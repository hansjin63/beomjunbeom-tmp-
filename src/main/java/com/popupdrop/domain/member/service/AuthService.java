package com.popupdrop.domain.member.service;

import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.popupdrop.domain.member.dto.LoginRequest;
import com.popupdrop.domain.member.entity.Member;
import com.popupdrop.domain.member.repository.MemberRepository;
import com.popupdrop.global.error.BusinessException;
import com.popupdrop.global.error.ErrorCode;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class AuthService {

	private final MemberRepository memberRepository;
	private final PasswordEncoder passwordEncoder;
	private static final String LOGIN_FAILED_MESSAGE = "아이디 또는 비밀번호가 올바르지 않습니다.";

	@Transactional(readOnly = true)
	public Long login(LoginRequest request){
		Member member = memberRepository.findByIdName(request.idName())
			.orElseThrow(() -> new BusinessException(ErrorCode.UNAUTHORIZED, LOGIN_FAILED_MESSAGE));

		if (!passwordEncoder.matches(request.password(), member.getPasswordHash())) {
			throw new BusinessException(ErrorCode.UNAUTHORIZED, LOGIN_FAILED_MESSAGE);
		}

		return member.getId();
	}
}
