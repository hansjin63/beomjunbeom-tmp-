package com.popupdrop.domain.entry.controller;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.bind.annotation.SessionAttribute;

import com.popupdrop.domain.entry.dto.EntryStatusResponse;
import com.popupdrop.domain.entry.service.EntryService;
import com.popupdrop.global.constant.SessionConst;
import com.popupdrop.global.error.BusinessException;
import com.popupdrop.global.error.ErrorCode;

import lombok.RequiredArgsConstructor;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/popups/{popupId}/queue")
public class EntryController {

	private final EntryService entryService;

	@PostMapping
	public ResponseEntity<EntryStatusResponse> enter(
		@PathVariable("popupId") Long popupId,
		@SessionAttribute(name = SessionConst.LOGIN_MEMBER_ID, required = false) Long memberId
	) {
		validateLogin(memberId);
		return ResponseEntity.ok(entryService.enterQueue(popupId, memberId));
	}

	@GetMapping("/status")
	public ResponseEntity<EntryStatusResponse> status(
		@PathVariable("popupId") Long popupId,
		@SessionAttribute(name = SessionConst.LOGIN_MEMBER_ID, required = false) Long memberId
	) {
		validateLogin(memberId);
		return ResponseEntity.ok(entryService.getQueueStatus(popupId, memberId));
	}

	@PostMapping("/exit")
	public ResponseEntity<Void> exit(
		@PathVariable("popupId") Long popupId,
		@SessionAttribute(name = SessionConst.LOGIN_MEMBER_ID, required = false) Long memberId
	) {
		validateLogin(memberId);
		entryService.exitQueue(popupId, memberId);
		return ResponseEntity.noContent().build();
	}

	private void validateLogin(Long memberId) {
		if (memberId == null) {
			throw new BusinessException(ErrorCode.UNAUTHORIZED);
		}
	}
}
