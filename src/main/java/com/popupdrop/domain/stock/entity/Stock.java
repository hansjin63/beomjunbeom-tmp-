package com.popupdrop.domain.stock.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

// TODO(#12): PR #9 머지 후 BaseTimeEntity를 상속한다.
@Getter
@Entity
@Table(name = "stock")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Stock {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	// TODO(#12): Product 테이블이 추가되면 DB 외래 키를 연결한다.
	@Column(name = "product_id", nullable = false, unique = true)
	private Long productId;

	@Column(name = "quantity", nullable = false)
	private int quantity;
}
