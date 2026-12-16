package com.popupdrop.domain.product.dto;

import com.popupdrop.domain.product.entity.Product;

public record ProductListItemResponse(Long id, String name, int price, String image) {

	public static ProductListItemResponse from(Product product) {
		return new ProductListItemResponse(product.getId(), product.getName(), product.getPrice(), product.getImage());
	}
}
