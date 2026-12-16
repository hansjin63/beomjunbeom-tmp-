package com.popupdrop.domain.entry.entity;

import java.time.LocalDateTime;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Getter
@Entity
@Table(name = "entry_ticket")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class EntryTicket {
	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@Column(name = "popup_id", nullable = false)
	private Long popupId;

	@Column(name = "member_id", nullable = false)
	private Long memberId;

	@Column(name = "number", nullable = false)
	private Long number;

	@Enumerated(EnumType.STRING)
	@Column(name = "status", nullable = false, length = 20)
	private EntryStatus status;

	@Column(name = "created_at", nullable = false, updatable = false)
	private LocalDateTime createdAt;

	@Column(name = "entered_at", nullable = true)
	private LocalDateTime enteredAt;

	@Column(name = "expires_at", nullable = true)
	private LocalDateTime expiresAt;

	public EntryTicket(Long popupId, Long memberId, Long number, LocalDateTime createdAt) {
		this.popupId = popupId;
		this.memberId = memberId;
		this.number = number;
		this.status = EntryStatus.WAITING;
		this.createdAt = createdAt;
		this.enteredAt = null;
		this.expiresAt = null;
	}

	public void enter(LocalDateTime enteredAt, LocalDateTime expiresAt) {
		if (this.status != EntryStatus.WAITING) {
			throw new IllegalStateException("입장 대기 상태에서만 입장할수 있습니다. 현재 상태: " + this.status);
		}
		this.enteredAt = enteredAt;
		this.expiresAt = expiresAt;
		this.status = EntryStatus.ACTIVE;
	}

	//정각에도 만료포함
	public boolean isExpired(LocalDateTime now) {
		return this.expiresAt != null && !now.isBefore(expiresAt);
	}

	//이미 종료된 기록들은 보존하고 입장과 대기중인 인원들만 완료처리
	public void finish() {
		if (this.status == EntryStatus.ACTIVE || this.status == EntryStatus.WAITING) {
			this.status = EntryStatus.CLOSED;
		}
	}

	public void exit() {
		if (this.status != EntryStatus.ACTIVE) {
			throw new IllegalStateException("입장권이 활성화된 상태에서만 나갈 수 있습니다. 현재 상태: " + this.status);
		}
		this.status = EntryStatus.EXITED;
	}

	public void expire() {
		if (this.status != EntryStatus.ACTIVE) {
			throw new IllegalStateException("입장권이 활성화된 상태에서만 만료될수 있습니다. 현재 상태: " + this.status);
		}
		this.status = EntryStatus.EXPIRED;
	}

}
