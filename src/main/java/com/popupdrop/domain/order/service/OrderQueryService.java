package com.popupdrop.domain.order.service;

import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.popupdrop.domain.order.dto.OrderListItemResponse;
import com.popupdrop.domain.order.repository.OrderRepository;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class OrderQueryService {

	private final OrderRepository orderRepository;

	@Transactional(readOnly = true)
	public List<OrderListItemResponse> getOrders(Long memberId) {
		return orderRepository.findAllByMemberIdOrderByOrderedAtDescIdDesc(memberId)
			.stream()
			.map(OrderListItemResponse::from)
			.toList();
	}
}
