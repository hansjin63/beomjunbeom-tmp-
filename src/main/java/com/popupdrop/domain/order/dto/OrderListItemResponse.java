package com.popupdrop.domain.order.dto;

import java.time.LocalDateTime;

import com.popupdrop.domain.order.entity.OrderState;
import com.popupdrop.domain.order.entity.Orders;

public record OrderListItemResponse(
	Long orderId,
	OrderState state,
	int totalPrice,
	LocalDateTime orderedAt
) {
	public static OrderListItemResponse from(Orders order) {
		return new OrderListItemResponse(
			order.getId(),
			order.getState(),
			order.getTotalPrice(),
			order.getOrderedAt()
		);
	}
}
