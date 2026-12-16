package com.popupdrop.domain.stock.service;

import java.util.Map;
import java.util.TreeMap;

import org.hibernate.exception.ConstraintViolationException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.popupdrop.domain.stock.entity.Stock;
import com.popupdrop.domain.stock.repository.StockRepository;
import com.popupdrop.global.error.BusinessException;
import com.popupdrop.global.error.ErrorCode;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class StockService {

	private final StockRepository stockRepository;

	@Transactional
	public void decreaseStocks(Map<Long, Integer> quantitiesByProductId) {
		// 장바구니 순서와 무관하게 상품 ID 오름차순으로 재고 행을 잠근다.
		for (var item : new TreeMap<>(quantitiesByProductId).entrySet()) {
			Stock stock = stockRepository.findByProductIdForUpdate(item.getKey())
				.orElseThrow(() -> new BusinessException(ErrorCode.NOT_FOUND));
			stock.decrease(item.getValue());
		}
	}

	@Transactional
	public void createStock(Long productId, int quantity) {
		Stock stock = Stock.create(productId, quantity);
		try {
			stockRepository.save(stock);
		} catch (DataIntegrityViolationException e) {
			if (e.getCause() instanceof ConstraintViolationException violation
				&& violation.getKind() == ConstraintViolationException.ConstraintKind.UNIQUE) {
				throw new BusinessException(ErrorCode.CONFLICT);
			}
			throw e;
		}
	}
}
