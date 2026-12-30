#!/usr/bin/env bash
set -euo pipefail

# PopupDrop 2차 최종 통합 테스트용 curl 스크립트
# - 기본 실행: [필수] 시나리오 1~5 (비로그인, 로그인, 미입장 우회, 입장->구매, 멱등성, 주문 조회/IDOR 차단) + 로그아웃
# - --extended 옵션: [확장] 시나리오 6 (max-capacity=1 다중 고객 대기·승격·재고 초과 롤백) 포함
# - --check-404 옵션: [공통] PR #50(미등록 URL 404 C004) 검증 포함
#
# 환경변수로 값 재정의 가능 (CUSTOMER2_PW 생략 시 CUSTOMER1_PW와 동일한 값 사용):
#   BASE_URL=http://localhost:8080 POPUP_ID=1 PRODUCT_ID=1 CUSTOMER1_PW='...' \
#     bash scripts/demo/integration-v2-test.sh [--extended] [--check-404]

BASE_URL="${BASE_URL:-http://localhost:8080}"
POPUP_ID="${POPUP_ID:-1}"
PRODUCT_ID="${PRODUCT_ID:-1}"
IDEMPOTENCY_KEY="${IDEMPOTENCY_KEY:-demo-v2-order-$(date +%s)}"
IDEMPOTENCY_KEY_OVER="${IDEMPOTENCY_KEY_OVER:-demo-v2-over-$(date +%s)}"
CUSTOMER1_ID="${CUSTOMER1_ID:-demo_customer}"
CUSTOMER1_PW="${CUSTOMER1_PW:-}"
CUSTOMER2_ID="${CUSTOMER2_ID:-demo_customer2}"
CUSTOMER2_PW="${CUSTOMER2_PW:-}"

RUN_EXTENDED=false
CHECK_404=false
for arg in "$@"; do
    case "$arg" in
        --extended)
            RUN_EXTENDED=true
            ;;
        --check-404)
            CHECK_404=true
            ;;
        *)
            echo "사용법: $0 [--extended] [--check-404]"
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

COOKIE_1="$(mktemp)"
COOKIE_2="$(mktemp)"
RESP_BODY="$(mktemp)"

cleanup() {
    rm -f "$COOKIE_1" "$COOKIE_2" "$RESP_BODY"
}
trap cleanup EXIT

PASS_COUNT=0
FAIL_COUNT=0
LAST_BODY=""

request() {
    local label="$1"
    local expected_status="$2"
    local method="$3"
    local path="$4"
    local cookie_file="$5"
    local body="${6:-}"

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

    if [[ "$status" == "$expected_status" ]]; then
        echo "[PASS] ${label} | HTTP ${status} (expected ${expected_status})"
        PASS_COUNT=$((PASS_COUNT + 1))
    else
        echo "[FAIL] ${label} | HTTP ${status} (expected ${expected_status})"
        FAIL_COUNT=$((FAIL_COUNT + 1))
    fi
    if [[ -n "$LAST_BODY" ]]; then
        echo "       body: ${LAST_BODY}"
    fi
}

ORDER_BODY_1="{\"popupId\":${POPUP_ID},\"idempotencyKey\":\"${IDEMPOTENCY_KEY}\",\"address\":\"서울시 강남구 테헤란로 1\",\"items\":[{\"productId\":${PRODUCT_ID},\"quantity\":1}]}"
ORDER_BODY_CONFLICT="{\"popupId\":${POPUP_ID},\"idempotencyKey\":\"${IDEMPOTENCY_KEY}\",\"address\":\"서울시 강남구 테헤란로 1\",\"items\":[{\"productId\":${PRODUCT_ID},\"quantity\":2}]}"
ORDER_BODY_OVER="{\"popupId\":${POPUP_ID},\"idempotencyKey\":\"${IDEMPOTENCY_KEY_OVER}\",\"address\":\"서울시 강남구 테헤란로 1\",\"items\":[{\"productId\":${PRODUCT_ID},\"quantity\":99}]}"

echo "============================================================"
echo "PopupDrop 2차 최종 통합 테스트 시작 (${BASE_URL}, popupId=${POPUP_ID}, productId=${PRODUCT_ID})"
echo "idempotencyKey=${IDEMPOTENCY_KEY}, extended=${RUN_EXTENDED}, check404=${CHECK_404}"
echo "============================================================"

echo ""
echo "=== [시나리오 1] 비로그인 요청 차단 확인 (401 C002) ==="
request "1-1. 비로그인 대기 등록 차단" "401" "POST" "/api/popups/${POPUP_ID}/queue" ""
request "1-2. 비로그인 상품 조회 차단" "401" "GET" "/api/popups/${POPUP_ID}/products" ""
request "1-3. 비로그인 구매 요청 차단" "401" "POST" "/api/orders" "" "$ORDER_BODY_1"
request "1-4. 비로그인 주문 목록 조회 차단" "401" "GET" "/api/orders" ""
request "1-5. 비로그인 주문 상세 조회 차단" "401" "GET" "/api/orders/1" ""

echo ""
echo "=== [시나리오 2] 고객 1 로그인 & 미입장 우회 차단 ==="
request "2-1. 고객 1 로그인" "204" "POST" "/api/auth/login" "$COOKIE_1" "{\"idName\":\"${CUSTOMER1_ID}\",\"password\":\"${CUSTOMER1_PW}\"}"
request "2-2. 미입장 상품 목록 조회 차단" "404" "GET" "/api/popups/${POPUP_ID}/products" "$COOKIE_1"
request "2-3. 미입장 구매 API 직접 호출 차단" "404" "POST" "/api/orders" "$COOKIE_1" "$ORDER_BODY_1"
request "2-4. 미입장 상태 본인 주문 목록 조회 허용" "200" "GET" "/api/orders" "$COOKIE_1"

echo ""
echo "=== [시나리오 3] 메인 해피패스 (입장 -> 폴링 -> 상품 조회 -> 즉시 구매) ==="
if [[ "$RUN_EXTENDED" == "true" ]]; then
    echo ">>> [확장 6 사전단계] 고객 1 ACTIVE 상태에서 고객 2 WAITING 진입 (max-capacity=1 전제)"
    request "3-1. 고객 1 입장 대기 등록 (ACTIVE 기대)" "200" "POST" "/api/popups/${POPUP_ID}/queue" "$COOKIE_1"
    request "6-1. 고객 2 로그인" "204" "POST" "/api/auth/login" "$COOKIE_2" "{\"idName\":\"${CUSTOMER2_ID}\",\"password\":\"${CUSTOMER2_PW}\"}"
    request "6-2. 고객 2 대기 등록 (WAITING 기대)" "200" "POST" "/api/popups/${POPUP_ID}/queue" "$COOKIE_2"
    request "6-3. 고객 2 대기 중 상품 조회 차단" "403" "GET" "/api/popups/${POPUP_ID}/products" "$COOKIE_2"
else
    request "3-1. 고객 1 입장 대기 등록 (ACTIVE 기대)" "200" "POST" "/api/popups/${POPUP_ID}/queue" "$COOKIE_1"
    request "5-0. 고객 2 로그인 (IDOR 확인용)" "204" "POST" "/api/auth/login" "$COOKIE_2" "{\"idName\":\"${CUSTOMER2_ID}\",\"password\":\"${CUSTOMER2_PW}\"}"
fi

request "3-2. 고객 1 입장 상태 폴링 조회" "200" "GET" "/api/popups/${POPUP_ID}/queue/status" "$COOKIE_1"
request "3-3. 고객 1 상품 목록 조회" "200" "GET" "/api/popups/${POPUP_ID}/products" "$COOKIE_1"
request "3-4. 고객 1 모의 즉시 구매 (재고 차감 + 스냅샷 + EXITED)" "200" "POST" "/api/orders" "$COOKIE_1" "$ORDER_BODY_1"

CREATED_ORDER_ID="$(printf '%s' "$LAST_BODY" | sed -n 's/.*"orderId"[[:space:]]*:[[:space:]]*\([0-9][0-9]*\).*/\1/p')"

echo ""
echo "=== [시나리오 4] 구매 직후 재조회 차단 & 멱등성 재시도/충돌 ==="
request "4-1. 구매 직후 고객 1 상품 조회 재호출 차단" "403" "GET" "/api/popups/${POPUP_ID}/products" "$COOKIE_1"
request "4-2. 동일 idempotencyKey 재전송 (기존 주문 200 반환)" "200" "POST" "/api/orders" "$COOKIE_1" "$ORDER_BODY_1"
request "4-3. 동일 idempotencyKey + 다른 수량 요청 충돌" "409" "POST" "/api/orders" "$COOKIE_1" "$ORDER_BODY_CONFLICT"

echo ""
echo "=== [시나리오 5] 본인 주문 스냅샷 조회 & 타인 IDOR 차단 (#48) ==="
request "5-1. 고객 1 본인 주문 목록 조회" "200" "GET" "/api/orders" "$COOKIE_1"
if [[ -n "$CREATED_ORDER_ID" ]]; then
    request "5-2. 고객 1 본인 주문 상세 스냅샷 조회 (orderId=${CREATED_ORDER_ID})" "200" "GET" "/api/orders/${CREATED_ORDER_ID}" "$COOKIE_1"
    request "5-3. 존재하지 않는 주문 상세 조회 차단" "404" "GET" "/api/orders/999999" "$COOKIE_1"
    request "5-4. 고객 2가 고객 1 주문 상세 접근 시도 (IDOR 403 차단)" "403" "GET" "/api/orders/${CREATED_ORDER_ID}" "$COOKIE_2"
else
    echo "[FAIL] 5-2~5-4. orderId 추출 실패로 상세/IDOR 검증을 수행할 수 없습니다."
    FAIL_COUNT=$((FAIL_COUNT + 1))
fi
request "5-5. 고객 2 본인 주문 목록 조회 (타인 주문 미노출 확인)" "200" "GET" "/api/orders" "$COOKIE_2"

if [[ "$RUN_EXTENDED" == "true" ]]; then
    echo ""
    echo "=== [시나리오 6 - 확장] 고객 2 승격 & 재고 부족 롤백 ==="
    request "6-4. 고객 2 폴링 조회 (고객 1 EXITED 후 ACTIVE 승격 기대)" "200" "GET" "/api/popups/${POPUP_ID}/queue/status" "$COOKIE_2"
    request "6-5. 고객 2 승격 후 상품 목록 조회" "200" "GET" "/api/popups/${POPUP_ID}/products" "$COOKIE_2"
    request "6-6. 재고 초과 수량(99) 주문 거절 및 롤백" "409" "POST" "/api/orders" "$COOKIE_2" "$ORDER_BODY_OVER"
    request "6-7. 고객 2 자발적 퇴장 (롤백 후 ACTIVE 유지 확인)" "204" "POST" "/api/popups/${POPUP_ID}/queue/exit" "$COOKIE_2"
fi

echo ""
echo "=== [시나리오 7] 공통 예외 & 로그아웃 ==="
if [[ "$CHECK_404" == "true" ]]; then
    request "7-1. 미등록 URL 요청 404 반환 (PR #50)" "404" "GET" "/api/not-found-check" ""
else
    echo "[SKIP] 7-1. 미등록 URL 404 확인은 --check-404 옵션으로 실행하세요 (PR #50 포함 시)."
fi
request "7-2. 고객 1 로그아웃" "204" "POST" "/api/auth/logout" "$COOKIE_1"
request "7-3. 로그아웃 직후 본인 주문 목록 조회 차단" "401" "GET" "/api/orders" "$COOKIE_1"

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
