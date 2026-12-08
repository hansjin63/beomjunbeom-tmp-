package com.popupdrop.domain.member.repository;

import static org.assertj.core.api.AssertionsForClassTypes.*;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.test.context.ActiveProfiles;

import com.popupdrop.domain.member.entity.Member;

@DataJpaTest
@ActiveProfiles("test")
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
public class MemberRepositoryTest {

	@Autowired
	private MemberRepository memberRepository;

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

}
