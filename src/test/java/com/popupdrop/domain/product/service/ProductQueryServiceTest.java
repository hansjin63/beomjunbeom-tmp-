package com.popupdrop.domain.product.service;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.popupdrop.domain.popup.repository.PopupRepository;
import com.popupdrop.domain.product.repository.ProductRepository;
import com.popupdrop.global.error.BusinessException;
import com.popupdrop.global.error.ErrorCode;

public class ProductQueryServiceTest {

	private ProductQueryService service;
	private PopupRepository popupRepository;
	private ProductRepository productRepository;
	private Clock clock;

	@BeforeEach
	void setUp() {
		popupRepository = mock(PopupRepository.class);
		productRepository = mock(ProductRepository.class);
		clock = Clock.fixed(Instant.parse("2026-12-16T10:00:00Z"), ZoneOffset.UTC);

		service = new ProductQueryService(popupRepository, productRepository, clock);
	}

	@Test
	@DisplayName("존재하지 않는 팝업의 상품을 요청하면 실패한다")
	void getProductsFailsWhenPopupNotFound() {
		// given: 존재하지 않는 팝업(Optional.empty)
		when(popupRepository.findById(1000L)).thenReturn(Optional.empty());

		// when, then
		assertThatThrownBy(() -> service.getProducts(1000L))
			.isInstanceOfSatisfying(BusinessException.class, e ->
				assertThat(e.getErrorCode()).isEqualTo(ErrorCode.POPUP_NOT_FOUND));

		verifyNoInteractions(productRepository);
	}
}
