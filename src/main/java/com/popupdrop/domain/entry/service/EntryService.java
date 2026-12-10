package com.popupdrop.domain.entry.service;

import java.time.Clock;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.popupdrop.domain.entry.dto.EntryStatusResponse;
import com.popupdrop.domain.entry.repository.EntryTicketRepository;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class EntryService {
	private final EntryTicketRepository entryTicketRepository;
	private final Clock clock;

	@Value("${popupdrop.entry.max-capacity}")
	private int maxCapacity;

	@Value("${popupdrop.entry.active-duration-minutes}")
	private long activeDurationMinutes;

	/*
	트랙 B(구매 직전) · 트랙 C(상품 조회 가드) 호출용
	TICKET_NOT_FOUND(E001), TICKET_NOT_ACTIVE(E002), TICKET_EXPIRED(E003) 예외 조건
	만료 시각 경과 시 지연 만료(EXPIRED) 전환
	*/
	@Transactional
	public void validateActive(Long popupId, Long memberId) {

		throw new UnsupportedOperationException("구현 예정");
	}

	/*
	트랙 B 구매 트랜잭션 내부에서 호출
	본인 입장권만 즉시 EXITED 전환 / 다음 대기자 승격은 분리(미수행)
	DB 락 순서 합의(Popup → Product/Stock → Orders → EntryTicket)
	*/
	@Transactional
	public void markExited(Long popupId, Long memberId) {
		throw new UnsupportedOperationException("구현 예정");
	}

	/*
	티켓팅 대기 등록
	이미 WAITING·ACTIVE 티켓이 있으면 기존 상태 반환
	정원 여유 시 즉시 ACTIVE, 초과 시 WAITING 순번 발급
	*/
	@Transactional
	public EntryStatusResponse enterQueue(Long popupId, Long memberId) {
		throw new UnsupportedOperationException("구현 예정");
	}

	/*
	폴링 상태 조회
	지연 만료 처리 후 빈자리만큼 앞 순번 WAITING 승격
	내 상태·앞 대기자 수·만료 시각 반환
	*/
	@Transactional
	public EntryStatusResponse getQueueStatus(Long popupId, Long memberId) {
		throw new UnsupportedOperationException("구현 예정");
	}

	// 사용자 자발적 퇴장 시 본인 입장권 EXITED 전환
	@Transactional
	public void exitQueue(Long popupId, Long memberId) {
		throw new UnsupportedOperationException("구현 예정");
	}
}
