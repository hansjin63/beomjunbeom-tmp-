package com.popupdrop.domain.member.entity;

import static org.assertj.core.api.Assertions.*;

import java.time.LocalDate;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

public class MemberTest {

	@Test
	@DisplayName("입력한 정보로 회원을 생성한다")
	void createCustomerTest() {

		String name = "홍길동";
		String email = "test@example.com";
		String idName = "hong";
		String passwordHash = "test-hash";
		LocalDate birthDate = LocalDate.of(2000, 1, 1);
		String phoneNumber = "0102345678";
		String address = "서울시";

		Member member = Member.createCustomer(name, email, idName, passwordHash,
			birthDate, phoneNumber, address);

		assertThat(member.getName()).isEqualTo(name);
		assertThat(member.getEmail()).isEqualTo(email);
		assertThat(member.getIdName()).isEqualTo(idName);
		assertThat(member.getPasswordHash()).isEqualTo(passwordHash);
		assertThat(member.getBirthDate()).isEqualTo(birthDate);
		assertThat(member.getPhoneNumber()).isEqualTo(phoneNumber);
		assertThat(member.getAddress()).isEqualTo(address);
	}

	@Test
	@DisplayName("회원 생성 시 기본 권한은 CUSTOMER이다")
	void defaultRoleTest() {

		Member member = Member.createCustomer("홍길동", "test@example.com", "hong", "test-hash",
			null, null, null);

		assertThat(member.getRole()).isEqualTo(MemberRole.CUSTOMER);
	}

	@Test
	@DisplayName("관리자 회원 생성 시 기본 권한은 ADMIN이다")
	void createAdminTest() {
		Member member = Member.createAdmin("관리자", "admin@example.com", "admin", "admin-hash");

		assertThat(member.getRole()).isEqualTo(MemberRole.ADMIN);
	}

	@Test
	@DisplayName("회원 생성 직후 ID는 null이다")
	void idBeforeSaveTest() {

		Member member = Member.createCustomer("홍길동", "hong@example.com", "hong", "hongPass",
			null, null, null);

		assertThat(member.getId()).isNull();
	}

	@Test
	@DisplayName("생년월일, 전화번호, 주소는 입력값이 없으면 null이다")
	void optionalFieldsTest() {

		Member member = Member.createCustomer("홍길동", "hong@example.com", "hong", "hongPass",
			null, null, null);

		assertThat(member.getBirthDate()).isNull();
		assertThat(member.getPhoneNumber()).isNull();
		assertThat(member.getAddress()).isNull();
	}
}
