package com.popupdrop.domain.order.dto;

import java.time.LocalDateTime;
import java.util.List;

import com.popupdrop.domain.order.entity.OrderItem;
import com.popupdrop.domain.order.entity.OrderState;
import com.popupdrop.domain.order.entity.Orders;

public record OrderDetailResponse(
	Long orderId,
	OrderState state,
	int totalPrice,
	LocalDateTime orderedAt,
	String address,
	List<OrderItemResponse> items
) {

	public static OrderDetailResponse from(Orders order, List<OrderItem> orderItems) {
		return new OrderDetailResponse(
			order.getId(),
			order.getState(),
			order.getTotalPrice(),
			order.getOrderedAt(),
			order.getAddress(),
			orderItems.stream()
				.map(OrderItemResponse::from)
				.toList()
		);
	}
}