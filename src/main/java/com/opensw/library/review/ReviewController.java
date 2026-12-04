package com.opensw.library.review;

import jakarta.validation.Valid;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class ReviewController {

	private final ReviewService reviewService;

	public ReviewController(ReviewService reviewService) {
		this.reviewService = reviewService;
	}

	@PostMapping("/api/books/{bookId}/reviews")
	public ResponseEntity<ReviewResponse> create(@PathVariable Long bookId,
			@Valid @RequestBody ReviewRequest request) {
		return ResponseEntity.status(HttpStatus.CREATED).body(reviewService.create(bookId, request));
	}

	@GetMapping("/api/books/{bookId}/reviews")
	public List<ReviewResponse> findByBook(@PathVariable Long bookId) {
		return reviewService.findByBook(bookId);
	}

	@DeleteMapping("/api/reviews/{id}")
	public ResponseEntity<Void> delete(@PathVariable Long id, @RequestParam Long memberId) {
		reviewService.delete(id, memberId);
		return ResponseEntity.noContent().build();
	}
}
