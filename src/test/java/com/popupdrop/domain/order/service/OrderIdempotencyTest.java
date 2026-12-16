package com.popupdrop.domain.order.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import com.popupdrop.domain.member.entity.Member;
import com.popupdrop.domain.member.repository.MemberRepository;
import com.popupdrop.domain.order.dto.OrderCreateRequest;
import com.popupdrop.domain.order.dto.OrderCreateRequest.Item;
import com.popupdrop.domain.order.dto.OrderCreateResponse;
import com.popupdrop.domain.popup.entity.Popup;
import com.popupdrop.domain.popup.repository.PopupRepository;
import com.popupdrop.domain.product.entity.Product;
import com.popupdrop.domain.product.repository.ProductRepository;
import com.popupdrop.domain.stock.repository.StockRepository;
import com.popupdrop.domain.stock.service.StockService;
import com.popupdrop.global.error.BusinessException;
import com.popupdrop.global.error.ErrorCode;

@SpringBootTest
class OrderIdempotencyTest {

	@Autowired
	private OrderService service;
	@Autowired
	private MemberRepository members;
	@Autowired
	private PopupRepository popups;
	@Autowired
	private ProductRepository products;
	@Autowired
	private StockService stockService;
	@Autowired
	private StockRepository stocks;
	@Autowired
	private JdbcTemplate jdbc;
	@Autowired
	private Clock clock;
	@MockitoBean
	private NewOrderProcessor processor;

	private Long memberId;
	private Long popupId;
	private Item first;
	private Item second;
	private OrderCreateRequest request;

	@BeforeEach
	void setUp() {
		LocalDateTime now = LocalDateTime.now(clock);
		memberId = members.save(Member.createCustomer("구매자", "retry33@example.com", "retry33",
			"test-hash", null, null, null)).getId();
		popupId = popups.save(Popup.create("재요청 테스트", now.minusHours(1), now.plusHours(1))).getId();
		first = new Item(products.save(Product.create(popupId, null, "키링", 8000, null, null)).getId(), 2);
		second = new Item(products.save(Product.create(popupId, null, "스티커", 3000, null, null)).getId(), 1);
		stockService.createStock(first.productId(), 10);
		stockService.createStock(second.productId(), 10);
		request = new OrderCreateRequest(popupId, "retry-key", "서울", List.of(first, second));
		when(processor.create(eq(memberId), any(Popup.class), eq(request))).thenAnswer(call -> savePurchase());
	}

	// 신규 구매 연동 전까지 테스트 대역에서 동일 트랜잭션으로 재고와 주문을 실제 DB에 기록한다.
	private OrderCreateResponse savePurchase() {
		stockService.decreaseStocks(Map.of(first.productId(), 2, second.productId(), 1));
		LocalDateTime now = LocalDateTime.now(clock);
		jdbc.update("""
			INSERT INTO orders (member_id, idempotency_key, address, total_price, state, ordered_at, created_date, updated_date)
			VALUES (?, ?, ?, 19000, 'CONFIRMED', ?, ?, ?)
			""", memberId, request.idempotencyKey(), request.address(), now, now, now);
		Long orderId = jdbc.queryForObject("SELECT LAST_INSERT_ID()", Long.class);
		jdbc.update("""
			INSERT INTO order_items (order_id, product_id, product_name, unit_price, quantity)
			VALUES (?, ?, '키링', 8000, 2), (?, ?, '스티커', 3000, 1)
			""", orderId, first.productId(), orderId, second.productId());
		return new OrderCreateResponse(orderId, 19000);
	}

	@AfterEach
	void cleanUp() {
		if (memberId != null) {
			jdbc.update("DELETE FROM order_items WHERE order_id IN (SELECT id FROM orders WHERE member_id = ?)",
				memberId);
			jdbc.update("DELETE FROM orders WHERE member_id = ?", memberId);
			members.deleteById(memberId);
		}
		if (popupId != null) {
			jdbc.update("DELETE FROM stock WHERE product_id IN (SELECT id FROM product WHERE popup_id = ?)", popupId);
			jdbc.update("DELETE FROM product WHERE popup_id = ?", popupId);
			popups.deleteById(popupId);
		}
	}

	@Test
	@DisplayName("같은 키와 주문 내용이면 상품 순서와 현재 단가에 관계없이 최초 결과를 반환한다")
	void replaysOriginalResult() {
		OrderCreateResponse original = service.purchase(memberId, request);
		jdbc.update("UPDATE product SET price = 10000 WHERE id = ?", first.productId());
		OrderCreateRequest reordered = new OrderCreateRequest(popupId, request.idempotencyKey(), "서울",
			List.of(second, first));
		assertThat(service.purchase(memberId, reordered)).isEqualTo(original);
		assertThat(original.totalPrice()).isEqualTo(19000);
		verify(processor).create(eq(memberId), any(), any());
	}

	@Test
	@DisplayName("같은 키로 회차, 배송지, 상품 또는 수량을 바꾸면 충돌을 반환한다")
	void rejectsChangedRequest() {
		service.purchase(memberId, request);
		assertConflict(popupId + 1, "서울", request.items());
		assertConflict(popupId, "부산", request.items());
		assertConflict(popupId, "서울", List.of(first));
		assertConflict(popupId, "서울", List.of(new Item(first.productId(), 3), second));
		assertConflict(popupId, "서울", List.of(first, new Item(second.productId() + 1, 1)));
		verify(processor).create(eq(memberId), any(), any());
	}

	private void assertConflict(Long popup, String address, List<Item> items) {
		OrderCreateRequest changed = new OrderCreateRequest(popup, request.idempotencyKey(), address, items);
		assertThatThrownBy(() -> service.purchase(memberId, changed))
			.isInstanceOfSatisfying(BusinessException.class,
				e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.CONFLICT));
	}

	@Test
	@DisplayName("동일한 구매 요청 8건이 동시에 들어와도 한 주문만 저장하고 모두 같은 결과를 받는다")
	void concurrentRetriesReturnOneOrder() throws Exception {
		int count = 8;
		CyclicBarrier start = new CyclicBarrier(count);
		List<Future<OrderCreateResponse>> calls = new ArrayList<>();
		try (var executor = Executors.newFixedThreadPool(count)) {
			for (int i = 0; i < count; i++) {
				calls.add(executor.submit(() -> {
					start.await(10, TimeUnit.SECONDS);
					return service.purchase(memberId, request);
				}));
			}
			OrderCreateResponse original = calls.getFirst().get(20, TimeUnit.SECONDS);
			assertThat(original.orderId()).isPositive();
			for (var call : calls) {
				assertThat(call.get(20, TimeUnit.SECONDS)).isEqualTo(original);
			}
		}
		verify(processor).create(eq(memberId), any(), any());
		assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM orders WHERE member_id = ?", Integer.class, memberId))
			.isOne();
		assertThat(stocks.findByProductId(first.productId()).orElseThrow().getQuantity()).isEqualTo(8);
		assertThat(stocks.findByProductId(second.productId()).orElseThrow().getQuantity()).isEqualTo(9);
	}
}
