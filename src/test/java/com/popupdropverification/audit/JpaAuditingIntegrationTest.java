package com.popupdropverification.audit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import java.io.StringWriter;
import java.time.LocalDateTime;
import java.util.Optional;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.hibernate.autoconfigure.HibernatePropertiesCustomizer;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.boot.persistence.autoconfigure.EntityScan;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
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

@DataJpaTest(properties = {"spring.jpa.hibernate.ddl-auto=none", "spring.data.jpa.repositories.enabled=false}")
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@ContextConfiguration(classes = PopupdropApplication.class)
@EntityScan(basePackageClasses = JpaAuditingIntegrationTest.class)
@Import({JpaAuditingConfig.class, JpaAuditingIntegrationTest.AuditDdlConfiguration.class})
class JpaAuditingIntegrationTest {

	@PersistenceContext
	private EntityManager entityManager;

	@Autowired
	private JdbcTemplate jdbcTemplate;

	@Autowired
	private StringWriter generatedAuditDdl;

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

	@Test
	@DisplayName("감사 엔티티 매핑으로 생성한 DDL에 두 시각의 NOT NULL 제약이 포함된다")
	void generatesNotNullAuditTimestampColumns() {
		assertThat(generatedAuditDdl.toString())
			.contains("created_date datetime(6) not null", "updated_date datetime(6) not null");
	}

	@TestConfiguration(proxyBeanMethods = false)
	static class AuditDdlConfiguration {

		@Bean
		StringWriter generatedAuditDdl() {
			return new StringWriter();
		}

		@Bean
		HibernatePropertiesCustomizer captureAuditDdl(StringWriter generatedAuditDdl) {
			return properties -> {
				properties.put("jakarta.persistence.schema-generation.database.action", "none");
				properties.put("jakarta.persistence.schema-generation.scripts.action", "create");
				properties.put("jakarta.persistence.schema-generation.scripts.create-target", generatedAuditDdl);
			};
		}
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
