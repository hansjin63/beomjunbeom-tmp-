package com.popupdrop.domain.product.repository;

import static org.assertj.core.api.Assertions.*;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.test.context.ActiveProfiles;

import com.popupdrop.domain.product.entity.Product;

import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;

@DataJpaTest
@ActiveProfiles("test")
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
class ProductRepositoryTest {

	@Autowired
	private ProductRepository productRepository;

	@PersistenceContext
	private EntityManager entityManager;

	@Test
	@DisplayName("상품을 저장하면 ID가 발급되고 상품 정보를 다시 조회할 수 있다")
	void findsSavedProductById() {
		// given
		Product product = Product.create(
			"키링", "아크릴 키링", 8000, "투명 아크릴 소재", "/images/keyring.png"
		);

		// when
		Product saved = productRepository.saveAndFlush(product);
		Long productId = saved.getId();
		assertThat(productId).isNotNull();

		entityManager.clear();
		Product found = productRepository.findById(productId).orElseThrow();

		// then
		assertThat(found.getCategory()).isEqualTo("키링");
		assertThat(found.getName()).isEqualTo("아크릴 키링");
		assertThat(found.getPrice()).isEqualTo(8000);
		assertThat(found.getDetail()).isEqualTo("투명 아크릴 소재");
		assertThat(found.getImage()).isEqualTo("/images/keyring.png");
	}
}