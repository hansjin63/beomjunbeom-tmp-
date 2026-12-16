#!/usr/bin/env bash
set -euo pipefail

# PopupDrop 수요일(12/16) 1차 통합 테스트용 curl 스크립트
# - 기본 실행: [필수] 시나리오 1~5 실행
# - --extended 옵션: [확장] 시나리오 6~7까지 실행 (max-capacity=1, 고객 2명 시드 필요)
#
# 환경변수로 값 재정의 가능:
#   BASE_URL=http://localhost:8080 POPUP_ID=1 PRODUCT_ID=1 ./scripts/demo/integration-test.sh

BASE_URL="${BASE_URL:-http://localhost:8080}"
POPUP_ID="${POPUP_ID:-1}"
PRODUCT_ID="${PRODUCT_ID:-1}"
IDEMPOTENCY_KEY="${IDEMPOTENCY_KEY:-demo-order-$(date +%s)}"
CUSTOMER1_ID="${CUSTOMER1_ID:-demo_customer}"
CUSTOMER1_PW="${CUSTOMER1_PW:-demo1234!}"
CUSTOMER2_ID="${CUSTOMER2_ID:-demo_customer2}"
CUSTOMER2_PW="${CUSTOMER2_PW:-demo1234!}"

RUN_EXTENDED=false
if [[ "${1:-}" == "--extended" ]]; then
    RUN_EXTENDED=true
elif [[ -n "${1:-}" ]]; then
    echo "사용법: $0 [--extended]"
    exit 1
fi

COOKIE_1="$(mktemp)"
COOKIE_2="$(mktemp)"
RESP_BODY="$(mktemp)"

cleanup() {
    rm -f "$COOKIE_1" "$COOKIE_2" "$RESP_BODY"
}
trap cleanup EXIT

PASS_COUNT=0
FAIL_COUNT=0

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
        curl_args+=(-H "Content-Type: application/json" -d "$body")
    fi

    local status
    status="$(curl "${curl_args[@]}" "${BASE_URL}${path}")"
    local response_text
    response_text="$(cat "$RESP_BODY")"

    if [[ "$status" == "$expected_status" ]]; then
        echo "[PASS] ${label} | HTTP ${status} (expected ${expected_status})"
        PASS_COUNT=$((PASS_COUNT + 1))
    else
        echo "[FAIL] ${label} | HTTP ${status} (expected ${expected_status})"
        FAIL_COUNT=$((FAIL_COUNT + 1))
    fi
    if [[ -n "$response_text" ]]; then
        echo "       body: ${response_text}"
    fi
}

ORDER_BODY_1="{\"popupId\":${POPUP_ID},\"idempotencyKey\":\"${IDEMPOTENCY_KEY}\",\"address\":\"서울시 강남구 테스트로 1\",\"items\":[{\"productId\":${PRODUCT_ID},\"quantity\":1}]}"
ORDER_BODY_CONFLICT="{\"popupId\":${POPUP_ID},\"idempotencyKey\":\"${IDEMPOTENCY_KEY}\",\"address\":\"서울시 강남구 테스트로 1\",\"items\":[{\"productId\":${PRODUCT_ID},\"quantity\":2}]}"

echo "============================================================"
echo "PopupDrop 1차 통합 테스트 시작 (${BASE_URL}, popupId=${POPUP_ID}, productId=${PRODUCT_ID})"
echo "idempotencyKey=${IDEMPOTENCY_KEY}, extended=${RUN_EXTENDED}"
echo "============================================================"

echo ""
echo "=== [필수 1] 비로그인 요청 차단 확인 ==="
request "1-1. 비로그인 대기 등록 차단" "401" "POST" "/api/popups/${POPUP_ID}/queue" ""
request "1-2. 비로그인 상품 조회 차단" "401" "GET" "/api/popups/${POPUP_ID}/products" ""
request "1-3. 비로그인 구매 요청 차단" "401" "POST" "/api/orders" "" "$ORDER_BODY_1"

echo ""
echo "=== [필수 2] 고객 1 로그인 ==="
request "2-1. 고객 1 로그인" "204" "POST" "/api/auth/login" "$COOKIE_1" "{\"idName\":\"${CUSTOMER1_ID}\",\"password\":\"${CUSTOMER1_PW}\"}"

echo ""
echo "=== [필수 3] 미입장 상태 우회 접근 차단 확인 ==="
request "3-1. 미입장 상품 목록 조회 차단" "404" "GET" "/api/popups/${POPUP_ID}/products" "$COOKIE_1"
request "3-2. 미입장 구매 API 직접 호출 차단" "404" "POST" "/api/orders" "$COOKIE_1" "$ORDER_BODY_1"

echo ""
echo "=== [필수 4] 입장 -> 상품 조회 -> 구매 흐름 ==="
if [[ "$RUN_EXTENDED" == "true" ]]; then
    echo ">>> [확장 6 사전단계] 고객 1 ACTIVE 상태에서 고객 2 먼저 WAITING 진입 (max-capacity=1 전제)"
    request "4-1. 고객 1 입장 대기 등록 (ACTIVE 기대)" "200" "POST" "/api/popups/${POPUP_ID}/queue" "$COOKIE_1"
    request "6-1. 고객 2 로그인" "204" "POST" "/api/auth/login" "$COOKIE_2" "{\"idName\":\"${CUSTOMER2_ID}\",\"password\":\"${CUSTOMER2_PW}\"}"
    request "6-2. 고객 2 대기 등록 (WAITING 기대)" "200" "POST" "/api/popups/${POPUP_ID}/queue" "$COOKIE_2"
    request "6-3. 고객 2 대기 중 상품 조회 차단" "403" "GET" "/api/popups/${POPUP_ID}/products" "$COOKIE_2"
else
    request "4-1. 고객 1 입장 대기 등록 (ACTIVE 기대)" "200" "POST" "/api/popups/${POPUP_ID}/queue" "$COOKIE_1"
fi

request "4-2. 고객 1 입장 상태 폴링 조회" "200" "GET" "/api/popups/${POPUP_ID}/queue/status" "$COOKIE_1"
request "4-3. 고객 1 상품 목록 조회" "200" "GET" "/api/popups/${POPUP_ID}/products" "$COOKIE_1"
request "4-4. 고객 1 모의 즉시 구매 (재고 차감 + 스냅샷 + EXITED)" "200" "POST" "/api/orders" "$COOKIE_1" "$ORDER_BODY_1"

echo ""
echo "=== [필수 5] 구매 즉시 퇴장 후 재조회 차단 & 멱등성 재시도 ==="
request "5-1. 구매 직후 고객 1 상품 조회 재호출 차단" "403" "GET" "/api/popups/${POPUP_ID}/products" "$COOKIE_1"
request "5-2. 동일 idempotencyKey 재전송 (기존 주문 200 반환)" "200" "POST" "/api/orders" "$COOKIE_1" "$ORDER_BODY_1"

if [[ "$RUN_EXTENDED" == "true" ]]; then
    echo ""
    echo "=== [확장 6~7] 고객 2 승격 확인 & idempotencyKey 충돌 ==="
    request "6-4. 고객 2 폴링 조회 (고객 1 EXITED 후 ACTIVE 승격 기대)" "200" "GET" "/api/popups/${POPUP_ID}/queue/status" "$COOKIE_2"
    request "6-5. 고객 2 승격 후 상품 목록 조회" "200" "GET" "/api/popups/${POPUP_ID}/products" "$COOKIE_2"
    request "6-6. 고객 2 자발적 퇴장" "204" "POST" "/api/popups/${POPUP_ID}/queue/exit" "$COOKIE_2"
    request "7-1. 동일 idempotencyKey + 다른 수량 요청 충돌" "409" "POST" "/api/orders" "$COOKIE_1" "$ORDER_BODY_CONFLICT"
fi

echo ""
echo "============================================================"
echo "테스트 종료: PASS=${PASS_COUNT}, FAIL=${FAIL_COUNT}"
echo "DB 결과 확인: scripts/demo/verify.sql 을 MySQL(--default-character-set=utf8mb4)에서 실행하세요."
echo "============================================================"

if [[ "$FAIL_COUNT" -gt 0 ]]; then
    exit 1
fi
