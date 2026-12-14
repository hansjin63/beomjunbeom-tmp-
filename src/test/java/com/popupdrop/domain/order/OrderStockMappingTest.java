package com.popupdrop.domain.order;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.when;
import static org.springframework.test.util.ReflectionTestUtils.setField;

import java.time.LocalDateTime;
import java.util.Optional;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.BeanUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.data.auditing.DateTimeProvider;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import com.popupdrop.domain.order.entity.OrderItem;
import com.popupdrop.domain.order.entity.OrderState;
import com.popupdrop.domain.order.entity.Orders;
import com.popupdrop.domain.order.repository.OrderItemRepository;
import com.popupdrop.domain.order.repository.OrderRepository;
import com.popupdrop.domain.stock.entity.Stock;
import com.popupdrop.domain.stock.repository.StockRepository;
import com.popupdrop.global.config.JpaAuditingConfig;

import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;

@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Import(JpaAuditingConfig.class)
class OrderStockMappingTest {

    private static final Long PRODUCT_ID = 4_000_000_001L;
    private static final long MEMBER_ID = 4_000_000_002L;
    private static final LocalDateTime CREATED_AT = LocalDateTime.of(2026, 12, 11, 9, 0);

    @PersistenceContext
    private EntityManager entityManager;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private StockRepository stockRepository;

    @Autowired
    private OrderRepository orderRepository;

    @Autowired
    private OrderItemRepository orderItemRepository;

    @MockitoBean(name = "auditDateTimeProvider", enforceOverride = true)
    private DateTimeProvider auditDateTimeProvider;

    @Test
    @DisplayName("재고와 주문을 처음 저장하면 생성·수정 시각이 같고 변경하면 수정 시각만 갱신된다")
    void recordsCreationAndModificationTimesForStockAndOrders() {
        when(auditDateTimeProvider.getNow()).thenReturn(Optional.of(CREATED_AT));
        Stock stock = persistStock();
        Orders order = persistOrder();
        entityManager.flush();
        entityManager.clear();

        Stock savedStock = stockRepository.findByProductId(PRODUCT_ID).orElseThrow();
        Orders savedOrder = orderRepository.findById(order.getId()).orElseThrow();
        assertThat(savedStock.getId()).isEqualTo(stock.getId());
        assertThat(savedStock.getQuantity()).isEqualTo(10);
        assertThat(savedStock.getCreatedDate()).isEqualTo(CREATED_AT);
        assertThat(savedStock.getUpdatedDate()).isEqualTo(CREATED_AT);
        assertThat(savedOrder.getCreatedDate()).isEqualTo(CREATED_AT);
        assertThat(savedOrder.getUpdatedDate()).isEqualTo(CREATED_AT);
        assertThat(savedOrder.getMemberId()).isEqualTo(MEMBER_ID);
        assertThat(savedOrder.getState()).isEqualTo(OrderState.CONFIRMED);
        assertThat(savedOrder.getCanceledDatetime()).isNull();
        assertThat(jdbcTemplate.queryForObject("SELECT state FROM orders WHERE id = ?", String.class, order.getId()))
                .isEqualTo("CONFIRMED");

        LocalDateTime updatedAt = CREATED_AT.plusMinutes(1);
        when(auditDateTimeProvider.getNow()).thenReturn(Optional.of(updatedAt));
        setField(savedStock, "quantity", 8);
        setField(savedOrder, "canceledDatetime", updatedAt);
        setField(savedOrder, "state", OrderState.CANCELED);
        entityManager.flush();
        entityManager.clear();

        Stock updatedStock = stockRepository.findById(stock.getId()).orElseThrow();
        Orders updatedOrder = orderRepository.findById(order.getId()).orElseThrow();
        assertThat(updatedStock.getCreatedDate()).isEqualTo(CREATED_AT);
        assertThat(updatedStock.getUpdatedDate()).isEqualTo(updatedAt);
        assertThat(updatedOrder.getCreatedDate()).isEqualTo(CREATED_AT);
        assertThat(updatedOrder.getUpdatedDate()).isEqualTo(updatedAt);
        assertThat(updatedOrder.getState()).isEqualTo(OrderState.CANCELED);
        assertThat(updatedOrder.getCanceledDatetime()).isEqualTo(updatedAt);
        assertThat(jdbcTemplate.queryForObject("SELECT state FROM orders WHERE id = ?", String.class, order.getId()))
                .isEqualTo("CANCELED");
    }

    @Test
    @DisplayName("같은 상품의 재고를 두 행으로 저장할 수 없다")
    void rejectsAnotherStockRowForTheSameProduct() {
        when(auditDateTimeProvider.getNow()).thenReturn(Optional.of(CREATED_AT));
        persistStock();
        entityManager.flush();

        assertThatThrownBy(() -> jdbcTemplate.update(
                "INSERT INTO stock (product_id, quantity, created_date, updated_date) VALUES (?, ?, ?, ?)",
                PRODUCT_ID, 5, CREATED_AT, CREATED_AT))
                .isInstanceOf(DuplicateKeyException.class);
    }

    @Test
    @DisplayName("주문상품을 다시 조회하면 구매 당시 상품명과 단가, 수량이 유지된다")
    void keepsTheProductSnapshotOnTheOrderItem() {
        when(auditDateTimeProvider.getNow()).thenReturn(Optional.of(CREATED_AT));
        Orders order = persistOrder();

        OrderItem item = BeanUtils.instantiateClass(OrderItem.class);
        setField(item, "orderId", order.getId());
        setField(item, "productId", PRODUCT_ID);
        setField(item, "productName", "팝업 키링");
        setField(item, "unitPrice", 6000);
        setField(item, "quantity", 2);
        orderItemRepository.saveAndFlush(item);
        entityManager.clear();

        OrderItem savedItem = orderItemRepository.findById(item.getId()).orElseThrow();
        assertThat(savedItem.getOrderId()).isEqualTo(order.getId());
        assertThat(savedItem.getProductId()).isEqualTo(PRODUCT_ID);
        assertThat(savedItem.getProductName()).isEqualTo("팝업 키링");
        assertThat(savedItem.getUnitPrice()).isEqualTo(6000);
        assertThat(savedItem.getQuantity()).isEqualTo(2);
    }

    @DisplayName("주문의 필수 컬럼을 NULL로 변경할 수 없다")
    @ParameterizedTest(name = "{0}에 NULL을 넣으면 거절된다")
    @ValueSource(strings = {"member_id", "idempotency_key", "ordered_at", "state", "total_price", "address"})
    void rejectsNullInRequiredOrderColumn(String column) {
        when(auditDateTimeProvider.getNow()).thenReturn(Optional.of(CREATED_AT));
        Orders order = persistOrder();

        assertThatThrownBy(() -> jdbcTemplate.update(
                "UPDATE orders SET " + column + " = NULL WHERE id = ?", order.getId()))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @DisplayName("주문상품의 필수 컬럼을 NULL로 변경할 수 없다")
    @ParameterizedTest(name = "{0}에 NULL을 넣으면 거절된다")
    @ValueSource(strings = {"order_id", "product_id", "product_name", "quantity", "unit_price"})
    void rejectsNullInRequiredOrderItemColumn(String column) {
        when(auditDateTimeProvider.getNow()).thenReturn(Optional.of(CREATED_AT));
        Orders order = persistOrder();
        insertItem(order.getId(), PRODUCT_ID);

        assertThatThrownBy(() -> jdbcTemplate.update(
                "UPDATE order_items SET " + column + " = NULL WHERE order_id = ?", order.getId()))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    @DisplayName("회원과 요청 키가 모두 일치하는 주문만 조회한다")
    void findsOrderByMemberAndRequestKey() {
        when(auditDateTimeProvider.getNow()).thenReturn(Optional.of(CREATED_AT));
        Orders order = persistOrder();
        persistOrder(MEMBER_ID, "order-request-2");
        persistOrder(MEMBER_ID + 1, order.getIdempotencyKey());
        entityManager.flush();
        entityManager.clear();

        assertThat(orderRepository.findByMemberIdAndIdempotencyKey(MEMBER_ID, order.getIdempotencyKey()))
                .map(Orders::getId).contains(order.getId());
        assertThat(orderRepository.findByMemberIdAndIdempotencyKey(MEMBER_ID + 1, "order-request-2")).isEmpty();
    }

    @Test
    @DisplayName("지정한 주문에 속한 상품만 모두 조회한다")
    void findsItemsForOneOrder() {
        when(auditDateTimeProvider.getNow()).thenReturn(Optional.of(CREATED_AT));
        Orders first = persistOrder();
        Orders second = persistOrder(MEMBER_ID, "order-request-2");
        insertItem(first.getId(), PRODUCT_ID);
        insertItem(first.getId(), PRODUCT_ID + 1);
        insertItem(second.getId(), PRODUCT_ID);

        assertThat(orderItemRepository.findAllByOrderId(first.getId()))
                .extracting(OrderItem::getProductId)
                .containsExactlyInAnyOrder(PRODUCT_ID, PRODUCT_ID + 1);
    }

    @Test
    @DisplayName("같은 회원의 주문에서만 요청 키 중복을 거절한다")
    void rejectsRepeatedRequestKeyOnlyForTheSameMember() {
        when(auditDateTimeProvider.getNow()).thenReturn(Optional.of(CREATED_AT));
        Orders order = persistOrder();
        persistOrder(MEMBER_ID, "order-request-2");
        persistOrder(MEMBER_ID + 1, order.getIdempotencyKey());

        assertThatThrownBy(() -> jdbcTemplate.update("""
                INSERT INTO orders (member_id, idempotency_key, ordered_at, state, total_price, address,
                                    created_date, updated_date)
                SELECT member_id, idempotency_key, ordered_at, state, total_price, address, created_date, updated_date
                FROM orders WHERE id = ?
                """, order.getId()))
                .isInstanceOf(DuplicateKeyException.class);
    }

    @Test
    @DisplayName("같은 주문에서만 동일 상품의 중복 저장을 거절한다")
    void rejectsRepeatedProductOnlyInTheSameOrder() {
        when(auditDateTimeProvider.getNow()).thenReturn(Optional.of(CREATED_AT));
        Orders first = persistOrder();
        Orders second = persistOrder(MEMBER_ID, "order-request-2");
        insertItem(first.getId(), PRODUCT_ID);
        insertItem(first.getId(), PRODUCT_ID + 1);
        insertItem(second.getId(), PRODUCT_ID);

        assertThatThrownBy(() -> insertItem(first.getId(), PRODUCT_ID))
                .isInstanceOf(DuplicateKeyException.class);
    }

    private void insertItem(long orderId, long productId) {
        jdbcTemplate.update("""
                INSERT INTO order_items (order_id, product_id, product_name, quantity, unit_price)
                VALUES (?, ?, '팝업 키링', 2, 6000)
                """, orderId, productId);
    }

    private Stock persistStock() {
        return stockRepository.save(Stock.create(PRODUCT_ID, 10));
    }

    private Orders persistOrder() {
        return persistOrder(MEMBER_ID, "order-request-1");
    }

    private Orders persistOrder(long memberId, String requestKey) {
        Orders order = BeanUtils.instantiateClass(Orders.class);
        setField(order, "memberId", memberId);
        setField(order, "idempotencyKey", requestKey);
        setField(order, "address", "서울시 테스트로 1");
        setField(order, "orderedAt", CREATED_AT);
        setField(order, "state", OrderState.CONFIRMED);
        setField(order, "totalPrice", 12000);
        return orderRepository.save(order);
    }
}
