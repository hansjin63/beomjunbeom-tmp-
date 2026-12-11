package com.popupdropverification.audit;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import java.time.LocalDateTime;
import java.util.Optional;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.boot.persistence.autoconfigure.EntityScan;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.auditing.DateTimeProvider;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import com.popupdrop.PopupdropApplication;
import com.popupdrop.global.config.JpaAuditingConfig;
import com.popupdrop.global.entity.BaseTimeEntity;

import jakarta.persistence.Entity;
import jakarta.persistence.EntityManager;
import jakarta.persistence.Id;
import jakarta.persistence.PersistenceContext;
import jakarta.persistence.Table;

@DataJpaTest(properties = "spring.jpa.hibernate.ddl-auto=none")
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@ContextConfiguration(classes = PopupdropApplication.class)
@EntityScan(basePackageClasses = JpaAuditingIntegrationTest.class)
@Import(JpaAuditingConfig.class)
class JpaAuditingIntegrationTest {

	@PersistenceContext
	private EntityManager entityManager;

	@Autowired
	private JdbcTemplate jdbcTemplate;

	@MockitoBean(name = "auditDateTimeProvider", enforceOverride = true)
	private DateTimeProvider auditDateTimeProvider;

	@BeforeEach
	void createAuditTable() {
		entityManager.createNativeQuery("""
			CREATE TEMPORARY TABLE audit_probe (
				id BIGINT PRIMARY KEY,
				name VARCHAR(100),
				created_date DATETIME NOT NULL,
				updated_date DATETIME NOT NULL
			)
			""").executeUpdate();
	}

	@AfterEach
	void dropAuditTable() {
		entityManager.createNativeQuery("DROP TEMPORARY TABLE IF EXISTS audit_probe").executeUpdate();
	}

	@Test
	@DisplayName("최초 저장 시 생성 시간, 수정 시간을 기록하고, 수정 시 수정 시간만 갱신한다")
	void savesCreationTimeAndOnlyChangesModificationTimeOnUpdate() {
		LocalDateTime firstTime = LocalDateTime.of(2026, 12, 3, 9, 0);
		LocalDateTime secondTime = firstTime.plusMinutes(10);

		when(auditDateTimeProvider.getNow()).thenReturn(Optional.of(firstTime));
		entityManager.persist(new AuditProbe(1L, "before"));
		entityManager.flush();
		entityManager.clear();

		AuditProbe created = entityManager.find(AuditProbe.class, 1L);
		assertEquals(firstTime, created.getCreatedDate());
		assertEquals(firstTime, created.getUpdatedDate());

		when(auditDateTimeProvider.getNow()).thenReturn(Optional.of(secondTime));
		created.name = "after";
		entityManager.flush();
		entityManager.clear();

		AuditProbe updated = entityManager.find(AuditProbe.class, 1L);
		assertEquals("after", updated.name);
		assertEquals(firstTime, updated.getCreatedDate());
		assertEquals(secondTime, updated.getUpdatedDate());
	}

	@Test
	@DisplayName("MySQL은 생성 시간이나 수정 시간이 NULL인 행을 거부한다")
	void rejectsNullAuditTimestamps() {
		LocalDateTime timestamp = LocalDateTime.of(2026, 12, 3, 9, 0);
		String insert = "INSERT INTO audit_probe (id, created_date, updated_date) VALUES (?, ?, ?)";

		assertThrows(DataIntegrityViolationException.class, () -> jdbcTemplate.update(insert, 1L, null, timestamp));
		assertThrows(DataIntegrityViolationException.class, () -> jdbcTemplate.update(insert, 2L, timestamp, null));
	}

	@Entity
	@Table(name = "audit_probe")
	public static class AuditProbe extends BaseTimeEntity {

		@Id
		private Long id;

		private String name;

		protected AuditProbe() {
		}

		AuditProbe(Long id, String name) {
			this.id = id;
			this.name = name;
		}
	}
}
