# PopupDrop 2차 최종 통합 테스트 가이드 (`chore/integration-test-v2`)

1차 통합 테스트(12/16) 이후 추가된 **본인 주문 스냅샷 조회 · IDOR 차단(`#48`)** 및 **미등록 URL 404 처리(`#50`)**까지 포함해 전체 MVP 흐름을 한 번에 검증하기 위한 2차 통합 시나리오입니다.

> 열려 있는 PR(`#50`, `#52`, `#53`)이 아직 `develop` 머지 전이더라도, 이 브랜치에서 팀원 각자가 필요한 시나리오·테스트를 자유롭게 추가해 PR로 함께 리뷰·실행할 수 있도록 구성했습니다.

---

## 1. 사전 준비 및 실행 순서

### 1) 브랜치 받기
```bash
git fetch origin
git switch chore/integration-test-v2
git pull origin chore/integration-test-v2
```

### 2) Docker MySQL 실행 및 시드 적재
> 한글 깨짐 방지를 위해 `--default-character-set=utf8mb4` 옵션을 반드시 지정합니다.

```bash
docker compose up -d
docker exec -i popupdrop-mysql mysql --default-character-set=utf8mb4 -upopupdrop -ppopupdrop1234 popupdrop < scripts/demo/seed.sql
```
- 시드 확인: `scripts/demo/verify.sql` 실행 (1~3번 쿼리로 `popup_id`, `product_id`, `stock=10`, `is_open=1` 확인)

### 3) 서버 실행
```bash
# 기본 실행 (max-capacity=10)
./gradlew bootRun

# 확장 시나리오(정원 1명 대기·승격) 포함 시
./gradlew bootRun --args='--popupdrop.entry.max-capacity=1'
```

### 4) 2차 통합 시나리오 실행 (택 1)
- **IntelliJ HTTP Client (수동 단계별 확인)**:
  - `scripts/demo/integration-v2-test.http` 상단 변수(`@popupId`, `@productId`, 시연 비밀번호)를 실제 값에 맞춰 위에서부터 실행
  - 실제 시연 비밀번호는 커밋하지 않고 `http-client.private.env.json`으로 분리 권장
- **Bash 쉘 스크립트 (자동 실행)**:
  - HTTP 상태 코드뿐 아니라 응답 JSON 필드(`code`, `status`, `id`, `number`, `expiresAt`, `orderId`, `totalPrice`, 배열 포함/미포함)까지 엄격하게 검증합니다.
  ```bash
  # 기본 시나리오 1~5 + 6B(재입장 멱등성) + 7(세션 무효화/로그아웃)
  bash scripts/demo/integration-v2-test.sh

  # 확장 시나리오 6 (max-capacity=1 대기·중복 대기·WAITING 차단·승격·롤백·타인 동일 키 독립 주문) 포함
  bash scripts/demo/integration-v2-test.sh --extended

  # 반복 실행 안전 모드(--isolate: 임시 회원 3명 자동 생성 + 3인 FIFO) + DB 정합성 대조(--verify-db: 만료 E003·승격 포함)
  bash scripts/demo/integration-v2-test.sh --extended --isolate --verify-db

  # PR #50(미등록 URL 404 C004 + 잘못된 경로 변수 400 C001) 포함 시
  bash scripts/demo/integration-v2-test.sh --extended --isolate --verify-db --check-pr50
  ```
  *(실행 시 `CUSTOMER1_PW` 환경변수가 없으면 숨김 입력 프롬프트로 안전하게 비밀번호를 입력받습니다. `CUSTOMER2_PW` 생략 시 동일 값을 사용합니다.)*
- 실행 직후 `scripts/demo/verify.sql`로 DB 최종 상태(`stock`, `orders`, `order_items` 스냅샷, `entry_ticket`) 대조

### 5) 전체 자동 테스트 실행
```bash
./gradlew test
```

---

## 2. 시나리오 구성 요약 (1~7)

| 시나리오 | 검증 내용 | 기대 응답 | 담당 트랙 |
| --- | --- | --- | --- |
| **1. 비로그인 차단** | 쿠키 없이 대기 등록 · 폴링 · 퇴장 · 상품 조회 · 구매 · 주문 목록 · 주문 상세 호출 | `401 (C002)` | 공통 · A · B · C |
| **2. 잘못된 로그인 & 미입장 우회 차단** | 잘못된 비밀번호 로그인/보호 API 차단 · 고객 1 로그인(`204`) 후 미입장 상품/구매 호출 · 본인 주문 목록 허용(`[]`) | `401 (C002)` / `404 (E001)` / `200 []` | A · B · C |
| **3. 메인 해피패스** | 입장(`ACTIVE`) → **중복 입장 불변** → 반복 폴링 만료 시각 불변 → 상품 조회 → 즉시 구매(재고 차감 · 스냅샷 · `EXITED`) | `200 OK` | A · B · C |
| **4. 퇴장 후 차단 & 멱등성** | 구매 직후 상품 재조회/재퇴장 차단 · 동일 키 재요청(`orderId`·`totalPrice` 일치) · 동일 키 다른 수량 충돌 · **새 키 재구매 차단** | `403 (E002)` / `200 OK` / `409 (C005)` / `403 (E002)` | A · B |
| **5. 주문 스냅샷 조회 & IDOR (`#48`)** | 고객 1 본인 주문 목록·상세 스냅샷 조회 · 미존재 주문 조회 · **고객 2 타인 주문 접근 차단** · 고객 2 목록 미노출(`[]`) | `200 OK` / `404 (C004)` / `403 (C003)` / `200 []` | C · B |
| **5B. 재입장 후 이전 키 멱등 재전송 (`.http` 기준 시나리오 5 직후 / `.sh`는 `6B`)** | 구매 완료 후 고객 1 재입장(새 티켓 `ACTIVE`) → 이전 `idempotencyKey` 재전송 → **기존 주문 반환 & 새 입장권 `ACTIVE` 유지** → 자발적 퇴장 | `200 OK` / `204` | A · B |
| **6. 정원 초과 · 승격 · FIFO · 만료 · 롤백 (`--extended`)** | `max-capacity=1` 기준 고객 2 `WAITING` → 중복 대기 불변 → 상품/구매/퇴장 차단(**DB 불변**) → 고객 2 승격 → **3인 FIFO 승격(`--isolate`)** → **만료 `403 E003` 차단 및 다음 대기자 승격(`--isolate --verify-db`)** → 재고 초과 롤백(`99`) → 서로 다른 회원 동일 키 독립 주문 | `403 (E002/E003)` / `200 OK` / `409 (O001)` | A · B |
| **7. 공통 예외 & 세션 무효화 (`--check-pr50`)** | 미등록 URL(`404 C004`) · **잘못된 경로 변수(`400 C001`)** (`#50` 반영 시) · 재로그인 시 이전 쿠키 무효화 · 로그아웃 및 차단 | `404` / `400` / `204` / `401 (C002)` | 공통 · C |

> `--isolate` 옵션으로 실행하면 매회 `demo_customer` 해시를 복사한 임시 테스트 회원 **3명**을 생성하므로 기존 시드 이력(`EXITED` 티켓)과 충돌하지 않고 반복 실행할 수 있으며 3인 FIFO 승격까지 검증합니다. `--verify-db` 옵션은 구매·멱등 재시도·`WAITING` 차단·롤백 직후 실제 MySQL `stock`, `orders`, `entry_ticket` 값을 대조하고, `--extended --isolate`와 함께 사용 시 고객 3 티켓 만료 처리 후 `403 (E003)` 차단·`EXPIRED` 전환·다음 대기자 승격까지 검증합니다.
>
> **반복 실행 시 재고 주의**: `--extended` 1회 실행당 재고가 **2개**(고객 1·2 각 1개) 소모됩니다. `seed.sql` 초기 재고 10개 기준 연속 최대 **5회**까지 실행할 수 있으며, 재고 부족 시 로컬 DB에서 `UPDATE stock SET quantity = 10 WHERE product_id = 1;`로 복구한 뒤 다시 실행하세요.
>
> **JSON 검증 파서**: `integration-v2-test.sh`는 `node` → `jq` → 구분자 경계 정규식 순서로 JSON 파서를 자동 선택해 정수 경계(`1` vs `10`)와 `null` vs 필드 누락을 정확하게 판정합니다.

---

## 3. 팀원별 추가 테스트 작성 방법

이 브랜치(`chore/integration-test-v2`)를 받아 **각자 필요한 검증 항목을 직접 추가하고 커밋·푸시**해 주세요!

```bash
git switch chore/integration-test-v2
git pull origin chore/integration-test-v2
# scripts/demo/integration-v2-test.http 또는 integration-v2-test.sh 하단 트랙별 섹션에 추가
git add scripts/demo/
git commit -m "chore: <트랙> 2차 통합 테스트 시나리오 추가"
git push origin chore/integration-test-v2
```

### 트랙별 추가 확인 체크리스트
- **트랙 A (승언)**
  - [x] 비로그인·미입장·`WAITING`·구매 직후 `EXITED` 접근 차단 (`401` / `404 E001` / `403 E002`)
  - [x] 정원 1명 초과 대기 및 퇴장 후 폴링 승격 (`--extended`)
  - [x] 미등록 URL `404 (C004)` 검증 옵션 (`--check-404`, PR `#50`)
  - [ ] *(선택)* PR `#52` 머지/반영 후 50명 동시 입장 · 동시 폴링 승격 테스트 실행 결과 기록
- **트랙 B (준범)**
  - [ ] *(선택)* `order-test.sh` 또는 구매 실패 롤백·마감 후 재요청 케이스 추가 / `#45` 결과 연결
  - [ ] *(선택)* 다건 상품 구매 시 총액·스냅샷 검증 케이스 추가
- **트랙 C (예원)**
  - [ ] *(선택)* 상품명/가격 변경 SQL 실행 후 기존 주문 상세 스냅샷 불변 검증 케이스 추가
  - [ ] *(선택)* 팝업 판매 종료 후 상품 조회(`409 P002`) 및 기존 주문 조회(`200 OK`) 케이스 추가
