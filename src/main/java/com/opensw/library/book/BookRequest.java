package com.opensw.library.book;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record BookRequest(
		@NotBlank @Pattern(regexp = "\\d{13}", message = "ISBN-13 숫자 13자리") String isbn,
		@NotBlank @Size(max = 500) String title,
		@NotBlank @Size(max = 300) String author,
		@Size(max = 200) String publisher,
		Integer publishedYear,
		@Min(0) int quantity) {
}
