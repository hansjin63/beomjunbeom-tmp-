package com.popupdrop.domain.order.entity;

import java.time.LocalDateTime;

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

// TODO(#12): 팀 합의 후 (user_id, idempotency_key) 복합 고유 제약을 적용한다.
@Getter
@Entity
@Table(name = "orders")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Orders extends BaseTimeEntity {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@Column(name = "idempotency_key", length = 100)
	private String idempotencyKey;

	@Column(name = "ordered_at")
	private LocalDateTime orderedAt;

	@Column(name = "canceled_datetime")
	private LocalDateTime canceledDatetime;

	// TODO(#12): 상태 값이 확정되면 주문 상태 enum과 @Enumerated(EnumType.STRING)을 적용한다.
	@Column(name = "state", length = 20)
	private String state;

	@Column(name = "total_price")
	private int totalPrice;

	@Column(name = "address", length = 255)
	private String address;

	// TODO(#12): Member 테이블이 추가되면 DB 외래 키를 연결한다.
	@Column(name = "user_id")
	private Long userId;
}
