package com.popupdrop.domain.order;

import static org.assertj.core.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.WebApplicationContext;

import com.popupdrop.domain.entry.entity.EntryStatus;
import com.popupdrop.domain.entry.entity.EntryTicket;
import com.popupdrop.domain.entry.repository.EntryTicketRepository;
import com.popupdrop.domain.member.entity.Member;
import com.popupdrop.domain.member.repository.MemberRepository;
import com.popupdrop.domain.order.dto.OrderCreateRequest;
import com.popupdrop.domain.order.service.OrderService;
import com.popupdrop.domain.popup.entity.Popup;
import com.popupdrop.domain.popup.repository.PopupRepository;
import com.popupdrop.domain.product.entity.Product;
import com.popupdrop.domain.product.repository.ProductRepository;
import com.popupdrop.domain.stock.service.StockService;
import com.popupdrop.global.constant.SessionConst;

import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;

@SpringBootTest
@Transactional
class OrderQueryIntegrationTest {

	@Autowired
	private WebApplicationContext context;

	@Autowired
	private MemberRepository memberRepository;

	@Autowired
	private PopupRepository popupRepository;

	@Autowired
	private ProductRepository productRepository;

	@Autowired
	private EntryTicketRepository entryTicketRepository;

	@Autowired
	private StockService stockService;

	@Autowired
	private OrderService orderService;

	@Autowired
	private JdbcTemplate jdbcTemplate;

	@Autowired
	private Clock clock;

	@PersistenceContext
	private EntityManager entityManager;

	private MockMvc mockMvc;

	private Long memberId;
	private Long otherMemberId;
	private Long popupId;
	private Long productId;
	private Long ticketId;
	private Long orderId;

	@BeforeEach
	void setUp() {
		mockMvc = MockMvcBuilders.webAppContextSetup(context).build();

		LocalDateTime now = LocalDateTime.now(clock);

		// 회원 생성
		memberId = saveMember("구매자");
		otherMemberId = saveMember("다른 회원");

		// 판매 중인 팝업 생성
		Popup popup = popupRepository.save(
			Popup.create("주문 조회 테스트 팝업", now.minusHours(1), now.plusHours(1))
		);
		popupId = popup.getId();

		// 상품 및 초기 재고 생성
		Product product = productRepository.save(
			Product.create(popupId, "키링", "아크릴 키링", 8000, null, null)
		);
		productId = product.getId();

		stockService.createStock(productId, 10);

		// 입장권 생성 및 입장 처리
		EntryTicket ticket = new EntryTicket(popupId, memberId, 1L, now);
		ticket.enter(now, now.plusMinutes(10));
		ticketId = entryTicketRepository.save(ticket).getId();

		entityManager.flush();
		entityManager.clear();

		// 실제 구매 처리
		OrderCreateRequest request = new OrderCreateRequest(
			popupId,
			UUID.randomUUID().toString(),
			"서울시 테스트 주소",
			List.of(new OrderCreateRequest.Item(productId, 2))
		);

		orderId = orderService.purchase(memberId, request).orderId();

		entityManager.flush();
		entityManager.clear();
	}

	@Test
	@DisplayName("구매 이후 본인의 주문 목록과 상세 정보를 조회할 수 있다")
	void returnsPurchasedOrderListAndDetail() throws Exception {
		// when, then
		mockMvc.perform(get("/api/orders")
				.sessionAttr(SessionConst.LOGIN_MEMBER_ID, memberId))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.length()").value(1))
			.andExpect(jsonPath("$[0].orderId").value(orderId.intValue()))
			.andExpect(jsonPath("$[0].state").value("CONFIRMED"))
			.andExpect(jsonPath("$[0].totalPrice").value(16000));

		mockMvc.perform(get("/api/orders/{orderId}", orderId)
				.sessionAttr(SessionConst.LOGIN_MEMBER_ID, memberId))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.orderId").value(orderId.intValue()))
			.andExpect(jsonPath("$.state").value("CONFIRMED"))
			.andExpect(jsonPath("$.totalPrice").value(16000))
			.andExpect(jsonPath("$.address").value("서울시 테스트 주소"))
			.andExpect(jsonPath("$.items.length()").value(1))
			.andExpect(jsonPath("$.items[0].productName").value("아크릴 키링"))
			.andExpect(jsonPath("$.items[0].unitPrice").value(8000))
			.andExpect(jsonPath("$.items[0].quantity").value(2));
	}

	@Test
	@DisplayName("다른 회원의 주문은 목록에 노출되지 않고 상세 조회 시 403을 반환한다")
	void deniesAccessToAnotherMembersOrder() throws Exception {
		// when, then
		mockMvc.perform(get("/api/orders")
				.sessionAttr(SessionConst.LOGIN_MEMBER_ID, otherMemberId))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$").isEmpty());

		mockMvc.perform(get("/api/orders/{orderId}", orderId)
				.sessionAttr(SessionConst.LOGIN_MEMBER_ID, otherMemberId))
			.andExpect(status().isForbidden())
			.andExpect(jsonPath("$.code").value("C003"));
	}

	@Test
	@DisplayName("상품명과 가격이 변경되어도 구매 당시 상품 정보를 반환한다")
	void preservesOrderSnapshotAfterProductChanges() throws Exception {
		// given
		int updated = jdbcTemplate.update(
			"UPDATE product SET name = ?, price = ? WHERE id = ?",
			"변경된 키링", 12000, productId
		);

		assertThat(updated).isEqualTo(1);

		entityManager.clear();

		Product changedProduct = productRepository.findById(productId).orElseThrow();

		assertThat(changedProduct.getName()).isEqualTo("변경된 키링");
		assertThat(changedProduct.getPrice()).isEqualTo(12000);

		// when, then
		mockMvc.perform(get("/api/orders/{orderId}", orderId)
				.sessionAttr(SessionConst.LOGIN_MEMBER_ID, memberId))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.totalPrice").value(16000))
			.andExpect(jsonPath("$.items[0].productName").value("아크릴 키링"))
			.andExpect(jsonPath("$.items[0].unitPrice").value(8000))
			.andExpect(jsonPath("$.items[0].quantity").value(2));
	}

	@Test
	@DisplayName("팝업 판매가 종료되어도 기존 주문을 조회할 수 있다")
	void returnsOrderAfterPopupClosed() throws Exception {
		// given
		LocalDateTime now = LocalDateTime.now(clock);

		int updated = jdbcTemplate.update(
			"UPDATE popup SET end_datetime = ? WHERE id = ?",
			now.minusMinutes(1), popupId
		);

		assertThat(updated).isEqualTo(1);

		entityManager.clear();

		Popup popup = popupRepository.findById(popupId).orElseThrow();

		assertThat(popup.isOpen(clock)).isFalse();

		// when, then
		mockMvc.perform(get("/api/orders")
				.sessionAttr(SessionConst.LOGIN_MEMBER_ID, memberId))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$[0].orderId").value(orderId.intValue()));

		mockMvc.perform(get("/api/orders/{orderId}", orderId)
				.sessionAttr(SessionConst.LOGIN_MEMBER_ID, memberId))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.orderId").value(orderId.intValue()));
	}

	@Test
	@DisplayName("구매 완료로 입장권이 종료되어도 주문을 조회할 수 있다")
	void returnsOrderAfterTicketExited() throws Exception {
		// given
		EntryTicket ticket = entryTicketRepository.findById(ticketId).orElseThrow();

		assertThat(ticket.getStatus()).isEqualTo(EntryStatus.EXITED);

		// when, then
		mockMvc.perform(get("/api/orders/{orderId}", orderId)
				.sessionAttr(SessionConst.LOGIN_MEMBER_ID, memberId))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.orderId").value(orderId.intValue()));
	}

	@Test
	@DisplayName("주문 목록과 상세 정보를 조회해도 재고가 변경되지 않는다")
	void doesNotChangeStockWhenReadingOrders() throws Exception {
		// given
		int beforeQuantity = getStockQuantity();

		assertThat(beforeQuantity).isEqualTo(8);

		// when
		mockMvc.perform(get("/api/orders")
				.sessionAttr(SessionConst.LOGIN_MEMBER_ID, memberId))
			.andExpect(status().isOk());

		mockMvc.perform(get("/api/orders/{orderId}", orderId)
				.sessionAttr(SessionConst.LOGIN_MEMBER_ID, memberId))
			.andExpect(status().isOk());

		// then
		entityManager.flush();

		int afterQuantity = getStockQuantity();

		assertThat(afterQuantity).isEqualTo(beforeQuantity);
	}

	@Test
	@DisplayName("다른 회차의 입장권이 만료되어도 기존 주문을 조회할 수 있다")
	void returnsOrderWhenAnotherTicketExpired() throws Exception {
		// given
		LocalDateTime now = LocalDateTime.now(clock);

		Popup previousPopup = popupRepository.save(
			Popup.create("이전 테스트 팝업", now.minusDays(2), now.minusDays(1))
		);

		EntryTicket expiredTicket = new EntryTicket(
			previousPopup.getId(),
			memberId,
			1L,
			now.minusDays(2).plusMinutes(1)
		);

		expiredTicket.enter(
			now.minusDays(2).plusMinutes(2),
			now.minusDays(2).plusMinutes(12)
		);

		assertThat(expiredTicket.isExpired(now)).isTrue();

		expiredTicket.expire();

		Long expiredTicketId = entryTicketRepository.save(expiredTicket).getId();

		entityManager.flush();
		entityManager.clear();

		EntryTicket savedTicket = entryTicketRepository
			.findById(expiredTicketId)
			.orElseThrow();

		assertThat(savedTicket.getStatus()).isEqualTo(EntryStatus.EXPIRED);

		// when, then
		mockMvc.perform(get("/api/orders")
				.sessionAttr(SessionConst.LOGIN_MEMBER_ID, memberId))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.length()").value(1))
			.andExpect(jsonPath("$[0].orderId").value(orderId.intValue()));

		mockMvc.perform(get("/api/orders/{orderId}", orderId)
				.sessionAttr(SessionConst.LOGIN_MEMBER_ID, memberId))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.orderId").value(orderId.intValue()))
			.andExpect(jsonPath("$.totalPrice").value(16000));
	}

	private Long saveMember(String name) {
		String idName = UUID.randomUUID().toString();

		return memberRepository.save(
			Member.createCustomer(
				name,
				idName + "@example.com",
				idName,
				"test-hash",
				null,
				null,
				null
			)
		).getId();
	}

	private int getStockQuantity() {
		return jdbcTemplate.queryForObject(
			"SELECT quantity FROM stock WHERE product_id = ?",
			Integer.class,
			productId
		);
	}
}