# 트랙 B 구매·재고 인수 테스트 (#45)

마지막 재고 경쟁과 저장 실패는 Gradle에서 재현하고, 실제 로그인부터 구매 재시도까지는 셸에서 확인한다.
두 검증 모두 로컬 전용 MySQL 8.4.13을 사용한다. 다른 시연과 동시에 실행하지 않는다.

## 1. 동시 구매와 트랜잭션 검증

저장소 루트에서 실행한다. Java 테스트가 회원, 팝업, 상품, 입장권을 직접 만들고 정리한다.

```bash
docker compose up -d mysql
# MySQL이 연결을 받을 수 있게 되면 실행
./gradlew test --tests '*OrderIdempotencyTest' --rerun-tasks
```

| 테스트 | 재현 방법 | 통과 조건 |
| --- | --- | --- |
| sellsLastItemOnce | ACTIVE 고객 2명, 재고 1개, 서로 다른 세션과 키로 MockMvc 요청 2건을 동시에 시작 | 200 한 건, 409/O001 한 건, 확정 주문과 주문상품 각 1건, 재고 0개, 성공자 EXITED, 실패자 ACTIVE |
| rollsBackFailedOrderSave | 재고 1개 차감 후 flush로 DB에서 0개를 확인하고 주문 저장소에서 예외 주입 | 주문·주문상품 0건, 재고 1개, ACTIVE |
| replaysAfterClose | 성공 직후 해당 테스트 회차의 마감 시각을 과거로 옮긴 후 재요청 | 같은 입력은 기존 주문 반환, 주소 변경은 충돌, 추가 차감 없음 |

## 2. 실행 중인 서버와 DB 대조

앱을 `./gradlew bootRun`으로 시작한 뒤 다른 Bash 터미널에서 실행한다. Docker Compose 기본 설정, curl, Node.js 18 이상이 필요하다.

```bash
docker exec -i popupdrop-mysql sh -c 'MYSQL_PWD="$MYSQL_PASSWORD" mysql --default-character-set=utf8mb4 -u "$MYSQL_USER" popupdrop' < scripts/demo/seed.sql
bash scripts/demo/order-test.sh
```

- 최초 생성 시 `order_fixture`가 `demo_customer`의 비밀번호 해시를 복사한다. 해당 시연 비밀번호를 프롬프트에 입력한다.
- 판매 중인 시드 팝업과 빈 입장 자리 1개가 필요하다. 앱 포트나 컨테이너 이름을 바꿨다면 `APP_PORT`, `MYSQL_CONTAINER`를 같은 환경으로 맞춘다.
- 매번 `order-seed.sql`이 전용 상품 A와 B의 재고만 2개와 1개로 복구한다. 기존 주문은 남고 새 UUID로 실행한다. 전용 상품도 해당 회차의 상품 목록에 보인다.
- 오류 응답, 입장권, 재고, 주문 수, 스냅샷이 다르면 셸이 실패로 종료된다. 최초 구매와 재요청은 200과 같은 주문 번호·16,000원을 확인하고 주소·상품·수량을 각각 바꾸면 409/C005를 확인한다.
- 수동 시연은 `order-seed.sql` 결과를 `order-test.http` 상단에 옮긴다. 동일한 실행 키를 MySQL 세션에서 `SET @order_key = '발급된 UUID';`로 지정한 뒤 `order-verify.sql`로 각 단계의 DB 상태를 확인한다.

## 실행 기록

2026-12-16, Windows, Java 21.0.11, Spring Boot 4.1.3, Gradle 8.14.8, Docker MySQL 8.4.13에서 검증했다.
검증한 코드는 `af76205`, `58e412d`, `b87adfc`에 포함돼 있다. 격리한 DB의 시연 암호 해시만 임시 값으로 교체했다.

| 실행 | 관측 결과 |
| --- | --- |
| 전체 Gradle 테스트 1회 | 167건 통과, 실패·오류·건너뜀 0건. 마지막 재고 경쟁 1회에서 초과 판매 0건 |
| 셸 2회, 회당 순차 HTTP 요청 12건 | 두 번 모두 10개 검증 통과. 매회 주문 1건 증가, 상품 A 재고 0개, B 재고 1개 |

Gradle 원본은 `build/test-results/test/`에 생성된다. 셸은 실행 키와 판정 결과를 표준 출력에 남긴다.
동시 구매는 두 스레드의 정합성 검사이며 처리량이나 대규모 부하를 측정하지 않는다.
