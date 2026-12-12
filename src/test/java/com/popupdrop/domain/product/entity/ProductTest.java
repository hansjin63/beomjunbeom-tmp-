package com.popupdrop.domain.product.entity;

import static org.assertj.core.api.Assertions.*;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.popupdrop.global.error.BusinessException;
import com.popupdrop.global.error.ErrorCode;

class ProductTest {

	private static final Long POPUP_ID = 1L;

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
		Product product = Product.create(POPUP_ID, category, name, price, detail, image);

		// then
		assertThat(product.getPopupId()).isEqualTo(POPUP_ID);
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
		Product product = Product.create(POPUP_ID, null, "아크릴 키링", 0, null, null);

		// then
		assertThat(product.getName()).isEqualTo("아크릴 키링");
		assertThat(product.getPrice()).isEqualTo(0);
		assertThat(product.getCategory()).isNull();
		assertThat(product.getDetail()).isNull();
		assertThat(product.getImage()).isNull();
	}

	@Test
	@DisplayName("상품 가격이 음수이면 INVALID_INPUT 예외가 발생한다")
	void createFailsWhenPriceIsNegative() {
		assertThatThrownBy(() -> Product.create(POPUP_ID, "문구", "스티커", -1, null, null))
			.isInstanceOfSatisfying(BusinessException.class, e ->
				assertThat(e.getErrorCode()).isEqualTo(ErrorCode.INVALID_INPUT));
	}

	@Test
	@DisplayName("상품 이름이 없거나 100자 초과되면 생성되지 않는다")
	void createFailsWhenNameIsInvalid() {
		assertThatThrownBy(() -> Product.create(POPUP_ID, "문구", null, 1000, null, null))
			.isInstanceOfSatisfying(BusinessException.class, e ->
				assertThat(e.getErrorCode()).isEqualTo(ErrorCode.INVALID_INPUT));

		assertThatThrownBy(() -> Product.create(POPUP_ID, "문구", " ", 1000, null, null))
			.isInstanceOfSatisfying(BusinessException.class, e ->
				assertThat(e.getErrorCode()).isEqualTo(ErrorCode.INVALID_INPUT));

		String name = "가".repeat(101);
		assertThatThrownBy(() -> Product.create(POPUP_ID, "문구", name, 1000, null, null))
			.isInstanceOfSatisfying(BusinessException.class, e ->
				assertThat(e.getErrorCode()).isEqualTo(ErrorCode.INVALID_INPUT));
	}

	@Test
	@DisplayName("문자열 길이가 최대 허용 길이이면 정상적으로 생성된다")
	void createsProductWhenFieldsHaveMaxLength() {
		String category = "가".repeat(30);
		String name = "가".repeat(100);
		String image = "a".repeat(500);

		Product product = Product.create(POPUP_ID, category, name, 1000, null, image);

		assertThat(product.getCategory()).isEqualTo(category);
		assertThat(product.getName()).isEqualTo(name);
		assertThat(product.getImage()).isEqualTo(image);
	}

	@Test
	@DisplayName("문자열 길이가 최대 길이를 초과하면 생성되지 않는다")
	void createFailsWhenFieldsExceedMaxLength() {
		String category = "가".repeat(31);
		String image = "a".repeat(501);

		assertThatThrownBy(() -> Product.create(POPUP_ID, category, "아크릴 키링", 1000, null, null))
			.isInstanceOfSatisfying(BusinessException.class, e ->
				assertThat(e.getErrorCode()).isEqualTo(ErrorCode.INVALID_INPUT));

		assertThatThrownBy(() -> Product.create(POPUP_ID, "문구", "아크릴 키링", 1000, null, image))
			.isInstanceOfSatisfying(BusinessException.class, e ->
				assertThat(e.getErrorCode()).isEqualTo(ErrorCode.INVALID_INPUT));
	}

	@Test
	@DisplayName("팝업 ID가 null이거나 0 이하이면 상품이 생성되지 않는다")
	void createFailsWhenPopupIdIsInvalid() {
		assertThatThrownBy(() -> Product.create(null, "문구", "스티커", 1000, null, null))
			.isInstanceOfSatisfying(BusinessException.class, e ->
				assertThat(e.getErrorCode()).isEqualTo(ErrorCode.INVALID_INPUT));

		assertThatThrownBy(() -> Product.create(0L, "문구", "스티커", 1000, null, null))
			.isInstanceOfSatisfying(BusinessException.class, e ->
				assertThat(e.getErrorCode()).isEqualTo(ErrorCode.INVALID_INPUT));

		assertThatThrownBy(() -> Product.create(-1L, "문구", "스티커", 1000, null, null))
			.isInstanceOfSatisfying(BusinessException.class, e ->
				assertThat(e.getErrorCode()).isEqualTo(ErrorCode.INVALID_INPUT));
	}
}