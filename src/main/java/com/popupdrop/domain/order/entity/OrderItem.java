package com.popupdrop.domain.order.entity;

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

	// TODO(#12): Product 테이블이 추가되면 DB 외래 키를 연결한다.
	@Column(name = "product_id", nullable = false)
	private Long productId;
}
