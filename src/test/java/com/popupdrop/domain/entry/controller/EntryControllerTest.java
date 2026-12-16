package com.popupdrop.domain.entry.controller;

import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import java.time.LocalDateTime;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import com.popupdrop.domain.entry.dto.EntryStatusResponse;
import com.popupdrop.domain.entry.service.EntryService;
import com.popupdrop.global.constant.SessionConst;
import com.popupdrop.global.error.BusinessException;
import com.popupdrop.global.error.ErrorCode;
import com.popupdrop.global.error.GlobalExceptionHandler;

class EntryControllerTest {

	private EntryService entryService;
	private MockMvc mockMvc;

	@BeforeEach
	void setUp() {
		entryService = mock(EntryService.class);
		mockMvc = MockMvcBuilders.standaloneSetup(new EntryController(entryService))
			.setControllerAdvice(new GlobalExceptionHandler())
			.build();
	}

	@Test
	@DisplayName("비로그인 상태에서 서비스 요청시 401과 C002를 반환한다")
	void returnsUnauthorizedWhenNotLoggedIn() throws Exception {
		mockMvc.perform(post("/api/popups/1/queue"))
			.andExpect(status().isUnauthorized())
			.andExpect(jsonPath("$.code").value("C002"));
		mockMvc.perform(get("/api/popups/1/queue/status"))
			.andExpect(status().isUnauthorized())
			.andExpect(jsonPath("$.code").value("C002"));
		mockMvc.perform(post("/api/popups/1/queue/exit"))
			.andExpect(status().isUnauthorized())
			.andExpect(jsonPath("$.code").value("C002"));

		verifyNoInteractions(entryService); //서비스가 아예 실행이 안됐는지 검증
	}

	@Test
	@DisplayName("로그인 상태에서 대기 등록 시 200과 티켓 정보를 반환한다")
	void returnTicketWhenLoggedIn() throws Exception {
		EntryStatusResponse response = new EntryStatusResponse(10L, 1L, 1L, "ACTIVE", 0L,
			LocalDateTime.of(2026, 12, 14, 10, 0));
		when(entryService.enterQueue(1L, 100L)).thenReturn(response);

		mockMvc.perform(post("/api/popups/1/queue")
				.sessionAttr(SessionConst.LOGIN_MEMBER_ID, 100L)) // 가짜 로그인 세션 주입!
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.id").value(10))
			.andExpect(jsonPath("$.popupId").value(1))
			.andExpect(jsonPath("$.number").value(1))
			.andExpect(jsonPath("$.status").value("ACTIVE"))
			.andExpect(jsonPath("$.peopleAhead").value(0));

		verify(entryService).enterQueue(1L, 100L);
	}

	@Test
	@DisplayName("로그인 상태에서 대기 확인 시 200과 대기 정보를 반환한다")
	void returnStatusWhenLoggedIn() throws Exception {
		EntryStatusResponse response = new EntryStatusResponse(10L, 1L, 1L, "WAITING", 0L,
			null);
		when(entryService.getQueueStatus(1L, 100L)).thenReturn(response);

		mockMvc.perform(get("/api/popups/1/queue/status")
				.sessionAttr(SessionConst.LOGIN_MEMBER_ID, 100L))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.status").value("WAITING"));

		verify(entryService).getQueueStatus(1L, 100L);
	}

	@Test
	@DisplayName("로그인 상태에서 퇴장 시 204를 반환한다")
	void returnExitWhenLoggedIn() throws Exception {
		mockMvc.perform(post("/api/popups/1/queue/exit")
				.sessionAttr(SessionConst.LOGIN_MEMBER_ID, 100L))
			.andExpect(status().isNoContent());

		verify(entryService).exitQueue(1L, 100L);
	}

	@Test
	@DisplayName("BusinessException 발생시 GlobalExceptionHandler응답을 확인한다")
	void checkGlobalExceptionHandlerWhenBusinessException() throws Exception {
		when(entryService.getQueueStatus(1L, 100L)).thenThrow(new BusinessException(ErrorCode.TICKET_NOT_FOUND));

		mockMvc.perform(get("/api/popups/1/queue/status")
				.sessionAttr(SessionConst.LOGIN_MEMBER_ID, 100L))
			.andExpect(status().isNotFound())
			.andExpect(jsonPath("$.code").value("E001"));

		doThrow(new BusinessException(ErrorCode.TICKET_NOT_ACTIVE)).when(entryService).exitQueue(1L, 100L);
		mockMvc.perform(post("/api/popups/1/queue/exit")
				.sessionAttr(SessionConst.LOGIN_MEMBER_ID, 100L))
			.andExpect(status().isForbidden())
			.andExpect(jsonPath("$.code").value("E002"));

	}

}