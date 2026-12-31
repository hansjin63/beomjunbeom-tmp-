package com.popupdrop.domain.entry.service;

import static org.assertj.core.api.Assertions.*;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.stream.LongStream;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;

import com.popupdrop.domain.entry.dto.EntryStatusResponse;
import com.popupdrop.domain.entry.entity.EntryStatus;
import com.popupdrop.domain.entry.entity.EntryTicket;
import com.popupdrop.domain.entry.repository.EntryTicketRepository;
import com.popupdrop.domain.popup.entity.Popup;
import com.popupdrop.domain.popup.repository.PopupRepository;

@SpringBootTest(properties = {
	"popupdrop.entry.max-capacity=2",
	"popupdrop.entry.active-duration-minutes=10"
})

public class EntryServiceConcurrencyTest {

	@Autowired
	private EntryService entryService;

	@Autowired
	private PopupRepository popupRepository;

	@Autowired
	private EntryTicketRepository entryTicketRepository;

	@Autowired
	private Clock clock;

	@Autowired
	private JdbcTemplate jdbcTemplate;

	private Long popupId;

	@BeforeEach
	void setup() {
		LocalDateTime now = LocalDateTime.now(clock);
		Popup popup = Popup.create("동시성 테스트", now, now.plusHours(1));
		Popup savedPopup = popupRepository.save(popup);
		popupId = savedPopup.getId();
	}

	@AfterEach
	void cleanUp() {
		jdbcTemplate.update("DELETE FROM entry_ticket WHERE popup_id = ?", popupId);
		popupRepository.deleteById(popupId);
	}

	@Test
	@DisplayName("정원이 2명인 팝업에 50명이 동시에 요청해도 순번이 정상 발급되며 active는 2명이다")
	void enterQueueConcurrency() throws Exception {
		int threadCount = 50;
		ExecutorService executor = Executors.newFixedThreadPool(threadCount);
		CountDownLatch readyLatch = new CountDownLatch(threadCount);
		CountDownLatch startLatch = new CountDownLatch(1);
		CountDownLatch doneLatch = new CountDownLatch(threadCount);
		List<Long> issuedNumber = Collections.synchronizedList(new ArrayList<>());
		List<Throwable> errors = Collections.synchronizedList(new ArrayList<>());

		try {
			for (int i = 0; i < threadCount; i++) {
				Long userId = 100L + i;
				executor.submit(() -> {
					readyLatch.countDown();
					try {
						startLatch.await();
						EntryStatusResponse result = entryService.enterQueue(popupId, userId);
						issuedNumber.add(result.number());
					} catch (Throwable t) {
						errors.add(t);
					} finally {
						doneLatch.countDown();
					}
				});
			}
			assertThat(readyLatch.await(10, TimeUnit.SECONDS))
				.as("모든 스레드가 시작 준비 상태에 도달해야 한다")
				.isTrue();
			startLatch.countDown(); //동시에 실행
			assertThat(doneLatch.await(30, TimeUnit.SECONDS))
				.as("모든 스레드가 제한 시간 내에 완료되어야 한다")
				.isTrue();
		} finally {
			startLatch.countDown();
			executor.shutdownNow();
		}

		assertThat(errors).isEmpty();
		assertThat(entryTicketRepository.countByPopupIdAndStatus(popupId, EntryStatus.ACTIVE)).isEqualTo(2);
		assertThat(entryTicketRepository.countByPopupIdAndStatus(popupId, EntryStatus.WAITING)).isEqualTo(
			threadCount - 2);
		List<Long> expectedNumbers = LongStream.rangeClosed(1, threadCount).boxed().toList();
		assertThat(issuedNumber).containsExactlyInAnyOrderElementsOf(expectedNumbers);
	}

	@Test
	@DisplayName("퇴장 후 빈자리 1칸에 대기자 10명이 동시에 폴링해도 맨 앞 순번 1명만 ACTIVE로 승격된다")
	void promoteOnlyOneWaitingTicketWhenPollingConcurrentlyAfterExit() throws Exception {
		for (long userId = 101L; userId <= 112L; userId++) {
			entryService.enterQueue(popupId, userId);
		}
		entryService.markExited(popupId, 101L);

		int threadCount = 10;
		ExecutorService executor = Executors.newFixedThreadPool(threadCount);
		CountDownLatch readyLatch = new CountDownLatch(threadCount);
		CountDownLatch startLatch = new CountDownLatch(1);
		CountDownLatch doneLatch = new CountDownLatch(threadCount);
		List<Throwable> errors = Collections.synchronizedList(new ArrayList<>());

		try {
			for (int i = 0; i < threadCount; i++) {
				Long userId = 103L + i;
				executor.submit(() -> {
					readyLatch.countDown();
					try {
						startLatch.await();
						entryService.getQueueStatus(popupId, userId);
					} catch (Throwable t) {
						errors.add(t);
					} finally {
						doneLatch.countDown();
					}
				});
			}
			assertThat(readyLatch.await(10, TimeUnit.SECONDS))
				.as("모든 스레드가 시작 준비 상태에 도달해야 한다")
				.isTrue();
			startLatch.countDown();
			assertThat(doneLatch.await(30, TimeUnit.SECONDS))
				.as("모든 스레드가 제한 시간 내에 완료되어야 한다")
				.isTrue();
		} finally {
			startLatch.countDown();
			executor.shutdownNow();
		}

		assertThat(errors).isEmpty();
		assertThat(entryTicketRepository.countByPopupIdAndStatus(popupId, EntryStatus.ACTIVE)).isEqualTo(2);
		assertThat(entryTicketRepository.countByPopupIdAndStatus(popupId, EntryStatus.WAITING)).isEqualTo(9);

		EntryTicket firstWaiting = entryTicketRepository
			.findTopByPopupIdAndMemberIdOrderByIdDesc(popupId, 103L)
			.orElseThrow();
		EntryTicket secondWaiting = entryTicketRepository
			.findTopByPopupIdAndMemberIdOrderByIdDesc(popupId, 104L)
			.orElseThrow();
		assertThat(firstWaiting.getStatus()).isEqualTo(EntryStatus.ACTIVE);
		assertThat(secondWaiting.getStatus()).isEqualTo(EntryStatus.WAITING);
	}
}
