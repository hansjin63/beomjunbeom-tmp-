package com.popupdrop.domain.order.entity;

import static org.assertj.core.api.Assertions.*;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;

import com.popupdrop.global.error.BusinessException;
import com.popupdrop.global.error.ErrorCode;

class OrderItemTest {

	@Test
	@DisplayName("유효한 값으로 생성하면 그대로 저장된다")
	void createsOrderItemWithValidInput() {
		OrderItem orderItem = OrderItem.create(1L, 2L, "a", 1, 2);

		assertThat(orderItem.getOrderId()).isEqualTo(1L);
		assertThat(orderItem.getProductId()).isEqualTo(2L);
		assertThat(orderItem.getProductName()).isEqualTo("a");
		assertThat(orderItem.getUnitPrice()).isEqualTo(1);
		assertThat(orderItem.getQuantity()).isEqualTo(2);
	}

	@Test
	@DisplayName("경계값으로 생성해도 그대로 저장된다")
	void createsOrderItemWithAllowedBoundaries() {
		String maxNameLength = "a".repeat(100);
		OrderItem orderItem = OrderItem.create(1L, 2L, maxNameLength, 0, 1);

		assertThat(orderItem.getOrderId()).isEqualTo(1L);
		assertThat(orderItem.getProductId()).isEqualTo(2L);
		assertThat(orderItem.getProductName()).isEqualTo(maxNameLength);
		assertThat(orderItem.getUnitPrice()).isEqualTo(0);
		assertThat(orderItem.getQuantity()).isEqualTo(1);
	}

	@Test
	@DisplayName("유효한 값은 공백을 제거하지 않고 그대로 저장된다")
	void createsOrderItemWithAllowedBlank() {
		OrderItem orderItem = OrderItem.create(1L, 2L, " 치이카와 키링 ", 0, 1);

		assertThat(orderItem.getOrderId()).isEqualTo(1L);
		assertThat(orderItem.getProductId()).isEqualTo(2L);
		assertThat(orderItem.getProductName()).isEqualTo(" 치이카와 키링 ");
		assertThat(orderItem.getUnitPrice()).isEqualTo(0);
		assertThat(orderItem.getQuantity()).isEqualTo(1);
	}

	@ParameterizedTest
	@NullSource
	@ValueSource(longs = {0L, -1L})
	@DisplayName("오더id가 null이거나 0이하의 값이면 예외가 발생한다")
	void rejectInvalidOrderId(Long invalidOrderId) {
		assertThatThrownBy(() -> OrderItem.create(invalidOrderId, 2L, "a", 1, 2))
			.isInstanceOf(BusinessException.class)
			.extracting("errorCode")
			.isEqualTo(ErrorCode.INVALID_INPUT);
	}

	@ParameterizedTest
	@NullSource
	@ValueSource(longs = {0L, -1L})
	@DisplayName("제품id가 null이거나 0이하의 값이면 예외가 발생한다")
	void rejectInvalidProductId(Long invalidProductId) {
		assertThatThrownBy(() -> OrderItem.create(1L, invalidProductId, "a", 1, 2))
			.isInstanceOf(BusinessException.class)
			.extracting("errorCode")
			.isEqualTo(ErrorCode.INVALID_INPUT);
	}

	@ParameterizedTest
	@NullSource
	@ValueSource(strings = {"", "  "})
	@DisplayName("제품 이름이 null이거나 빈값이면 예외가 발생한다")
	void rejectInvalidProductName(String invalidProductName) {
		assertThatThrownBy(() -> OrderItem.create(1L, 2L, invalidProductName, 1, 2))
			.isInstanceOf(BusinessException.class)
			.extracting("errorCode")
			.isEqualTo(ErrorCode.INVALID_INPUT);
	}

	@ParameterizedTest
	@ValueSource(ints = {0, -1})
	@DisplayName("제품수량이 0이하이면 예외가 발생한다")
	void rejectInvalidQuantity(int invalidQuantity) {
		assertThatThrownBy(() -> OrderItem.create(1L, 2L, "a", 1, invalidQuantity))
			.isInstanceOf(BusinessException.class)
			.extracting("errorCode")
			.isEqualTo(ErrorCode.INVALID_INPUT);
	}

	@Test
	@DisplayName("검사하지 않은 나머지 예외값을 검증한다")
	void rejectInvalidInputs() {
		String overNameLength = "a".repeat(101);

		assertThatThrownBy(() -> OrderItem.create(1L, 2L, overNameLength, 1, 2))
			.isInstanceOf(BusinessException.class)
			.extracting("errorCode")
			.isEqualTo(ErrorCode.INVALID_INPUT);
		assertThatThrownBy(() -> OrderItem.create(1L, 2L, "a", -1, 2))
			.isInstanceOf(BusinessException.class)
			.extracting("errorCode")
			.isEqualTo(ErrorCode.INVALID_INPUT);
	}

}