package com.popupdrop.domain.member.repository;

import static org.assertj.core.api.AssertionsForClassTypes.*;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.transaction.annotation.Transactional;

import com.popupdrop.domain.member.entity.Member;
import com.popupdrop.domain.member.entity.MemberRole;

import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;

@SpringBootTest
@Transactional
public class MemberRepositoryTest {

	@Autowired
	private MemberRepository memberRepository;

	@PersistenceContext
	private EntityManager entityManager;

	@Test
	@DisplayName("이미 등록된 이메일로 회원을 저장하면 실패한다")
	void saveFailsWhenEmailsDuplicated() {

		Member first = Member.createCustomer("홍길동", "test@example.com", "hong", "hong-hash",
			null, null, null);

		memberRepository.saveAndFlush(first);

		Member second = Member.createCustomer("장산범", "test@example.com", "jang", "jang-hash",
			null, null, null);

		assertThatThrownBy(() -> memberRepository.saveAndFlush(second))
			.isInstanceOf(DataIntegrityViolationException.class);
	}

	@Test
	@DisplayName("이미 등록된 아이디로 회원을 저장하면 실패한다")
	void saveFailsWhenIdNameDuplicated() {
		Member first = Member.createCustomer("홍길동", "hong@example.com", "good", "hong-hash",
			null, null, null);

		memberRepository.saveAndFlush(first);

		Member second = Member.createCustomer("장산범", "jang@example.com", "good", "jang-hash",
			null, null, null);

		assertThatThrownBy(() -> memberRepository.saveAndFlush(second))
			.isInstanceOf(DataIntegrityViolationException.class);
	}

	@Test
	@DisplayName("회원 저장 시 ID와 생성 및 수정 시간이 기록된다")
	void saveMemberTest() {
		Member member = Member.createCustomer("홍길동", "hong@example.com", "good", "hong-hash",
			null, null, null);

		Member saved = memberRepository.saveAndFlush(member);

		entityManager.clear();

		Member found = memberRepository.findById(saved.getId()).orElseThrow();

		assertThat(found.getId()).isNotNull();
		assertThat(found.getCreatedDate()).isNotNull();
		assertThat(found.getUpdatedDate()).isNotNull();
		assertThat(found.getCreatedDate()).isEqualTo(found.getUpdatedDate());
		assertThat(found.getName()).isEqualTo("홍길동");
		assertThat(found.getRole()).isEqualTo(MemberRole.CUSTOMER);
	}
}
