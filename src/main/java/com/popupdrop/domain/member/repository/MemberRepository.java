package com.popupdrop.domain.member.repository;

import org.springframework.data.jpa.repository.JpaRepository;

import com.popupdrop.domain.member.entity.Member;

public interface MemberRepository extends JpaRepository<Member, Long> {
}
