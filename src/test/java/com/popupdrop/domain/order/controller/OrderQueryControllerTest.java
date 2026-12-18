package com.popupdrop.domain.order.controller;

import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import java.time.LocalDateTime;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import com.popupdrop.domain.order.dto.OrderDetailResponse;
import com.popupdrop.domain.order.dto.OrderItemResponse;
import com.popupdrop.domain.order.dto.OrderListItemResponse;
import com.popupdrop.domain.order.entity.OrderState;
import com.popupdrop.domain.order.service.OrderQueryService;
import com.popupdrop.global.constant.SessionConst;
import com.popupdrop.global.error.BusinessException;
import com.popupdrop.global.error.ErrorCode;
import com.popupdrop.global.error.GlobalExceptionHandler;

class OrderQueryControllerTest {

	private OrderQueryService orderQueryService;
	private MockMvc mockMvc;

	@BeforeEach
	void setUp() {
		orderQueryService = mock(OrderQueryService.class);

		mockMvc = MockMvcBuilders.standaloneSetup(
				new OrderQueryController(orderQueryService))
			.setControllerAdvice(new GlobalExceptionHandler())
			.build();
	}

	@Test
	@DisplayName("비로그인 상태에서 주문 목록을 요청하면 401을 반환한다")
	void returnsUnauthorizedWhenNotLoggedIn() throws Exception {
		// when, then
		mockMvc.perform(get("/api/orders"))
			.andExpect(status().isUnauthorized())
			.andExpect(jsonPath("$.code").value("C002"));

		verifyNoInteractions(orderQueryService);
	}

	@Test
	@DisplayName("로그인한 회원의 주문 목록을 반환한다")
	void returnsOrdersWhenLoggedIn() throws Exception {
		// given
		Long memberId = 1L;

		var order = new OrderListItemResponse(
			10L,
			OrderState.CONFIRMED,
			16000,
			LocalDateTime.of(2026, 12, 17, 10, 0)
		);

		when(orderQueryService.getOrders(memberId))
			.thenReturn(List.of(order));

		// when, then
		mockMvc.perform(get("/api/orders")
				.sessionAttr(SessionConst.LOGIN_MEMBER_ID, memberId))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.length()").value(1))
			.andExpect(jsonPath("$[0].orderId").value(10))
			.andExpect(jsonPath("$[0].state").value("CONFIRMED"))
			.andExpect(jsonPath("$[0].totalPrice").value(16000))
			.andExpect(jsonPath("$[0].orderedAt").exists());

		verify(orderQueryService).getOrders(memberId);
	}

	@Test
	@DisplayName("로그인한 회원의 주문이 없으면 빈 배열을 반환한다")
	void returnsEmptyListWhenNoOrdersExist() throws Exception {
		// given
		Long memberId = 1L;

		when(orderQueryService.getOrders(memberId))
			.thenReturn(List.of());

		// when, then
		mockMvc.perform(get("/api/orders")
				.sessionAttr(SessionConst.LOGIN_MEMBER_ID, memberId))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$").isArray())
			.andExpect(jsonPath("$").isEmpty());

		verify(orderQueryService).getOrders(memberId);
	}

	@Test
	@DisplayName("요청 파라미터에 다른 회원 ID를 전달해도 세션 회원의 주문을 조회한다")
	void usesSessionMemberIdInsteadOfRequestParameter() throws Exception {
		// given
		Long memberId = 1L;

		when(orderQueryService.getOrders(memberId))
			.thenReturn(List.of());

		// when, then
		mockMvc.perform(get("/api/orders")
				.sessionAttr(SessionConst.LOGIN_MEMBER_ID, memberId)
				.param("memberId", "2"))
			.andExpect(status().isOk());

		verify(orderQueryService).getOrders(1L);
		verify(orderQueryService, never()).getOrders(2L);
	}

	@Test
	@DisplayName("비로그인 상태에서 주문 상세를 요청하면 401을 반환한다")
	void returnsUnauthorizedWhenGettingOrderWithoutLogin() throws Exception {
		// when, then
		mockMvc.perform(get("/api/orders/{orderId}", 10L))
			.andExpect(status().isUnauthorized())
			.andExpect(jsonPath("$.code").value("C002"));

		verifyNoInteractions(orderQueryService);
	}

	@Test
	@DisplayName("본인 주문을 조회하면 주문 상세 정보와 구매 당시 상품 정보를 반환한다")
	void returnsOrderDetailWhenOwner() throws Exception {
		// given
		Long orderId = 10L;
		Long memberId = 1L;

		OrderDetailResponse response = createOrderDetailResponse(orderId);

		when(orderQueryService.getOrder(orderId, memberId))
			.thenReturn(response);

		// when, then
		mockMvc.perform(get("/api/orders/{orderId}", orderId)
				.sessionAttr(SessionConst.LOGIN_MEMBER_ID, memberId))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.orderId").value(10))
			.andExpect(jsonPath("$.state").value("CONFIRMED"))
			.andExpect(jsonPath("$.totalPrice").value(19000))
			.andExpect(jsonPath("$.orderedAt").exists())
			.andExpect(jsonPath("$.address").value("서울시 테스트 주소"))
			.andExpect(jsonPath("$.items").isArray())
			.andExpect(jsonPath("$.items.length()").value(2))
			.andExpect(jsonPath("$.items[0].productId").value(30))
			.andExpect(jsonPath("$.items[0].productName").value("아크릴 키링"))
			.andExpect(jsonPath("$.items[0].unitPrice").value(8000))
			.andExpect(jsonPath("$.items[0].quantity").value(2))
			.andExpect(jsonPath("$.items[1].productId").value(31))
			.andExpect(jsonPath("$.items[1].productName").value("스티커"))
			.andExpect(jsonPath("$.items[1].unitPrice").value(3000))
			.andExpect(jsonPath("$.items[1].quantity").value(1));

		verify(orderQueryService).getOrder(orderId, memberId);
	}

	@Test
	@DisplayName("존재하지 않는 주문을 조회하면 404를 반환한다")
	void returnsNotFoundWhenOrderDoesNotExist() throws Exception {
		// given
		Long orderId = 999L;
		Long memberId = 1L;

		when(orderQueryService.getOrder(orderId, memberId))
			.thenThrow(new BusinessException(ErrorCode.NOT_FOUND));

		// when, then
		mockMvc.perform(get("/api/orders/{orderId}", orderId)
				.sessionAttr(SessionConst.LOGIN_MEMBER_ID, memberId))
			.andExpect(status().isNotFound())
			.andExpect(jsonPath("$.code").value("C004"));

		verify(orderQueryService).getOrder(orderId, memberId);
	}

	@Test
	@DisplayName("다른 회원의 주문을 조회하면 403을 반환한다")
	void returnsForbiddenWhenMemberIsNotOwner() throws Exception {
		// given
		Long orderId = 10L;
		Long memberId = 1L;

		when(orderQueryService.getOrder(orderId, memberId))
			.thenThrow(new BusinessException(ErrorCode.FORBIDDEN));

		// when, then
		mockMvc.perform(get("/api/orders/{orderId}", orderId)
				.sessionAttr(SessionConst.LOGIN_MEMBER_ID, memberId))
			.andExpect(status().isForbidden())
			.andExpect(jsonPath("$.code").value("C003"));

		verify(orderQueryService).getOrder(orderId, memberId);
	}

	@Test
	@DisplayName("주문 상세 요청에 다른 회원 ID를 전달해도 세션 회원 ID를 사용한다")
	void usesSessionMemberIdWhenGettingOrderDetail() throws Exception {
		// given
		Long orderId = 10L;
		Long memberId = 1L;

		when(orderQueryService.getOrder(orderId, memberId))
			.thenReturn(createOrderDetailResponse(orderId));

		// when, then
		mockMvc.perform(get("/api/orders/{orderId}", orderId)
				.sessionAttr(SessionConst.LOGIN_MEMBER_ID, memberId)
				.param("memberId", "2"))
			.andExpect(status().isOk());

		verify(orderQueryService).getOrder(orderId, 1L);
		verify(orderQueryService, never()).getOrder(orderId, 2L);
	}

	private OrderDetailResponse createOrderDetailResponse(Long orderId) {
		return new OrderDetailResponse(
			orderId,
			OrderState.CONFIRMED,
			19000,
			LocalDateTime.of(2026, 12, 18, 10, 0),
			"서울시 테스트 주소",
			List.of(
				new OrderItemResponse(30L, "아크릴 키링", 8000, 2),
				new OrderItemResponse(31L, "스티커", 3000, 1)
			)
		);
	}
}