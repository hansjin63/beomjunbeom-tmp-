package com.popupdrop.domain.entry.repository;

import org.springframework.data.jpa.repository.JpaRepository;

import com.popupdrop.domain.entry.entity.EntryTicket;

public interface EntryTicketRepository extends JpaRepository<EntryTicket, Long> {
}
