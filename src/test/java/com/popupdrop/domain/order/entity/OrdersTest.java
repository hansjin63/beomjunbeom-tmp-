package com.popupdrop.domain.order.entity;

import static org.assertj.core.api.AssertionsForClassTypes.*;

import java.time.LocalDateTime;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;

import com.popupdrop.global.error.BusinessException;
import com.popupdrop.global.error.ErrorCode;

class OrdersTest {

	private LocalDateTime orderAt;

	@BeforeEach
	void setup() {
		orderAt = LocalDateTime.of(2026, 12, 15, 10, 0);
	}

	@Test
	@DisplayName("유효한 값으로 생성하면 그대로 저장된다")
	void createsOrdersWithValidInput() {
		Orders order = Orders.create(1L, "1", 11, "a", orderAt);

		assertThat(order.getMemberId()).isEqualTo(1L);
		assertThat(order.getIdempotencyKey()).isEqualTo("1");
		assertThat(order.getTotalPrice()).isEqualTo(11);
		assertThat(order.getAddress()).isEqualTo("a");
		assertThat(order.getOrderedAt()).isEqualTo(orderAt);
		assertThat(order.getState()).isEqualTo(OrderState.CONFIRMED);
		assertThat(order.getCanceledDatetime()).isNull();
	}

	@Test
	@DisplayName("경계값으로 생성해도 잘 저장된다")
	void createsOrdersWithAllowedBoundaries() {
		String maxKeyLength = "a".repeat(100);
		String maxAddressLength = "a".repeat(255);

		Orders order = Orders.create(1L, maxKeyLength, 0, maxAddressLength, orderAt);

		assertThat(order.getMemberId()).isEqualTo(1L);
		assertThat(order.getIdempotencyKey()).isEqualTo(maxKeyLength);
		assertThat(order.getTotalPrice()).isEqualTo(0);
		assertThat(order.getAddress()).isEqualTo(maxAddressLength);
		assertThat(order.getOrderedAt()).isEqualTo(orderAt);
		assertThat(order.getState()).isEqualTo(OrderState.CONFIRMED);
		assertThat(order.getCanceledDatetime()).isNull();
	}

	@ParameterizedTest
	@NullSource
	@ValueSource(longs = {0L, -1L})
	@DisplayName("회원id가 null이거나 0이하의 값이면 예외가 발생한다")
	void rejectInvalidMemberId(Long invalidMemberId) {
		assertThatThrownBy(() -> Orders.create(invalidMemberId, "1", 11, "a", orderAt))
			.isInstanceOf(BusinessException.class)
			.extracting("errorCode")
			.isEqualTo(ErrorCode.INVALID_INPUT);
	}

	@ParameterizedTest
	@NullSource
	@ValueSource(strings = {"", "  "})
	@DisplayName("idempotencyKey가 null이거나 빈값이면 예외가 발생한다")
	void rejectInvalidIdempotencyKey(String invalidIdempotencyKey) {
		assertThatThrownBy(() -> Orders.create(1L, invalidIdempotencyKey, 11, "a", orderAt))
			.isInstanceOf(BusinessException.class)
			.extracting("errorCode")
			.isEqualTo(ErrorCode.INVALID_INPUT);
	}

	@ParameterizedTest
	@NullSource
	@ValueSource(strings = {"", "  "})
	@DisplayName("address가 null이거나 빈값이면 예외가 발생한다")
	void rejectInvalidAddress(String invalidAddress) {
		assertThatThrownBy(() -> Orders.create(1L, "1", 11, invalidAddress, orderAt))
			.isInstanceOf(BusinessException.class)
			.extracting("errorCode")
			.isEqualTo(ErrorCode.INVALID_INPUT);
	}

	@Test
	@DisplayName("검사하지 않은 나머지 예외값을 검증한다")
	void rejectInvalidInputs() {
		String overKeyLength = "a".repeat(101);
		String overAddressLength = "a".repeat(256);

		assertThatThrownBy(() -> Orders.create(1L, "1", 11, overAddressLength, orderAt))
			.isInstanceOf(BusinessException.class)
			.extracting("errorCode")
			.isEqualTo(ErrorCode.INVALID_INPUT);
		assertThatThrownBy(() -> Orders.create(1L, overKeyLength, 11, "a", orderAt))
			.isInstanceOf(BusinessException.class)
			.extracting("errorCode")
			.isEqualTo(ErrorCode.INVALID_INPUT);
		assertThatThrownBy(() -> Orders.create(1L, "1", -1, "a", orderAt))
			.isInstanceOf(BusinessException.class)
			.extracting("errorCode")
			.isEqualTo(ErrorCode.INVALID_INPUT);
		assertThatThrownBy(() -> Orders.create(1L, "1", 0, "a", null))
			.isInstanceOf(BusinessException.class)
			.extracting("errorCode")
			.isEqualTo(ErrorCode.INVALID_INPUT);
	}

}