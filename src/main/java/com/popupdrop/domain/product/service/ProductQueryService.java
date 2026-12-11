package com.popupdrop.domain.product.service;

import java.util.List;

import org.springframework.stereotype.Service;

import com.popupdrop.domain.product.dto.ProductListItemResponse;

@Service
public class ProductQueryService {

	public List<ProductListItemResponse> getProducts(Long popupId, Long memberId) {
		throw new UnsupportedOperationException("상품 조회 구현 예정");
	}
}
