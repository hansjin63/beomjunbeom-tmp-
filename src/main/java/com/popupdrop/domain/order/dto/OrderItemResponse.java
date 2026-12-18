package com.popupdrop.domain.order.dto;

import com.popupdrop.domain.order.entity.OrderItem;

public record OrderItemResponse(
	Long productId,
	String productName,
	int unitPrice,
	int quantity
) {

	public static OrderItemResponse from(OrderItem orderItem) {
		return new OrderItemResponse(
			orderItem.getProductId(),
			orderItem.getProductName(),
			orderItem.getUnitPrice(),
			orderItem.getQuantity()
		);
	}
}