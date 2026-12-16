package com.popupdrop.global.error;

import org.springframework.http.HttpStatus;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

// 접두사 규칙 C=공통, M=회원, P=팝업/상품, E=입장, O=주문
@Getter
@RequiredArgsConstructor
public enum ErrorCode {
	INVALID_INPUT(HttpStatus.BAD_REQUEST, "C001", "입력값이 올바르지 않습니다"),
	UNAUTHORIZED(HttpStatus.UNAUTHORIZED, "C002", "로그인이 필요합니다"),
	FORBIDDEN(HttpStatus.FORBIDDEN, "C003", "접근 권한이 없습니다"),
	NOT_FOUND(HttpStatus.NOT_FOUND, "C004", "요청한 리소스를 찾을 수 없습니다"),
	CONFLICT(HttpStatus.CONFLICT, "C005", "요청이 현재 상태와 충돌합니다"),
	INTERNAL_SERVER_ERROR(HttpStatus.INTERNAL_SERVER_ERROR, "C006", "서버 내부 오류가 발생했습니다"),
	TICKET_NOT_FOUND(HttpStatus.NOT_FOUND, "E001", "유효한 입장권이 없습니다"),
	TICKET_NOT_ACTIVE(HttpStatus.FORBIDDEN, "E002", "현재 입장중인 상태가 아닙니다"),
	TICKET_EXPIRED(HttpStatus.FORBIDDEN, "E003", "입장권의 유효기간이 만료되었습니다"),
	POPUP_NOT_FOUND(HttpStatus.NOT_FOUND, "P001", "존재하지 않는 팝업입니다"),
	POPUP_NOT_OPEN(HttpStatus.CONFLICT, "P002", "현재 팝업 판매 기간이 아닙니다"),

	INSUFFICIENT_STOCK(HttpStatus.CONFLICT, "O001", "상품 재고가 부족합니다"),
	ORDER_UNAVAILABLE(HttpStatus.SERVICE_UNAVAILABLE, "O900", "현재 주문을 처리할 수 없습니다");

	private final HttpStatus status;
	private final String code;
	private final String message;
}
