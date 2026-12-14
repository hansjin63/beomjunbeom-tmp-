package com.popupdrop.domain.popup.entity;

import static org.assertj.core.api.Assertions.*;

import java.time.Clock;
import java.time.Duration;
import java.time.LocalDateTime;
import java.time.ZoneOffset;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.popupdrop.global.error.BusinessException;
import com.popupdrop.global.error.ErrorCode;

public class PopupTest {

	@Test
	@DisplayName("시작 시각이 종료 시각보다 빠르면 팝업이 생성된다")
	void createPopupWhenStartIsBeforeEnd() {
		LocalDateTime start = LocalDateTime.of(2026, 12, 9, 10, 0);
		LocalDateTime end = start.plusHours(1);

		Popup popup = Popup.create("test", start, end);

		assertThat(popup.getName()).isEqualTo("test");
		assertThat(popup.getStartDatetime()).isEqualTo(start);
		assertThat(popup.getEndDatetime()).isEqualTo(end);
	}

	@Test
	@DisplayName("시작 시각과 종료 시각이 같으면 팝업이 생성되지 않는다")
	void createFailsWhenStartEqualsEnd() {
		LocalDateTime start = LocalDateTime.of(2026, 12, 9, 10, 0);

		assertThatThrownBy(() -> Popup.create("test", start, start))
			.isInstanceOfSatisfying(BusinessException.class, e ->
				assertThat(e.getErrorCode()).isEqualTo(ErrorCode.INVALID_INPUT));
	}

	@Test
	@DisplayName("시작 시각이 종료 시각보다 늦으면 팝업이 생성되지 않는다")
	void createFailsWhenStartIsAfterEnd() {
		LocalDateTime start = LocalDateTime.of(2026, 12, 9, 10, 0);
		LocalDateTime end = start.minusHours(1);

		assertThatThrownBy(() -> Popup.create("test", start, end))
			.isInstanceOfSatisfying(BusinessException.class, e ->
				assertThat(e.getErrorCode()).isEqualTo(ErrorCode.INVALID_INPUT));
	}

	@Test
	@DisplayName("시작 시각이나 종료 시각이 누락되면 팝업이 생성되지 않는다")
	void createFailsWhenStartOrEndIsNull() {
		LocalDateTime start = LocalDateTime.of(2026, 12, 9, 10, 0);
		LocalDateTime end = start.plusHours(1);

		assertThatThrownBy(() -> Popup.create("test", null, end))
			.isInstanceOfSatisfying(BusinessException.class, e ->
				assertThat(e.getErrorCode()).isEqualTo(ErrorCode.INVALID_INPUT));
		assertThatThrownBy(() -> Popup.create("test", start, null))
			.isInstanceOfSatisfying(BusinessException.class, e ->
				assertThat(e.getErrorCode()).isEqualTo(ErrorCode.INVALID_INPUT));
	}

	@Test
	@DisplayName("팝업 이름이 누락되거나 공백이면 생성되지 않는다.")
	void createFailsWhenNameIsBlank() {
		LocalDateTime start = LocalDateTime.of(2026, 12, 9, 10, 0);
		LocalDateTime end = start.plusHours(1);

		assertThatThrownBy(() -> Popup.create(null, start, end))
			.isInstanceOfSatisfying(BusinessException.class, e ->
				assertThat(e.getErrorCode()).isEqualTo(ErrorCode.INVALID_INPUT));
		assertThatThrownBy(() -> Popup.create("", start, end))
			.isInstanceOfSatisfying(BusinessException.class, e ->
				assertThat(e.getErrorCode()).isEqualTo(ErrorCode.INVALID_INPUT));
		assertThatThrownBy(() -> Popup.create("   ", start, end))
			.isInstanceOfSatisfying(BusinessException.class, e ->
				assertThat(e.getErrorCode()).isEqualTo(ErrorCode.INVALID_INPUT));
	}

	@Test
	@DisplayName("팝업 종료 전에는 판매 가능하지만 종료 정각에 판매가 종료된다")
	void closedAtEndTime() {
		LocalDateTime start = LocalDateTime.of(2026, 12, 9, 10, 0);
		LocalDateTime end = start.plusHours(1);
		Popup popup = Popup.create("test", start, end);

		Clock atEnd = Clock.fixed(end.toInstant(ZoneOffset.UTC), ZoneOffset.UTC);
		Clock beforeEnd = Clock.offset(atEnd, Duration.ofSeconds(-1));

		assertThat(popup.isOpen(beforeEnd)).isTrue();
		assertThat(popup.isOpen(atEnd)).isFalse();
	}

	@Test
	@DisplayName("팝업 시작 전에는 판매하지 않다가 정각에 판매가 시작된다")
	void openAtStartTime() {
		LocalDateTime start = LocalDateTime.of(2026, 12, 9, 10, 0);
		LocalDateTime end = start.plusHours(1);
		Popup popup = Popup.create("test", start, end);

		Clock atStart = Clock.fixed(start.toInstant(ZoneOffset.UTC), ZoneOffset.UTC);
		Clock beforeStart = Clock.offset(atStart, Duration.ofSeconds(-1));

		assertThat(popup.isOpen(beforeStart)).isFalse();
		assertThat(popup.isOpen(atStart)).isTrue();
	}

	@Test
	@DisplayName("팝업 이름이 100자이면 정상적으로 생성된다")
	void createPopupWhenNameLengthIs100() {
		LocalDateTime start = LocalDateTime.of(2026, 12, 9, 10, 0);
		LocalDateTime end = start.plusHours(1);
		String name = "가".repeat(100);

		Popup popup = Popup.create(name, start, end);

		assertThat(popup.getName()).isEqualTo(name);
	}

	@Test
	@DisplayName("팝업 이름이 100자를 초과하면 생성되지 않는다")
	void createFailsWhenNameLengthExceeds100() {
		LocalDateTime start = LocalDateTime.of(2026, 12, 9, 10, 0);
		LocalDateTime end = start.plusHours(1);
		String name = "가".repeat(101);

		assertThatThrownBy(() -> Popup.create(name, start, end))
			.isInstanceOfSatisfying(BusinessException.class, e ->
				assertThat(e.getErrorCode()).isEqualTo(ErrorCode.INVALID_INPUT));
	}
}
