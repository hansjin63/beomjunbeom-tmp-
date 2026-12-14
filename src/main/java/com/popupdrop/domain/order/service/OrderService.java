package com.popupdrop.domain.order.service;

import com.popupdrop.domain.order.dto.OrderCreateRequest;
import com.popupdrop.domain.order.dto.OrderCreateResponse;

public interface OrderService {

    OrderCreateResponse purchase(Long memberId, OrderCreateRequest request);
}
