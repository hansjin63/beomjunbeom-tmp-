package com.popupdrop.domain.order.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import com.popupdrop.domain.order.dto.OrderCreateRequest;
import com.popupdrop.domain.order.dto.OrderCreateResponse;
import com.popupdrop.domain.order.service.OrderService;
import com.popupdrop.global.constant.SessionConst;
import com.popupdrop.global.error.BusinessException;
import com.popupdrop.global.error.ErrorCode;
import com.popupdrop.global.error.GlobalExceptionHandler;

class OrderControllerTest {

	private static final String REQUEST = """
		{
		    "popupId": 3,
		    "idempotencyKey": "order-33",
		    "address": "서울시 테스트로 1",
		    "items": [{"productId": 7, "quantity": 2}, {"productId": 8, "quantity": 1}]
		}
		""";

	private final OrderService service = mock(OrderService.class);
	private final MockMvc mockMvc = MockMvcBuilders.standaloneSetup(new OrderController(service))
		.setControllerAdvice(new GlobalExceptionHandler())
		.build();

	@Test
	@DisplayName("세션 회원과 주문 항목을 전달하고 서비스가 계산한 총액과 주문 ID를 반환한다")
	void delegatesPurchaseToService() throws Exception {
		OrderCreateRequest request = new OrderCreateRequest(3L, "order-33", "서울시 테스트로 1",
			List.of(new OrderCreateRequest.Item(7L, 2), new OrderCreateRequest.Item(8L, 1)));
		when(service.purchase(12L, request)).thenReturn(new OrderCreateResponse(42L, 9000));

		mockMvc.perform(order(REQUEST).sessionAttr(SessionConst.LOGIN_MEMBER_ID, 12L))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.orderId").value(42))
			.andExpect(jsonPath("$.totalPrice").value(9000));
	}

	@Test
	@DisplayName("세션에 회원 ID가 없으면 구매를 호출하지 않는다")
	void requiresLogin() throws Exception {
		mockMvc.perform(order(REQUEST))
			.andExpect(status().isUnauthorized())
			.andExpect(jsonPath("$.code").value("C002"));
		verifyNoInteractions(service);
	}

	@ParameterizedTest
	@ValueSource(strings = {
		"[]", "[null]", "[{}]",
		"[{\"productId\": 0, \"quantity\": 1}]",
		"[{\"productId\": 7, \"quantity\": -1}]",
		"[{\"productId\": 7, \"quantity\": 0}]",
		"[{\"productId\": 7, \"quantity\": 1}, {\"productId\": 7, \"quantity\": 2}]"
	})
	@DisplayName("주문 항목이 비었거나 상품 ID와 수량이 유효하지 않거나 상품이 중복되면 거절한다")
	void rejectsInvalidItems(String items) throws Exception {
		String body = """
			{"popupId": 3, "idempotencyKey": "order-33", "address": "서울시 테스트로 1", "items": %s}
			""".formatted(items);
		assertInvalid(body);
	}

	@Test
	@DisplayName("회차 ID, 요청 키와 배송지의 필수값 및 길이 제한을 검사한다")
	void rejectsInvalidOrderFields() throws Exception {
		assertInvalid(REQUEST.replace("\"popupId\": 3", "\"popupId\": null"));
		assertInvalid(REQUEST.replace("order-33", " "));
		assertInvalid(REQUEST.replace("order-33", "a".repeat(101)));
		assertInvalid(REQUEST.replace("서울시 테스트로 1", " "));
		assertInvalid(REQUEST.replace("서울시 테스트로 1", "가".repeat(256)));
	}

	@Test
	@DisplayName("재고가 부족하면 409와 O001을 반환한다")
	void reportsInsufficientStock() throws Exception {
		when(service.purchase(eq(12L), any(OrderCreateRequest.class)))
			.thenThrow(new BusinessException(ErrorCode.INSUFFICIENT_STOCK));
		mockMvc.perform(order(REQUEST).sessionAttr(SessionConst.LOGIN_MEMBER_ID, 12L))
			.andExpect(status().isConflict())
			.andExpect(jsonPath("$.code").value("O001"))
			.andExpect(jsonPath("$.message").value("상품 재고가 부족합니다"));
	}

	@Test
	@DisplayName("신규 주문 처리 준비 중에는 서비스의 주문 처리 불가 응답을 전달한다")
	void reportsUnavailableWithoutService() throws Exception {
		when(service.purchase(eq(12L), any(OrderCreateRequest.class)))
			.thenThrow(new BusinessException(ErrorCode.ORDER_UNAVAILABLE));
		mockMvc.perform(order(REQUEST).sessionAttr(SessionConst.LOGIN_MEMBER_ID, 12L))
			.andExpect(status().isServiceUnavailable())
			.andExpect(jsonPath("$.code").value("O900"))
			.andExpect(jsonPath("$.message").value("현재 주문을 처리할 수 없습니다"));
	}

	private void assertInvalid(String body) throws Exception {
		mockMvc.perform(order(body).sessionAttr(SessionConst.LOGIN_MEMBER_ID, 12L))
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.code").value("C001"));
		verifyNoInteractions(service);
	}

	private MockHttpServletRequestBuilder order(String body) {
		return post("/api/orders").contentType(MediaType.APPLICATION_JSON).content(body);
	}

}
