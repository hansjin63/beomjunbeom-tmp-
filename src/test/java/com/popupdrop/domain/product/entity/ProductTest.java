package com.popupdrop.domain.product.entity;

import static org.assertj.core.api.Assertions.*;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.popupdrop.global.error.BusinessException;
import com.popupdrop.global.error.ErrorCode;

class ProductTest {

	@Test
	@DisplayName("입력한 카테고리, 상품명, 가격, 설명, 이미지로 상품을 생성한다")
	void createsProductWithGivenValues() {
		// given
		String category = "키링";
		String name = "아크릴 키링";
		int price = 8000;
		String detail = "투명 아크릴 소재";
		String image = "/images/keyring.png";

		// when
		Product product = Product.create(category, name, price, detail, image);

		// then
		assertThat(product.getCategory()).isEqualTo(category);
		assertThat(product.getName()).isEqualTo(name);
		assertThat(product.getPrice()).isEqualTo(price);
		assertThat(product.getDetail()).isEqualTo(detail);
		assertThat(product.getImage()).isEqualTo(image);
	}

	@Test
	@DisplayName("카테고리, 설명, 이미지 없이도 상품을 생성할 수 있다")
	void createsProductWithOnlyRequiredFields() {
		// when
		Product product = Product.create(null, "아크릴 키링", 8000, null, null);

		// then
		assertThat(product.getName()).isEqualTo("아크릴 키링");
		assertThat(product.getPrice()).isEqualTo(8000);
		assertThat(product.getCategory()).isNull();
		assertThat(product.getDetail()).isNull();
		assertThat(product.getImage()).isNull();
	}

	@Test
	@DisplayName("상품 가격이 음수이면 INVALID_INPUT 예외가 발생한다")
	void createFailsWhenPriceIsNegative() {
		assertThatThrownBy(() -> Product.create("문구", "스티커", -1, null, null))
			.isInstanceOfSatisfying(BusinessException.class, e ->
				assertThat(e.getErrorCode()).isEqualTo(ErrorCode.INVALID_INPUT));
	}
}