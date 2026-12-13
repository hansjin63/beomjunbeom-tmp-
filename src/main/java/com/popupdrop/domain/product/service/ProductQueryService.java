package com.popupdrop.domain.product.service;

import java.util.List;

import org.springframework.stereotype.Service;

import com.popupdrop.domain.popup.entity.Popup;
import com.popupdrop.domain.popup.repository.PopupRepository;
import com.popupdrop.domain.product.dto.ProductListItemResponse;
import com.popupdrop.global.error.BusinessException;
import com.popupdrop.global.error.ErrorCode;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class ProductQueryService {

	private final PopupRepository popupRepository;

	public List<ProductListItemResponse> getProducts(Long popupId, Long memberId) {
		Popup popup = popupRepository.findById(popupId)
			.orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND));

		throw new UnsupportedOperationException("상품 조회 구현 예정");
	}
}
