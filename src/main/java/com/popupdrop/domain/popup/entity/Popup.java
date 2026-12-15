package com.popupdrop.domain.popup.entity;

import java.time.Clock;
import java.time.LocalDateTime;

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

@Entity
@Table(name = "popup")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Popup extends BaseTimeEntity {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@Column(nullable = false, length = 100)
	private String name;

	@Column(nullable = false)
	private LocalDateTime startDatetime;

	@Column(nullable = false)
	private LocalDateTime endDatetime;

	public static Popup create(String name, LocalDateTime startDatetime, LocalDateTime endDatetime) {
		if (startDatetime == null || endDatetime == null ||
			!startDatetime.isBefore(endDatetime)) {
			throw new BusinessException(ErrorCode.INVALID_INPUT, "팝업 시작 시각과 종료 시각은 필수이며 팝업 종료 시각은 시작 시각보다 늦어야 합니다.");
		}
		if (name == null || name.isBlank()) {
			throw new BusinessException(ErrorCode.INVALID_INPUT, "팝업 이름은 필수입니다.");
		}
		if (name.length() > 100) {
			throw new BusinessException(ErrorCode.INVALID_INPUT, "팝업 이름은 100자 이하여야 합니다.");
		}
		Popup popup = new Popup();
		popup.name = name;
		popup.startDatetime = startDatetime;
		popup.endDatetime = endDatetime;
		return popup;
	}

	public boolean isOpen(Clock clock) {
		LocalDateTime now = LocalDateTime.now(clock);
		return !now.isBefore(startDatetime) && now.isBefore(endDatetime);
	}
}
