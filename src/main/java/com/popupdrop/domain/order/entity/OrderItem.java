package com.popupdrop.domain.order.entity;

import com.popupdrop.global.error.BusinessException;
import com.popupdrop.global.error.ErrorCode;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Getter
@Entity
@Table(name = "order_items", uniqueConstraints = {
	@UniqueConstraint(name = "uk_order_items_order_id_product_id", columnNames = {"order_id", "product_id"})
})
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class OrderItem {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@Column(name = "product_name", length = 100, nullable = false)
	private String productName;

	@Column(name = "quantity", nullable = false)
	private int quantity;

	@Column(name = "unit_price", nullable = false)
	private int unitPrice;

	@Column(name = "order_id", nullable = false)
	private Long orderId;

	// TODO(#29): 상품 테이블에 DB 외래 키를 연결한다.
	@Column(name = "product_id", nullable = false)
	private Long productId;

	private static void checkValid(int input) {
		if (input < 0) {
			throw new BusinessException(ErrorCode.INVALID_INPUT);
		}
	}

	private static void checkValid(Long input) {
		if (input == null || input <= 0) {
			throw new BusinessException(ErrorCode.INVALID_INPUT);
		}
	}

	private static void checkValid(String input) {
		if (input == null || input.isBlank()) {
			throw new BusinessException(ErrorCode.INVALID_INPUT);
		}
	}

	public static OrderItem create(Long orderId, Long productId, String productName, int unitPrice, int quantity) {
		checkValid(orderId);
		checkValid(productId);
		checkValid(productName);
		checkValid(unitPrice);
		checkValid(quantity);
		if (quantity == 0 || productName.length() > 100) {
			throw new BusinessException(ErrorCode.INVALID_INPUT);
		}
		OrderItem orderItem = new OrderItem();
		orderItem.orderId = orderId;
		orderItem.productId = productId;
		orderItem.productName = productName;
		orderItem.unitPrice = unitPrice;
		orderItem.quantity = quantity;
		return orderItem;
	}
}
