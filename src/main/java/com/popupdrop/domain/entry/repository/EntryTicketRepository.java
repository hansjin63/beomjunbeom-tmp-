package com.popupdrop.domain.entry.repository;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import com.popupdrop.domain.entry.entity.EntryTicket;

public interface EntryTicketRepository extends JpaRepository<EntryTicket, Long> {
	//popupId+memberId가 일치하는 것중 가장 큰(최신) 1건 조회
	Optional<EntryTicket> findTopByPopupIdAndMemberIdOrderByIdDesc(Long popupId, Long memberId);
}
