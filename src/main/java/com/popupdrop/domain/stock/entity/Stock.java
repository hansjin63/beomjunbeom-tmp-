package com.popupdrop.domain.stock.entity;

import com.popupdrop.global.entity.BaseTimeEntity;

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

	// TODO(#12): Product 테이블이 추가되면 DB 외래 키를 연결한다.
	@Column(name = "product_id", nullable = false, unique = true)
	private Long productId;

	@Column(name = "quantity", nullable = false)
	private int quantity;
}
