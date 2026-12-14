package com.popupdrop.domain.stock.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.context.annotation.Import;

import com.popupdrop.domain.stock.entity.Stock;
import com.popupdrop.domain.stock.repository.StockRepository;
import com.popupdrop.global.config.ClockConfig;
import com.popupdrop.global.config.JpaAuditingConfig;
import com.popupdrop.global.error.BusinessException;
import com.popupdrop.global.error.ErrorCode;

import jakarta.persistence.EntityManager;

@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Import({StockService.class, ClockConfig.class, JpaAuditingConfig.class})
class StockServiceTest {

    private static final Long PRODUCT_ID = 4_000_000_003L;

    @Autowired
    private StockService stockService;

    @Autowired
    private StockRepository stockRepository;

    @Autowired
    private EntityManager entityManager;

    @DisplayName("상품의 초기 재고를 지정한 수량으로 저장한다")
    @ParameterizedTest
    @ValueSource(ints = {0, 10})
    void createsInitialStock(int quantity) {
        stockService.createStock(PRODUCT_ID, quantity);
        entityManager.flush();
        entityManager.clear();

        Stock stock = stockRepository.findByProductId(PRODUCT_ID).orElseThrow();
        assertThat(stock.getQuantity()).isEqualTo(quantity);
    }

    @DisplayName("상품 ID가 없거나 0 이하인 경우와 음수 재고를 거절한다")
    @ParameterizedTest
    @CsvSource({", 10", "0, 10", "-1, 10", "1, -1"})
    void rejectsInvalidStock(Long productId, int quantity) {
        assertThatThrownBy(() -> stockService.createStock(productId, quantity))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.INVALID_INPUT));
    }

    @Test
    @DisplayName("같은 상품의 초기 재고를 다시 생성하면 충돌로 처리한다")
    void rejectsDuplicateStock() {
        stockService.createStock(PRODUCT_ID, 10);

        assertThatThrownBy(() -> stockService.createStock(PRODUCT_ID, 5))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.CONFLICT));
    }
}
