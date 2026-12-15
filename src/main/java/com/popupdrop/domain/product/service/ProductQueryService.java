package com.popupdrop.domain.product.service;

import java.time.Clock;
import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.popupdrop.domain.popup.entity.Popup;
import com.popupdrop.domain.popup.repository.PopupRepository;
import com.popupdrop.domain.product.dto.ProductListItemResponse;
import com.popupdrop.domain.product.repository.ProductRepository;
import com.popupdrop.global.error.BusinessException;
import com.popupdrop.global.error.ErrorCode;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class ProductQueryService {

	private final PopupRepository popupRepository;
	private final ProductRepository productRepository;
	private final Clock clock;

	@Transactional(readOnly = true)
	public List<ProductListItemResponse> getProducts(Long popupId) {
		Popup popup = popupRepository.findById(popupId)
			.orElseThrow(() -> new BusinessException(ErrorCode.POPUP_NOT_FOUND));

		if (!popup.isOpen(clock)) {
			throw new BusinessException(ErrorCode.POPUP_NOT_OPEN);
		}

		return productRepository.findAllByPopupId(popupId).stream()
			.map(ProductListItemResponse::from)
			.toList();
	}
}
