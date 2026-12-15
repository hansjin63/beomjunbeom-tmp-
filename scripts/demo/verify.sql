USE popupdrop;

-- ============================================================
-- 1. 시드 데이터 확인 (테스트 시작 전 popupId, productId, 초기 재고 확인)
-- ============================================================
SELECT id, id_name, name, role
FROM member
ORDER BY id;

SELECT id, name, start_datetime, end_datetime, created_date, updated_date
FROM popup
ORDER BY id;

SELECT p.id AS product_id, p.popup_id, p.name, p.price, s.quantity AS stock_quantity
FROM product p
         LEFT JOIN stock s ON s.product_id = p.id
ORDER BY p.id;


-- ============================================================
-- 2. 시나리오 3·4(구매 & 멱등 재요청) 직후 DB 상태 대조
-- ============================================================
SELECT id, product_id, quantity, updated_date
FROM stock
ORDER BY id;

SELECT id, member_id, idempotency_key, state, total_price, address, ordered_at
FROM orders
ORDER BY id DESC;

SELECT id, order_id, product_id, product_name, unit_price, quantity
FROM order_items
ORDER BY id DESC;

SELECT id, popup_id, member_id, number, status, created_at, entered_at, expires_at
FROM entry_ticket
ORDER BY id DESC;


-- ============================================================
-- 3. 재시연용 초기화 SQL (실수 방지를 위해 주석 처리 — 필요한 블록만 선택 실행)
--    시드 데이터(member, popup, product)는 유지하고 주문·입장권·재고만 초기 상태로 복구
-- ============================================================
-- DELETE FROM order_items;
-- DELETE FROM orders;
-- DELETE FROM entry_ticket;
-- UPDATE stock SET quantity = 10, updated_date = UTC_TIMESTAMP(6);
