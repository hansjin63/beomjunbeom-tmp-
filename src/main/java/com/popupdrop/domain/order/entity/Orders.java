package com.popupdrop.domain.order.entity;

import java.time.LocalDateTime;

import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import com.popupdrop.global.entity.BaseTimeEntity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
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

	@Column(name = "idempotency_key", length = 100, nullable = false)
	private String idempotencyKey;

	@Column(name = "ordered_at", nullable = false)
	private LocalDateTime orderedAt;

	@Column(name = "canceled_datetime")
	private LocalDateTime canceledDatetime;

	@Enumerated(EnumType.STRING)
	@JdbcTypeCode(SqlTypes.VARCHAR)
	@Column(name = "state", length = 20, nullable = false)
	private OrderState state;

	@Column(name = "total_price", nullable = false)
	private int totalPrice;

	@Column(name = "address", length = 255, nullable = false)
	private String address;

	// TODO(#12): Member 테이블이 추가되면 DB 외래 키를 연결한다.
	@Column(name = "user_id", nullable = false)
	private Long userId;
}
