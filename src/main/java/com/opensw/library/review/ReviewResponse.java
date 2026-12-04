package com.opensw.library.review;

import java.time.LocalDateTime;

/** 원본은 "익명N" 이름을 COUNT(*)+1 로 매겼지만 동시 작성 시 중복되므로, 작성자 이름 일부만 노출한다. */
public record ReviewResponse(Long id, Long bookId, Long memberId, String writer, int rating, String comment,
		LocalDateTime createdAt) {

	public static ReviewResponse from(Review review) {
		String name = review.getMember().getName();
		String masked = name.charAt(0) + "*".repeat(Math.max(1, name.length() - 1));
		return new ReviewResponse(review.getId(), review.getBook().getId(), review.getMember().getId(), masked, review.getRating(),
				review.getComment(), review.getCreatedAt());
	}
}
