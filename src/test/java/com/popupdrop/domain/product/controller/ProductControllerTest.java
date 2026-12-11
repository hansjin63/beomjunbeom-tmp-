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
		when(service.getProducts(3L, 12L)).thenReturn(List.of(item));

		// when, then
		mockMvc.perform(get("/api/popups/3/products")
				.sessionAttr(SessionConst.LOGIN_MEMBER_ID, 12L))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$[0].id").value(7))
			.andExpect(jsonPath("$[0].name").value("팝업 스티커"))
			.andExpect(jsonPath("$[0].price").value(3000));

		verify(service).getProducts(3L, 12L);
	}

	@Test
	@DisplayName("상품 조회 서비스가 접근을 거절하면 403을 반환한다")
	void returnsForbiddenWhenServiceDeniesAccess() throws Exception {
		// given
		when(service.getProducts(3L, 12L)).thenThrow(new BusinessException(ErrorCode.FORBIDDEN));

		// when, then
		mockMvc.perform(get("/api/popups/3/products")
				.sessionAttr(SessionConst.LOGIN_MEMBER_ID, 12L))
			.andExpect(status().isForbidden());

		verify(service).getProducts(3L, 12L);
	}
}
