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

import com.popupdrop.domain.order.dto.OrderListItemResponse;
import com.popupdrop.domain.order.entity.OrderState;
import com.popupdrop.domain.order.service.OrderQueryService;
import com.popupdrop.global.constant.SessionConst;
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
}