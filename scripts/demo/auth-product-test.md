# 트랙 C · 로그인 세션과 상품 조회 권한 검증 (#46)

실행 중인 로컬 PopupDrop 서버와 MySQL을 사용한다. Bash 자동 실행과 IntelliJ 수동 실행 중 한 가지를 선택한다. 두 방식 모두 입장권을 생성하고 상태를 바꾸므로 연이어 실행할 때는 새 시연 계정을 사용한다. 주문·재고 변경 요청은 없다.

## 1. 로컬 준비

프로젝트 루트에서 Docker Desktop을 실행한 뒤 PowerShell로 서버를 시작한다. 기존 서버는 먼저 종료한다. 정원 1명과 2분 만료는 이번 실행에만 적용한다.

```powershell
docker compose up -d mysql
./gradlew bootRun --args="--popupdrop.entry.max-capacity=1 --popupdrop.entry.active-duration-minutes=2"
```

MySQL 준비와 서버 시작을 확인한다. 로컬 전용 DB에서 scripts/demo/seed.sql을 실행하고 verify.sql의 1~4번 조회 결과를 확인한다. docker exec로 mysql을 호출할 때 --default-character-set=utf8mb4 옵션을 사용한다.

- 판매 시간이 충분히 남은 회차(is_open=1), 해당 상품 ID·이름·가격 확인. 기본 상품은 아크릴 키링 8000원.
- 대상 회차의 ACTIVE·WAITING 고객이 없는 상태에서 단독 실행. 공통 시나리오나 주문 테스트와 동시 실행 금지.
- 두 계정 모두 해당 회차의 과거 입장권까지 없어야 미등록 E001 검증 가능. seed.sql은 기존 입장권을 지우지 않는다.
- 실제 비밀번호·쿠키·요청 이력은 커밋하거나 화면에 공유하지 않는다.

### 기존 시연 이력이 있거나 다시 실행할 때

로컬 시연 DB에서만 아래 SQL로 기존 시연 고객의 BCrypt 해시를 사용하는 새 고객 두 명을 만든다. 실행마다 새 접미사를 사용하므로 기존 주문과 입장 이력을 삭제할 필요가 없다. 생성된 회원과 입장 이력은 DB에 남는다. 공유 DB에는 실행하지 않는다.

```sql
USE popupdrop;
SET @run = REPLACE(UUID(), '-', '');
INSERT INTO member (id_name, name, email, password_hash, role, created_date, updated_date)
SELECT CONCAT('c46_', t.n, '_', @run), CONCAT('트랙 C ', t.n),
       CONCAT('c46_', t.n, '_', @run, '@example.com'),
       m.password_hash, 'CUSTOMER', UTC_TIMESTAMP(6), UTC_TIMESTAMP(6)
FROM member m
JOIN (SELECT 1 AS n, 'demo_customer' AS source_id
      UNION ALL SELECT 2, 'demo_customer2') t ON t.source_id = m.id_name
WHERE m.role = 'CUSTOMER' AND m.password_hash LIKE '$2%';
SELECT id_name FROM member
WHERE id_name IN (CONCAT('c46_1_', @run), CONCAT('c46_2_', @run))
ORDER BY id_name;
```

결과가 두 행인지 확인하고 각 id_name을 아래 고객 1·2에 사용한다. 0~1행이면 시드 계정 및 해시부터 확인한다. 이전 실행 중단으로 ACTIVE 또는 WAITING이 남았다면 해당 계정으로 폴링·퇴장 처리 후 진행한다. 전체 초기화 SQL은 필요 없다.

## 2. 자동 검증 · Git Bash

Bash, curl, jq 1.6 이상과 기본 Git Bash 유틸리티 필요. jq가 없다면 PowerShell에서 `winget install --id jqlang.jq -e` 실행 후 터미널을 다시 연다. 스크립트는 UTF-8, LF로 유지한다.

아래 ID는 예시이므로 조회한 값으로 교체한다. 두 계정의 비밀번호가 같으면 실행 시 한 번만 입력한다. 다르면 먼저 `read -rs -p 'Customer 2 password: ' CUSTOMER2_PW; export CUSTOMER2_PW`로 두 번째 값을 설정한다.

```bash
export POPUP_ID=11 PRODUCT_ID=30
export CUSTOMER1_ID=demo_customer CUSTOMER2_ID=demo_customer2
export PRODUCT_NAME='아크릴 키링' PRODUCT_PRICE=8000
bash scripts/demo/auth-product-test.sh
unset CUSTOMER1_PW CUSTOMER2_PW
```

기본 BASE_URL은 http://localhost:8080 이며 localhost 또는 127.0.0.1만 허용한다. 환경에서 CUSTOMER1_PW, CUSTOMER2_PW를 제공해도 된다. 동일 비밀번호 사용 시 두 번째 값 생략 가능. 기본 EXPIRY_TIMEOUT은 690초다. 서버 만료 시간이 길면 초 단위로 늘린다.

첫 실패 시 중단하고 종료 코드 1 이상을 반환한다. 성공 기준은 PASS=25 FAIL=0 및 종료 코드 0이다. 종료 시 임시 쿠키와 응답 파일을 삭제한다. 오류 발생 시 서버 로그와 해당 단계의 HTTP 응답을 대조한다.

## 3. 수동 검증 · IntelliJ HTTP Client

auth-product-test.http와 같은 폴더의 로컬 전용 http-client.private.env.json에 아래 형식으로 설정한다. 실제 계정과 ID로 바꾼 뒤 local 환경을 선택한다. 이 설정 파일은 Git에 추가하지 않는다. 비밀번호에 따옴표나 역슬래시가 포함된 경우 JSON을 안전하게 생성하는 Bash 방식 사용을 권장한다.

```json
{
  "local": {
    "popupId": "11",
    "productId": "30",
    "productName": "아크릴 키링",
    "productPrice": "8000",
    "customer1Id": "demo_customer",
    "customer2Id": "demo_customer2",
    "customer1Password": "<로컬 값>",
    "customer2Password": "<로컬 값>"
  }
}
```

1~21번을 차례대로 개별 실행한다. 15번 응답의 expiresAt(UTC) 이전에 21번까지 끝내고, 만료 시각이 지난 다음 22~25번을 실행한다. 수동으로 시간이 부족하면 서버 만료 시간을 10분으로 늘린다. 자동 쿠키 저장소를 끄고 고객별 세션을 별도 변수로 관리한다. 재로그인 시 기존 입장권의 만료 시각은 유지된다.

## 4. 판정 기준

| 단계 | 필수 확인 |
|---|---|
| 인증 | 익명 및 잘못된 로그인 401 C002, 로그인 204와 JSESSIONID |
| 미등록 | 로그인 후 입장 전 404 E001, A 입장 후에도 B는 미등록 |
| 정원 1명 | A ACTIVE, B WAITING 및 peopleAhead=0, B 상품 조회 403 E002 |
| 상품 | ACTIVE 회원에게 200과 기대한 ID·상품명·가격의 상품 반환 |
| 퇴장 | A 퇴장 후 403 E002, B 폴링 후 ACTIVE 승격 |
| 세션 | B 로그아웃 전 쿠키 재사용 시 401 C002, A는 여전히 403 E002 |
| 만료 | B 재로그인 후 조회 성공, 만료 후 폴링 EXPIRED 및 상품 조회 403 E003 |

HTTP 수동 요청과 Bash의 세부 번호는 다르다. Bash는 잘못된 로그인 직후의 접근도 검사하고 만료까지 3초 간격으로 폴링한다. 수동 방식은 만료 상태 확인을 별도 요청으로 분리한다. 응답이 E001 대신 E002/E003이면 기존 입장 이력을 먼저 확인한다.
