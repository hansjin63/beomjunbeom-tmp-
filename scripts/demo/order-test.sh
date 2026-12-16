#!/usr/bin/env bash
# 준비: Docker Compose MySQL, 앱, seed.sql, Bash, curl, Node.js 18 이상
# 실행: bash scripts/demo/order-test.sh (demo_customer 시연 비밀번호 입력)
# APP_PORT와 MYSQL_CONTAINER는 반드시 같은 로컬 DB를 사용하도록 지정한다.
# order-seed.sql이 전용 상품 2개의 재고를 복구한다. HTTP 시연과 동시에 실행하지 않는다.
set -euo pipefail
cd "$(dirname "$0")"
port="${APP_PORT:-8080}"
[[ "$port" =~ ^[0-9]+$ ]] || exit 1
base="http://127.0.0.1:$port/api"
for tool in node docker curl; do
    command -v "$tool" >/dev/null || { echo "$tool 설치 필요" >&2; exit 1; }
done
if [[ -z "${ORDER_PASSWORD:-}" ]]; then
    read -rs -p 'demo_customer 시연 비밀번호: ' ORDER_PASSWORD
    echo
fi

db() {
    docker exec -i "${MYSQL_CONTAINER:-popupdrop-mysql}" sh -c \
        'MYSQL_PWD="$MYSQL_PASSWORD" mysql --default-character-set=utf8mb4 -u "$MYSQL_USER" -BN popupdrop' |
        tr -d '\r'
}

fail() { echo "[FAIL] $*" >&2; exit 1; }
fixture=$(db < order-seed.sql)
[[ -n "$fixture" ]] || fail 'seed.sql의 판매 중인 팝업과 시연 계정, 상품 ID 순서를 확인하세요.'
read -r popup a b key <<< "$fixture"
echo "popup=$popup productA=$a productB=$b orderKey=$key"

tmp=$(mktemp -d)
trap 'rm -f "$tmp/cookies" "$tmp/body"; rmdir "$tmp"' EXIT
post() {
    local path=$1 expected=$2 body=${3:-} http
    local args=()
    if [[ -n "$body" ]]; then
        args=(-H 'Content-Type: application/json' --data-binary @-)
    fi
    http=$(curl -sS --max-time 15 -X POST -b "$tmp/cookies" -c "$tmp/cookies" \
        -o "$tmp/body" -w '%{http_code}' "${args[@]}" "$base/$path" <<< "$body")
    [[ "$http" == "$expected" ]] || fail "$path HTTP $http (기대 $expected) $(cat "$tmp/body")"
}

# 누락된 필드, 타입 오류, 잘못된 JSON 모두 실패 처리한다.
expect_json() {
    node -e '
        const actual = JSON.parse(require("fs").readFileSync(0, "utf8"));
        const expected = JSON.parse(process.argv[1]);
        for (const [name, value] of Object.entries(expected)) {
            require("node:assert/strict").strictEqual(actual[name], value, name);
        }
    ' "$1" < "$tmp/body"
}

state() {
    { echo "SET @order_key = '$key';"; cat order-verify.sql; } | db
}

check_db() {
    local expected actual
    if [[ -z "${order_id:-}" ]]; then
        expected="ACTIVE 2 1 0 0 NULL NULL NULL NULL NULL NULL NULL $orders $items"
    else
        expected="EXITED 0 1 1 1 $order_id CONFIRMED 16000 $a Order-A 8000 2 $((orders+1)) $((items+1))"
    fi
    actual=$(state)
    [[ "${actual//$'\t'/ }" == "$expected" ]] || fail "DB 기대 [$expected] 실제 [$actual]"
    echo "[PASS] $1"
}

login=$(printf '%s' "$ORDER_PASSWORD" | node -e '
    console.log(JSON.stringify({idName:"order_fixture", password:require("fs").readFileSync(0,"utf8")}))
')
unset ORDER_PASSWORD
post auth/login 204 "$login"
unset login
post "popups/$popup/queue" 200
expect_json '{"status":"ACTIVE"}'
order_id=''
initial=$(state)
# 이전 실행의 주문은 유지하고 이번 실행으로 늘어난 건수만 비교한다.
read -r orders items <<< "$(cut -f13,14 <<< "$initial")"
check_db '입장 및 초기 재고'

order() {
    local expected=$1 address=$2 products=$3
    post orders "$expected" "{\"popupId\":$popup,\"idempotencyKey\":\"$key\",\"address\":\"$address\",\"items\":[$products]}"
}

reject() {
    order "$2" "$4" "$5"
    expect_json "{\"code\":\"$3\"}"
    check_db "$1"
}

item() { printf '{"productId":%s,"quantity":%s}' "$1" "$2"; }
purchase=$(item "$a" 2)
reject '수량 0' 400 C001 Seoul "$(item "$a" 0)"
reject '음수 수량' 400 C001 Seoul "$(item "$a" -1)"
reject '단일 상품 재고 부족' 409 O001 Seoul "$(item "$a" 3)"
reject '두 번째 상품 부족 시 전체 롤백' 409 O001 Seoul "$(item "$a" 1),$(item "$b" 2)"

order 200 Seoul "$purchase"
order_id=$(node -e '
    const {orderId} = JSON.parse(require("fs").readFileSync(0,"utf8"));
    if (!Number.isSafeInteger(orderId) || orderId <= 0) process.exit(1);
    console.log(orderId);
' < "$tmp/body")
expect_json '{"totalPrice":16000}'
check_db '전량 구매 및 주문 스냅샷'
order 200 Seoul "$purchase"
expect_json "{\"orderId\":$order_id,\"totalPrice\":16000}"
check_db '동일 키 재시도'
reject '동일 키 주소 변경' 409 C005 Busan "$purchase"
reject '동일 키 상품 변경' 409 C005 Seoul "$(item "$b" 2)"
reject '동일 키 수량 변경' 409 C005 Seoul "$(item "$a" 1)"
post auth/logout 204
