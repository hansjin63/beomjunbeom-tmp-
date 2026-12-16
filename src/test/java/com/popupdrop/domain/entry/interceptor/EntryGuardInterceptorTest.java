package com.popupdrop.domain.entry.interceptor;

import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

import com.popupdrop.domain.entry.service.EntryService;
import com.popupdrop.global.constant.SessionConst;
import com.popupdrop.global.error.BusinessException;
import com.popupdrop.global.error.ErrorCode;
import com.popupdrop.global.error.GlobalExceptionHandler;

class EntryGuardInterceptorTest {

	private EntryService entryService;
	private MockMvc mockMvc;

	@BeforeEach
	void setUp() {
		entryService = mock(EntryService.class);
		mockMvc = MockMvcBuilders.standaloneSetup(new DummyEntryController())
			.addMappedInterceptors(new String[] {"/api/popups/*/products"}, new EntryGuardInterceptor(entryService))
			.setControllerAdvice(new GlobalExceptionHandler())
			.build();
	}

	@RestController
	static class DummyEntryController {
		@GetMapping("/api/popups/{popupId}/products")
		public String products(@PathVariable("popupId") String popupId) {
			return "ok";
		}
	}

	@Test
	@DisplayName("비로그인 요청시 401에러를 발생한다")
	void blockRequestWhenNotLoggedIn() throws Exception {
		mockMvc.perform(get("/api/popups/1/products"))
			.andExpect(status().isUnauthorized())
			.andExpect(jsonPath("$.code").value("C002"));

		verifyNoInteractions(entryService);
	}

	@Test
	@DisplayName("popupId가 숫자가 아닐경우 400에러를 발생한다")
	void errorRequestWhenPopupIdIsNotNumber() throws Exception {
		mockMvc.perform(get("/api/popups/aaa/products")
				.sessionAttr(SessionConst.LOGIN_MEMBER_ID, 100L))
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.code").value("C001"));

		verifyNoInteractions(entryService);
	}

	@Test
	@DisplayName("입장권 미등록 상태일 경우 404에러를 발생한다")
	void errorRequestWhenNoTicketExist() throws Exception {
		doThrow(new BusinessException(ErrorCode.TICKET_NOT_FOUND)).when(entryService).validateActive(1L, 100L);
		mockMvc.perform(get("/api/popups/1/products")
				.sessionAttr(SessionConst.LOGIN_MEMBER_ID, 100L))
			.andExpect(status().isNotFound())
			.andExpect(jsonPath("$.code").value("E001"));
	}

	@Test
	@DisplayName("입장권 비활성화 상태일 경우 403에러를 발생한다")
	void errorRequestWhenNoValidTicket() throws Exception {
		doThrow(new BusinessException(ErrorCode.TICKET_NOT_ACTIVE)).when(entryService).validateActive(1L, 100L);
		mockMvc.perform(get("/api/popups/1/products")
				.sessionAttr(SessionConst.LOGIN_MEMBER_ID, 100L))
			.andExpect(status().isForbidden())
			.andExpect(jsonPath("$.code").value("E002"));
	}

	@Test
	@DisplayName("입장권 만료된 상태일 경우 403에러를 발생한다")
	void errorRequestWhenTicketExpire() throws Exception {
		doThrow(new BusinessException(ErrorCode.TICKET_EXPIRED)).when(entryService).validateActive(1L, 100L);
		mockMvc.perform(get("/api/popups/1/products")
				.sessionAttr(SessionConst.LOGIN_MEMBER_ID, 100L))
			.andExpect(status().isForbidden())
			.andExpect(jsonPath("$.code").value("E003"));
	}

	@Test
	@DisplayName("유효한 입장권이 있으면 컨트롤러까지 정상 통과한다")
	void allowsRequestWhenActive() throws Exception {
		mockMvc.perform(get("/api/popups/1/products")
				.sessionAttr(SessionConst.LOGIN_MEMBER_ID, 100L))
			.andExpect(status().isOk())
			.andExpect(content().string("ok"));

		verify(entryService).validateActive(1L, 100L);
	}
}