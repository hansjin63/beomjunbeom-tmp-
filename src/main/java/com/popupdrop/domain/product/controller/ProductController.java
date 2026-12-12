package com.popupdrop.domain.product.controller;

import java.util.List;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.bind.annotation.SessionAttribute;

import com.popupdrop.domain.product.dto.ProductListItemResponse;
import com.popupdrop.domain.product.service.ProductQueryService;
import com.popupdrop.global.constant.SessionConst;
import com.popupdrop.global.error.BusinessException;
import com.popupdrop.global.error.ErrorCode;

import lombok.RequiredArgsConstructor;

@RestController
@RequiredArgsConstructor
public class ProductController {

	private final ProductQueryService productQueryService;

	@GetMapping("/api/popups/{popupId}/products")
	public List<ProductListItemResponse> getProducts(
		@PathVariable("popupId") Long popupId,
		@SessionAttribute(name = SessionConst.LOGIN_MEMBER_ID, required = false) Long memberId
	) {
		if (memberId == null){
			throw new BusinessException(ErrorCode.UNAUTHORIZED);
		}
		return productQueryService.getProducts(popupId, memberId);
	}
}
