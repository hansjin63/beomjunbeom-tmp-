package com.popupdrop.domain.product.repository;

import org.springframework.data.jpa.repository.JpaRepository;

import com.popupdrop.domain.product.entity.Product;

public interface ProductRepositoty extends JpaRepository<Product, Long> {
}
