package com.popupdrop.domain.product.controller;

import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import com.popupdrop.domain.product.dto.ProductListItemResponse;
import com.popupdrop.domain.product.service.ProductQueryService;
import com.popupdrop.global.constant.SessionConst;
import com.popupdrop.global.error.BusinessException;
import com.popupdrop.global.error.ErrorCode;
import com.popupdrop.global.error.GlobalExceptionHandler;

public class ProductControllerTest {

	private ProductQueryService service;
	private MockMvc mockMvc;

	@BeforeEach
	void setUp() {
		service = mock(ProductQueryService.class);
		mockMvc = MockMvcBuilders.standaloneSetup(new ProductController(service))
			.setControllerAdvice(new GlobalExceptionHandler())
			.build();
	}

	@Test
	@DisplayName("비로그인 상태에서 상품 목록을 요청하면 401을 반환한다")
	void returnsUnauthorizedWhenNotLoggedIn() throws Exception {
		// when, then
		mockMvc.perform(get("/api/popups/3/products"))
			.andExpect(status().isUnauthorized())
			.andExpect(jsonPath("$.code").value("C002"));

		verifyNoInteractions(service);
	}

	@Test
	@DisplayName("세션에 회원 ID가 있으면 서비스가 조회한 상품 목록을 반환한다")
	void returnsProductsWhenLoggedIn() throws Exception {
		// given
		var item = new ProductListItemResponse(7L, "팝업 스티커", 3000, null);
		when(service.getProducts(3L)).thenReturn(List.of(item));

		// when, then
		mockMvc.perform(get("/api/popups/3/products")
				.sessionAttr(SessionConst.LOGIN_MEMBER_ID, 12L))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$[0].id").value(7))
			.andExpect(jsonPath("$[0].name").value("팝업 스티커"))
			.andExpect(jsonPath("$[0].price").value(3000));

		verify(service).getProducts(3L);
	}

	@Test
	@DisplayName("존재하지 않는 팝업의 상품을 요청하면 404를 반환한다")
	void returnsNotFoundWhenPopupDoesNotExist() throws Exception {
		// given
		when(service.getProducts(3L))
			.thenThrow(new BusinessException(ErrorCode.POPUP_NOT_FOUND));

		// when, then
		mockMvc.perform(get("/api/popups/3/products")
				.sessionAttr(SessionConst.LOGIN_MEMBER_ID, 12L))
			.andExpect(status().isNotFound())
			.andExpect(jsonPath("$.code").value("P001"));

		verify(service).getProducts(3L);
	}

	@Test
	@DisplayName("판매 기간이 아닌 팝업의 상품을 요청하면 409를 반환한다")
	void returnsConflictWhenPopupIsNotOpen() throws Exception {
		// given
		when(service.getProducts(3L))
			.thenThrow(new BusinessException(ErrorCode.POPUP_NOT_OPEN));

		// when, then
		mockMvc.perform(get("/api/popups/3/products")
				.sessionAttr(SessionConst.LOGIN_MEMBER_ID, 12L))
			.andExpect(status().isConflict())
			.andExpect(jsonPath("$.code").value("P002"));

		verify(service).getProducts(3L);
	}

	@Test
	@DisplayName("조회할 상품이 없으면 200과 빈 배열을 반환한다")
	void returnsEmptyListWhenNoProductsExist() throws Exception {
		// given
		when(service.getProducts(3L)).thenReturn(List.of());

		// when, then
		mockMvc.perform(get("/api/popups/3/products")
				.sessionAttr(SessionConst.LOGIN_MEMBER_ID, 12L))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$").isArray())
			.andExpect(jsonPath("$").isEmpty());

		verify(service).getProducts(3L);
	}
}
