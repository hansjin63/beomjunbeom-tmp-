package com.popupdrop.domain.order.service;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import com.popupdrop.domain.entry.service.EntryService;
import com.popupdrop.domain.order.dto.OrderCreateRequest;
import com.popupdrop.domain.order.dto.OrderCreateResponse;
import com.popupdrop.domain.order.entity.OrderItem;
import com.popupdrop.domain.order.entity.Orders;
import com.popupdrop.domain.order.repository.OrderItemRepository;
import com.popupdrop.domain.order.repository.OrderRepository;
import com.popupdrop.domain.popup.entity.Popup;
import com.popupdrop.domain.popup.repository.PopupRepository;
import com.popupdrop.domain.product.entity.Product;
import com.popupdrop.domain.product.repository.ProductRepository;
import com.popupdrop.domain.stock.service.StockService;
import com.popupdrop.global.error.BusinessException;
import com.popupdrop.global.error.ErrorCode;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class OrderService {

	private final OrderRepository orderRepository;
	private final OrderItemRepository orderItemRepository;
	private final ProductRepository productRepository;
	private final StockService stockService;
	private final Clock clock;
	private final PopupRepository popupRepository;
	private final EntryService entryService;

	// 잠금 대기 중 다른 요청이 커밋한 주문을 두 번째 조회에서 확인한다.
	@Transactional(isolation = Isolation.READ_COMMITTED)
	public OrderCreateResponse purchase(Long memberId, OrderCreateRequest request) {
		Optional<Orders> existing = orderRepository.findByMemberIdAndIdempotencyKey(memberId, request.idempotencyKey());
		if (existing.isPresent()) {
			return replay(existing.get(), request);
		}

		// TODO(#33): 회차 단위 직렬화의 대기 시간을 측정하고 더 좁은 잠금 범위를 검토한다.
		Popup popup = popupRepository.findByIdForUpdate(request.popupId())
			.orElseThrow(() -> new BusinessException(ErrorCode.POPUP_NOT_FOUND));
		Optional<Orders> committed = orderRepository.findByMemberIdAndIdempotencyKey(memberId,
			request.idempotencyKey());
		if (committed.isPresent()) {
			return replay(committed.get(), request);
		}
		entryService.validateActive(popup.getId(), memberId);
		if (!popup.isOpen(clock)) {
			throw new BusinessException(ErrorCode.POPUP_NOT_OPEN);
		}

		Map<Long, Integer> quantities = requestedQuantities(request);
		List<Product> products = productRepository.findAllById(quantities.keySet());
		if (products.size() != quantities.size()) {
			throw new BusinessException(ErrorCode.NOT_FOUND);
		}
		long total = 0;
		for (Product product : products) {
			if (!popup.getId().equals(product.getPopupId())) {
				throw new BusinessException(ErrorCode.NOT_FOUND);
			}
			int quantity = quantities.get(product.getId());
			total += (long)product.getPrice() * quantity;
			if (total > Integer.MAX_VALUE) {
				throw new BusinessException(ErrorCode.INVALID_INPUT);
			}
		}

		stockService.decreaseStocks(quantities);
		Orders order = orderRepository.save(Orders.create(memberId, request.idempotencyKey(), (int)total,
			request.address(), LocalDateTime.now(clock)));
		orderItemRepository.saveAll(products.stream()
			.map(product -> OrderItem.create(order.getId(), product.getId(), product.getName(), product.getPrice(),
				quantities.get(product.getId())))
			.toList());
		entryService.markExited(popup.getId(), memberId);
		return new OrderCreateResponse(order.getId(), order.getTotalPrice());
	}

	private Map<Long, Integer> requestedQuantities(OrderCreateRequest request) {
		return request.items().stream()
			.collect(Collectors.toMap(OrderCreateRequest.Item::productId, OrderCreateRequest.Item::quantity));
	}

	private OrderCreateResponse replay(Orders order, OrderCreateRequest request) {
		if (!order.getAddress().equals(request.address())) {
			throw new BusinessException(ErrorCode.CONFLICT);
		}

		List<OrderItem> items = orderItemRepository.findAllByOrderId(order.getId());
		Map<Long, Integer> quantities = items.stream()
			.collect(Collectors.toMap(OrderItem::getProductId, OrderItem::getQuantity));
		if (items.isEmpty() || !quantities.equals(requestedQuantities(request))) {
			throw new BusinessException(ErrorCode.CONFLICT);
		}

		// TODO(#33): 상품 삭제·회차 이동을 허용할 때 주문에 회차 ID를 보존할지 검토한다.
		if (productRepository.countByPopupIdAndIdIn(request.popupId(), quantities.keySet()) != items.size()) {
			throw new BusinessException(ErrorCode.CONFLICT);
		}
		return new OrderCreateResponse(order.getId(), order.getTotalPrice());
	}
}
