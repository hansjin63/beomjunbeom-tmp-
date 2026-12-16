package com.popupdrop.domain.entry.dto;

import java.time.LocalDateTime;

import com.popupdrop.domain.entry.entity.EntryTicket;

public record EntryStatusResponse(
	Long id,
	Long popupId,
	Long number,
	String status,
	long peopleAhead,
	LocalDateTime expiresAt
) {
	public static EntryStatusResponse of(EntryTicket ticket, long peopleAhead) {
		return new EntryStatusResponse(
			ticket.getId(),
			ticket.getPopupId(),
			ticket.getNumber(),
			ticket.getStatus().name(),
			peopleAhead,
			ticket.getExpiresAt()
		);
	}
}
