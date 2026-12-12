package com.popupdrop.domain.product.entity;

import com.popupdrop.global.entity.BaseTimeEntity;
import com.popupdrop.global.error.BusinessException;
import com.popupdrop.global.error.ErrorCode;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Entity
@Table(name = "product")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Product extends BaseTimeEntity {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@Column(length = 30)
	private String category;

	@Column(nullable = false, length = 100)
	private String name;

	@Column(nullable = false)
	private int price;

	@Column(name = "popup_id", nullable = false)
	private Long popupId;

	@Column(columnDefinition = "TEXT")
	private String detail;

	@Column(length = 500)
	private String image;

	public static Product create(Long popupId, String category, String name, int price, String detail, String image) {
		if (name == null || name.isBlank()) {
			throw new BusinessException(ErrorCode.INVALID_INPUT, "상품 이름은 필수입니다.");
		}
		if (name.length() > 100) {
			throw new BusinessException(ErrorCode.INVALID_INPUT, "상품 이름은 100자 이하여야 합니다.");
		}
		if (price < 0) {
			throw new BusinessException(ErrorCode.INVALID_INPUT, "상품 가격은 0원 이상이어야 합니다.");
		}
		if (category != null && category.length() > 30) {
			throw new BusinessException(ErrorCode.INVALID_INPUT, "카테고리는 30자 이하여야 합니다.");
		}
		if (image != null && image.length() > 500) {
			throw new BusinessException(ErrorCode.INVALID_INPUT, "이미지 경로는 500자 이하여야 합니다.");
		}
		if (popupId == null || popupId <= 0) {
			throw new BusinessException(ErrorCode.INVALID_INPUT, "유효한 팝업 ID가 필요합니다.");
		}
		Product product = new Product();
		product.popupId = popupId;
		product.category = category;
		product.name = name;
		product.price = price;
		product.detail = detail;
		product.image = image;
		return product;
	}
}
