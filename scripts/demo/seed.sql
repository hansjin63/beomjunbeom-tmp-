USE
popupdrop;

INSERT INTO member (id_name, name, email, password_hash, created_date, updated_date)
SELECT 'demo_customer',
       '시연 고객',
       'demo.customer@example.com',
       'DEMO_LOGIN_DISABLED',
       UTC_TIMESTAMP(6),
       UTC_TIMESTAMP(6) WHERE NOT EXISTS (
    SELECT 1
    FROM member
    WHERE id_name = 'demo_customer'
);

SELECT id, id_name, name, email, role, created_date, updated_date
FROM member
WHERE id_name = 'demo_customer';

-- 시연용 팝업 등록
SET @demo_now = UTC_TIMESTAMP(6);
SET @popup_name = _utf8mb4'통합 시연용 팝업 2회차'
    COLLATE utf8mb4_unicode_ci;

INSERT INTO popup (name, start_datetime, end_datetime)
SELECT
    @popup_name,
    @demo_now - INTERVAL 1 HOUR,
    @demo_now + INTERVAL 2 DAY
WHERE NOT EXISTS (
    SELECT 1
    FROM popup
    WHERE name = @popup_name
   OR (start_datetime < @demo_now + INTERVAL 2 DAY
  AND end_datetime > @demo_now - INTERVAL 1 HOUR)
    );

-- 시연용 팝업 ID 조회
SET @popup_id = (
    SELECT id
    FROM popup
    WHERE name = @popup_name
      AND start_datetime <= @demo_now
      AND @demo_now < end_datetime
);

SELECT @popup_id;

-- 시연용 상품 등록
INSERT INTO product (
    popup_id,
    category,
    name,
    price,
    detail,
    image,
    created_date,
    updated_date
)
SELECT
    @popup_id,
    '키링',
    '아크릴 키링',
    8000,
    '투명 아크릴 소재의 시연용 키링',
    NULL,
    @demo_now,
    @demo_now
    WHERE @popup_id IS NOT NULL
  AND NOT EXISTS (
      SELECT 1
      FROM product
      WHERE popup_id = @popup_id
        AND name = '아크릴 키링'
  );

SELECT
    p.id AS popup_id,
    p.name AS popup_name,
    pr.id AS product_id,
    pr.name AS product_name,
    pr.price
FROM popup p
         JOIN product pr ON p.id = pr.popup_id
WHERE p.id = @popup_id;