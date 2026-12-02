#!/bin/bash
set -e

TRADE=http://localhost:8080
SUFFIX=$(date +%s)

get() {
  python3 -c "import sys, json; print(json.load(sys.stdin)['$1'])"
}

echo "== 1. 가입"
curl -s -X POST $TRADE/api/auth/signup -H 'Content-Type: application/json' \
  -d "{\"email\":\"seller-$SUFFIX@test.com\",\"name\":\"매도자\",\"password\":\"password1234\"}"; echo
curl -s -X POST $TRADE/api/auth/signup -H 'Content-Type: application/json' \
  -d "{\"email\":\"buyer-$SUFFIX@test.com\",\"name\":\"매수자\",\"password\":\"password1234\"}"; echo

echo "== 2. 로그인"
SELLER_TOKEN=$(curl -s -X POST $TRADE/api/auth/login -H 'Content-Type: application/json' \
  -d "{\"email\":\"seller-$SUFFIX@test.com\",\"password\":\"password1234\"}" | get accessToken)
BUYER_TOKEN=$(curl -s -X POST $TRADE/api/auth/login -H 'Content-Type: application/json' \
  -d "{\"email\":\"buyer-$SUFFIX@test.com\",\"password\":\"password1234\"}" | get accessToken)
echo "토큰 받음"

echo "== 3. 계좌 개설"
SELLER_ACCOUNT=$(curl -s -X POST $TRADE/api/accounts -H "Authorization: Bearer $SELLER_TOKEN" | get accountId)
BUYER_ACCOUNT=$(curl -s -X POST $TRADE/api/accounts -H "Authorization: Bearer $BUYER_TOKEN" | get accountId)
echo "매도자 계좌=$SELLER_ACCOUNT 매수자 계좌=$BUYER_ACCOUNT"

echo "== 4. 매수자 입금 200만 원"
curl -s -X POST $TRADE/api/accounts/deposit -H "Authorization: Bearer $BUYER_TOKEN" -H 'Content-Type: application/json' \
  -d '{"amount":2000000}'; echo

echo "== 5. 매도 주문 035720 100,000원 10주"
SELL_ORDER=$(curl -s -X POST $TRADE/api/orders -H "Authorization: Bearer $SELLER_TOKEN" -H 'Content-Type: application/json' \
  -d "{\"accountId\":$SELLER_ACCOUNT,\"symbol\":\"035720\",\"quantity\":10,\"limitPrice\":100000,\"side\":\"SELL\"}" | get orderId)
echo "매도 주문=$SELL_ORDER"

echo "== 6. 매수 주문 035720 100,000원 10주"
BUY_ORDER=$(curl -s -X POST $TRADE/api/orders -H "Authorization: Bearer $BUYER_TOKEN" -H 'Content-Type: application/json' \
  -d "{\"accountId\":$BUYER_ACCOUNT,\"symbol\":\"035720\",\"quantity\":10,\"limitPrice\":100000,\"side\":\"BUY\"}" | get orderId)
echo "매수 주문=$BUY_ORDER"

echo "== 2초 대기 (체결 통보)"
sleep 2

echo "== 7. 주문 확인 (기대: 둘 다 FILLED)"
curl -s $TRADE/api/orders/$SELL_ORDER -H "Authorization: Bearer $SELLER_TOKEN"; echo
curl -s $TRADE/api/orders/$BUY_ORDER -H "Authorization: Bearer $BUYER_TOKEN"; echo

echo "== 8. 체결 내역"
curl -s $TRADE/api/fills/me -H "Authorization: Bearer $SELLER_TOKEN"; echo
curl -s $TRADE/api/fills/me -H "Authorization: Bearer $BUYER_TOKEN"; echo

echo "== 9. 계좌 잔고는 DB에서: SELECT id, balance, reserved_balance FROM account WHERE id IN ($SELLER_ACCOUNT, $BUYER_ACCOUNT);"
