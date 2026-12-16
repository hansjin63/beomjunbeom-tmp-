package com.popupdrop.domain.entry.interceptor;

import java.util.Map;

import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;
import org.springframework.web.servlet.HandlerMapping;

import com.popupdrop.domain.entry.service.EntryService;
import com.popupdrop.global.constant.SessionConst;
import com.popupdrop.global.error.BusinessException;
import com.popupdrop.global.error.ErrorCode;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import lombok.RequiredArgsConstructor;

@Component
@RequiredArgsConstructor
public class EntryGuardInterceptor implements HandlerInterceptor {

	private final EntryService entryService;

	@Override
	public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
		//세션에서 로그인 회원 ID추출 (세션이 없으면 새로 만들지 않음 : 새로만들경우 비회원 요청마다 빈 세션이 생성됨)
		HttpSession session = request.getSession(false);
		Object memberIdObj = (session != null) ? session.getAttribute(SessionConst.LOGIN_MEMBER_ID) : null;
		if (memberIdObj == null) {
			throw new BusinessException(ErrorCode.UNAUTHORIZED);
		}
		Long memberId = (Long)memberIdObj;

		//URL경로변수 popupId추출
		@SuppressWarnings("unchecked")
		Map<String, String> pathVars = (Map<String, String>)request.getAttribute(
			HandlerMapping.URI_TEMPLATE_VARIABLES_ATTRIBUTE);
		if (pathVars == null || !pathVars.containsKey("popupId")) {
			throw new BusinessException(ErrorCode.INVALID_INPUT);
		}
		Long popupId;
		try {
			popupId = Long.valueOf(pathVars.get("popupId"));
		} catch (NumberFormatException e) {
			throw new BusinessException(ErrorCode.INVALID_INPUT);
		}
		//유효한 입장 상태 검증(실패시 Exception 발생 + 진입 차단)
		entryService.validateActive(popupId, memberId);
		return true;
	}
}
