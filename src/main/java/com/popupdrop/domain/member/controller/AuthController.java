package com.popupdrop.domain.member.controller;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.popupdrop.domain.member.dto.LoginRequest;
import com.popupdrop.domain.member.service.AuthService;
import com.popupdrop.global.constant.SessionConst;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping("/api/auth")
@RequiredArgsConstructor
public class AuthController {

	private final AuthService authService;

	@PostMapping("/login")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	public void login(@Valid @RequestBody LoginRequest request,
		HttpServletRequest httpRequest) {

		Long memberId = authService.login(request);

		HttpSession existingSession = httpRequest.getSession(false);
		if(existingSession != null) {
			existingSession.invalidate();
		}

		HttpSession session = httpRequest.getSession(true);
		session.setAttribute(SessionConst.LOGIN_MEMBER_ID, memberId);
	}

	@PostMapping("/logout")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	public void logout(HttpServletRequest httpServletRequest) {
		HttpSession session = httpServletRequest.getSession(false);

		if (session != null) {
			session.invalidate();
		}
	}
}
