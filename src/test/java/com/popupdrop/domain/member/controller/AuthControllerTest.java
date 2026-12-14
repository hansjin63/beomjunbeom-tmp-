package com.popupdrop.domain.member.controller;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.request;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import com.popupdrop.domain.member.dto.LoginRequest;
import com.popupdrop.domain.member.service.AuthService;
import com.popupdrop.global.constant.SessionConst;
import com.popupdrop.global.error.BusinessException;
import com.popupdrop.global.error.ErrorCode;
import com.popupdrop.global.error.GlobalExceptionHandler;

class AuthControllerTest {

	private AuthService authService;
	private MockMvc mockMvc;

	@BeforeEach
	void setUp() {
		authService = mock(AuthService.class);
		mockMvc = MockMvcBuilders.standaloneSetup(new AuthController(authService))
			.setControllerAdvice(new GlobalExceptionHandler())
			.build();
	}

	@Test
	@DisplayName("로그인에 성공하면 세션에 회원 ID를 저장한다")
	void loginStoresMemberIdInSession() throws Exception {
		// given
		LoginRequest loginRequest = new LoginRequest("hong", "1234");
		when(authService.login(loginRequest)).thenReturn(12L);

		// when, then
		mockMvc.perform(post("/api/auth/login")
				.contentType(MediaType.APPLICATION_JSON)
				.content("""
					{
						"idName": "hong",
						"password": "1234"
					}
					"""))
			.andExpect(status().isNoContent())
			.andExpect(request().sessionAttribute(SessionConst.LOGIN_MEMBER_ID, 12L));

		verify(authService).login(loginRequest);
	}

	@Test
	@DisplayName("로그인에 실패하면 401을 반환하고 세션을 생성하지 않는다")
	void loginFailsWhenCredentialsAreInvalid() throws Exception {
		// given
		LoginRequest loginRequest = new LoginRequest("hong", "wrong-password");
		when(authService.login(loginRequest))
			.thenThrow(new BusinessException(ErrorCode.UNAUTHORIZED));

		// when, then
		mockMvc.perform(post("/api/auth/login")
				.contentType(MediaType.APPLICATION_JSON)
				.content("""
					{
						"idName": "hong",
						"password": "wrong-password"
					}
					"""))
			.andExpect(status().isUnauthorized())
			.andExpect(jsonPath("$.code").value("C002"))
			.andExpect(result ->
				assertThat(result.getRequest().getSession(false)).isNull());
	}

	@Test
	@DisplayName("아이디가 공백이면 400을 반환한다")
	void loginFailsWhenIdNameIsBlank() throws Exception {
		// when, then
		mockMvc.perform(post("/api/auth/login")
				.contentType(MediaType.APPLICATION_JSON)
				.content("""
					{
						"idName": " ",
						"password": "1234"
					}
					"""))
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.code").value("C001"));

		verifyNoInteractions(authService);
	}

	@Test
	@DisplayName("비밀번호가 누락되면 400을 반환한다")
	void loginFailsWhenPasswordIsMissing() throws Exception {
		// when, then
		mockMvc.perform(post("/api/auth/login")
				.contentType(MediaType.APPLICATION_JSON)
				.content("""
					{
						"idName": "hong"
					}
					"""))
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.code").value("C001"));

		verifyNoInteractions(authService);
	}

	@Test
	@DisplayName("로그인에 성공하면 기존 세션을 무효화하고 새 세션을 생성한다")
	void loginInvalidatesExistingSession() throws Exception {
		// given
		MockHttpSession existingSession = new MockHttpSession();
		existingSession.setAttribute(SessionConst.LOGIN_MEMBER_ID, 1L);

		LoginRequest loginRequest = new LoginRequest("hong", "1234");
		when(authService.login(loginRequest)).thenReturn(12L);

		// when
		mockMvc.perform(post("/api/auth/login")
				.session(existingSession)
				.contentType(MediaType.APPLICATION_JSON)
				.content("""
					{
						"idName": "hong",
						"password": "1234"
					}
					"""))
			.andExpect(status().isNoContent())
			.andExpect(request().sessionAttribute(SessionConst.LOGIN_MEMBER_ID, 12L));

		// then
		assertThat(existingSession.isInvalid()).isTrue();
	}

	@Test
	@DisplayName("로그아웃하면 기존 세션이 무효화된다")
	void logoutInvalidatesSession() throws Exception {
		// given
		MockHttpSession session = new MockHttpSession();
		session.setAttribute(SessionConst.LOGIN_MEMBER_ID, 12L);

		// when
		mockMvc.perform(post("/api/auth/logout")
				.session(session))
			.andExpect(status().isNoContent());

		// then
		assertThat(session.isInvalid()).isTrue();
	}

	@Test
	@DisplayName("세션이 없는 상태에서 로그아웃해도 정상 처리된다")
	void logoutSucceedsWithoutSession() throws Exception {
		// when, then
		mockMvc.perform(post("/api/auth/logout"))
			.andExpect(status().isNoContent())
			.andExpect(result ->
				assertThat(result.getRequest().getSession(false)).isNull());
	}
}