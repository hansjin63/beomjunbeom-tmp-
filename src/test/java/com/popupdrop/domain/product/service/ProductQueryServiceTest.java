package com.popupdrop.domain.product.service;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.popupdrop.domain.popup.entity.Popup;
import com.popupdrop.domain.popup.repository.PopupRepository;
import com.popupdrop.domain.product.dto.ProductListItemResponse;
import com.popupdrop.domain.product.entity.Product;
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

	@Test
	@DisplayName("판매 중인 팝업의 상품 목록을 조회한다")
	void getProductsReturnsProductsWhenPopupIsOpen() {
		// given
		LocalDateTime now = LocalDateTime.now(clock);
		Popup popup = Popup.create("테스트 팝업", now.minusHours(1), now.plusHours(1));

		Product product = mock(Product.class);
		when(product.getId()).thenReturn(7L);
		when(product.getName()).thenReturn("아크릴 키링");
		when(product.getPrice()).thenReturn(8000);
		when(product.getImage()).thenReturn("/images/keyring.png");

		when(popupRepository.findById(3L)).thenReturn(Optional.of(popup));
		when(productRepository.findAllByPopupId(3L)).thenReturn(List.of(product));

		// when
		List<ProductListItemResponse> result = service.getProducts(3L);

		// then
		assertThat(result).containsExactly(
			new ProductListItemResponse(7L, "아크릴 키링", 8000, "/images/keyring.png")
		);

		verify(productRepository).findAllByPopupId(3L);
	}

	@Test
	@DisplayName("판매 중인 팝업에 상품이 없으면 빈 목록을 반환한다")
	void getProductsReturnsEmptyListWhenNoProductsExist() {
		// given
		LocalDateTime now = LocalDateTime.now(clock);
		Popup popup = Popup.create("테스트 팝업", now.minusHours(1), now.plusHours(1));

		when(popupRepository.findById(3L)).thenReturn(Optional.of(popup));
		when(productRepository.findAllByPopupId(3L)).thenReturn(List.of());

		// when
		List<ProductListItemResponse> result = service.getProducts(3L);

		// then
		assertThat(result).isEmpty();

		verify(productRepository).findAllByPopupId(3L);
	}

	@Test
	@DisplayName("판매 시작 전에는 상품 목록을 조회할 수 없다")
	void getProductsFailsBeforeStartTime() {
		// given
		LocalDateTime now = LocalDateTime.now(clock);
		Popup popup = Popup.create("테스트 팝업", now.plusSeconds(1), now.plusHours(1));

		when(popupRepository.findById(3L)).thenReturn(Optional.of(popup));

		// when, then
		assertThatThrownBy(() -> service.getProducts(3L))
			.isInstanceOfSatisfying(BusinessException.class, e ->
				assertThat(e.getErrorCode()).isEqualTo(ErrorCode.POPUP_NOT_OPEN));

		verifyNoInteractions(productRepository);
	}

	@Test
	@DisplayName("판매 시작 정각에는 상품 목록을 조회할 수 있다")
	void getProductsSucceedsAtStartTime() {
		// given
		LocalDateTime now = LocalDateTime.now(clock);
		Popup popup = Popup.create("테스트 팝업", now, now.plusHours(1));

		when(popupRepository.findById(3L)).thenReturn(Optional.of(popup));
		when(productRepository.findAllByPopupId(3L)).thenReturn(List.of());

		// when
		List<ProductListItemResponse> result = service.getProducts(3L);

		// then
		assertThat(result).isEmpty();

		verify(productRepository).findAllByPopupId(3L);
	}

	@Test
	@DisplayName("판매 종료 정각에는 상품 목록을 조회할 수 없다")
	void getProductsFailsAtEndTime() {
		// given
		LocalDateTime now = LocalDateTime.now(clock);
		Popup popup = Popup.create("테스트 팝업", now.minusHours(1), now);

		when(popupRepository.findById(3L)).thenReturn(Optional.of(popup));

		// when, then
		assertThatThrownBy(() -> service.getProducts(3L))
			.isInstanceOfSatisfying(BusinessException.class, e ->
				assertThat(e.getErrorCode()).isEqualTo(ErrorCode.POPUP_NOT_OPEN));

		verifyNoInteractions(productRepository);
	}
}
