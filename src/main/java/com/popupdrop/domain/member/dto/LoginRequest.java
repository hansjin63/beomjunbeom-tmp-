package com.popupdrop.domain.member.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record LoginRequest(
	@NotBlank(message = "아이디는 필수입니다.")
	@Size(max = 50, message = "아이디는 50자 이하여야 합니다.")
	String idName,

	@NotBlank(message = "비밀번호는 필수입니다.")
	String password
) {
}
