package com.opensw.library.review;

import com.opensw.library.book.BookRepository;
import com.opensw.library.common.ErrorCode;
import com.opensw.library.common.LibraryException;
import com.opensw.library.member.Member;
import com.opensw.library.member.MemberRepository;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.List;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
public class ReviewService {

	private final ReviewRepository reviewRepository;
	private final MemberRepository memberRepository;
	private final BookRepository bookRepository;
	private final Clock clock;

	public ReviewService(ReviewRepository reviewRepository, MemberRepository memberRepository,
			BookRepository bookRepository, Clock clock) {
		this.reviewRepository = reviewRepository;
		this.memberRepository = memberRepository;
		this.bookRepository = bookRepository;
		this.clock = clock;
	}

	@Transactional
	public ReviewResponse create(Long bookId, ReviewRequest request) {
		Member member = memberRepository.findById(request.memberId())
				.filter(Member::isActive)
				.orElseThrow(() -> new LibraryException(ErrorCode.MEMBER_NOT_FOUND));
		var book = bookRepository.findById(bookId)
				.orElseThrow(() -> new LibraryException(ErrorCode.BOOK_NOT_FOUND));
		try {
			Review review = reviewRepository.saveAndFlush(
					new Review(member, book, request.rating(), request.comment(), LocalDateTime.now(clock)));
			return ReviewResponse.from(review);
		} catch (DataIntegrityViolationException e) {
			throw new LibraryException(ErrorCode.DUPLICATE_REVIEW);
		}
	}

	public List<ReviewResponse> findByBook(Long bookId) {
		return reviewRepository.findWithMemberByBookId(bookId).stream().map(ReviewResponse::from).toList();
	}

	@Transactional
	public void delete(Long reviewId, Long memberId) {
		Review review = reviewRepository.findById(reviewId)
				.orElseThrow(() -> new LibraryException(ErrorCode.REVIEW_NOT_FOUND));
		if (!review.getMember().getId().equals(memberId)) {
			throw new LibraryException(ErrorCode.FORBIDDEN);
		}
		reviewRepository.delete(review);
	}
}
