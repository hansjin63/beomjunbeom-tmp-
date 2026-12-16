package com.popupdrop.domain.order.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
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
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import com.popupdrop.domain.entry.entity.EntryStatus;
import com.popupdrop.domain.entry.entity.EntryTicket;
import com.popupdrop.domain.entry.repository.EntryTicketRepository;
import com.popupdrop.domain.entry.service.EntryService;
import com.popupdrop.domain.member.entity.Member;
import com.popupdrop.domain.member.repository.MemberRepository;
import com.popupdrop.domain.order.dto.OrderCreateRequest;
import com.popupdrop.domain.order.dto.OrderCreateRequest.Item;
import com.popupdrop.domain.order.dto.OrderCreateResponse;
import com.popupdrop.domain.order.entity.OrderItem;
import com.popupdrop.domain.order.entity.OrderState;
import com.popupdrop.domain.order.entity.Orders;
import com.popupdrop.domain.order.repository.OrderItemRepository;
import com.popupdrop.domain.order.repository.OrderRepository;
import com.popupdrop.domain.popup.entity.Popup;
import com.popupdrop.domain.popup.repository.PopupRepository;
import com.popupdrop.domain.product.entity.Product;
import com.popupdrop.domain.product.repository.ProductRepository;
import com.popupdrop.domain.stock.repository.StockRepository;
import com.popupdrop.domain.stock.service.StockService;
import com.popupdrop.global.constant.SessionConst;
import com.popupdrop.global.error.BusinessException;
import com.popupdrop.global.error.ErrorCode;

import jakarta.persistence.EntityManager;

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
	@Autowired
	private EntryTicketRepository tickets;
	@MockitoSpyBean
	private OrderRepository orders;
	@Autowired
	private OrderItemRepository orderItems;
	@Autowired
	private EntityManager entityManager;
	@MockitoSpyBean
	private EntryService entryService;

	private Long ticketId;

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
		EntryTicket ticket = new EntryTicket(popupId, memberId, 1L, now);
		ticket.enter(now, now.plusMinutes(10));
		ticketId = tickets.save(ticket).getId();
	}

	@Test
	@DisplayName("구매 시 주문과 상품별 스냅샷을 저장하고 구매자만 퇴장한다")
	void confirmsPurchaseAndExitsBuyerOnly() {
		Long otherId = members.save(Member.createCustomer("다른 회원", "other33@example.com", "other33",
			"test-hash", null, null, null)).getId();
		try {
			LocalDateTime now = LocalDateTime.now(clock);
			EntryTicket other = new EntryTicket(popupId, otherId, 2L, now);
			other.enter(now, now.plusMinutes(10));
			Long otherTicketId = tickets.save(other).getId();

			OrderCreateResponse result = service.purchase(memberId, request);

			Orders order = orders.findById(result.orderId()).orElseThrow();
			assertThat(order.getState()).isEqualTo(OrderState.CONFIRMED);
			assertThat(order.getMemberId()).isEqualTo(memberId);
			assertThat(order.getAddress()).isEqualTo(request.address());
			assertThat(order.getTotalPrice()).isEqualTo(19000);
			assertThat(order.getOrderedAt()).isBetween(now.withNano(0), LocalDateTime.now(clock).plusSeconds(1));
			assertThat(orderItems.findAllByOrderId(order.getId()))
				.extracting(OrderItem::getProductId, OrderItem::getProductName, OrderItem::getUnitPrice,
					OrderItem::getQuantity)
				.containsExactlyInAnyOrder(tuple(first.productId(), "키링", 8000, 2),
					tuple(second.productId(), "스티커", 3000, 1));
			assertThat(ticketStatus()).isEqualTo(EntryStatus.EXITED);
			assertThat(tickets.findById(otherTicketId).orElseThrow().getStatus()).isEqualTo(EntryStatus.ACTIVE);
		} finally {
			jdbc.update("DELETE FROM entry_ticket WHERE popup_id = ? AND member_id = ?", popupId, otherId);
			members.deleteById(otherId);
		}
	}

	private EntryStatus ticketStatus() {
		return tickets.findById(ticketId).orElseThrow().getStatus();
	}

	@Test
	@DisplayName("입장권이 없으면 재고 차감과 주문 생성을 거절한다")
	void rejectsMissingTicket() {
		tickets.deleteById(ticketId);
		assertRejected(request, ErrorCode.TICKET_NOT_FOUND);
	}

	@Test
	@DisplayName("구매 후 다른 키로 다시 주문하면 퇴장한 입장권으로 구매할 수 없다")
	void rejectsExitedTicket() {
		service.purchase(memberId, request);
		OrderCreateRequest next = new OrderCreateRequest(popupId, "new-key", request.address(), request.items());
		assertThatThrownBy(() -> service.purchase(memberId, next))
			.isInstanceOfSatisfying(BusinessException.class,
				e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.TICKET_NOT_ACTIVE));
		assertSinglePurchase();
	}

	@Test
	@DisplayName("만료된 입장권으로는 구매할 수 없다")
	void rejectsExpiredTicket() {
		tickets.deleteById(ticketId);
		LocalDateTime now = LocalDateTime.now(clock);
		EntryTicket expired = new EntryTicket(popupId, memberId, 1L, now.minusMinutes(11));
		expired.enter(now.minusMinutes(11), now.minusMinutes(1));
		ticketId = tickets.save(expired).getId();
		assertThat(tickets.findById(ticketId).orElseThrow().isExpired(now)).isTrue();
		assertRejected(request, ErrorCode.TICKET_EXPIRED);
	}

	@Test
	@DisplayName("두 번째 상품 재고가 부족하면 첫 번째 상품 재고도 복구하고 입장을 유지한다")
	void rejectsInsufficientStock() {
		assertRejected(new OrderCreateRequest(popupId, "short", "서울",
			List.of(first, new Item(second.productId(), 11))), ErrorCode.INSUFFICIENT_STOCK);
		assertThat(ticketStatus()).isEqualTo(EntryStatus.ACTIVE);
	}

	@Test
	@DisplayName("판매가 끝난 회차는 구매할 수 없다")
	void rejectsClosedPopup() {
		LocalDateTime now = LocalDateTime.now(clock);
		jdbc.update("UPDATE popup SET start_datetime = ?, end_datetime = ? WHERE id = ?",
			now.minusDays(2), now.minusDays(1), popupId);
		assertRejected(request, ErrorCode.POPUP_NOT_OPEN);
	}

	@Test
	@DisplayName("없는 상품이 포함되면 주문을 거절한다")
	void rejectsMissingProduct() {
		assertRejected(new OrderCreateRequest(popupId, "missing", "서울",
			List.of(first, new Item(Long.MAX_VALUE, 1))), ErrorCode.NOT_FOUND);
	}

	@Test
	@DisplayName("다른 회차의 상품을 함께 주문할 수 없다")
	void rejectsOtherPopupProduct() {
		LocalDateTime now = LocalDateTime.now(clock);
		Long oldId = popups.save(Popup.create("지난 회차", now.minusDays(2), now.minusDays(1))).getId();
		try {
			jdbc.update("UPDATE product SET popup_id = ? WHERE id = ?", oldId, second.productId());
			assertRejected(request, ErrorCode.NOT_FOUND);
		} finally {
			jdbc.update("UPDATE product SET popup_id = ? WHERE id = ?", popupId, second.productId());
			popups.deleteById(oldId);
		}
	}

	@Test
	@DisplayName("총액이 정수 범위를 넘으면 주문을 거절한다")
	void rejectsOverflow() {
		jdbc.update("UPDATE product SET price = ? WHERE id = ?", Integer.MAX_VALUE, first.productId());
		assertRejected(request, ErrorCode.INVALID_INPUT);
	}

	@Test
	@DisplayName("두 고객이 마지막 한 개를 동시에 주문하면 한 명만 구매하고 나머지는 입장을 유지한다")
	void sellsLastItemOnce(@Autowired WebApplicationContext context) throws Exception {
		MockMvc mvc = MockMvcBuilders.webAppContextSetup(context).build();
		prepareLastItem();
		Long otherId = members.save(Member.createCustomer("경쟁 구매자", "race45@example.com", "race45",
			"test-hash", null, null, null)).getId();
		try {
			LocalDateTime now = LocalDateTime.now(clock);
			EntryTicket other = new EntryTicket(popupId, otherId, 2L, now);
			other.enter(now, now.plusMinutes(10));
			tickets.save(other);

			CyclicBarrier start = new CyclicBarrier(2);
			try (var executor = Executors.newFixedThreadPool(2)) {
				var left = executor.submit(() -> buyLastItem(mvc, start, memberId));
				var right = executor.submit(() -> buyLastItem(mvc, start, otherId));
				MvcResult firstResult = left.get(20, TimeUnit.SECONDS);
				MvcResult secondResult = right.get(20, TimeUnit.SECONDS);
				assertThat(List.of(firstResult.getResponse().getStatus(), secondResult.getResponse().getStatus()))
					.containsExactlyInAnyOrder(200, 409);
				assertBuyerResult(memberId, firstResult);
				assertBuyerResult(otherId, secondResult);
			}
			assertThat(stocks.findByProductId(second.productId()).orElseThrow().getQuantity()).isZero();
			assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM orders WHERE member_id IN (?, ?)",
				Integer.class, memberId, otherId)).isOne();
			assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM order_items WHERE product_id = ?",
				Integer.class, second.productId())).isOne();
		} finally {
			deleteBuyer(otherId);
		}
	}

	private void prepareLastItem() {
		jdbc.update("UPDATE stock SET quantity = 1 WHERE product_id = ?", second.productId());
	}

	private MvcResult buyLastItem(MockMvc mvc, CyclicBarrier start, Long buyer) throws Exception {
		String body = """
			{"popupId": %d, "idempotencyKey": "last-%d", "address": "서울",
			 "items": [{"productId": %d, "quantity": 1}]}
			""".formatted(popupId, buyer, second.productId());
		start.await(10, TimeUnit.SECONDS);
		return mvc.perform(post("/api/orders").sessionAttr(SessionConst.LOGIN_MEMBER_ID, buyer)
			.contentType(MediaType.APPLICATION_JSON).content(body)).andReturn();
	}

	private void assertBuyerResult(Long buyer, MvcResult result) throws Exception {
		EntryTicket ticket = tickets.findTopByPopupIdAndMemberIdOrderByIdDesc(popupId, buyer).orElseThrow();
		var order = orders.findByMemberIdAndIdempotencyKey(buyer, "last-" + buyer);
		if (result.getResponse().getStatus() == 200) {
			Orders confirmed = order.orElseThrow();
			jsonPath("$.orderId").value(confirmed.getId()).match(result);
			assertThat(confirmed.getState()).isEqualTo(OrderState.CONFIRMED);
			assertThat(orderItems.findAllByOrderId(confirmed.getId()))
				.extracting(OrderItem::getProductId, OrderItem::getQuantity)
				.containsExactly(tuple(second.productId(), 1));
			assertThat(ticket.getStatus()).isEqualTo(EntryStatus.EXITED);
		} else {
			jsonPath("$.code").value("O001").match(result);
			assertThat(order).isEmpty();
			assertThat(ticket.getStatus()).isEqualTo(EntryStatus.ACTIVE);
		}
	}

	@Test
	@DisplayName("마지막 재고 차감 후 주문 저장에 실패하면 재고 한 개와 입장을 유지한다")
	void rollsBackFailedOrderSave() {
		prepareLastItem();
		OrderCreateRequest last = new OrderCreateRequest(popupId, "save-failure", "서울", List.of(second));
		doAnswer(call -> {
			entityManager.flush();
			assertThat(jdbc.queryForObject("SELECT quantity FROM stock WHERE product_id = ?",
				Integer.class, second.productId())).isZero();
			throw new DataIntegrityViolationException("주문 저장 실패");
		}).when(orders).save(any(Orders.class));

		assertThatThrownBy(() -> service.purchase(memberId, last))
			.isInstanceOf(DataIntegrityViolationException.class).hasMessage("주문 저장 실패");
		assertThat(stocks.findByProductId(second.productId()).orElseThrow().getQuantity()).isOne();
		assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM orders WHERE member_id = ?", Integer.class, memberId))
			.isZero();
		assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM order_items WHERE product_id = ?",
			Integer.class, second.productId())).isZero();
		assertThat(ticketStatus()).isEqualTo(EntryStatus.ACTIVE);
	}

	@Test
	@DisplayName("퇴장 처리 후 예외가 발생하면 입장권, 주문, 주문상품, 재고가 모두 롤백된다")
	void rollsBackPurchase() {
		List<Long> orderIds = new ArrayList<>();
		doAnswer(call -> {
			call.callRealMethod();
			entityManager.flush();
			Orders order = orders.findByMemberIdAndIdempotencyKey(memberId, request.idempotencyKey()).orElseThrow();
			orderIds.add(order.getId());
			assertThat(orderItems.findAllByOrderId(order.getId())).hasSize(2);
			assertThat(ticketStatus()).isEqualTo(EntryStatus.EXITED);
			throw new BusinessException(ErrorCode.CONFLICT);
		}).when(entryService).markExited(popupId, memberId);

		assertRejected(request, ErrorCode.CONFLICT);
		assertThat(orderItems.findAllByOrderId(orderIds.getFirst())).isEmpty();
		assertThat(ticketStatus()).isEqualTo(EntryStatus.ACTIVE);
	}

	private void assertRejected(OrderCreateRequest input, ErrorCode code) {
		assertThatThrownBy(() -> service.purchase(memberId, input))
			.isInstanceOfSatisfying(BusinessException.class, e -> assertThat(e.getErrorCode()).isEqualTo(code));
		assertThat(stocks.findByProductId(first.productId()).orElseThrow().getQuantity()).isEqualTo(10);
		assertThat(stocks.findByProductId(second.productId()).orElseThrow().getQuantity()).isEqualTo(10);
		assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM orders WHERE member_id = ?", Integer.class, memberId))
			.isZero();
	}

	@AfterEach
	void cleanUp() {
		if (memberId != null) {
			deleteBuyer(memberId);
		}
		if (popupId != null) {
			jdbc.update("DELETE FROM stock WHERE product_id IN (SELECT id FROM product WHERE popup_id = ?)", popupId);
			jdbc.update("DELETE FROM product WHERE popup_id = ?", popupId);
			popups.deleteById(popupId);
		}
	}

	private void deleteBuyer(Long buyer) {
		jdbc.update("DELETE FROM order_items WHERE order_id IN (SELECT id FROM orders WHERE member_id = ?)", buyer);
		jdbc.update("DELETE FROM orders WHERE member_id = ?", buyer);
		jdbc.update("DELETE FROM entry_ticket WHERE member_id = ? AND popup_id = ?", buyer, popupId);
		members.deleteById(buyer);
	}

	@Test
	@DisplayName("마감 후에도 동일 요청은 최초 주문을 반환하고 변경한 요청은 충돌한다")
	void replaysAfterClose() {
		OrderCreateResponse original = service.purchase(memberId, request);
		jdbc.update("UPDATE popup SET end_datetime = ? WHERE id = ?", LocalDateTime.now(clock).minusSeconds(1),
			popupId);
		assertThat(popups.findById(popupId).orElseThrow().isOpen(clock)).isFalse();

		assertThat(service.purchase(memberId, request)).isEqualTo(original);
		assertConflict(popupId, "부산", request.items());
		assertSinglePurchase();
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
		assertSinglePurchase();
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
		assertSinglePurchase();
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
		assertSinglePurchase();
	}

	private void assertSinglePurchase() {
		assertThat(ticketStatus()).isEqualTo(EntryStatus.EXITED);
		assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM orders WHERE member_id = ?", Integer.class, memberId))
			.isOne();
		assertThat(stocks.findByProductId(first.productId()).orElseThrow().getQuantity()).isEqualTo(8);
		assertThat(stocks.findByProductId(second.productId()).orElseThrow().getQuantity()).isEqualTo(9);
	}
}
