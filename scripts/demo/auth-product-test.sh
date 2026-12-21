#!/usr/bin/env bash
# Track C / #46. Run from Git Bash with curl + jq. See auth-product-test.md.
set -euo pipefail
umask 077
die() { printf '[FAIL] %s\n' "$*" >&2; exit 1; }
for tool in curl jq mktemp; do command -v "$tool" >/dev/null || die "Missing $tool"; done
base=${BASE_URL:-http://localhost:8080}
[[ "$base" =~ ^http://(localhost|127\.0\.0\.1):[0-9]+$ ]] || die 'Use http://localhost:PORT or http://127.0.0.1:PORT'
for k in POPUP_ID PRODUCT_ID; do
    [[ ${!k:-} =~ ^[1-9][0-9]*$ ]] || die "Set $k to a positive integer"
done
name=${PRODUCT_NAME:-아크릴 키링}
price=${PRODUCT_PRICE:-8000}
[[ $price =~ ^(0|[1-9][0-9]*)$ ]] || die 'Invalid PRODUCT_PRICE'
one=${CUSTOMER1_ID:-demo_customer}
two=${CUSTOMER2_ID:-demo_customer2}
[[ $one != "$two" ]] || die 'Use two different customers'
if [[ -z ${CUSTOMER1_PW:-} ]]; then
    read -rs -p 'Customer 1 password: ' CUSTOMER1_PW; echo
fi
[[ -n $CUSTOMER1_PW ]] || die 'Missing password'
CUSTOMER2_PW=${CUSTOMER2_PW:-$CUSTOMER1_PW}
tmp=$(mktemp -d)
pass=0
finish() {
    local rc=$?
    rm -rf -- "$tmp"
    printf 'PASS=%d FAIL=%d (stop on first failure)\n' "$pass" "$((rc != 0))"
}
trap finish EXIT
trap 'exit 130' INT
trap 'exit 143' TERM
p="/api/popups/$POPUP_ID"
login=/api/auth/login
logout=/api/auth/logout

# label, customer jar, method, path, HTTP status, optional jq condition
check() {
    local label=$1 jar=$2 method=$3 path=$4 expected=$5 condition=${6:-} http
    local -a args=(-q -sS --connect-timeout 5 --max-time 20 -X "$method" -o "$tmp/body" -w '%{http_code}')
    if [[ $jar != none ]]; then
        [[ ! -f $tmp/$jar ]] || args+=(-b "$tmp/$jar")
        args+=(-c "$tmp/$jar")
    fi
    if [[ $path == "$login" ]]; then args+=(-H 'Content-Type: application/json' --data-binary @-); fi
    http=$(curl "${args[@]}" "$base$path") || die "$label: curl failed"
    if [[ $http != "$expected" ]] || { [[ -n $condition ]] &&
        ! jq -se --arg id "$PRODUCT_ID" --arg popup "$POPUP_ID" --arg name "$name" --argjson price "$price" \
          "length == 1 and (.[0] | ($condition))" "$tmp/body" >/dev/null; }; then
        printf 'Expected HTTP %s %s, got HTTP %s\n' "$expected" "$condition" "$http" >&2
        head -c 400 "$tmp/body" >&2; echo >&2
        die "$label (check seed, ticket history and capacity=1)"
    fi
    if [[ $path == "$login" && $expected == 204 ]]; then
        [[ -n $(sid "$jar") ]] || die "$label: missing JSESSIONID"
    fi
    pass=$((pass+1))
    printf '[PASS] %s | HTTP %s\n' "$label" "$http"
}
sid() { awk '$6=="JSESSIONID" {print $7}' "$tmp/$1" | tr -d '\r'; }
sign_in() {
    local payload
    payload=$(printf '%s' "$3" | jq -Rs --arg user "$2" '{idName:$user,password:.}')
    check "Login $1" "$1" POST "$login" "$4" "${5:-}" <<< "$payload"
}
products='type=="array" and any(.[]; (.id|tostring)==$id and .name==$name and .price==$price)'
active='(.popupId|tostring)==$popup and .status=="ACTIVE" and (.expiresAt!=null)'
check 'Anonymous' none GET "$p/products" 401 '.code=="C002"'
sign_in unknown "absent_${RANDOM}_$$" invalid 401 '.code=="C002"'
sign_in wrong "$one" "${CUSTOMER1_PW}_invalid" 401 '.code=="C002"'
check 'Failed login grants no access' wrong GET "$p/products" 401 '.code=="C002"'
sign_in A "$one" "$CUSTOMER1_PW" 204
sign_in B "$two" "$CUSTOMER2_PW" 204
[[ $(sid A) != "$(sid B)" ]] || die 'Customers share a session'
check 'A unregistered' A GET "$p/products" 404 '.code=="E001"'
check 'B unregistered' B GET "$p/products" 404 '.code=="E001"'
check 'A admitted' A POST "$p/queue" 200 "$active"
check 'B cannot use A ticket' B GET "$p/products" 404 '.code=="E001"'
check 'B waiting' B POST "$p/queue" 200 '(.popupId|tostring)==$popup and .status=="WAITING" and .peopleAhead==0'
check 'B denied' B GET "$p/products" 403 '.code=="E002"'
check 'A product' A GET "$p/products" 200 "$products"
check 'A exit' A POST "$p/queue/exit" 204
check 'A exited' A GET "$p/products" 403 '.code=="E002"'
check 'B promoted' B GET "$p/queue/status" 200 "$active"
check 'B product' B GET "$p/products" 200 "$products"
cp "$tmp/B" "$tmp/previous"
check 'B logout' B POST "$logout" 204
check 'B old cookie rejected' previous GET "$p/products" 401 '.code=="C002"'
check 'A session still authenticated' A GET "$p/products" 403 '.code=="E002"'
sign_in B2 "$two" "$CUSTOMER2_PW" 204
check 'B ticket after login' B2 GET "$p/products" 200 "$products"
# Poll until the server marks the ticket EXPIRED. No local clock conversion.
limit=${EXPIRY_TIMEOUT:-690}
[[ $limit =~ ^[1-9][0-9]*$ ]] || die 'Invalid EXPIRY_TIMEOUT'
deadline=$((SECONDS+limit))
echo "Waiting for B ticket expiry (up to $limit seconds)"
while :; do
    http=$(curl -q -sS --max-time 15 -b "$tmp/B2" -o "$tmp/body" -w '%{http_code}' "$base$p/queue/status")
    [[ $http == 200 ]] || die "Expiry poll HTTP $http"
    state=$(jq -er .status "$tmp/body" | tr -d '\r')
    [[ $state != EXPIRED ]] || break
    [[ $state == ACTIVE && $SECONDS -lt $deadline ]] || die "Expiry timeout or unexpected state: $state"
    sleep 3
done
check 'B expired' B2 GET "$p/products" 403 '.code=="E003"'
check 'A logout' A POST "$logout" 204
check 'B logout after expiry' B2 POST "$logout" 204
