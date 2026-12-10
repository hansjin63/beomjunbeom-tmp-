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

SET
@demo_now = UTC_TIMESTAMP(6);

INSERT INTO popup (name, start_datetime, end_datetime)
SELECT '통합 시연용 팝업',
       @demo_now - INTERVAL 1 HOUR, @demo_now + INTERVAL 2 DAY
WHERE NOT EXISTS (
    SELECT 1
    FROM popup
    WHERE name = '통합 시연용 팝업'
   OR (start_datetime
    < @demo_now + INTERVAL 2 DAY
  AND end_datetime
    > @demo_now - INTERVAL 1 HOUR)
    );

SELECT id,
       name,
       start_datetime,
       end_datetime,
       (start_datetime <= @demo_now AND @demo_now < end_datetime) AS is_open
FROM popup
WHERE name = '통합 시연용 팝업';