package com.popupdrop.global.error;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.resource.NoResourceFoundException;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;

public class GlobalExceptionHandlerTest {
	private MockMvc mockMvc;

	@BeforeEach
	void setUp() {
		mockMvc = MockMvcBuilders.standaloneSetup(new TestController())
			.setControllerAdvice(new GlobalExceptionHandler())
			.build();
	}

	@Test
	@DisplayName("예외 발생 시 약속된 HTTP 상태와 JSON을 반환한다")
	void handleBusinessException() throws Exception {
		mockMvc.perform(get("/test/business"))
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.code").value("C001"))
			.andExpect(jsonPath("$.message").value("입력값이 올바르지 않습니다"));
	}

	@Test
	@DisplayName("@Valid 검증 실패 시 400과 검증 메시지를 반환한다")
	void handleValidation() throws Exception {
		mockMvc.perform(post("/test/valid")
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"name\":\"\"}"))
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.code").value("C001"))
			.andExpect(jsonPath("$.message").value("이름은 필수입니다"));
	}

	@Test
	@DisplayName("재고 부족 발생시 약속된 코드와 메시지를 반환한다")
	void handleConflictException() throws Exception {
		mockMvc.perform(get("/test/conflict"))
			.andExpect(status().isConflict())
			.andExpect(jsonPath("$.code").value("C005"))
			.andExpect(jsonPath("$.message").value("재고가 부족합니다"));
	}

	@Test
	@DisplayName("잘못된 JSON 파싱시 약속된 코드와 메시지를 반환한다")
	void wrongJSONException() throws Exception {
		mockMvc.perform(post("/test/valid")
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"name\":"))
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.code").value("C001"))
			.andExpect(jsonPath("$.message").value("입력값이 올바르지 않습니다"));
	}

	@Test
	@DisplayName("잘못된 주소 파싱시 약속된 코드와 메시지를 반환한다")
	void wrongUrlException() throws Exception {
		mockMvc.perform(get("/test/url"))
			.andExpect(status().isNotFound())
			.andExpect(jsonPath("$.code").value("C004"))
			.andExpect(jsonPath("$.message").value("요청한 리소스를 찾을 수 없습니다"));
	}

	@Test
	@DisplayName("잘못된 경로 변수 타입 전달 시 400과 C001 코드를 반환한다")
	void wrongPathVariableTypeException() throws Exception {
		mockMvc.perform(get("/test/type/abc"))
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.code").value("C001"))
			.andExpect(jsonPath("$.message").value("입력값이 올바르지 않습니다"));
	}

	@Test
	@DisplayName("서버 내부 오류 발생시 약속된 코드와 메시지를 반환한다")
	void handleInternalErrorException() throws Exception {
		mockMvc.perform(get("/test/internalError"))
			.andExpect(status().isInternalServerError())
			.andExpect(jsonPath("$.code").value("C006"))
			.andExpect(jsonPath("$.message").value("서버 내부 오류가 발생했습니다"));
	}

	record TestRequest(@NotBlank(message = "이름은 필수입니다") String name) {
	}

	@RestController
	static class TestController {
		@GetMapping("/test/business")
		public void businessError() {
			throw new BusinessException(ErrorCode.INVALID_INPUT);
		}

		@PostMapping("/test/valid")
		public void validError(@Valid @RequestBody TestRequest request) {
		}

		@GetMapping("/test/url")
		public void urlError() throws NoResourceFoundException {
			throw new NoResourceFoundException(HttpMethod.GET, "/test/url", "/test/url");
		}

		@GetMapping("/test/type/{id}")
		public void typeMismatch(@PathVariable Long id) {
		}

		@GetMapping("/test/conflict")
		public void conflictError() {
			throw new BusinessException(ErrorCode.CONFLICT, "재고가 부족합니다");
		}

		@GetMapping("/test/internalError")
		public void internalError() {
			throw new RuntimeException("내부 DB오류");
		}
	}

}
