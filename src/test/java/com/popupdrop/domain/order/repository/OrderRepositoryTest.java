package com.popupdrop.domain.order.repository;

import static org.assertj.core.api.Assertions.*;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

import com.popupdrop.domain.member.entity.Member;
import com.popupdrop.domain.member.repository.MemberRepository;
import com.popupdrop.domain.order.entity.Orders;

import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;

@SpringBootTest
@Transactional
class OrderRepositoryTest {

	@Autowired
	private OrderRepository orderRepository;

	@Autowired
	private MemberRepository memberRepository;

	@PersistenceContext
	private EntityManager entityManager;

	@Test
	@DisplayName("본인의 주문만 주문 시각이 최신인 순서대로 조회한다")
	void findsOnlyMemberOrdersOrderedByLatest() {
		// given
		Member member = saveMember();
		Member otherMember = saveMember();

		LocalDateTime now = LocalDateTime.of(2026, 12, 17, 10, 0);

		Orders latestOrder = saveOrder(member.getId(), now);
		saveOrder(otherMember.getId(), now.minusMinutes(10));
		Orders oldestOrder = saveOrder(member.getId(), now.minusHours(1));

		entityManager.flush();
		entityManager.clear();

		// when
		List<Orders> orders = orderRepository
			.findAllByMemberIdOrderByOrderedAtDescIdDesc(member.getId());

		// then
		assertThat(orders)
			.extracting(Orders::getId)
			.containsExactly(latestOrder.getId(), oldestOrder.getId());
	}

	@Test
	@DisplayName("주문 시각이 동일하면 주문 ID 내림차순으로 조회한다")
	void findsOrdersByIdDescendingWhenOrderedAtIsSame() {
		// given
		Member member = saveMember();

		LocalDateTime now = LocalDateTime.of(2026, 12, 17, 10, 0);

		Orders firstOrder = saveOrder(member.getId(), now);
		Orders secondOrder = saveOrder(member.getId(), now);

		entityManager.flush();
		entityManager.clear();

		// when
		List<Orders> orders = orderRepository
			.findAllByMemberIdOrderByOrderedAtDescIdDesc(member.getId());

		// then
		assertThat(orders)
			.extracting(Orders::getId)
			.containsExactly(secondOrder.getId(), firstOrder.getId());
	}

	@Test
	@DisplayName("본인의 주문 내역이 없으면 빈 리스트를 반환한다")
	void returnsEmptyListWhenMemberHasNoOrders() {
		// given
		Member member = saveMember();
		Member otherMember = saveMember();

		saveOrder(otherMember.getId(), LocalDateTime.of(2026, 12, 17, 10, 0));

		entityManager.flush();
		entityManager.clear();

		// when
		List<Orders> orders = orderRepository
			.findAllByMemberIdOrderByOrderedAtDescIdDesc(member.getId());

		// then
		assertThat(orders).isEmpty();
	}

	private Member saveMember() {
		String idName = UUID.randomUUID().toString();

		return memberRepository.save(Member.createCustomer(
			"테스트 회원",
			idName + "@example.com",
			idName,
			"encoded-password",
			null,
			null,
			null
		));
	}

	private Orders saveOrder(Long memberId, LocalDateTime orderedAt) {
		return orderRepository.save(Orders.create(
			memberId,
			UUID.randomUUID().toString(),
			8000,
			"서울시 테스트 주소",
			orderedAt
		));
	}
}