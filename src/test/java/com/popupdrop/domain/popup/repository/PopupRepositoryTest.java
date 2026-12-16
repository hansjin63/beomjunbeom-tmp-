package com.popupdrop.domain.popup.repository;

import static org.assertj.core.api.Assertions.*;

import java.time.LocalDateTime;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

import com.popupdrop.domain.popup.entity.Popup;

import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;

@SpringBootTest
@Transactional
public class PopupRepositoryTest {

	@Autowired
	private PopupRepository popupRepository;

	@PersistenceContext
	private EntityManager entityManager;

	@Test
	@DisplayName("저장한 팝업을 ID로 조회할 수 있다")
	void findsSavedPopupById() {
		LocalDateTime start = LocalDateTime.of(2026, 12, 9, 10, 0);
		LocalDateTime end = start.plusHours(1);

		Popup saved = popupRepository.saveAndFlush(Popup.create("test", start, end));
		entityManager.clear();
		Popup found = popupRepository.findById(saved.getId()).orElseThrow();

		assertThat(found.getName()).isEqualTo("test");
		assertThat(found.getStartDatetime()).isEqualTo(start);
		assertThat(found.getEndDatetime()).isEqualTo(end);
	}
}
