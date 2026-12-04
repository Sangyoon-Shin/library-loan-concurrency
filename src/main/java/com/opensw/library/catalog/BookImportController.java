package com.opensw.library.catalog;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class BookImportController {

	private final BookImportService importService;

	public BookImportController(BookImportService importService) {
		this.importService = importService;
	}

	/** 예: POST /api/admin/books/import?query=자바&pages=3 */
	@PostMapping("/api/admin/books/import")
	public BookImportResponse importBooks(@RequestParam String query,
			@RequestParam(defaultValue = "1") @Min(1) @Max(50) int pages) {
		return importService.importBooks(query, pages);
	}
}
