package com.popupdrop.domain.stock.entity;

import com.popupdrop.global.entity.BaseTimeEntity;
import com.popupdrop.global.error.BusinessException;
import com.popupdrop.global.error.ErrorCode;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Getter
@Entity
@Table(name = "stock")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Stock extends BaseTimeEntity {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	// TODO(#29): 상품 테이블에 DB 외래 키를 연결한다.
	@Column(name = "product_id", nullable = false, unique = true)
	private Long productId;

	@Column(name = "quantity", nullable = false)
	private int quantity;

	public static Stock create(Long productId, int quantity) {
		if (productId == null || productId <= 0 || quantity < 0) {
			throw new BusinessException(ErrorCode.INVALID_INPUT);
		}

		Stock stock = new Stock();
		stock.productId = productId;
		stock.quantity = quantity;
		return stock;
	}

	public void decrease(int amount) {
		if (amount <= 0) {
			throw new BusinessException(ErrorCode.INVALID_INPUT);
		}
		if (quantity < amount) {
			throw new BusinessException(ErrorCode.INSUFFICIENT_STOCK);
		}
		quantity -= amount;
	}
}
