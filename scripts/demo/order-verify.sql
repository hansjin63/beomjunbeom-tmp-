-- order-seed.sql 결과의 order_key를 같은 세션에서 SET @order_key = '...'; 로 지정한다.
-- 실패 직후 ACTIVE / 2 / 1 / 0 / 0, 성공·재시도 후 EXITED / 0 / 1 / 1 / 1
USE popupdrop;
SET @customer = (SELECT id FROM member WHERE id_name = 'order_fixture');
SET @popup = (SELECT id FROM popup WHERE name = '12월 16일 통합 테스트 팝업'
              AND start_datetime <= UTC_TIMESTAMP(6) AND UTC_TIMESTAMP(6) < end_datetime);
SET @a = (SELECT id FROM product WHERE popup_id = @popup AND category = 'order-fixture' AND name = 'Order-A');
SET @b = (SELECT id FROM product WHERE popup_id = @popup AND category = 'order-fixture' AND name = 'Order-B');

SELECT (SELECT status FROM entry_ticket WHERE member_id = @customer AND popup_id = @popup
        ORDER BY id DESC LIMIT 1) AS ticket,
       (SELECT quantity FROM stock WHERE product_id = @a) AS stock_a,
       (SELECT quantity FROM stock WHERE product_id = @b) AS stock_b,
       COUNT(DISTINCT o.id) AS orders_count, COUNT(i.id) AS items_count,
       MAX(o.id) AS order_id, MAX(o.state) AS state, MAX(o.total_price) AS total_price,
       MAX(i.product_id) AS product_id, MAX(i.product_name) AS product_name,
       MAX(i.unit_price) AS unit_price, MAX(i.quantity) AS quantity,
       (SELECT COUNT(*) FROM orders WHERE member_id = @customer) AS customer_orders,
       (SELECT COUNT(*) FROM order_items WHERE product_id IN (@a, @b)) AS fixture_items
FROM orders o LEFT JOIN order_items i ON i.order_id = o.id
WHERE o.member_id = @customer AND o.idempotency_key = CAST(@order_key AS BINARY)
HAVING @order_key IS NOT NULL AND @order_key <> '';
