package com.opensw.library.book;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record BookUpdateRequest(
		@NotBlank @Size(max = 500) String title,
		@NotBlank @Size(max = 300) String author,
		@Size(max = 200) String publisher,
		Integer publishedYear,
		@Min(0) Integer totalQuantity) {
}
