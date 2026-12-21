USE popupdrop;

-- =============================================================================
-- PopupDrop 1차 통합 테스트 DB 상태 검증 & 초기화 SQL (UTC+0 기준)
-- 주의 1: 앱과 DB 저장 시각은 UTC+0 이므로 비교 시 NOW() 대신 UTC_TIMESTAMP(6) 사용
-- 주의 2: docker exec로 실행 시 --default-character-set=utf8mb4 옵션을 함께 지정
-- =============================================================================

-- 1. 현재 UTC 기준 시각 및 시연 회원 확인
SELECT UTC_TIMESTAMP(6) AS current_utc;

SELECT id, id_name, name, email, role, created_date, updated_date
FROM member
ORDER BY id;

-- 2. 시연 팝업 판매 기간 판정 확인 (is_open = 1 이어야 판매 중)
SELECT
    id,
    name,
    start_datetime,
    end_datetime,
    (start_datetime <= UTC_TIMESTAMP(6) AND UTC_TIMESTAMP(6) < end_datetime) AS is_open,
    created_date,
    updated_date
FROM popup
ORDER BY id;

-- 3. 상품 및 현재 재고 확인 (구매 전후 quantity 감소 확인)
SELECT
    p.id AS product_id,
    p.popup_id,
    p.name AS product_name,
    p.price,
    s.id AS stock_id,
    s.quantity AS stock_quantity,
    s.updated_date AS stock_updated_date
FROM product p
         LEFT JOIN stock s ON p.id = s.product_id
ORDER BY p.id;

-- 4. 입장권(entry_ticket) 상태 및 만료 시각 확인
--    구매 완료 직후에는 본인 티켓 status = 'EXITED' 여야 함
SELECT
    id,
    popup_id,
    member_id,
    number,
    status,
    created_at,
    entered_at,
    expires_at,
    (expires_at IS NOT NULL AND UTC_TIMESTAMP(6) >= expires_at) AS is_expired_by_utc
FROM entry_ticket
ORDER BY id DESC;

-- 5. 주문(orders) 및 멱등성 키 확인
--    동일 idempotency_key 재전송 후에도 1행만 유지되어야 함
SELECT
    id AS order_id,
    member_id,
    idempotency_key,
    state,
    total_price,
    address,
    ordered_at,
    canceled_datetime,
    created_date,
    updated_date
FROM orders
ORDER BY id DESC;

-- 6. 주문상품(order_items) 스냅샷 확인 (product_name, unit_price, quantity 박제 여부)
SELECT
    oi.id AS order_item_id,
    oi.order_id,
    oi.product_id,
    oi.product_name AS snapshot_product_name,
    oi.unit_price AS snapshot_unit_price,
    oi.quantity,
    o.state AS order_state,
    o.member_id
FROM order_items oi
         JOIN orders o ON oi.order_id = o.id
ORDER BY oi.id DESC;

-- =============================================================================
-- 7. 재시연용 초기화 SQL (실수 방지를 위해 주석 처리 — 필요한 블록만 선택 실행)
--    시드 데이터(member, popup, product)는 유지하고 주문·입장권·재고만 초기 상태로 복구
-- =============================================================================
-- DELETE FROM order_items;
-- DELETE FROM orders;
-- DELETE FROM entry_ticket;
-- UPDATE stock SET quantity = 10, updated_date = UTC_TIMESTAMP(6);
