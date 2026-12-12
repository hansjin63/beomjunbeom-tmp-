package com.popupdrop.domain.entry.entity;

// 구매완료와 같이 확실한 퇴장은 exited, expired는 최후의 안전장치
public enum EntryStatus {
	WAITING, ACTIVE, EXITED, EXPIRED, CLOSED
}
