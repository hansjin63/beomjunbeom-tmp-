package com.popupdrop.domain.order.entity;

import java.time.LocalDateTime;

import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import com.popupdrop.global.entity.BaseTimeEntity;
import com.popupdrop.global.error.BusinessException;
import com.popupdrop.global.error.ErrorCode;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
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
@Table(name = "orders", uniqueConstraints = {
	@UniqueConstraint(name = "uk_orders_member_id_idempotency_key", columnNames = {"member_id", "idempotency_key"})
})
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

	// TODO(#29): 회원 테이블에 DB 외래 키를 연결한다.
	@Column(name = "member_id", nullable = false)
	private Long memberId;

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

	public static Orders create(Long memberId, String idempotencyKey, int totalPrice, String address,
		LocalDateTime orderedAt) {
		checkValid(memberId);
		checkValid(idempotencyKey);
		checkValid(totalPrice);
		checkValid(address);
		if (idempotencyKey.length() > 100 || address.length() > 255 || orderedAt == null) {
			throw new BusinessException(ErrorCode.INVALID_INPUT);
		}
		Orders orders = new Orders();
		orders.memberId = memberId;
		orders.idempotencyKey = idempotencyKey;
		orders.totalPrice = totalPrice;
		orders.address = address;
		orders.orderedAt = orderedAt;
		orders.state = OrderState.CONFIRMED;
		orders.canceledDatetime = null;
		return orders;
	}
}
