package com.popupdrop.domain.product.repository;

import static org.assertj.core.api.Assertions.*;

import java.util.List;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

import com.popupdrop.domain.product.entity.Product;

import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;

@SpringBootTest
@Transactional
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
			1L, "키링", "아크릴 키링", 8000, "투명 아크릴 소재", "/images/keyring.png"
		);

		// when
		Product saved = productRepository.saveAndFlush(product);
		Long productId = saved.getId();
		assertThat(productId).isNotNull();

		entityManager.clear();
		Product found = productRepository.findById(productId).orElseThrow();

		// then
		assertThat(found.getPopupId()).isEqualTo(1L);
		assertThat(found.getCategory()).isEqualTo("키링");
		assertThat(found.getName()).isEqualTo("아크릴 키링");
		assertThat(found.getPrice()).isEqualTo(8000);
		assertThat(found.getDetail()).isEqualTo("투명 아크릴 소재");
		assertThat(found.getImage()).isEqualTo("/images/keyring.png");
	}

	@Test
	@DisplayName("특정 팝업에 속한 상품만 조회할 수 있다")
	void findsAllProductsByPopupId() {
		// given
		Long firstPopupId = 4_000_000_001L;
		Long secondPopupId = 4_000_000_002L;

		Product first = Product.create(firstPopupId, "키링", "아크릴 키링", 8000, null, null);
		Product second = Product.create(firstPopupId, "문구", "스티커", 2000, null, null);
		Product third = Product.create(secondPopupId, "생활용품", "텀블러", 15000, null, null);

		productRepository.saveAllAndFlush(List.of(first, second, third));
		entityManager.clear();

		// when
		List<Product> found = productRepository.findAllByPopupId(firstPopupId);

		// then
		assertThat(found).hasSize(2);
		assertThat(found).extracting(Product::getName)
			.containsExactlyInAnyOrder("아크릴 키링", "스티커");
		assertThat(found).allMatch(product -> product.getPopupId().equals(firstPopupId));
	}

	@Test
	@DisplayName("해당 팝업에 상품이 없으면 빈 리스트를 반환한다")
	void returnEmptyListWhenPopupHasNoProducts() {
		Long popupId = 4_000_000_003L;

		List<Product> found = productRepository.findAllByPopupId(popupId);

		assertThat(found).isEmpty();
	}
}