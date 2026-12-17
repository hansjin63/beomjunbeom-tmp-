package com.popupdrop.domain.order.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import com.popupdrop.domain.order.entity.Orders;

public interface OrderRepository extends JpaRepository<Orders, Long> {

	Optional<Orders> findByMemberIdAndIdempotencyKey(Long memberId, String idempotencyKey);

	List<Orders> findAllByMemberIdOrderByOrderedAtDescIdDesc(Long memberId);
}
