#!/usr/bin/env bash
set -euo pipefail

# PopupDrop 2차 최종 통합 테스트용 curl 스크립트
# - 기본 실행: [필수] 시나리오 1~5 + 6B(재입장 후 이전 키 멱등 재전송) + 7(세션 무효화/로그아웃)
# - --extended 옵션: [확장] 시나리오 6 (max-capacity=1 다중 고객 대기·중복 대기·WAITING 차단·승격·재고 초과 롤백·타인 동일 키 독립 주문·3인 FIFO)
# - --check-pr50 / --check-404 옵션: [공통] PR #50 (미등록 URL 404 C004 + 경로 변수 타입 오류 400 C001) 검증
# - --isolate 옵션: 실행마다 demo_customer 해시를 복사한 임시 테스트 회원 3명 생성 (반복 실행 가능 + 3인 FIFO/만료 테스트 활성화)
# - --verify-db 옵션: 구매·멱등 재시도·WAITING 차단·롤백 전후 MySQL 상태 대조 (+ --extended --isolate 시 만료 E003·승격 검증)
#
# 환경변수로 값 재정의 가능 (CUSTOMER2_PW 생략 시 CUSTOMER1_PW와 동일한 값 사용):
#   BASE_URL=http://localhost:8080 POPUP_ID=1 PRODUCT_ID=1 CUSTOMER1_PW='...' \
#     bash scripts/demo/integration-v2-test.sh [--extended] [--check-pr50] [--isolate] [--verify-db]

BASE_URL="${BASE_URL:-http://localhost:8080}"
POPUP_ID="${POPUP_ID:-1}"
PRODUCT_ID="${PRODUCT_ID:-1}"
PRODUCT_PRICE="${PRODUCT_PRICE:-8000}"
MYSQL_CONTAINER="${MYSQL_CONTAINER:-popupdrop-mysql}"
DB_NAME="${DB_NAME:-popupdrop}"
IDEMPOTENCY_KEY="${IDEMPOTENCY_KEY:-demo-v2-order-$(date +%s)-$$}"
IDEMPOTENCY_KEY_NEW="${IDEMPOTENCY_KEY_NEW:-demo-v2-new-$(date +%s)-$$}"
IDEMPOTENCY_KEY_OVER="${IDEMPOTENCY_KEY_OVER:-demo-v2-over-$(date +%s)-$$}"
CUSTOMER1_ID="${CUSTOMER1_ID:-demo_customer}"
CUSTOMER1_PW="${CUSTOMER1_PW:-}"
CUSTOMER2_ID="${CUSTOMER2_ID:-demo_customer2}"
CUSTOMER2_PW="${CUSTOMER2_PW:-}"
CUSTOMER3_ID="${CUSTOMER3_ID:-}"
CUSTOMER3_PW="${CUSTOMER3_PW:-}"

RUN_EXTENDED=false
CHECK_PR50=false
ISOLATE_USERS=false
VERIFY_DB=false

for arg in "$@"; do
    case "$arg" in
        --extended)
            RUN_EXTENDED=true
            ;;
        --check-404|--check-pr50)
            CHECK_PR50=true
            ;;
        --isolate)
            ISOLATE_USERS=true
            ;;
        --verify-db)
            VERIFY_DB=true
            ;;
        *)
            echo "사용법: $0 [--extended] [--check-pr50|--check-404] [--isolate] [--verify-db]"
            exit 1
            ;;
    esac
done

if [[ -z "$CUSTOMER1_PW" ]]; then
    read -rs -p "시연 계정(${CUSTOMER1_ID}) 비밀번호 입력: " CUSTOMER1_PW
    echo
fi
if [[ -z "$CUSTOMER1_PW" ]]; then
    echo "오류: 시연 계정 비밀번호가 비어 있습니다." >&2
    exit 1
fi
CUSTOMER2_PW="${CUSTOMER2_PW:-$CUSTOMER1_PW}"
CUSTOMER3_PW="${CUSTOMER3_PW:-$CUSTOMER1_PW}"

COOKIE_1="$(mktemp)"
COOKIE_1_OLD="$(mktemp)"
COOKIE_2="$(mktemp)"
COOKIE_3="$(mktemp)"
COOKIE_BAD="$(mktemp)"
RESP_BODY="$(mktemp)"

cleanup() {
    rm -f "$COOKIE_1" "$COOKIE_1_OLD" "$COOKIE_2" "$COOKIE_3" "$COOKIE_BAD" "$RESP_BODY"
}
trap cleanup EXIT

PASS_COUNT=0
FAIL_COUNT=0
LAST_BODY=""

db_query() {
    local sql="$1"
    docker exec -i "$MYSQL_CONTAINER" sh -c \
        'MYSQL_PWD="$MYSQL_PASSWORD" mysql --default-character-set=utf8mb4 -u "$MYSQL_USER" -BN "$1"' \
        -- "$DB_NAME" <<< "$sql" | tr -d '\r'
}

JSON_PARSER="regex"
if command -v node >/dev/null 2>&1; then
    JSON_PARSER="node"
elif command -v jq >/dev/null 2>&1; then
    JSON_PARSER="jq"
fi

json_int() {
    local body="$1"
    local key="$2"
    case "$JSON_PARSER" in
        node)
            printf '%s' "$body" | node -e '
                const fs = require("fs");
                const k = process.argv[1];
                try {
                    const data = JSON.parse(fs.readFileSync(0, "utf8"));
                    if (data && typeof data === "object" && !Array.isArray(data) &&
                        Object.prototype.hasOwnProperty.call(data, k) &&
                        Number.isInteger(data[k])) {
                        process.stdout.write(String(data[k]));
                    }
                } catch {}
            ' "$key"
            ;;
        jq)
            printf '%s' "$body" | jq -r --arg k "$key" \
                'if type == "object" and has($k) and (.[$k] | type == "number") and (.[$k] == (.[$k] | floor)) then .[$k] | tostring else empty end' \
                2>/dev/null || true
            ;;
        *)
            printf '%s' "$body" | sed -n "s/.*\"${key}\"[[:space:]]*:[[:space:]]*\([0-9][0-9]*\)\([[:space:]]*[,}\]]\|$\).*/\1/p" | head -n 1
            ;;
    esac
}

json_str() {
    local body="$1"
    local key="$2"
    case "$JSON_PARSER" in
        node)
            printf '%s' "$body" | node -e '
                const fs = require("fs");
                const k = process.argv[1];
                try {
                    const data = JSON.parse(fs.readFileSync(0, "utf8"));
                    if (data && typeof data === "object" && !Array.isArray(data) &&
                        Object.prototype.hasOwnProperty.call(data, k) &&
                        typeof data[k] === "string") {
                        process.stdout.write(data[k]);
                    }
                } catch {}
            ' "$key"
            ;;
        jq)
            printf '%s' "$body" | jq -r --arg k "$key" \
                'if type == "object" and has($k) and (.[$k] | type == "string") then .[$k] else empty end' \
                2>/dev/null || true
            ;;
        *)
            printf '%s' "$body" | sed -n "s/.*\"${key}\"[[:space:]]*:[[:space:]]*\"\([^\"]*\)\"[[:space:]]*\([,}]\|$\).*/\1/p" | head -n 1
            ;;
    esac
}

json_is_null() {
    local body="$1"
    local key="$2"
    case "$JSON_PARSER" in
        node)
            printf '%s' "$body" | node -e '
                const fs = require("fs");
                const k = process.argv[1];
                try {
                    const data = JSON.parse(fs.readFileSync(0, "utf8"));
                    const ok = !!(data && typeof data === "object" && !Array.isArray(data) &&
                        Object.prototype.hasOwnProperty.call(data, k) && data[k] === null);
                    process.exit(ok ? 0 : 1);
                } catch {
                    process.exit(1);
                }
            ' "$key"
            ;;
        jq)
            printf '%s' "$body" | jq -e --arg k "$key" \
                'type == "object" and has($k) and .[$k] == null' >/dev/null 2>&1
            ;;
        *)
            printf '%s' "$body" | grep -qE "\"${key}\"[[:space:]]*:[[:space:]]*null([[:space:]]*[,}])"
            ;;
    esac
}

json_has_int() {
    local body="$1"
    local key="$2"
    local expected="$3"
    [[ "$expected" =~ ^[0-9]+$ ]] || return 1
    case "$JSON_PARSER" in
        node)
            printf '%s' "$body" | node -e '
                const fs = require("fs");
                const k = process.argv[1];
                const expected = Number(process.argv[2]);
                function hasKeyVal(node) {
                    if (Array.isArray(node)) {
                        return node.some(hasKeyVal);
                    }
                    if (node && typeof node === "object") {
                        if (Object.prototype.hasOwnProperty.call(node, k) && node[k] === expected) {
                            return true;
                        }
                        return Object.values(node).some(hasKeyVal);
                    }
                    return false;
                }
                try {
                    const data = JSON.parse(fs.readFileSync(0, "utf8"));
                    process.exit(hasKeyVal(data) ? 0 : 1);
                } catch {
                    process.exit(1);
                }
            ' "$key" "$expected"
            ;;
        jq)
            printf '%s' "$body" | jq -e --arg k "$key" --argjson v "$expected" \
                'any(.. | objects; has($k) and .[$k] == $v)' >/dev/null 2>&1
            ;;
        *)
            printf '%s' "$body" | grep -qE "\"${key}\"[[:space:]]*:[[:space:]]*${expected}([[:space:]]*[,}\]])"
            ;;
    esac
}

pass() {
    echo "[PASS] $1"
    PASS_COUNT=$((PASS_COUNT + 1))
}

fail() {
    echo "[FAIL] $1"
    FAIL_COUNT=$((FAIL_COUNT + 1))
}

assert_eq() {
    local label="$1"
    local actual="$2"
    local expected="$3"
    if [[ "$actual" == "$expected" ]]; then
        pass "${label} (value=${actual})"
    else
        fail "${label} (expected=${expected}, actual=${actual})"
    fi
}

assert_ne() {
    local label="$1"
    local actual="$2"
    local unexpected="$3"
    if [[ -n "$actual" && "$actual" != "$unexpected" ]]; then
        pass "${label} (value=${actual})"
    else
        fail "${label} (must not equal ${unexpected}, actual=${actual})"
    fi
}

assert_gt() {
    local label="$1"
    local left="$2"
    local right="$3"
    if [[ "$left" =~ ^[0-9]+$ && "$right" =~ ^[0-9]+$ && "$left" -gt "$right" ]]; then
        pass "${label} (${left} > ${right})"
    else
        fail "${label} (expected ${left} > ${right})"
    fi
}

assert_non_empty() {
    local label="$1"
    local actual="$2"
    if [[ -n "$actual" ]]; then
        pass "${label} (value=${actual})"
    else
        fail "${label} (expected non-empty value)"
    fi
}

assert_json_null() {
    local label="$1"
    local body="$2"
    local key="$3"
    if json_is_null "$body" "$key"; then
        pass "${label} (${key}=null)"
    else
        fail "${label} (expected ${key}=null in '${body}')"
    fi
}

assert_json_contains_int() {
    local label="$1"
    local body="$2"
    local key="$3"
    local expected="$4"
    if json_has_int "$body" "$key" "$expected"; then
        pass "${label} (${key}=${expected})"
    else
        fail "${label} (missing ${key}=${expected} in '${body}')"
    fi
}

assert_json_not_contains_int() {
    local label="$1"
    local body="$2"
    local key="$3"
    local unexpected="$4"
    if [[ ! "$unexpected" =~ ^[0-9]+$ ]]; then
        fail "${label} (invalid unexpected integer '${unexpected}')"
    elif json_has_int "$body" "$key" "$unexpected"; then
        fail "${label} (unexpected ${key}=${unexpected} in '${body}')"
    else
        pass "${label} (${key}!=${unexpected})"
    fi
}

request() {
    local label="$1"
    local expected_status="$2"
    local method="$3"
    local path="$4"
    local cookie_file="$5"
    local body="${6:-}"
    local expected_code="${7:-}"

    local -a curl_args=(-sS -o "$RESP_BODY" -w "%{http_code}" -X "$method")
    if [[ -n "$cookie_file" ]]; then
        curl_args+=(-b "$cookie_file" -c "$cookie_file")
    fi
    if [[ -n "$body" ]]; then
        curl_args+=(-H "Content-Type: application/json; charset=utf-8" --data-binary @-)
    fi

    local status
    if [[ -n "$body" ]]; then
        status="$(printf '%s' "$body" | curl "${curl_args[@]}" "${BASE_URL}${path}")"
    else
        status="$(curl "${curl_args[@]}" "${BASE_URL}${path}")"
    fi
    LAST_BODY="$(cat "$RESP_BODY")"

    if [[ "$status" != "$expected_status" ]]; then
        fail "${label} | HTTP ${status} (expected ${expected_status})"
    elif [[ -n "$expected_code" ]]; then
        local actual_code
        actual_code="$(json_str "$LAST_BODY" "code")"
        if [[ "$actual_code" == "$expected_code" ]]; then
            pass "${label} | HTTP ${status}, code=${actual_code}"
        else
            fail "${label} | HTTP ${status}, code=${actual_code} (expected code=${expected_code})"
        fi
    else
        pass "${label} | HTTP ${status}"
    fi

    if [[ -n "$LAST_BODY" ]]; then
        echo "       body: ${LAST_BODY}"
    fi
}

if [[ "$ISOLATE_USERS" == "true" ]]; then
    command -v docker >/dev/null || { echo "오류: --isolate 옵션에는 docker CLI가 필요합니다." >&2; exit 1; }
    RUN_TAG="$(date +%s)_$$"
    ISO_1="v2_1_${RUN_TAG}"
    ISO_2="v2_2_${RUN_TAG}"
    ISO_3="v2_3_${RUN_TAG}"
    ISO_SQL="
INSERT INTO member (id_name, name, email, password_hash, role, created_date, updated_date)
SELECT CONCAT('v2_', t.n, '_${RUN_TAG}'),
       CONCAT('2차통합고객', t.n),
       CONCAT('v2_', t.n, '_${RUN_TAG}@example.com'),
       m.password_hash,
       'CUSTOMER',
       UTC_TIMESTAMP(6),
       UTC_TIMESTAMP(6)
FROM member m
JOIN (SELECT 1 AS n UNION ALL SELECT 2 UNION ALL SELECT 3) t
WHERE m.id_name = 'demo_customer' AND m.role = 'CUSTOMER' AND m.password_hash LIKE '\$2%';
SELECT COUNT(*) FROM member WHERE id_name IN ('${ISO_1}', '${ISO_2}', '${ISO_3}');"
    CREATED_COUNT="$(db_query "$ISO_SQL" | tail -n 1)"
    if [[ "$CREATED_COUNT" != "3" ]]; then
        echo "오류: 임시 테스트 회원 생성 실패 (created=${CREATED_COUNT}). demo_customer 시드를 확인하세요." >&2
        exit 1
    fi
    CUSTOMER1_ID="$ISO_1"
    CUSTOMER2_ID="$ISO_2"
    CUSTOMER3_ID="$ISO_3"
    CUSTOMER2_PW="$CUSTOMER1_PW"
    CUSTOMER3_PW="$CUSTOMER1_PW"
    echo "[INFO] 격리 테스트 회원 3명 생성: ${CUSTOMER1_ID}, ${CUSTOMER2_ID}, ${CUSTOMER3_ID}"
fi

if [[ "$VERIFY_DB" == "true" ]]; then
    command -v docker >/dev/null || { echo "오류: --verify-db 옵션에는 docker CLI가 필요합니다." >&2; exit 1; }
fi

get_stock() {
    db_query "SELECT quantity FROM stock WHERE product_id = ${PRODUCT_ID};"
}

get_order_count() {
    local id_name="$1"
    db_query "SELECT COUNT(*) FROM orders o JOIN member m ON m.id = o.member_id WHERE m.id_name = '${id_name}';"
}

get_latest_ticket_status() {
    local id_name="$1"
    db_query "SELECT t.status FROM entry_ticket t JOIN member m ON m.id = t.member_id WHERE m.id_name = '${id_name}' AND t.popup_id = ${POPUP_ID} ORDER BY t.id DESC LIMIT 1;"
}

ORDER_BODY_1="{\"popupId\":${POPUP_ID},\"idempotencyKey\":\"${IDEMPOTENCY_KEY}\",\"address\":\"서울시 강남구 테헤란로 1\",\"items\":[{\"productId\":${PRODUCT_ID},\"quantity\":1}]}"
ORDER_BODY_CONFLICT="{\"popupId\":${POPUP_ID},\"idempotencyKey\":\"${IDEMPOTENCY_KEY}\",\"address\":\"서울시 강남구 테헤란로 1\",\"items\":[{\"productId\":${PRODUCT_ID},\"quantity\":2}]}"
ORDER_BODY_NEW="{\"popupId\":${POPUP_ID},\"idempotencyKey\":\"${IDEMPOTENCY_KEY_NEW}\",\"address\":\"서울시 강남구 테헤란로 1\",\"items\":[{\"productId\":${PRODUCT_ID},\"quantity\":1}]}"
ORDER_BODY_OVER="{\"popupId\":${POPUP_ID},\"idempotencyKey\":\"${IDEMPOTENCY_KEY_OVER}\",\"address\":\"서울시 강남구 테헤란로 1\",\"items\":[{\"productId\":${PRODUCT_ID},\"quantity\":99}]}"

echo "============================================================"
echo "PopupDrop 2차 최종 통합 테스트 시작 (${BASE_URL}, popupId=${POPUP_ID}, productId=${PRODUCT_ID})"
echo "customer1=${CUSTOMER1_ID}, customer2=${CUSTOMER2_ID}, idempotencyKey=${IDEMPOTENCY_KEY}"
echo "extended=${RUN_EXTENDED}, checkPr50=${CHECK_PR50}, isolate=${ISOLATE_USERS}, verifyDb=${VERIFY_DB}"
echo "============================================================"

echo ""
echo "=== [시나리오 1] 비로그인 요청 차단 확인 (401 C002) ==="
request "1-1. 비로그인 대기 등록 차단" "401" "POST" "/api/popups/${POPUP_ID}/queue" "" "" "C002"
request "1-2. 비로그인 대기 상태 폴링 차단" "401" "GET" "/api/popups/${POPUP_ID}/queue/status" "" "" "C002"
request "1-3. 비로그인 퇴장 차단" "401" "POST" "/api/popups/${POPUP_ID}/queue/exit" "" "" "C002"
request "1-4. 비로그인 상품 조회 차단" "401" "GET" "/api/popups/${POPUP_ID}/products" "" "" "C002"
request "1-5. 비로그인 구매 요청 차단" "401" "POST" "/api/orders" "" "$ORDER_BODY_1" "C002"
request "1-6. 비로그인 주문 목록 조회 차단" "401" "GET" "/api/orders" "" "" "C002"
request "1-7. 비로그인 주문 상세 조회 차단" "401" "GET" "/api/orders/1" "" "" "C002"

echo ""
echo "=== [시나리오 2] 잘못된 로그인 & 고객 1 미입장 우회 차단 ==="
request "2-0a. 잘못된 비밀번호 로그인 차단" "401" "POST" "/api/auth/login" "$COOKIE_BAD" "{\"idName\":\"${CUSTOMER1_ID}\",\"password\":\"wrong-password\"}" "C002"
request "2-0b. 잘못된 로그인 후 보호 API 접근 차단" "401" "GET" "/api/orders" "$COOKIE_BAD" "" "C002"
request "2-1. 고객 1 로그인" "204" "POST" "/api/auth/login" "$COOKIE_1" "{\"idName\":\"${CUSTOMER1_ID}\",\"password\":\"${CUSTOMER1_PW}\"}"
request "2-2. 미입장 상품 목록 조회 차단" "404" "GET" "/api/popups/${POPUP_ID}/products" "$COOKIE_1" "" "E001"
request "2-3. 미입장 구매 API 직접 호출 차단" "404" "POST" "/api/orders" "$COOKIE_1" "$ORDER_BODY_1" "E001"
request "2-4. 미입장 상태 본인 주문 목록 조회 허용" "200" "GET" "/api/orders" "$COOKIE_1"
assert_eq "2-4b. 미입장 본인 주문 목록 빈 배열" "$LAST_BODY" "[]"

echo ""
echo "=== [시나리오 3] 메인 해피패스 (입장 · 중복 입장 불변 · WAITING 차단 · 구매) ==="
request "3-1. 고객 1 입장 대기 등록 (ACTIVE)" "200" "POST" "/api/popups/${POPUP_ID}/queue" "$COOKIE_1"
TICKET1_ID="$(json_int "$LAST_BODY" "id")"
TICKET1_NUM="$(json_int "$LAST_BODY" "number")"
TICKET1_EXP="$(json_str "$LAST_BODY" "expiresAt")"
TICKET1_EXP_PREFIX="${TICKET1_EXP:0:19}"
assert_eq "3-1b. 고객 1 상태 ACTIVE" "$(json_str "$LAST_BODY" "status")" "ACTIVE"
assert_non_empty "3-1c. 고객 1 expiresAt 존재" "$TICKET1_EXP"

request "3-1d. 고객 1 ACTIVE 중복 입장 등록" "200" "POST" "/api/popups/${POPUP_ID}/queue" "$COOKIE_1"
assert_eq "3-1e. 중복 입장 티켓 ID 유지" "$(json_int "$LAST_BODY" "id")" "$TICKET1_ID"
assert_eq "3-1f. 중복 입장 순번 유지" "$(json_int "$LAST_BODY" "number")" "$TICKET1_NUM"
assert_eq "3-1g. 중복 입장 상태 ACTIVE 유지" "$(json_str "$LAST_BODY" "status")" "ACTIVE"
DUP_EXP="$(json_str "$LAST_BODY" "expiresAt")"
assert_eq "3-1h. 중복 입장 만료 시각 유지" "${DUP_EXP:0:19}" "$TICKET1_EXP_PREFIX"

if [[ "$RUN_EXTENDED" == "true" ]]; then
    echo ">>> [확장 6 사전단계] 고객 1 ACTIVE 상태에서 고객 2 WAITING 진입 (max-capacity=1 전제)"
    request "6-1. 고객 2 로그인" "204" "POST" "/api/auth/login" "$COOKIE_2" "{\"idName\":\"${CUSTOMER2_ID}\",\"password\":\"${CUSTOMER2_PW}\"}"
    request "6-2. 고객 2 대기 등록 (WAITING)" "200" "POST" "/api/popups/${POPUP_ID}/queue" "$COOKIE_2"
    TICKET2_ID="$(json_int "$LAST_BODY" "id")"
    TICKET2_NUM="$(json_int "$LAST_BODY" "number")"
    assert_eq "6-2b. 고객 2 상태 WAITING" "$(json_str "$LAST_BODY" "status")" "WAITING"
    assert_eq "6-2c. 고객 2 앞 대기자 수 0" "$(json_int "$LAST_BODY" "peopleAhead")" "0"
    assert_json_null "6-2d. 고객 2 WAITING expiresAt null" "$LAST_BODY" "expiresAt"

    request "6-2e. 고객 2 WAITING 중복 대기 등록" "200" "POST" "/api/popups/${POPUP_ID}/queue" "$COOKIE_2"
    assert_eq "6-2f. 중복 대기 티켓 ID 유지" "$(json_int "$LAST_BODY" "id")" "$TICKET2_ID"
    assert_eq "6-2g. 중복 대기 순번 유지" "$(json_int "$LAST_BODY" "number")" "$TICKET2_NUM"
    assert_eq "6-2h. 중복 대기 상태 WAITING 유지" "$(json_str "$LAST_BODY" "status")" "WAITING"

    request "6-3a. 고객 2 대기 중 상품 조회 차단" "403" "GET" "/api/popups/${POPUP_ID}/products" "$COOKIE_2" "" "E002"
    if [[ "$VERIFY_DB" == "true" ]]; then
        STOCK_WAIT_BEFORE="$(get_stock)"
        ORDERS2_WAIT_BEFORE="$(get_order_count "$CUSTOMER2_ID")"
    fi
    request "6-3b. 고객 2 대기 중 구매 API 직접 호출 차단" "403" "POST" "/api/orders" "$COOKIE_2" "$ORDER_BODY_1" "E002"
    if [[ "$VERIFY_DB" == "true" ]]; then
        assert_eq "6-3b1. [DB] WAITING 구매 차단 후 재고 불변" "$(get_stock)" "$STOCK_WAIT_BEFORE"
        assert_eq "6-3b2. [DB] WAITING 구매 차단 후 고객 2 주문 건수 불변" "$(get_order_count "$CUSTOMER2_ID")" "$ORDERS2_WAIT_BEFORE"
        assert_eq "6-3b3. [DB] WAITING 구매 차단 후 입장권 WAITING 유지" "$(get_latest_ticket_status "$CUSTOMER2_ID")" "WAITING"
    fi
    request "6-3c. 고객 2 대기 중 자발적 퇴장 차단" "403" "POST" "/api/popups/${POPUP_ID}/queue/exit" "$COOKIE_2" "" "E002"

    if [[ -n "$CUSTOMER3_ID" ]]; then
        request "6-2i. 고객 3 로그인 (3인 FIFO 검증용)" "204" "POST" "/api/auth/login" "$COOKIE_3" "{\"idName\":\"${CUSTOMER3_ID}\",\"password\":\"${CUSTOMER3_PW}\"}"
        request "6-2j. 고객 3 대기 등록 (WAITING, peopleAhead=1)" "200" "POST" "/api/popups/${POPUP_ID}/queue" "$COOKIE_3"
        TICKET3_ID="$(json_int "$LAST_BODY" "id")"
        TICKET3_NUM="$(json_int "$LAST_BODY" "number")"
        assert_eq "6-2k. 고객 3 상태 WAITING" "$(json_str "$LAST_BODY" "status")" "WAITING"
        assert_eq "6-2l. 고객 3 앞 대기자 수 1" "$(json_int "$LAST_BODY" "peopleAhead")" "1"
        assert_gt "6-2m. 고객 3 순번이 고객 2보다 큼" "$TICKET3_NUM" "$TICKET2_NUM"
        assert_json_null "6-2n. 고객 3 WAITING expiresAt null" "$LAST_BODY" "expiresAt"
    fi
else
    request "5-0. 고객 2 로그인 (IDOR 확인용)" "204" "POST" "/api/auth/login" "$COOKIE_2" "{\"idName\":\"${CUSTOMER2_ID}\",\"password\":\"${CUSTOMER2_PW}\"}"
fi

request "3-2. 고객 1 반복 폴링 조회" "200" "GET" "/api/popups/${POPUP_ID}/queue/status" "$COOKIE_1"
POLL_EXP="$(json_str "$LAST_BODY" "expiresAt")"
assert_eq "3-2b. 폴링 티켓 ID 유지" "$(json_int "$LAST_BODY" "id")" "$TICKET1_ID"
assert_eq "3-2c. 폴링 상태 ACTIVE 유지" "$(json_str "$LAST_BODY" "status")" "ACTIVE"
assert_eq "3-2d. 폴링 만료 시각 유지" "${POLL_EXP:0:19}" "$TICKET1_EXP_PREFIX"

request "3-3. 고객 1 상품 목록 조회" "200" "GET" "/api/popups/${POPUP_ID}/products" "$COOKIE_1"
assert_json_contains_int "3-3b. 상품 목록에 productId=${PRODUCT_ID} 포함" "$LAST_BODY" "id" "$PRODUCT_ID"

if [[ "$VERIFY_DB" == "true" ]]; then
    STOCK_BEFORE="$(get_stock)"
    ORDERS1_BEFORE="$(get_order_count "$CUSTOMER1_ID")"
fi

request "3-4. 고객 1 모의 즉시 구매" "200" "POST" "/api/orders" "$COOKIE_1" "$ORDER_BODY_1"
CREATED_ORDER_ID="$(json_int "$LAST_BODY" "orderId")"
assert_non_empty "3-4b. orderId 반환 확인" "$CREATED_ORDER_ID"
assert_eq "3-4c. totalPrice 일치 확인" "$(json_int "$LAST_BODY" "totalPrice")" "$PRODUCT_PRICE"

if [[ "$VERIFY_DB" == "true" ]]; then
    assert_eq "3-4d. [DB] 구매 직후 재고 1 감소" "$(get_stock)" "$((STOCK_BEFORE - 1))"
    assert_eq "3-4e. [DB] 구매 직후 고객 1 주문 1건 증가" "$(get_order_count "$CUSTOMER1_ID")" "$((ORDERS1_BEFORE + 1))"
    assert_eq "3-4f. [DB] 구매 직후 고객 1 입장권 EXITED" "$(get_latest_ticket_status "$CUSTOMER1_ID")" "EXITED"
fi

echo ""
echo "=== [시나리오 4] 구매 직후 재조회/재퇴장 차단 & 멱등성 재시도/충돌 ==="
request "4-1. 구매 직후 고객 1 상품 조회 재호출 차단" "403" "GET" "/api/popups/${POPUP_ID}/products" "$COOKIE_1" "" "E002"
request "4-1b. 구매 직후 EXITED 상태 재퇴장 차단" "403" "POST" "/api/popups/${POPUP_ID}/queue/exit" "$COOKIE_1" "" "E002"
request "4-2. 동일 idempotencyKey 재전송 (기존 주문 반환)" "200" "POST" "/api/orders" "$COOKIE_1" "$ORDER_BODY_1"
assert_eq "4-2b. 멱등 재전송 orderId 동일" "$(json_int "$LAST_BODY" "orderId")" "$CREATED_ORDER_ID"
assert_eq "4-2c. 멱등 재전송 totalPrice 동일" "$(json_int "$LAST_BODY" "totalPrice")" "$PRODUCT_PRICE"

if [[ "$VERIFY_DB" == "true" ]]; then
    assert_eq "4-2d. [DB] 멱등 재전송 후 재고 변동 없음" "$(get_stock)" "$((STOCK_BEFORE - 1))"
    assert_eq "4-2e. [DB] 멱등 재전송 후 주문 건수 변동 없음" "$(get_order_count "$CUSTOMER1_ID")" "$((ORDERS1_BEFORE + 1))"
fi

request "4-3. 동일 idempotencyKey + 다른 수량 요청 충돌" "409" "POST" "/api/orders" "$COOKIE_1" "$ORDER_BODY_CONFLICT" "C005"
request "4-4. 구매 직후 새 idempotencyKey 재구매 차단" "403" "POST" "/api/orders" "$COOKIE_1" "$ORDER_BODY_NEW" "E002"

echo ""
echo "=== [시나리오 5] 본인 주문 스냅샷 조회 & 타인 IDOR 차단 (#48) ==="
request "5-1. 고객 1 본인 주문 목록 조회" "200" "GET" "/api/orders" "$COOKIE_1"
assert_json_contains_int "5-1b. 고객 1 목록에 본인 orderId 포함" "$LAST_BODY" "orderId" "$CREATED_ORDER_ID"

if [[ -n "$CREATED_ORDER_ID" ]]; then
    request "5-2. 고객 1 본인 주문 상세 스냅샷 조회 (orderId=${CREATED_ORDER_ID})" "200" "GET" "/api/orders/${CREATED_ORDER_ID}" "$COOKIE_1"
    assert_eq "5-2b. 주문 상세 orderId 일치" "$(json_int "$LAST_BODY" "orderId")" "$CREATED_ORDER_ID"
    assert_eq "5-2c. 주문 상세 state CONFIRMED" "$(json_str "$LAST_BODY" "state")" "CONFIRMED"
    assert_eq "5-2d. 주문 상세 totalPrice 일치" "$(json_int "$LAST_BODY" "totalPrice")" "$PRODUCT_PRICE"
    assert_json_contains_int "5-2e. 주문 상세 productId 포함" "$LAST_BODY" "productId" "$PRODUCT_ID"
    assert_json_contains_int "5-2f. 주문 상세 quantity=1 포함" "$LAST_BODY" "quantity" "1"

    request "5-3. 존재하지 않는 주문 상세 조회 차단" "404" "GET" "/api/orders/999999" "$COOKIE_1" "" "C004"
    request "5-4. 고객 2가 고객 1 주문 상세 접근 시도 (IDOR 차단)" "403" "GET" "/api/orders/${CREATED_ORDER_ID}" "$COOKIE_2" "" "C003"
else
    fail "5-2~5-4. orderId 추출 실패로 상세/IDOR 검증을 수행할 수 없습니다."
fi

request "5-5. 고객 2 본인 주문 목록 조회 (타인 주문 미노출)" "200" "GET" "/api/orders" "$COOKIE_2"
assert_eq "5-5b. 고객 2 주문 목록 빈 배열" "$LAST_BODY" "[]"

if [[ "$RUN_EXTENDED" == "true" ]]; then
    echo ""
    echo "=== [시나리오 6 - 확장] 고객 2 승격 · 3인 FIFO · 재고 부족 롤백 · 타인 동일 키 독립 주문 ==="
    if [[ -n "$CUSTOMER3_ID" ]]; then
        request "6-4a. [FIFO] 뒷순번 고객 3 먼저 폴링 (여전히 WAITING)" "200" "GET" "/api/popups/${POPUP_ID}/queue/status" "$COOKIE_3"
        assert_eq "6-4a1. [FIFO] 고객 3 상태 WAITING 유지" "$(json_str "$LAST_BODY" "status")" "WAITING"
        assert_eq "6-4a2. [FIFO] 고객 3 앞 대기자 수 0" "$(json_int "$LAST_BODY" "peopleAhead")" "0"
    fi
    request "6-4. 고객 2 폴링 조회 (ACTIVE 승격)" "200" "GET" "/api/popups/${POPUP_ID}/queue/status" "$COOKIE_2"
    TICKET2_PROMOTED_EXP="$(json_str "$LAST_BODY" "expiresAt")"
    assert_eq "6-4b. 고객 2 상태 ACTIVE 승격 확인" "$(json_str "$LAST_BODY" "status")" "ACTIVE"
    assert_non_empty "6-4c. 고객 2 승격 후 expiresAt 존재" "$TICKET2_PROMOTED_EXP"

    request "6-5. 고객 2 승격 후 상품 목록 조회" "200" "GET" "/api/popups/${POPUP_ID}/products" "$COOKIE_2"
    assert_json_contains_int "6-5b. 고객 2 상품 목록에 productId=${PRODUCT_ID} 포함" "$LAST_BODY" "id" "$PRODUCT_ID"

    if [[ "$VERIFY_DB" == "true" ]]; then
        STOCK_MID="$(get_stock)"
        ORDERS2_BEFORE="$(get_order_count "$CUSTOMER2_ID")"
    fi

    request "6-6. 재고 초과 수량(99) 주문 거절 및 롤백" "409" "POST" "/api/orders" "$COOKIE_2" "$ORDER_BODY_OVER" "O001"
    if [[ "$VERIFY_DB" == "true" ]]; then
        assert_eq "6-6b. [DB] 롤백 후 재고 불변" "$(get_stock)" "$STOCK_MID"
        assert_eq "6-6c. [DB] 롤백 후 고객 2 주문 건수 불변" "$(get_order_count "$CUSTOMER2_ID")" "$ORDERS2_BEFORE"
        assert_eq "6-6d. [DB] 롤백 후 고객 2 ACTIVE 유지" "$(get_latest_ticket_status "$CUSTOMER2_ID")" "ACTIVE"
    fi

    request "6-7. 고객 2가 고객 1과 동일한 idempotencyKey로 정상 구매" "200" "POST" "/api/orders" "$COOKIE_2" "$ORDER_BODY_1"
    ORDER2_ID="$(json_int "$LAST_BODY" "orderId")"
    assert_ne "6-7b. 서로 다른 회원 동일 키 독립 orderId 생성" "$ORDER2_ID" "$CREATED_ORDER_ID"
    assert_eq "6-7c. 고객 2 주문 totalPrice 일치" "$(json_int "$LAST_BODY" "totalPrice")" "$PRODUCT_PRICE"

    if [[ "$VERIFY_DB" == "true" ]]; then
        assert_eq "6-7d. [DB] 고객 2 구매 후 재고 1 감소" "$(get_stock)" "$((STOCK_MID - 1))"
        assert_eq "6-7e. [DB] 고객 2 구매 후 주문 1건 증가" "$(get_order_count "$CUSTOMER2_ID")" "$((ORDERS2_BEFORE + 1))"
        assert_eq "6-7f. [DB] 고객 2 구매 후 입장권 EXITED" "$(get_latest_ticket_status "$CUSTOMER2_ID")" "EXITED"
    fi

    request "6-8. 두 회원 모두 주문 보유 상태에서 고객 2 목록 조회" "200" "GET" "/api/orders" "$COOKIE_2"
    assert_json_contains_int "6-8b. 고객 2 목록에 본인 orderId 포함" "$LAST_BODY" "orderId" "$ORDER2_ID"
    assert_json_not_contains_int "6-8c. 고객 2 목록에 고객 1 orderId 미포함" "$LAST_BODY" "orderId" "$CREATED_ORDER_ID"

    if [[ -n "$CUSTOMER3_ID" ]]; then
        request "6-9a. [FIFO] 고객 2 구매 후 고객 3 폴링 (ACTIVE 승격)" "200" "GET" "/api/popups/${POPUP_ID}/queue/status" "$COOKIE_3"
        assert_eq "6-9a1. 고객 3 상태 ACTIVE 승격 확인" "$(json_str "$LAST_BODY" "status")" "ACTIVE"
        assert_non_empty "6-9a2. 고객 3 expiresAt 존재" "$(json_str "$LAST_BODY" "expiresAt")"

        if [[ "$VERIFY_DB" == "true" ]]; then
            echo ">>> [만료 E003 & 다음 대기자 승격] 고객 3 티켓 만료 처리 후 차단/승격 검증"
            request "6-10a. 고객 1 재입장 대기 등록 (WAITING)" "200" "POST" "/api/popups/${POPUP_ID}/queue" "$COOKIE_1"
            TICKET1_RE_ID="$(json_int "$LAST_BODY" "id")"
            TICKET1_RE_NUM="$(json_int "$LAST_BODY" "number")"
            assert_eq "6-10a1. 고객 1 재입장 상태 WAITING" "$(json_str "$LAST_BODY" "status")" "WAITING"
            assert_eq "6-10a2. 고객 1 재입장 앞 대기자 수 0" "$(json_int "$LAST_BODY" "peopleAhead")" "0"
            assert_gt "6-10a3. 재입장 새 티켓 ID 발급" "$TICKET1_RE_ID" "$TICKET1_ID"
            assert_gt "6-10a4. 재입장 새 순번 발급" "$TICKET1_RE_NUM" "$TICKET1_NUM"

            db_query "UPDATE entry_ticket SET expires_at = UTC_TIMESTAMP(6) - INTERVAL 1 SECOND WHERE id = ${TICKET3_ID};"
            request "6-10c. 만료된 고객 3 상품 조회 차단" "403" "GET" "/api/popups/${POPUP_ID}/products" "$COOKIE_3" "" "E003"
            request "6-10d. 만료된 고객 3 구매 API 호출 차단" "403" "POST" "/api/orders" "$COOKIE_3" "$ORDER_BODY_NEW" "E003"

            request "6-10e. 고객 1 폴링 (고객 3 만료 후 ACTIVE 승격)" "200" "GET" "/api/popups/${POPUP_ID}/queue/status" "$COOKIE_1"
            assert_eq "6-10e1. 고객 1 새 티켓 ID 유지" "$(json_int "$LAST_BODY" "id")" "$TICKET1_RE_ID"
            assert_eq "6-10e2. 고객 1 ACTIVE 승격 확인" "$(json_str "$LAST_BODY" "status")" "ACTIVE"
            assert_non_empty "6-10e3. 고객 1 승격 expiresAt 존재" "$(json_str "$LAST_BODY" "expiresAt")"

            request "6-10f. 고객 3 폴링 (지연 만료 EXPIRED 확인)" "200" "GET" "/api/popups/${POPUP_ID}/queue/status" "$COOKIE_3"
            assert_eq "6-10f1. 고객 3 티켓 ID 유지" "$(json_int "$LAST_BODY" "id")" "$TICKET3_ID"
            assert_eq "6-10f2. 고객 3 상태 EXPIRED 확인" "$(json_str "$LAST_BODY" "status")" "EXPIRED"
            CUSTOMER1_ALREADY_REENTERED=true
        else
            request "6-9b. 고객 3 자발적 퇴장 (정원 반환)" "204" "POST" "/api/popups/${POPUP_ID}/queue/exit" "$COOKIE_3"
        fi
    fi
fi

echo ""
echo "=== [시나리오 6B] 구매 완료 후 재입장 -> 이전 구매 키 멱등 재전송 -> 새 ACTIVE 유지 ==="
if [[ "${CUSTOMER1_ALREADY_REENTERED:-false}" != "true" ]]; then
    request "6B-1. 고객 1 재입장 등록 (새 ACTIVE 티켓)" "200" "POST" "/api/popups/${POPUP_ID}/queue" "$COOKIE_1"
    TICKET1_RE_ID="$(json_int "$LAST_BODY" "id")"
    TICKET1_RE_NUM="$(json_int "$LAST_BODY" "number")"
    assert_eq "6B-1b. 재입장 상태 ACTIVE" "$(json_str "$LAST_BODY" "status")" "ACTIVE"
    assert_gt "6B-1c. 재입장 새 티켓 ID 발급" "$TICKET1_RE_ID" "$TICKET1_ID"
    assert_gt "6B-1d. 재입장 새 순번 발급" "$TICKET1_RE_NUM" "$TICKET1_NUM"
fi

request "6B-2. 새 ACTIVE 상태에서 이전 구매 키 재전송" "200" "POST" "/api/orders" "$COOKIE_1" "$ORDER_BODY_1"
assert_eq "6B-2b. 이전 주문 ID 그대로 반환" "$(json_int "$LAST_BODY" "orderId")" "$CREATED_ORDER_ID"
assert_eq "6B-2c. 이전 주문 금액 그대로 반환" "$(json_int "$LAST_BODY" "totalPrice")" "$PRODUCT_PRICE"

request "6B-3. 멱등 재전송 후 새 입장권 상태 폴링" "200" "GET" "/api/popups/${POPUP_ID}/queue/status" "$COOKIE_1"
assert_eq "6B-3b. 새 티켓 ID 유지" "$(json_int "$LAST_BODY" "id")" "$TICKET1_RE_ID"
assert_eq "6B-3c. 새 입장권 ACTIVE 유지 (EXITED 전환 안 됨)" "$(json_str "$LAST_BODY" "status")" "ACTIVE"

request "6B-4. 고객 1 새 입장권 자발적 퇴장" "204" "POST" "/api/popups/${POPUP_ID}/queue/exit" "$COOKIE_1"

echo ""
echo "=== [시나리오 7] 공통 예외 & 세션 무효화/로그아웃 ==="
if [[ "$CHECK_PR50" == "true" ]]; then
    request "7-1a. 미등록 URL 요청 404 반환 (PR #50)" "404" "GET" "/api/not-found-check" "" "" "C004"
    request "7-1b. 잘못된 주문 ID 경로 변수 400 반환 (PR #50)" "400" "GET" "/api/orders/abc" "$COOKIE_1" "" "C001"
    request "7-1c. 잘못된 팝업 ID 경로 변수 400 반환 (PR #50)" "400" "GET" "/api/popups/abc/queue/status" "$COOKIE_1" "" "C001"
else
    echo "[SKIP] 7-1. PR #50 공통 예외(404 C004 / 잘못된 경로 변수 400 C001) 확인은 --check-pr50 옵션으로 실행하세요."
fi

cp "$COOKIE_1" "$COOKIE_1_OLD"
request "7-2a. 고객 1 재로그인 (세션 교체)" "204" "POST" "/api/auth/login" "$COOKIE_1" "{\"idName\":\"${CUSTOMER1_ID}\",\"password\":\"${CUSTOMER1_PW}\"}"
request "7-2b. 재로그인 전 이전 세션 쿠키 무효화 확인" "401" "GET" "/api/orders" "$COOKIE_1_OLD" "" "C002"
request "7-2c. 재로그인 후 새 세션 쿠키 정상 동작" "200" "GET" "/api/orders" "$COOKIE_1"
request "7-3a. 고객 1 로그아웃" "204" "POST" "/api/auth/logout" "$COOKIE_1"
request "7-3b. 로그아웃 직후 본인 주문 목록 조회 차단" "401" "GET" "/api/orders" "$COOKIE_1" "" "C002"

# [트랙 B 추가 섹션 - 준범] 필요한 구매·재고 검증 요청을 여기에 추가하세요.
# [트랙 C 추가 섹션 - 예원] 필요한 스냅샷·판매 종료 검증 요청을 여기에 추가하세요.

echo ""
echo "============================================================"
echo "테스트 종료: PASS=${PASS_COUNT}, FAIL=${FAIL_COUNT}"
echo "DB 결과 확인: scripts/demo/verify.sql 을 MySQL(--default-character-set=utf8mb4)에서 실행하세요."
echo "============================================================"

if [[ "$FAIL_COUNT" -gt 0 ]]; then
    exit 1
fi
