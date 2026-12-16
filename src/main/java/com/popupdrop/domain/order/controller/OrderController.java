package com.popupdrop.domain.order.controller;

import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.bind.annotation.SessionAttribute;

import com.popupdrop.domain.order.dto.OrderCreateRequest;
import com.popupdrop.domain.order.dto.OrderCreateResponse;
import com.popupdrop.domain.order.service.OrderService;
import com.popupdrop.global.constant.SessionConst;
import com.popupdrop.global.error.BusinessException;
import com.popupdrop.global.error.ErrorCode;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

@RestController
@RequiredArgsConstructor
public class OrderController {

	private final OrderService orderService;

	@PostMapping("/api/orders")
	public OrderCreateResponse purchase(
		@SessionAttribute(name = SessionConst.LOGIN_MEMBER_ID, required = false) Long memberId,
		@Valid @RequestBody OrderCreateRequest request
	) {
		if (memberId == null) {
			throw new BusinessException(ErrorCode.UNAUTHORIZED);
		}
		request.validateDistinctProducts();
		return orderService.purchase(memberId, request);
	}
}
