package com.popupdrop.domain.entry.repository;

import static org.assertj.core.api.Assertions.*;

import java.time.LocalDateTime;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

import com.popupdrop.domain.entry.entity.EntryStatus;
import com.popupdrop.domain.entry.entity.EntryTicket;

@SpringBootTest
@Transactional
public class EntryTicketRepositoryTest {

	@Autowired
	private EntryTicketRepository repository;
	private LocalDateTime now;
	private EntryTicket saved;

	//given: 테스트 객체 만들기
	@BeforeEach
	void setUp() {
		//when: Mysql에 저장하고, 자동 생성된 id로 다시 조회한다
		this.now = LocalDateTime.of(2026, 12, 9, 10, 0);
		EntryTicket ticket = new EntryTicket(1L, 2L, 3L, now);
		this.saved = repository.save(ticket);
	}

	@Test
	@DisplayName("대기표를 저장하고 조회할 수 있다")
	void saveAndFind() {

		EntryTicket found = repository.findById(saved.getId()).orElseThrow();

		//then: 조회된 값이 기대값과 같은지 검증
		assertThat(found.getId()).isNotNull();
		assertThat(found.getPopupId()).isEqualTo(1L);
		assertThat(found.getMemberId()).isEqualTo(2L);
		assertThat(found.getNumber()).isEqualTo(3L);
		assertThat(found.getCreatedAt()).isEqualTo(now);
		assertThat(found.getEnteredAt()).isNull();
		assertThat(found.getExpiresAt()).isNull();
		assertThat(found.getStatus()).isEqualTo(EntryStatus.WAITING);
		assertThatThrownBy(found::exit).isInstanceOf(IllegalStateException.class);
		assertThatThrownBy(found::expire).isInstanceOf(IllegalStateException.class);
	}

	@Test
	@DisplayName("입장후 상태가 올바르게 변경된다")
	void enterAndCheckExpired() {
		EntryTicket found = repository.findById(saved.getId()).orElseThrow();
		found.enter(now, now.plusHours(1));
		assertThat(found.getStatus()).isEqualTo(EntryStatus.ACTIVE);
		assertThat(found.isExpired(now)).isFalse();
		assertThat(found.isExpired(now.plusHours(1))).isTrue();
		assertThat(found.isExpired(now.plusHours(2))).isTrue();
	}

	@Test
	@DisplayName("완료 함수가 제대로 동작한다")
	void finishStatus() {
		EntryTicket found = repository.findById(saved.getId()).orElseThrow();
		found.enter(now, now.plusHours(1));
		found.finish();
		assertThat(found.getStatus()).isEqualTo(EntryStatus.CLOSED);
		assertThatThrownBy(found::exit).isInstanceOf(IllegalStateException.class);
		assertThatThrownBy(found::expire).isInstanceOf(IllegalStateException.class);
	}

	@Test
	@DisplayName("퇴장 함수가 제대로 동작한다")
	void exitToFinish() {
		EntryTicket found = repository.findById(saved.getId()).orElseThrow();
		found.enter(now, now.plusHours(1));
		found.exit();
		assertThat(found.getStatus()).isEqualTo(EntryStatus.EXITED);
		found.finish();
		assertThat(found.getStatus()).isEqualTo(EntryStatus.EXITED);
		assertThatThrownBy(found::exit).isInstanceOf(IllegalStateException.class);
		assertThatThrownBy(found::expire).isInstanceOf(IllegalStateException.class);
	}

	@Test
	@DisplayName("만료 함수가 제대로 동작한다")
	void expireToFinish() {
		EntryTicket found = repository.findById(saved.getId()).orElseThrow();
		found.enter(now, now.plusHours(1));
		found.expire();
		assertThat(found.getStatus()).isEqualTo(EntryStatus.EXPIRED);
		found.finish();
		assertThat(found.getStatus()).isEqualTo(EntryStatus.EXPIRED);
		assertThatThrownBy(found::exit).isInstanceOf(IllegalStateException.class);
		assertThatThrownBy(found::expire).isInstanceOf(IllegalStateException.class);
	}

}
