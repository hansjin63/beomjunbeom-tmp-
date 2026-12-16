package com.popupdrop.domain.popup.repository;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.popupdrop.domain.popup.entity.Popup;

import jakarta.persistence.LockModeType;

public interface PopupRepository extends JpaRepository<Popup, Long> {

	@Lock(LockModeType.PESSIMISTIC_WRITE)
	@Query("select p from Popup p where p.id = :id")
	Optional<Popup> findByIdForUpdate(@Param("id") Long id);
}
