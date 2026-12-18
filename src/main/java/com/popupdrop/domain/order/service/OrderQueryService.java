package com.popupdrop.domain.order.service;

import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.popupdrop.domain.order.dto.OrderDetailResponse;
import com.popupdrop.domain.order.dto.OrderListItemResponse;
import com.popupdrop.domain.order.entity.OrderItem;
import com.popupdrop.domain.order.entity.Orders;
import com.popupdrop.domain.order.repository.OrderItemRepository;
import com.popupdrop.domain.order.repository.OrderRepository;
import com.popupdrop.global.error.BusinessException;
import com.popupdrop.global.error.ErrorCode;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class OrderQueryService {

	private final OrderRepository orderRepository;
	private final OrderItemRepository orderItemRepository;

	@Transactional(readOnly = true)
	public List<OrderListItemResponse> getOrders(Long memberId) {
		return orderRepository.findAllByMemberIdOrderByOrderedAtDescIdDesc(memberId)
			.stream()
			.map(OrderListItemResponse::from)
			.toList();
	}

	@Transactional(readOnly = true)
	public OrderDetailResponse getOrder(Long orderId, Long memberId) {
		Orders order = orderRepository.findById(orderId)
			.orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND));

		if (!order.getMemberId().equals(memberId)) {
			throw new BusinessException(ErrorCode.FORBIDDEN);
		}

		List<OrderItem> orderItems = orderItemRepository.findAllByOrderId(orderId);

		return OrderDetailResponse.from(order, orderItems);
	}
}
