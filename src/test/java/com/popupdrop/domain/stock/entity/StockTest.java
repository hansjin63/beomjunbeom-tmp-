package com.popupdrop.domain.stock.entity;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import com.popupdrop.global.error.BusinessException;
import com.popupdrop.global.error.ErrorCode;

class StockTest {

	@Test
	@DisplayName("재고를 차감하고 남은 수량까지 모두 구매할 수 있다")
	void decreasesToZero() {
		Stock stock = Stock.create(1L, 10);
		stock.decrease(2);
		assertThat(stock.getQuantity()).isEqualTo(8);
		stock.decrease(8);
		assertThat(stock.getQuantity()).isZero();
	}

	@ParameterizedTest
	@ValueSource(ints = {0, -1})
	@DisplayName("0 이하의 수량은 거절하고 재고를 유지한다")
	void rejectsInvalidAmount(int amount) {
		Stock stock = Stock.create(1L, 10);
		assertThatThrownBy(() -> stock.decrease(amount))
			.isInstanceOfSatisfying(BusinessException.class,
				e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.INVALID_INPUT));
		assertThat(stock.getQuantity()).isEqualTo(10);
	}

	@Test
	@DisplayName("요청 수량이 재고를 초과하면 차감하지 않는다")
	void rejectsInsufficientStock() {
		Stock stock = Stock.create(1L, 1);
		assertThatThrownBy(() -> stock.decrease(2))
			.isInstanceOfSatisfying(BusinessException.class,
				e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.INSUFFICIENT_STOCK));
		assertThat(stock.getQuantity()).isOne();
	}
}
