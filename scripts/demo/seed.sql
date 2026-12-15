USE popupdrop;

SET @demo_now = UTC_TIMESTAMP(6);

-- 로컬 시연용 회원 비밀번호 해시
SET @demo_password_hash =
    '$2a$10$ebcb4560a4522a64910bbOepWr6AGwrQXIqzJ2tBs0Ny9crllzvLC';

-- 시연 고객 1
INSERT INTO member (
    id_name, name, email, password_hash, role, created_date, updated_date
)
SELECT
    'demo_customer',
    '시연 고객1',
    'demo.customer@example.com',
    @demo_password_hash,
    'CUSTOMER',
    @demo_now,
    @demo_now
    WHERE NOT EXISTS (
        SELECT 1
        FROM member
        WHERE id_name = 'demo_customer'
    );

-- 시연 고객 2
INSERT INTO member (
    id_name, name, email, password_hash, role, created_date, updated_date
)
SELECT
    'demo_customer2',
    '시연 고객2',
    'demo.customer2@example.com',
    @demo_password_hash,
    'CUSTOMER',
    @demo_now,
    @demo_now
    WHERE NOT EXISTS (
    SELECT 1
    FROM member
    WHERE id_name = 'demo_customer2'
);

-- 기존 시연 회원의 로그인 비활성화 값 갱신
UPDATE member
SET password_hash = @demo_password_hash,
    updated_date = @demo_now
WHERE id_name IN ('demo_customer', 'demo_customer2')
  AND role = 'CUSTOMER'
  AND password_hash = 'DEMO_LOGIN_DISABLED';

-- 시연 회원 확인
SELECT id,
       id_name,
       name,
       email,
       role,
       created_date,
       updated_date
FROM member
WHERE id_name IN ('demo_customer', 'demo_customer2')
ORDER BY id;
-- 통합 테스트용 팝업 등록
SET @popup_name = _utf8mb4'12월 16일 통합 테스트 팝업'
    COLLATE utf8mb4_unicode_ci;

SET @start_datetime = @demo_now;
SET @end_datetime = @demo_now + INTERVAL 2 DAY;

INSERT INTO popup (
    name,
    start_datetime,
    end_datetime,
    created_date,
    updated_date
)
SELECT
    @popup_name,
    @start_datetime,
    @end_datetime,
    @demo_now,
    @demo_now
    WHERE NOT EXISTS (
    SELECT 1
    FROM popup
    WHERE start_datetime < @end_datetime
      AND end_datetime > @start_datetime
);

-- 판매 중인 시연용 팝업 ID 조회
SET @popup_id = (
    SELECT id
    FROM popup
    WHERE CAST(name AS BINARY) = CAST(@popup_name AS BINARY)
      AND start_datetime <= @demo_now
      AND @demo_now < end_datetime
    ORDER BY id DESC
    LIMIT 1
);

-- 팝업 생성 및 판매 상태 확인
SELECT id,
       name,
       start_datetime,
       end_datetime,
       created_date,
       updated_date,
       (start_datetime <= @demo_now
           AND @demo_now < end_datetime) AS is_open
FROM popup
WHERE id = @popup_id;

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

-- 시연용 상품 ID 조회
SET @product_id = (
    SELECT id
    FROM product
    WHERE popup_id = @popup_id
      AND name = '아크릴 키링'
    ORDER BY id
    LIMIT 1
);

-- 상품 초기 재고 10개 등록
INSERT INTO stock (
    product_id,
    quantity,
    created_date,
    updated_date
)
SELECT
    @product_id,
    10,
    @demo_now,
    @demo_now
    WHERE @product_id IS NOT NULL
  AND NOT EXISTS (
      SELECT 1
      FROM stock
      WHERE product_id = @product_id
  );

-- 팝업, 상품, 재고 연결 확인
SELECT p.id AS popup_id,
       p.name AS popup_name,
       p.start_datetime,
       p.end_datetime,
       (p.start_datetime <= @demo_now
           AND @demo_now < p.end_datetime) AS is_open,
       pr.id AS product_id,
       pr.name AS product_name,
       pr.price,
       s.id AS stock_id,
       s.quantity
FROM popup p
         JOIN product pr ON pr.popup_id = p.id
         JOIN stock s ON s.product_id = pr.id
WHERE p.id = @popup_id
  AND pr.id = @product_id;