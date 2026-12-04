package com.opensw.library.member;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record SignupRequest(
		@NotBlank @Size(max = 50) String loginId,
		@NotBlank @Size(min = 4, max = 64) String password,
		@NotBlank @Size(max = 50) String name,
		@NotBlank @Email @Size(max = 100) String email) {
}
