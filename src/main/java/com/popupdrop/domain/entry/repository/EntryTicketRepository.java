package com.popupdrop.domain.entry.repository;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import com.popupdrop.domain.entry.entity.EntryStatus;
import com.popupdrop.domain.entry.entity.EntryTicket;

public interface EntryTicketRepository extends JpaRepository<EntryTicket, Long> {
	//popupId+memberId가 일치하는 것중 가장 큰(최신) 1건 조회
	Optional<EntryTicket> findTopByPopupIdAndMemberIdOrderByIdDesc(Long popupId, Long memberId);

	//만료시각 지난 입장권 처리
	List<EntryTicket> findByPopupIdAndStatusAndExpiresAtLessThanEqual(Long popupId, EntryStatus status,
		LocalDateTime now);

	//현재 입장 인원 조회
	long countByPopupIdAndStatus(Long popupId, EntryStatus status);

	//현재 마지막 순번 조회
	Optional<EntryTicket> findTopByPopupIdOrderByNumberDesc(Long popupId);

	//앞에서부터 대기 N명 조회
	List<EntryTicket> findByPopupIdAndStatusOrderByNumberAsc(Long popupId, EntryStatus status, Pageable pageable);

	//현재 순번보다 앞 인원 조회
	long countByPopupIdAndStatusAndNumberLessThan(Long popupId, EntryStatus status, Long number);
}
