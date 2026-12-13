package com.popupdrop.domain.popup.repository;

import org.springframework.data.jpa.repository.JpaRepository;

import com.popupdrop.domain.popup.entity.Popup;

public interface PopupRepository extends JpaRepository<Popup, Long> {
}
