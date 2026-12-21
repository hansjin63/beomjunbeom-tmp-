-- 로컬 전용. seed.sql 실행 후 단독으로 사용한다. 기존 주문과 입장권은 삭제하지 않는다.
-- 재실행 시 아래 전용 상품 2개의 재고만 복구하므로 다른 시연과 동시에 실행하지 않는다.
USE popupdrop;
START TRANSACTION;
SET @now_utc = UTC_TIMESTAMP(6);
SET @popup = (
    SELECT id FROM popup
    WHERE name = '12월 16일 통합 테스트 팝업'
      AND start_datetime <= @now_utc AND @now_utc < end_datetime
);

-- 공통 고객의 입장권을 사용하지 않고 시연용 비밀번호 해시만 공유한다.
INSERT INTO member (id_name, name, email, password_hash, role, created_date, updated_date)
SELECT 'order_fixture', '주문 검증', 'order.fixture@example.com', password_hash, 'CUSTOMER', @now_utc, @now_utc
FROM member
WHERE id_name = 'demo_customer' AND role = 'CUSTOMER' AND @popup IS NOT NULL
  AND NOT EXISTS (SELECT 1 FROM member WHERE id_name = 'order_fixture');

SET @customer = (
    SELECT id FROM member
    WHERE id_name = 'order_fixture' AND email = 'order.fixture@example.com' AND role = 'CUSTOMER'
);

-- StockService는 ID 오름차순으로 차감한다. 뒤 상품에서 실패해야 앞 상품의 롤백을 검증할 수 있다.
INSERT INTO product (popup_id, category, name, price, created_date, updated_date)
SELECT @popup, 'order-fixture', fixture.name, fixture.price, @now_utc, @now_utc
FROM (SELECT 'Order-A' AS name, 8000 AS price UNION ALL SELECT 'Order-B', 3000) fixture
WHERE @popup IS NOT NULL AND @customer IS NOT NULL
  AND NOT EXISTS (
      SELECT 1 FROM product p
      WHERE p.popup_id = @popup AND p.category = 'order-fixture' AND p.name = fixture.name
  )
ORDER BY fixture.name;

SET @a = (SELECT id FROM product WHERE popup_id = @popup AND category = 'order-fixture' AND name = 'Order-A' AND price = 8000);
SET @b = (SELECT id FROM product WHERE popup_id = @popup AND category = 'order-fixture' AND name = 'Order-B' AND price = 3000);
INSERT INTO stock (product_id, quantity, created_date, updated_date)
SELECT id, IF(id = @a, 2, 1), @now_utc, @now_utc
FROM product WHERE id IN (@a, @b) AND @a < @b AND @customer IS NOT NULL
ON DUPLICATE KEY UPDATE quantity = IF(product_id = @a, 2, 1), updated_date = @now_utc;
COMMIT;

SELECT @popup AS popup_id, @a AS product_a, @b AS product_b, UUID() AS order_key
WHERE @a < @b AND @customer IS NOT NULL;
