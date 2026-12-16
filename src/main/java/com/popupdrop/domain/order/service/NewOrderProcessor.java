package com.popupdrop.domain.order.service;

import com.popupdrop.domain.order.dto.OrderCreateRequest;
import com.popupdrop.domain.order.dto.OrderCreateResponse;
import com.popupdrop.domain.popup.entity.Popup;

// #33 신규 구매 처리는 OrderService가 회차를 잠근 트랜잭션 안에서 실행한다.
interface NewOrderProcessor {
	OrderCreateResponse create(Long memberId, Popup popup, OrderCreateRequest request);
}
