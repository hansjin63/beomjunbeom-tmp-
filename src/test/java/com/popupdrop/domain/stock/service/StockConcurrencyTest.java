package com.popupdrop.domain.stock.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import com.popupdrop.domain.stock.entity.Stock;
import com.popupdrop.domain.stock.repository.StockRepository;
import com.popupdrop.global.error.BusinessException;
import com.popupdrop.global.error.ErrorCode;

@SpringBootTest
class StockConcurrencyTest {

	private static final long FIRST_PRODUCT = 4_000_000_033L;
	private static final long SECOND_PRODUCT = 4_000_000_034L;

	@Autowired
	private StockService stockService;

	@Autowired
	private StockRepository stockRepository;

	// 각 요청이 별도 트랜잭션에서 재고를 읽도록 테스트 데이터를 먼저 커밋한다.
	private final List<Long> stockIds = new ArrayList<>();

	@AfterEach
	void cleanUp() {
		stockRepository.deleteAllById(stockIds);
	}

	@Test
	@DisplayName("마지막 재고 1개에 8개 요청이 동시에 접근하면 하나만 성공한다")
	void onlyOneRequestGetsLastItem() throws Exception {
		createStock(FIRST_PRODUCT, 1);
		int requests = 8;
		CyclicBarrier start = new CyclicBarrier(requests);
		List<Future<Boolean>> results = new ArrayList<>();
		int successes = 0;
		try (var executor = Executors.newFixedThreadPool(requests)) {
			for (int i = 0; i < requests; i++) {
				results.add(executor.submit(() -> {
					start.await(10, TimeUnit.SECONDS);
					try {
						stockService.decreaseStocks(Map.of(FIRST_PRODUCT, 1));
						return true;
					} catch (BusinessException e) {
						assertThat(e.getErrorCode()).isEqualTo(ErrorCode.INSUFFICIENT_STOCK);
						return false;
					}
				}));
			}
			for (Future<Boolean> result : results) {
				if (result.get(20, TimeUnit.SECONDS)) {
					successes++;
				}
			}
		}
		assertThat(successes).isOne();
		assertThat(quantityOf(FIRST_PRODUCT)).isZero();
	}

	@Test
	@DisplayName("두 번째 상품의 재고가 부족하면 첫 번째 상품 차감도 롤백된다")
	void rollsBackAllItems() {
		createStock(FIRST_PRODUCT, 10);
		createStock(SECOND_PRODUCT, 1);
		assertThatThrownBy(() -> stockService.decreaseStocks(Map.of(FIRST_PRODUCT, 2, SECOND_PRODUCT, 2)))
			.isInstanceOfSatisfying(BusinessException.class,
				e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.INSUFFICIENT_STOCK));
		assertThat(quantityOf(FIRST_PRODUCT)).isEqualTo(10);
		assertThat(quantityOf(SECOND_PRODUCT)).isOne();
	}

	private void createStock(long productId, int quantity) {
		stockIds.add(stockRepository.save(Stock.create(productId, quantity)).getId());
	}

	private int quantityOf(long productId) {
		return stockRepository.findByProductId(productId).orElseThrow().getQuantity();
	}
}
