package com.popupdrop.domain.product.service;

import static org.assertj.core.api.AssertionsForClassTypes.*;
import static org.mockito.Mockito.*;

import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.popupdrop.domain.popup.repository.PopupRepository;
import com.popupdrop.global.error.BusinessException;
import com.popupdrop.global.error.ErrorCode;

public class ProductQueryServiceTest {

	private ProductQueryService service;
	private PopupRepository popupRepository;

	@BeforeEach
	void setUp() {
		popupRepository = mock(PopupRepository.class);
		service = new ProductQueryService(popupRepository);
	}

	@Test
	@DisplayName("존재하지 않는 팝업의 상품을 요청하면 NOT_FOUND 예외가 발생한다")
	void getProductsFailsWhenPopupNotFound() {
		// given: 존재하지 않는 팝업(Optional.empty)
		when(popupRepository.findById(1000L)).thenReturn(Optional.empty());

		// when, then
		assertThatThrownBy(() -> service.getProducts(1000L, 12L))
			.isInstanceOfSatisfying(BusinessException.class, e ->
				assertThat(e.getErrorCode()).isEqualTo(ErrorCode.NOT_FOUND));

		verify(popupRepository).findById(1000L);
	}
}
