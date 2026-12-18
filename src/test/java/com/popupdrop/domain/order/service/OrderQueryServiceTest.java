package com.popupdrop.domain.order.service;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

import java.time.LocalDateTime;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.popupdrop.domain.order.dto.OrderListItemResponse;
import com.popupdrop.domain.order.entity.OrderState;
import com.popupdrop.domain.order.entity.Orders;
import com.popupdrop.domain.order.repository.OrderItemRepository;
import com.popupdrop.domain.order.repository.OrderRepository;

public class OrderQueryServiceTest {

	private OrderQueryService orderQueryService;
	private OrderRepository orderRepository;
	private OrderItemRepository orderItemRepository;

	@BeforeEach
	void setUp() {
		orderRepository = mock(OrderRepository.class);
		orderItemRepository = mock(OrderItemRepository.class);
		orderQueryService = new OrderQueryService(orderRepository, orderItemRepository);
	}

	@Test
	@DisplayName("회원의 주문 목록을 조회하면 주문 정보를 응답 DTO로 변환한다")
	void getOrdersReturnsOrderList() {
		// given
		Long memberId = 1L;
		LocalDateTime orderedAt = LocalDateTime.of(2026, 12, 17, 10, 0);

		Orders order = mock(Orders.class);

		when(order.getId()).thenReturn(10L);
		when(order.getState()).thenReturn(OrderState.CONFIRMED);
		when(order.getTotalPrice()).thenReturn(16000);
		when(order.getOrderedAt()).thenReturn(orderedAt);

		when(orderRepository.findAllByMemberIdOrderByOrderedAtDescIdDesc(memberId))
			.thenReturn(List.of(order));

		// when
		List<OrderListItemResponse> result = orderQueryService.getOrders(memberId);

		// then
		assertThat(result).hasSize(1);
		assertThat(result.getFirst().orderId()).isEqualTo(10L);
		assertThat(result.getFirst().state()).isEqualTo(OrderState.CONFIRMED);
		assertThat(result.getFirst().totalPrice()).isEqualTo(16000);
		assertThat(result.getFirst().orderedAt()).isEqualTo(orderedAt);

		verify(orderRepository).findAllByMemberIdOrderByOrderedAtDescIdDesc(memberId);
	}

	@Test
	@DisplayName("회원의 주문이 없으면 빈 목록을 반환한다")
	void getOrdersReturnsEmptyListWhenNoOrdersExist() {
		// given
		Long memberId = 1L;

		when(orderRepository.findAllByMemberIdOrderByOrderedAtDescIdDesc(memberId))
			.thenReturn(List.of());

		// when
		List<OrderListItemResponse> result = orderQueryService.getOrders(memberId);

		// then
		assertThat(result).isEmpty();

		verify(orderRepository).findAllByMemberIdOrderByOrderedAtDescIdDesc(memberId);
	}
}
