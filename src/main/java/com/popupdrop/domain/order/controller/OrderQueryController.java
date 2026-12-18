package com.popupdrop.domain.order.controller;

import java.util.List;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.bind.annotation.SessionAttribute;

import com.popupdrop.domain.order.dto.OrderDetailResponse;
import com.popupdrop.domain.order.dto.OrderListItemResponse;
import com.popupdrop.domain.order.service.OrderQueryService;
import com.popupdrop.global.constant.SessionConst;
import com.popupdrop.global.error.BusinessException;
import com.popupdrop.global.error.ErrorCode;

import lombok.RequiredArgsConstructor;

@RestController
@RequiredArgsConstructor
public class OrderQueryController {

	private final OrderQueryService orderQueryService;

	@GetMapping("/api/orders")
	public List<OrderListItemResponse> getOrders(
		@SessionAttribute(name = SessionConst.LOGIN_MEMBER_ID, required = false) Long memberId
	) {
		if (memberId == null) {
			throw new BusinessException(ErrorCode.UNAUTHORIZED);
		}

		return orderQueryService.getOrders(memberId);
	}

	@GetMapping("/api/orders/{orderId}")
	public OrderDetailResponse getOrder(
		@PathVariable("orderId") Long orderId,
		@SessionAttribute(name = SessionConst.LOGIN_MEMBER_ID, required = false) Long memberId
	) {
		if (memberId == null) {
			throw new BusinessException(ErrorCode.UNAUTHORIZED);
		}

		return orderQueryService.getOrder(orderId, memberId);
	}
}
