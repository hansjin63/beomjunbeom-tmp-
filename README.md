# PopupDrop

시즌(회차)마다 한정 수량 굿즈를 판매하는 온라인 팝업샵 백엔드 프로젝트입니다. (팀 **범준범** · 3인 협업 4주 MVP)

티켓팅(입장 대기열) 영역과 동시 입장 정원이 제한된 판매·구매 영역을 분리하여, 대규모 트래픽 환경에서 필수로 요구되는 **정원 제어, 초과 판매 방지, 멱등성, 상태 전이, 스냅샷 불변성, IDOR 차단**을 RDB 기본기만으로 직접 구현하고 테스트로 증명합니다.

---

## 1. 프로젝트 설계 방향 (4주 MVP 의도적 제약)

외부 인프라나 프레임워크에 기대기 전에 **관계형 데이터베이스와 Spring MVC 기본기만으로 정합성 문제를 먼저 끝까지 해결하고 검증**하는 것을 목표로 합니다.

- **배제한 항목 (5~8주 확장 후보)**: Spring Security / JWT, Redis, Kafka, WebSocket / SSE, `@Scheduled` 기반 만료 배치, 외부 PG 결제, 5분 상품 선점, 다중 판매자(`SELLER`)
- **직접 구현·검증한 핵심**:
  - `HttpSession` + `HandlerInterceptor` 기반 최소 인증·입장 가드
  - RDB 비관적 쓰기 락(`PESSIMISTIC_WRITE`) 기반 동시 입장 정원·순번 제어 및 재고 차감
  - UTC `Clock` 빈 주입 기반 판매 시간 판정 및 고정 만료 시각 **지연 만료(Lazy Expiration)**
  - `Isolation.READ_COMMITTED` + 락 전후 이중 조회 + 복합 유니크 제약 기반 구매 **멱등성**
  - 주문 상품 스냅샷(`OrderItem`) 및 소유자 검증 기반 **IDOR 차단**

---

## 2. 기술 스택

| 구분 | 기술 / 버전 |
| --- | --- |
| Language | Java 21 (`Eclipse Temurin 21.0.13`) |
| Framework | Spring Boot `4.1.3` / Gradle `8.14.8` |
| Database / ORM | MySQL `8.4.13` (Docker Compose, port `3306`), Spring Data JPA (`open-in-view: false`) |
| Auth / Crypto | `HttpSession` + `HandlerInterceptor`, `spring-security-crypto` (BCrypt) |
| API Docs | `springdoc-openapi-starter-webmvc-ui:3.2.1` (Swagger UI) |
| Test | JUnit 5, AssertJ, MockMvc, 실DB MySQL 통합·멀티스레드 동시성 테스트 (30개 테스트 클래스) |
| Convention / CI | 네이버 캠퍼스 핵데이 Java 컨벤션(탭 들여쓰기), GitHub Actions PR 제목 자동 검증 (`.github/workflows/pr-title-check.yml`) |

---

## 3. 핵심 아키텍처 및 설계 원칙

### 전체 요청 흐름

```mermaid
flowchart LR
    A["로그인 (HttpSession)"] --> B["대기 등록 · 폴링 (Popup PESSIMISTIC_WRITE)"]
    B --> C["EntryGuardInterceptor (401 / 400 / 404 / 403)"]
    C --> D["상품 목록 조회 (Clock isOpen)"]
    D --> E["즉시 구매 단일 트랜잭션"]
    E --> F["본인 주문 스냅샷 조회 (IDOR 403 차단)"]
```

- **즉시 구매 단일 트랜잭션(`POST /api/orders`) 내부 순서**:  
  멱등성 선조회 → `Popup` 락 획득 & 2차 멱등성 조회 → 입장권 검증(`validateActive`) → 판매 시간 확인(`isOpen`) → `TreeMap` 상품 ID 오름차순 `Stock` 락 차감 → 주문·주문상품 스냅샷 저장 → 본인 입장권 `EXITED` 전환

### 4대 공통 설계 규칙

1. **타 도메인 간 `Long` ID 간접 참조**  
   트랙 간 엔티티 결합도를 낮추기 위해 `@ManyToOne` 객체 참조 대신 `popupId`, `memberId`, `productId`, `orderId` 등 `Long` ID로 참조합니다.
2. **전역 DB 락 획득 순서 합의 (데드락 방지)**  
   `Popup → Product/Stock → Orders → EntryTicket` 순서를 전역 규칙으로 유지하며, 다건 상품 주문 시 `StockService.decreaseStocks()`에서 `TreeMap`으로 상품 ID 오름차순 잠금을 강제합니다.
3. **결정적 UTC 시간 정책**  
   `LocalDateTime.now()` 직접 호출을 금지하고 `ClockConfig`(`Clock.systemUTC()`)와 `JpaAuditingConfig`(`DateTimeProvider`)를 주입받아 `LocalDateTime.now(clock)`으로 통일합니다.
4. **표준 예외·에러 응답 규격**  
   비즈니스 거절은 `BusinessException(ErrorCode.XXX)`로 통일하고 `{ "code", "message" }` (`ErrorResponse`) JSON으로 응답합니다.  
   접두사 규칙: `C`(공통), `M`(회원), `P`(팝업/상품), `E`(입장), `O`(주문) · 로그 레벨: `4xx` `log.warn` / `5xx` `log.error`

---

## 4. 팀 역할 및 트랙별 핵심 성과

| 트랙 (담당) | 담당 영역 | 핵심 구현 및 검증 |
| --- | --- | --- |
| **트랙 A · 승언 (팀장)** | 입장 제어 · 대기열 | - `EntryTicket` 상태 머신(`WAITING` / `ACTIVE` / `EXITED` / `EXPIRED` / `CLOSED`), 대기 등록·폴링·지연 만료·자발적 퇴장 (`EntryService`, `EntryController`)<br/>- `Popup` 행 `PESSIMISTIC_WRITE` 락(`PopupRepository.findByIdForUpdate`) 기반 정원 초과·순번 중복 방지 (`EntryServiceConcurrencyTest`: 50명 동시 입장 및 퇴장 후 동시 폴링 승격 검증, PR `#52`)<br/>- `EntryGuardInterceptor` (`/api/popups/*/products` 앞단 세션·입장권 상태별 `401/400/404/403` 차단) 및 구매 연동 경계(`validateActive`, `markExited`)<br/>- **트러블슈팅**: `validateActive()`를 `@Transactional(readOnly = true)` 순수 검증으로 분리해 `RuntimeException` 롤백 트랩을 해결하고, 폴링 여부와 무관하게 `E002`/`E003` 에러 코드 일관성 보장 |
| **트랙 B · 준범** | 구매 · 재고 정합성 · 인프라 | - `POST /api/orders` 단일 트랜잭션 즉시 구매 (`OrderService`, `OrderController`): `Isolation.READ_COMMITTED` + 락 전후 이중 조회 + `(member_id, idempotency_key)` 복합 유니크 제약(`replay` `200 OK` / 요청 내용 변경 `409 C005`)<br/>- `StockService.decreaseStocks()` `TreeMap` 오름차순 `PESSIMISTIC_WRITE` 락 기반 초과 판매 방지 (`StockConcurrencyTest`, `OrderIdempotencyTest`)<br/>- `BaseTimeEntity` 감사 컬럼 `NOT NULL` DB 제약 강제 (`JpaAuditingIntegrationTest`) |
| **트랙 C · 예원** | 인증 · 회차/상품 · 주문 이력 | - `HttpSession` + BCrypt 로그인/로그아웃 및 기존 세션 `invalidate()` 후 재발급을 통한 세션 고정 공격 방어 (`AuthController`, `AuthService`)<br/>- UTC `Clock` 기반 판매 시간 경계 판정(`start <= now < end`, `Popup.isOpen`) 및 상품 목록 조회 (`ProductController`, `ProductQueryService`)<br/>- `OrderQueryController` / `OrderQueryService` 본인 주문 목록(최신순·ID 내림차순) 및 상세 스냅샷 조회 + 상품명/가격 변경 후 스냅샷 불변 & 타인 주문 IDOR `403(C003)` 차단 (`OrderQueryIntegrationTest` 포함 24개 테스트)<br/>- 로컬 시연용 초기 데이터 SQL (`scripts/demo/seed.sql`) |

---

## 5. 도메인 모델 / ERD 요약

전 테이블 PK/FK는 `BIGINT`(Java `Long`)로 통일되어 있으며, 현재 7개 테이블이 구현되어 있습니다.

| 테이블 | 담당 | 주요 컬럼 및 제약 |
| --- | --- | --- |
| `member` | 트랙 C | `id`, `name`, `email`(UNIQUE), `id_name`(UNIQUE), `password_hash`, `role`(`ENUM STRING`), `created_date`/`updated_date`(NOT NULL) |
| `popup` | 트랙 C | `id`, `name`, `start_datetime`, `end_datetime`, `created_date`/`updated_date`(NOT NULL) |
| `product` | 트랙 C | `id`, `popup_id`, `category`, `name`, `price`, `detail`, `image`, `created_date`/`updated_date`(NOT NULL) |
| `stock` | 트랙 B | `id`, `product_id`(UNIQUE), `quantity`, `created_date`/`updated_date`(NOT NULL) |
| `orders` | 트랙 B | `id`, `member_id`, `idempotency_key`, `ordered_at`, `canceled_datetime`, `state`(`CONFIRMED`/`CANCELED`), `total_price`, `address` · UNIQUE(`uk_orders_member_id_idempotency_key`) |
| `order_items` | 트랙 B·C | `id`, `order_id`, `product_id`, `product_name`(스냅샷), `unit_price`(스냅샷), `quantity` · UNIQUE(`uk_order_items_order_id_product_id`) |
| `entry_ticket` | 트랙 A | `id`, `popup_id`, `member_id`, `number`, `status`(`WAITING`/`ACTIVE`/`EXITED`/`EXPIRED`/`CLOSED`), `created_at`, `entered_at`, `expires_at` |

> `payment` 테이블은 1차 MVP(모의 즉시 구매) 범위 외 항목으로, 5~8주 결제 확장 시점에 도입 예정입니다.

---

## 6. API 명세 요약

| Method | Endpoint | 설명 | 가드 / 주요 응답 코드 |
| --- | --- | --- | --- |
| `GET` | `/api/health` | 서버 헬스 체크 | `200 OK` |
| `POST` | `/api/auth/login` | 로그인 및 세션 발급 | `204 No Content`, `401 C002` |
| `POST` | `/api/auth/logout` | 로그아웃 및 세션 무효화 | `204 No Content` |
| `POST` | `/api/popups/{popupId}/queue` | 입장 대기 등록 / 정원 여유 시 즉시 `ACTIVE` | `200 OK`, `401 C002`, `404 P001` |
| `GET` | `/api/popups/{popupId}/queue/status` | 대기열 상태 폴링 (지연 만료 · 승격 수행) | `200 OK`, `401 C002`, `404 P001/E001` |
| `POST` | `/api/popups/{popupId}/queue/exit` | 자발적 퇴장 (`EXITED`) | `204 No Content`, `401 C002`, `404 E001`, `403 E002/E003` |
| `GET` | `/api/popups/{popupId}/products` | 판매 중 팝업 상품 목록 조회 | `EntryGuardInterceptor` 적용 · `200 OK`, `401 C002`, `400 C001`, `404 E001/P001`, `403 E002/E003`, `409 P002` |
| `POST` | `/api/orders` | 모의 즉시 구매 (재고 차감 · 스냅샷 · `EXITED`) | `200 OK`, `401 C002`, `400 C001`, `404 E001/P001/C004`, `403 E002/E003`, `409 P002/O001/C005` |
| `GET` | `/api/orders` | 본인 주문 목록 최신순 조회 | `200 OK`, `401 C002` |
| `GET` | `/api/orders/{orderId}` | 본인 주문 상세 및 스냅샷 조회 | `200 OK`, `401 C002`, `404 C004`, `403 C003` |

---

## 7. 로컬 실행 및 테스트 가이드

### 사전 준비
- Java 21 (`Eclipse Temurin 21.0.13`)
- Docker Desktop (MySQL `8.4.13` 실행용)

### 1) MySQL 컨테이너 실행
```bash
docker compose up -d
docker compose ps
```

### 2) 애플리케이션 실행
```bash
# macOS / Linux (기본 설정)
./gradlew bootRun

# Windows PowerShell (기본 설정)
.\gradlew.bat bootRun

# 9절의 19개 전체 검증(고객 2 대기·승격 포함) 재현 시 max-capacity=1로 실행
./gradlew bootRun --args='--popupdrop.entry.max-capacity=1'
# Windows PowerShell
.\gradlew.bat bootRun --args='--popupdrop.entry.max-capacity=1'
```
- Swagger UI: `http://localhost:8080/swagger-ui/index.html`
- 주요 설정 (`src/main/resources/application.yaml`): `popupdrop.entry.max-capacity: 10`, `popupdrop.entry.active-duration-minutes: 10`

### 3) 시드 데이터 적재 및 통합 시나리오 실행
> Docker 컨테이너로 SQL 파일을 실행할 때는 한글 깨짐 방지를 위해 `--default-character-set=utf8mb4` 옵션을 붙여주세요.

```bash
# 시드 데이터 적재 (회원 2명, 판매 중 팝업, 상품, 초기 재고 10개)
docker exec -i popupdrop-mysql mysql --default-character-set=utf8mb4 -upopupdrop -ppopupdrop1234 popupdrop < scripts/demo/seed.sql

# 기본 시나리오 실행
bash scripts/demo/integration-test.sh

# 확장 시나리오 실행 (max-capacity=1 기동 시 9절의 19개 전체 검증 재현)
bash scripts/demo/integration-test.sh --extended
```
- IntelliJ HTTP Client용 시나리오: `scripts/demo/integration-test.http`, DB 검증 SQL: `scripts/demo/verify.sql`
- 시연 계정 비밀번호 등 민감 정보는 커밋하지 않고 팀 내부 채널에서 별도로 관리합니다.

### 4) 전체 테스트 실행
> 매핑·동시성·통합 테스트가 실제 로컬 MySQL(`3306`)을 사용하므로 컨테이너가 실행 중인 상태에서 돌려야 합니다.

```bash
# macOS / Linux
./gradlew test

# Windows PowerShell
.\gradlew.bat test
```

---

## 8. 패키지 구조

```text
src/main/java/com/popupdrop/
├── domain/
│   ├── entry/       # EntryTicket, 대기열(Controller/Service/Repository), EntryGuardInterceptor
│   ├── member/      # Member, 세션 기반 AuthController / AuthService
│   ├── order/       # Orders, OrderItem, 즉시 구매(OrderService), 조회/IDOR 차단(OrderQueryService)
│   ├── popup/       # Popup, 판매 시간 판정(isOpen), 비관적 락 조회(findByIdForUpdate)
│   ├── product/     # Product, 판매 중 상품 목록 조회(ProductQueryService)
│   └── stock/       # Stock, TreeMap 정렬 비관적 락 차감(StockService)
└── global/
    ├── config/      # ClockConfig, JpaAuditingConfig, PasswordConfig, WebMvcConfig
    ├── constant/    # SessionConst
    ├── entity/      # BaseTimeEntity (UTC 감사 시각 NOT NULL)
    ├── error/       # BusinessException, ErrorCode, ErrorResponse, GlobalExceptionHandler
    └── health/      # HealthCheckController

scripts/demo/        # 시드 SQL, 통합 시나리오(.http / .sh), DB 검증 SQL
```

---

## 9. 1차 통합 테스트 결과 및 추후 확장 계획

### 1차 통합 테스트 결과 (2026-12-16)
- 환경: 로컬 `MySQL 8.4.13` + `scripts/demo/seed.sql` + `max-capacity=1`
- 결과: **19 / 19 PASS**
  - 비로그인 차단(`401 C002`), 로그인(`204`), 미입장 접근 차단(`404 E001`)
  - 정원 1명 기준 고객 1 `ACTIVE` / 고객 2 `WAITING`(상품 조회 `403 E002`)
  - 즉시 구매 `200 OK` → 재고 `10 → 9`, `orders` `CONFIRMED`, `order_items` 스냅샷 저장, 구매자 즉시 `EXITED`
  - 구매 직후 재조회 차단(`403 E002`), `EXITED` 상태 동일 키 재전송 `200 OK`(추가 차감 0), 키 충돌 `409 C005`
  - 구매 퇴장 후 고객 2 폴링 승격(`ACTIVE`) → 상품 조회 `200 OK` → 자발적 퇴장(`204`)

### 4주 MVP 잔여 작업 (Stretch · 12/16 일정 재조정)
- 판매 중 주문 전체 취소 및 재고 복구 (`#34`)
- 재고·주문 테이블 DB 외래 키 제약 적용 (`#29`)

### 추후 확장 계획 (5~8주)
- **기능 확장**: 5분 상품 선점(결제 vs 만료 경합), 다중 판매자(`SELLER`) 권한
- **성능 · 운영 고도화**: `EntryTicket` 복합 인덱스 설계 및 `EXPLAIN ANALYZE` 튜닝, Flyway 스키마 관리(`ddl-auto: validate`), `Popup` 단일 행 락 경합 분리(구매 vs 폴링), RDB vs Redis Sorted Set 대기열 벤치마크, `Spring Session Redis` 스케일아웃
