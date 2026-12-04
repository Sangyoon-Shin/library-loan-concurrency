package com.opensw.library.member;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record MemberUpdateRequest(
		@NotBlank @Size(max = 50) String name,
		@NotBlank @Email @Size(max = 100) String email) {
}
