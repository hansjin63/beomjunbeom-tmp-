package com.popupdrop.domain.member.entity;

import java.time.LocalDate;

import org.hibernate.annotations.ColumnDefault;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import com.popupdrop.global.entity.BaseTimeEntity;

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

@Entity
@Table(name = "member")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Member extends BaseTimeEntity {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@Column(nullable = false, length = 50)
	private String name;

	@Column(nullable = false, unique = true, length = 100)
	private String email;

	@Column(nullable = false, unique = true, length = 50)
	private String idName;

	@Column(nullable = false)
	private String passwordHash;

	private LocalDate birthDate;

	@Enumerated(EnumType.STRING)
	@JdbcTypeCode(SqlTypes.VARCHAR)
	@ColumnDefault("'CUSTOMER'")
	@Column(nullable = false, length = 20)
	private MemberRole role = MemberRole.CUSTOMER;

	@Column(length = 20)
	private String phoneNumber;

	private String address;

	public static Member createCustomer(String name, String email, String idName, String passwordHash,
		LocalDate birthDate, String phoneNumber, String address) {
		Member member = new Member();
		member.name = name;
		member.email = email;
		member.idName = idName;
		member.passwordHash = passwordHash;
		member.birthDate = birthDate;
		member.phoneNumber = phoneNumber;
		member.address = address;
		return member;
	}

	public static Member createAdmin(String name, String email, String idName, String passwordHash) {
		Member member = createCustomer(name, email, idName, passwordHash,
			null, null, null);

		member.role = MemberRole.ADMIN;

		return member;
	}
}
