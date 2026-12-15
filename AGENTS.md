# AGENTS.md — PopupDrop 프로젝트 공통 AI 가이드

이 문서는 PopupDrop(팀 범준범) 백엔드 프로젝트에서 **코드 작성 · PR 작성 · 코드 리뷰**에 AI를 활용할 때 모든 팀원이 동일한 기준으로 따르는 공통 규칙입니다.
코드를 제안하거나 PR을 리뷰할 때 아래 합의 사항에 어긋나는 부분이 있으면 반드시 먼저 지적하세요.

---

## 1. 프로젝트 개요 및 4주 MVP 범위

- **서비스**: 시즌(회차)마다 한정 수량 굿즈를 판매하는 온라인 팝업샵. 티켓팅(입장 대기) 페이지와 동시 입장 정원이 제한된 판매 페이지를 분리한다.
- **4주 MVP 확정 범위**:
  - 단일 회차 운영 (한 시점에 판매 중인 회차 최대 1개, 중첩 불가)
  - RDB 기반 입장 대기열 · 폴링 조회 · 고정 만료 시각 기반 지연 만료 · 구매/퇴장 시 즉시 `EXITED`
  - 모의 즉시 구매(`POST /api/orders`) + 판매 중 1회 전체 취소(재고 복구, 마감 후 재오픈 방지)
  - 본인 주문 스냅샷 조회(IDOR 차단)
- **MVP 금지 사항 (5~8주 확장 항목 — 임의 도입 금지)**:
  - **Spring Security / JWT 사용 금지** (`HttpSession` + `HandlerInterceptor` 직접 구현)
  - Redis, Kafka, WebSocket/SSE, 외부 PG 결제, 5분 상품 선점, 다중 판매자(`SELLER`), 스케줄러 기반 만료 임의 추가 금지

---

## 2. 확정 기술 스택 및 환경 (버전 임의 변경 금지)

- **Java**: 21 (`Eclipse Temurin 21.0.13`)
- **Framework**: Spring Boot `4.1.3` / Gradle `8.14.8` (`./gradlew`)
- **DB**: MySQL `8.4.13` (Docker Compose, 로컬 기본 포트 `3306` 고정)
- **ORM / Docs**: Spring Data JPA, `springdoc-openapi-starter-webmvc-ui:3.2.1`
- **코드 스타일**: 운영 코드와 테스트 코드 모두 네이버 캠퍼스 핵데이 Java 컨벤션을 따른다.
  - 들여쓰기 한 단계는 탭 문자(`\t`) 하나로 작성하고 탭 너비는 4칸으로 설정한다. 공백 4개로 대체하지 않는다.
  - 커밋 전 변경한 Java 파일에 IntelliJ의 `Naver-coding-convention-v1.2` 설정으로 포매팅을 적용한다(`Ctrl + Alt + L` 또는 명령줄 포매터).
  - 포매터를 실행할 수 없으면 들여쓰기와 줄바꿈을 직접 점검하고 실행하지 못한 사실을 사용자에게 알린다.
- **시간 정책 (필수)**:
  - DB 및 서버 기준 시각은 **`UTC+0`** 저장 (화면 표시 시 타임존 변환)
  - 현재 시각 조회 시 `LocalDateTime.now()` 직접 호출 금지 → 반드시 `ClockConfig`의 `Clock` 빈(`Clock.systemUTC()`)을 주입받아 `LocalDateTime.now(clock)` 사용
  - 최초 생성 시 `updated_date`는 `created_date`와 동일하게 저장

---

## 3. 역할(트랙) 경계 및 도메인 합의

- **트랙 A (승언 · 입장 제어/대기열)**: `EntryTicket` (`WAITING`/`ACTIVE`/`EXITED`/`EXPIRED`/`CLOSED`), 입장 대기/폴링/지연 만료, 판매 조회 가드, 구매용 입장권 검증 및 구매 트랜잭션 내 `EXITED` 전환
  - 최대 동시 입장 정원은 팝업별 DB 컬럼 없이 `application.yaml`의 `popupdrop.entry.max-capacity`로 일괄 관리
- **트랙 B (준범 · 구매/재고/취소)**: `Stock`, `Orders`, `OrderItems`, `BaseTimeEntity`, 단일 트랜잭션 즉시 구매(멱등성 선조회 → 입장권 검증 → 재고 차감 → 주문·스냅샷 저장 → 본인 `EXITED`), 전체 취소
- **트랙 C (예원 · 회차/상품/인증/이력)**: `Member`, `Popup`, `Product`, `ClockConfig`, `SessionConst`, 최소 인증·인가 인터셉터, 본인 주문 스냅샷 조회
- **DB 락 획득 순서 합의 (데드락 방지)**: `Popup → Product/Stock → Orders → EntryTicket`

---

## 4. 공통 코딩 및 아키텍처 규칙

- **ERD 테이블 (8개)**: `Popup`, `Product`, `Stock`, `Orders`, `OrderItems`, `Member`, `Payment`, `EntryTicket` (전 테이블 PK/FK `BIGINT` / Java `Long` 통일)
- **타 도메인 FK 참조**: 타 트랙 엔티티를 `@ManyToOne` 객체로 직접 참조하지 않고 **`Long` ID**(`popupId`, `memberId`, `productId`, `orderId` 등)로 참조한다.
- **JPA 규칙**:
  - `Enum` 매핑 시 `@Enumerated(EnumType.STRING)` 필수 (`ORDINAL` 금지)
  - `@Entity`에 무분별한 `@Setter` 금지 (상태 변경은 의도가 드러나는 도메인 메서드로 작성)
  - `spring.jpa.open-in-view: false` 유지
- **공통 예외 처리 (`com.popupdrop.global.error`)**:
  - 비즈니스 거절은 `throw new BusinessException(ErrorCode.XXX)`로 통일
  - 에러 응답 JSON 규격은 `{ "code", "message" }` 고정 (`ErrorResponse` record)
  - `ErrorCode` 도메인 접두사 규칙: `C`(공통), `M`(회원), `P`(팝업/상품), `E`(입장), `O`(주문)
  - 로그 레벨: `4xx`(`BusinessException`, `@Valid`)는 `log.warn`, `5xx`(예상치 못한 `Exception`)는 `log.error(..., e)` + 내부 메시지 은닉
- **세션 키**: `SessionConst.LOGIN_MEMBER_ID` 사용
- **보안 금지**: `.env`, `application-local.yml`, 실제 비밀번호, AWS 키 등 민감 정보 커밋 절대 금지

---

## 5. Git · 커밋 · PR 규칙

- `main`, `develop` 직접 Push 및 `--force` Push 금지
- 브랜치: `feature/#이슈번호-영문기능명`, `fix/#이슈번호-영문기능명`, `chore/작업명`
- PR 제목 형식 (`.github/workflows/pr-title-check.yml` 자동 검증):
  - `feat`, `fix`, `refactor`, `test`: `<type>: 달라진 동작 (#이슈번호)` (`#이슈번호` 필수)
  - `docs`, `chore`, `style`: `<type>: 달라진 동작` (`(#이슈번호)` 선택 · `style`은 로직 변경 없는 포매팅/공백/import 정렬 전용)
- 커밋 메시지: 위 PR 제목과 동일한 형식을 **팀 컨벤션(권장)**으로 따르며, 별도 자동 검증은 적용하지 않는다.
- 충돌 해결: `git merge develop` 사용 (`rebase` 지양)
- 경계 PR(공통코드, API 응답, DB 제약, 상태 전이 변경)은 PR 본문의 **경계 PR 3줄 체크** 필수

---

## 6. AI 코드 작성 및 PR 리뷰 체크리스트

AI에게 코드 리뷰 또는 PR 점검을 요청할 때 아래 6가지를 최우선으로 확인한다.

1. **스택·MVP 위반 여부**: Spring Security, Redis, 미합의 의존성이나 5~8주 확장 기능이 임의로 추가되지 않았는가?
2. **핵심 설계 준수 여부**: UTC `Clock` 주입, 타 도메인 `Long` FK, `BusinessException`/`ErrorCode`, `EnumType.STRING`, DB 락 순서를 지켰는가?
3. **경계 영향 확인**: 다른 트랙 코드에 영향을 주는 변경(공통코드·API·DB)이라면 경계 PR 체크가 작성되었는가?
4. **테스트 및 검증**: 핵심 로직과 엣지 케이스를 검증하는 테스트가 있고 `./gradlew test`가 통과하는가?
5. **설명 가능성 & 환각 점검**: 불필요한 보일러플레이트나 사용되지 않는 코드/import가 없고, 작성자가 설계 의도(Why)를 직접 설명할 수 있는가?
6. **형식 및 보안**: 변경한 Java 파일의 네이버 포매팅과 탭 들여쓰기를 확인하고, PR 제목 규칙과 민감 정보 제외 원칙을 지켰는가?
