package com.popupdrop.domain.order.service;

import java.util.List;

import com.popupdrop.domain.order.dto.OrderCreateRequest;

// #33 신규 구매 처리는 OrderService가 회차를 잠근 트랜잭션 안에서 실행한다.
interface NewOrderProcessor {
	void validateActive(Long popupId, Long memberId);

	Long saveAndExit(Long memberId, OrderCreateRequest request, int totalPrice, List<Line> lines);

	record Line(Long productId, String productName, int unitPrice, int quantity) {
	}
}
