package com.popupdrop.domain.member.service;

import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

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

	public Long login(LoginRequest request){
		Member member = memberRepository.findByIdName(request.idName())
			.orElseThrow(() -> new BusinessException(ErrorCode.UNAUTHORIZED));

		if(!passwordEncoder.matches(request.password(), member.getPasswordHash())) {
			throw new BusinessException(ErrorCode.UNAUTHORIZED);
		}

		return member.getId();
	}
}
