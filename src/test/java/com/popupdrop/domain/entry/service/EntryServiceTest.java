package com.popupdrop.domain.entry.service;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

import java.time.Clock;
import java.time.LocalDateTime;
import java.time.ZoneOffset;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.annotation.Transactional;

import com.popupdrop.domain.entry.dto.EntryStatusResponse;
import com.popupdrop.domain.entry.entity.EntryStatus;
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
	private Long popupId = 1L;

	@MockitoBean
	private Clock clock;

	private void setClock(LocalDateTime dateTime) {
		when(clock.instant()).thenReturn(dateTime.toInstant(ZoneOffset.UTC));
		when(clock.getZone()).thenReturn(ZoneOffset.UTC);
	}

	@Test
	@DisplayName("만료된 입장권 검증시 TICKET_EXPIRED 예외가 발생한다")
	void validateFailsWhenExpired() {
		LocalDateTime start = LocalDateTime.of(2026, 12, 13, 10, 0);
		setClock(start);
		entryService.enterQueue(popupId, 100L);

		setClock(start.plusMinutes(10));

		assertThatThrownBy(() -> entryService.validateActive(popupId, 100L))
			.isInstanceOfSatisfying(BusinessException.class,
				e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.TICKET_EXPIRED));
	}

	@Test
	@DisplayName("입장 가능시 즉시 입장")
	void enterQueueWhenPossible() {
		LocalDateTime start = LocalDateTime.of(2026, 12, 13, 10, 0);
		setClock(start);
		EntryStatusResponse entryStatusResponse = entryService.enterQueue(popupId, 100L);

		assertThat(entryStatusResponse.status()).isEqualTo(EntryStatus.ACTIVE.name());
		assertThat(entryStatusResponse.number()).isEqualTo(1L);
		assertThat(entryStatusResponse.peopleAhead()).isEqualTo(0L);
		assertThat(entryStatusResponse.expiresAt()).isEqualTo(start.plusMinutes(activeDurationMinutes));
	}
}