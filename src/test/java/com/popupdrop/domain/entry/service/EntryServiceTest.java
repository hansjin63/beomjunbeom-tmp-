package com.popupdrop.domain.entry.service;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

import java.time.Clock;
import java.time.LocalDateTime;
import java.time.ZoneOffset;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.annotation.Transactional;

import com.popupdrop.domain.entry.dto.EntryStatusResponse;
import com.popupdrop.domain.entry.entity.EntryStatus;
import com.popupdrop.domain.popup.entity.Popup;
import com.popupdrop.domain.popup.repository.PopupRepository;
import com.popupdrop.global.error.BusinessException;
import com.popupdrop.global.error.ErrorCode;

@SpringBootTest(properties = {
	"popupdrop.entry.max-capacity=2",
	"popupdrop.entry.active-duration-minutes=10"
})

@Transactional
class EntryServiceTest {

	@Value("${popupdrop.entry.active-duration-minutes}")
	private long activeDurationMinutes;

	@Autowired
	private EntryService entryService;

	@Autowired
	private PopupRepository popupRepository;

	private Long popupId;

	@MockitoBean
	private Clock clock;

	private final LocalDateTime start = LocalDateTime.of(2026, 12, 13, 10, 0);

	private void setClock(LocalDateTime dateTime) {
		when(clock.instant()).thenReturn(dateTime.toInstant(ZoneOffset.UTC));
		when(clock.getZone()).thenReturn(ZoneOffset.UTC);
	}

	private void assertValidateFails(Long userId, ErrorCode expected) {
		assertThatThrownBy(() -> entryService.validateActive(popupId, userId))
			.isInstanceOfSatisfying(BusinessException.class,
				e -> assertThat(e.getErrorCode()).isEqualTo(expected));
	}

	@BeforeEach
	void setup() {
		setClock(start);
		Popup popup = Popup.create("임시팝업", start, start.plusHours(1));
		Popup savedPopup = popupRepository.save(popup);
		popupId = savedPopup.getId();
	}

	@Test
	@DisplayName("만료된 입장권 검증시 TICKET_EXPIRED 예외가 발생한다")
	void validateFailsWhenExpired() {
		entryService.enterQueue(popupId, 100L);

		setClock(start.plusMinutes(activeDurationMinutes));

		assertValidateFails(100L, ErrorCode.TICKET_EXPIRED);
	}

	@Test
	@DisplayName("입장 가능시 즉시 입장")
	void enterWhenPossible() {
		EntryStatusResponse entryStatusResponse = entryService.enterQueue(popupId, 100L);

		assertThat(entryStatusResponse.status()).isEqualTo(EntryStatus.ACTIVE.name());
		assertThat(entryStatusResponse.number()).isEqualTo(1L);
		assertThat(entryStatusResponse.peopleAhead()).isEqualTo(0L);
		assertThat(entryStatusResponse.expiresAt()).isEqualTo(start.plusMinutes(activeDurationMinutes));
	}

	@Test
	@DisplayName("입장 불가시 입장대기및 대기인원반환")
	void enterQueueWhenFull() {
		entryService.enterQueue(popupId, 101L);
		entryService.enterQueue(popupId, 102L);
		EntryStatusResponse entryStatusResponse3 = entryService.enterQueue(popupId, 103L);
		EntryStatusResponse entryStatusResponse4 = entryService.enterQueue(popupId, 104L);

		assertThat(entryStatusResponse3.status()).isEqualTo(EntryStatus.WAITING.name());
		assertThat(entryStatusResponse4.status()).isEqualTo(EntryStatus.WAITING.name());

		assertThat(entryStatusResponse3.peopleAhead()).isEqualTo(0L);
		assertThat(entryStatusResponse4.peopleAhead()).isEqualTo(1L);

		assertThat(entryStatusResponse3.expiresAt()).isNull();
		assertThat(entryStatusResponse4.expiresAt()).isNull();
	}

	@Test
	@DisplayName("중복 대기 등록시 기존 티켓 반환")
	void returnTicketIfPresent() {
		EntryStatusResponse entryStatusResponse1 = entryService.enterQueue(popupId, 100L);
		EntryStatusResponse entryStatusResponse2 = entryService.enterQueue(popupId, 100L);

		assertThat(entryStatusResponse1).isEqualTo(entryStatusResponse2);
	}

	@Test
	@DisplayName("만료시간이후 티켓자동 만료 및 대기인원 입장")
	void activeToExpireAndWaitingToActive() {
		entryService.enterQueue(popupId, 101L);
		entryService.enterQueue(popupId, 102L);
		entryService.enterQueue(popupId, 103L);

		setClock(start.plusMinutes(activeDurationMinutes));
		EntryStatusResponse entryStatusResponse1 = entryService.getQueueStatus(popupId, 101L);
		EntryStatusResponse entryStatusResponse3 = entryService.getQueueStatus(popupId, 103L);

		assertThat(entryStatusResponse3.status()).isEqualTo(EntryStatus.ACTIVE.name());
		assertThat(entryStatusResponse3.expiresAt()).isEqualTo(start.plusMinutes(activeDurationMinutes * 2));
		assertThat(entryStatusResponse1.status()).isEqualTo(EntryStatus.EXPIRED.name());
	}

	@Test
	@DisplayName("validateActive 검증")
	void validateActiveTest() {
		assertThatThrownBy(() -> entryService.validateActive(popupId, 100L))
			.isInstanceOfSatisfying(BusinessException.class,
				e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.TICKET_NOT_FOUND));

		entryService.enterQueue(popupId, 101L);
		entryService.enterQueue(popupId, 102L);
		entryService.enterQueue(popupId, 103L);

		assertThatCode(() -> entryService.validateActive(popupId, 101L)).doesNotThrowAnyException();
		assertValidateFails(103L, ErrorCode.TICKET_NOT_ACTIVE);

		setClock(start.plusMinutes(activeDurationMinutes));
		entryService.getQueueStatus(popupId, 103L);
		assertThatCode(() -> entryService.validateActive(popupId, 103L)).doesNotThrowAnyException();
		assertValidateFails(101L, ErrorCode.TICKET_EXPIRED);
	}

	@Test
	@DisplayName("퇴장후 입장 분리 검증")
	void enterAfterExit() {
		entryService.enterQueue(popupId, 101L);
		entryService.enterQueue(popupId, 102L);
		entryService.enterQueue(popupId, 103L);

		entryService.markExited(popupId, 101L);
		assertValidateFails(101L, ErrorCode.TICKET_NOT_ACTIVE);
		assertValidateFails(103L, ErrorCode.TICKET_NOT_ACTIVE);

		entryService.getQueueStatus(popupId, 103L);
		assertThatCode(() -> entryService.validateActive(popupId, 103L)).doesNotThrowAnyException();
	}

	@Test
	@DisplayName("존재하지 않는 팝업으로 대기 등록·폴링 요청 시 POPUP_NOT_FOUND 예외가 발생한다")
	void throwsPopupNotFoundWhenPopupDoesNotExist() {
		Long missingPopupId = 999_999L;

		assertThatThrownBy(() -> entryService.enterQueue(missingPopupId, 100L))
			.isInstanceOfSatisfying(BusinessException.class,
				e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.POPUP_NOT_FOUND));
		assertThatThrownBy(() -> entryService.getQueueStatus(missingPopupId, 100L))
			.isInstanceOfSatisfying(BusinessException.class,
				e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.POPUP_NOT_FOUND));
	}
}