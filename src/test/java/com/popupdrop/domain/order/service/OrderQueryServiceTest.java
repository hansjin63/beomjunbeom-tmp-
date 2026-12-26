package com.popupdrop.domain.order.service;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.popupdrop.domain.order.dto.OrderDetailResponse;
import com.popupdrop.domain.order.dto.OrderItemResponse;
import com.popupdrop.domain.order.dto.OrderListItemResponse;
import com.popupdrop.domain.order.entity.OrderItem;
import com.popupdrop.domain.order.entity.OrderState;
import com.popupdrop.domain.order.entity.Orders;
import com.popupdrop.domain.order.repository.OrderItemRepository;
import com.popupdrop.domain.order.repository.OrderRepository;
import com.popupdrop.global.error.BusinessException;
import com.popupdrop.global.error.ErrorCode;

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

	@Test
	@DisplayName("본인의 주문을 조회하면 주문 정보와 구매 당시 상품 정보를 반환한다")
	void getOrderReturnsOrderDetailWhenOwner() {
		// given
		Long orderId = 10L;
		Long memberId = 1L;
		LocalDateTime orderedAt = LocalDateTime.of(2026, 12, 18, 10, 0);

		Orders order = mock(Orders.class);

		when(order.getId()).thenReturn(orderId);
		when(order.getMemberId()).thenReturn(memberId);
		when(order.getState()).thenReturn(OrderState.CONFIRMED);
		when(order.getTotalPrice()).thenReturn(19000);
		when(order.getOrderedAt()).thenReturn(orderedAt);
		when(order.getAddress()).thenReturn("서울시 테스트 주소");

		OrderItem keyring = OrderItem.create(orderId, 30L, "아크릴 키링", 8000, 2);
		OrderItem sticker = OrderItem.create(orderId, 31L, "스티커", 3000, 1);

		when(orderRepository.findById(orderId)).thenReturn(Optional.of(order));
		when(orderItemRepository.findAllByOrderId(orderId))
			.thenReturn(List.of(keyring, sticker));

		// when
		OrderDetailResponse result = orderQueryService.getOrder(orderId, memberId);

		// then
		assertThat(result.orderId()).isEqualTo(orderId);
		assertThat(result.state()).isEqualTo(OrderState.CONFIRMED);
		assertThat(result.totalPrice()).isEqualTo(19000);
		assertThat(result.orderedAt()).isEqualTo(orderedAt);
		assertThat(result.address()).isEqualTo("서울시 테스트 주소");

		assertThat(result.items()).containsExactlyInAnyOrder(
			new OrderItemResponse(30L, "아크릴 키링", 8000, 2),
			new OrderItemResponse(31L, "스티커", 3000, 1)
		);

		verify(orderRepository).findById(orderId);
		verify(orderItemRepository).findAllByOrderId(orderId);
	}

	@Test
	@DisplayName("존재하지 않는 주문을 조회하면 NOT_FOUND 예외가 발생한다")
	void getOrderFailsWhenOrderNotFound() {
		// given
		Long orderId = 999L;
		Long memberId = 1L;

		when(orderRepository.findById(orderId)).thenReturn(Optional.empty());

		// when, then
		assertThatThrownBy(() -> orderQueryService.getOrder(orderId, memberId))
			.isInstanceOfSatisfying(BusinessException.class, e ->
				assertThat(e.getErrorCode()).isEqualTo(ErrorCode.NOT_FOUND));

		verify(orderRepository).findById(orderId);
		verifyNoInteractions(orderItemRepository);
	}

	@Test
	@DisplayName("다른 회원의 주문을 조회하면 FORBIDDEN 예외가 발생한다")
	void getOrderFailsWhenMemberIsNotOwner() {
		// given
		Long orderId = 10L;
		Long memberId = 1L;
		Long otherMemberId = 2L;

		Orders order = mock(Orders.class);

		when(order.getMemberId()).thenReturn(otherMemberId);
		when(orderRepository.findById(orderId)).thenReturn(Optional.of(order));

		// when, then
		assertThatThrownBy(() -> orderQueryService.getOrder(orderId, memberId))
			.isInstanceOfSatisfying(BusinessException.class, e ->
				assertThat(e.getErrorCode()).isEqualTo(ErrorCode.FORBIDDEN));

		verify(orderRepository).findById(orderId);
		verifyNoInteractions(orderItemRepository);
	}
}