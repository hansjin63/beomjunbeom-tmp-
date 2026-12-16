package com.popupdrop.domain.entry.service;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.popupdrop.domain.entry.dto.EntryStatusResponse;
import com.popupdrop.domain.entry.entity.EntryStatus;
import com.popupdrop.domain.entry.entity.EntryTicket;
import com.popupdrop.domain.entry.repository.EntryTicketRepository;
import com.popupdrop.domain.popup.repository.PopupRepository;
import com.popupdrop.global.error.BusinessException;
import com.popupdrop.global.error.ErrorCode;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class EntryService {
	private final EntryTicketRepository entryTicketRepository;
	private final PopupRepository popupRepository;
	private final Clock clock;

	@Value("${popupdrop.entry.max-capacity}")
	private int maxCapacity;

	@Value("${popupdrop.entry.active-duration-minutes}")
	private long activeDurationMinutes;

	/*
	공용 헬퍼 함수
	*/
	private EntryTicket findValidActiveTicket(Long popupId, Long memberId) {
		LocalDateTime now = LocalDateTime.now(clock);

		EntryTicket ticket = entryTicketRepository
			.findTopByPopupIdAndMemberIdOrderByIdDesc(popupId, memberId)
			.orElseThrow(() -> new BusinessException(ErrorCode.TICKET_NOT_FOUND));

		if (ticket.getStatus() == EntryStatus.EXPIRED) {
			throw new BusinessException(ErrorCode.TICKET_EXPIRED);
		}

		if (ticket.getStatus() != EntryStatus.ACTIVE) {
			throw new BusinessException(ErrorCode.TICKET_NOT_ACTIVE);
		}

		if (ticket.isExpired(now)) {
			throw new BusinessException(ErrorCode.TICKET_EXPIRED);
		}

		return ticket;
	}

	private void expireOverdueTickets(Long popupId, LocalDateTime now) {
		List<EntryTicket> tickets = entryTicketRepository.findByPopupIdAndStatusAndExpiresAtLessThanEqual(popupId,
			EntryStatus.ACTIVE, now);
		for (EntryTicket ticket : tickets) {
			ticket.expire();
		}
	}

	private void promoteWaitingTickets(Long popupId, LocalDateTime now) {
		long remains = maxCapacity - entryTicketRepository.countByPopupIdAndStatus(popupId, EntryStatus.ACTIVE);
		if (remains > 0) {
			List<EntryTicket> tickets = entryTicketRepository.findByPopupIdAndStatusOrderByNumberAsc(popupId,
				EntryStatus.WAITING,
				PageRequest.of(0, (int)remains));
			for (EntryTicket ticket : tickets) {
				ticket.enter(now, now.plusMinutes(activeDurationMinutes));
			}
		}
	}

	private Long countPeopleAhead(EntryTicket ticket) {
		if (ticket.getStatus() != EntryStatus.WAITING) {
			return 0L;
		}
		return entryTicketRepository.countByPopupIdAndStatusAndNumberLessThan(ticket.getPopupId(), EntryStatus.WAITING,
			ticket.getNumber());

	}

	private void lockPopup(Long popupId) {
		popupRepository.findByIdForUpdate(popupId)
			.orElseThrow(() -> new BusinessException(ErrorCode.POPUP_NOT_FOUND));
	}

	/*
	트랙 B(구매 직전) · 트랙 C(상품 조회 가드) 호출용
	TICKET_NOT_FOUND(E001), TICKET_NOT_ACTIVE(E002), TICKET_EXPIRED(E003) 예외 조건
	만료 시각 경과 시 TICKET_EXPIRED 예외 발생 (DB 상태 정리는 대기열 진입/폴링 시 지연 만료로 처리)
	*/
	@Transactional(readOnly = true)
	public void validateActive(Long popupId, Long memberId) {
		findValidActiveTicket(popupId, memberId);
	}

	/*
	트랙 B 구매 트랜잭션 내부에서 호출
	본인 입장권만 즉시 EXITED 전환 / 다음 대기자 승격은 분리(미수행)
	DB 락 순서 합의(Popup → Product/Stock → Orders → EntryTicket)
	*/
	@Transactional
	public void markExited(Long popupId, Long memberId) {
		EntryTicket ticket = findValidActiveTicket(popupId, memberId);
		ticket.exit();
	}

	/*
	티켓팅 대기 등록
	이미 WAITING·ACTIVE 티켓이 있으면 기존 상태 반환
	정원 여유 시 즉시 ACTIVE, 초과 시 WAITING 순번 발급
	*/
	@Transactional
	public EntryStatusResponse enterQueue(Long popupId, Long memberId) {
		lockPopup(popupId);
		LocalDateTime now = LocalDateTime.now(clock);
		expireOverdueTickets(popupId, now);
		promoteWaitingTickets(popupId, now);
		Optional<EntryTicket> checkTicket = entryTicketRepository.findTopByPopupIdAndMemberIdOrderByIdDesc(popupId,
			memberId);
		if (checkTicket.isPresent() && (checkTicket.get().getStatus() == EntryStatus.ACTIVE
			|| checkTicket.get().getStatus() == EntryStatus.WAITING)) {
			return EntryStatusResponse.of(checkTicket.get(), countPeopleAhead(checkTicket.get()));
		}
		long nextNum = entryTicketRepository.findTopByPopupIdOrderByNumberDesc(popupId)
			.map(t -> t.getNumber() + 1L)
			.orElse(1L);
		EntryTicket ticket = new EntryTicket(popupId, memberId, nextNum, now);
		long remains = maxCapacity - entryTicketRepository.countByPopupIdAndStatus(popupId, EntryStatus.ACTIVE);
		if (remains > 0) {
			ticket.enter(now, now.plusMinutes(activeDurationMinutes));
		}
		EntryTicket save = entryTicketRepository.save(ticket);
		return EntryStatusResponse.of(save, countPeopleAhead(save));

	}

	/*
	폴링 상태 조회
	지연 만료 처리 후 빈자리만큼 앞 순번 WAITING 승격
	내 상태·앞 대기자 수·만료 시각 반환
	*/
	@Transactional
	public EntryStatusResponse getQueueStatus(Long popupId, Long memberId) {
		lockPopup(popupId);
		LocalDateTime now = LocalDateTime.now(clock);
		expireOverdueTickets(popupId, now);
		promoteWaitingTickets(popupId, now);
		EntryTicket ticket = entryTicketRepository
			.findTopByPopupIdAndMemberIdOrderByIdDesc(popupId, memberId)
			.orElseThrow(() -> new BusinessException(ErrorCode.TICKET_NOT_FOUND));
		return EntryStatusResponse.of(ticket, countPeopleAhead(ticket));
	}

	// 사용자 자발적 퇴장 시 본인 입장권 EXITED 전환
	@Transactional
	public void exitQueue(Long popupId, Long memberId) {
		markExited(popupId, memberId);
	}
}
