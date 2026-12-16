package com.popupdrop.domain.member.service;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.password.PasswordEncoder;

import com.popupdrop.domain.member.dto.LoginRequest;
import com.popupdrop.domain.member.entity.Member;
import com.popupdrop.domain.member.repository.MemberRepository;
import com.popupdrop.global.error.BusinessException;
import com.popupdrop.global.error.ErrorCode;

class AuthServiceTest {

	private AuthService authService;
	private MemberRepository memberRepository;
	private PasswordEncoder passwordEncoder;

	@BeforeEach
	void setUp() {
		memberRepository = mock(MemberRepository.class);
		passwordEncoder = mock(PasswordEncoder.class);
		authService = new AuthService(memberRepository, passwordEncoder);
	}

	@Test
	@DisplayName("아이디와 비밀번호가 일치하면 회원 ID를 반환한다")
	void loginReturnsMemberIdWhenCredentialsMatch() {
		// given
		LoginRequest request = new LoginRequest("hong", "1234");

		Member member = mock(Member.class);
		when(member.getId()).thenReturn(12L);
		when(member.getPasswordHash()).thenReturn("encoded-password");

		when(memberRepository.findByIdName(request.idName()))
			.thenReturn(Optional.of(member));
		when(passwordEncoder.matches(request.password(), "encoded-password"))
			.thenReturn(true);

		// when
		Long memberId = authService.login(request);

		// then
		assertThat(memberId).isEqualTo(12L);
	}

	@Test
	@DisplayName("존재하지 않는 아이디로 로그인하면 실패한다")
	void loginFailsWhenMemberNotFound() {
		// given
		LoginRequest request = new LoginRequest("unknown", "1234");

		when(memberRepository.findByIdName(request.idName()))
			.thenReturn(Optional.empty());

		// when, then
		assertThatThrownBy(() -> authService.login(request))
			.isInstanceOfSatisfying(BusinessException.class, e ->
				assertThat(e.getErrorCode()).isEqualTo(ErrorCode.UNAUTHORIZED));

		verifyNoInteractions(passwordEncoder);
	}

	@Test
	@DisplayName("비밀번호가 일치하지 않으면 로그인에 실패한다")
	void loginFailsWhenPasswordDoesNotMatch() {
		// given
		LoginRequest request = new LoginRequest("hong", "wrong-password");

		Member member = mock(Member.class);
		when(member.getPasswordHash()).thenReturn("encoded-password");

		when(memberRepository.findByIdName(request.idName()))
			.thenReturn(Optional.of(member));
		when(passwordEncoder.matches(request.password(), "encoded-password"))
			.thenReturn(false);

		// when, then
		assertThatThrownBy(() -> authService.login(request))
			.isInstanceOfSatisfying(BusinessException.class, e ->
				assertThat(e.getErrorCode()).isEqualTo(ErrorCode.UNAUTHORIZED));

		verify(passwordEncoder).matches(request.password(), "encoded-password");
	}
}