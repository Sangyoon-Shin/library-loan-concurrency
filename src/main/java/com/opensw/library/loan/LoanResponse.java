package com.opensw.library.loan;

import java.time.LocalDate;
import java.time.LocalDateTime;

public record LoanResponse(Long id, Long memberId, Long bookId, String title, String author, String thumbnailUrl,
		LoanStatus status, LocalDateTime loanedAt, LocalDate dueDate, LocalDateTime returnedAt, long overdueDays) {

	public static LoanResponse of(Loan loan, LocalDate today) {
		return new LoanResponse(loan.getId(), loan.getMember().getId(), loan.getBook().getId(),
				loan.getBook().getTitle(), loan.getBook().getAuthor(), loan.getBook().getThumbnailUrl(),
				loan.getStatus(), loan.getLoanedAt(), loan.getDueDate(), loan.getReturnedAt(), loan.overdueDays(today));
	}
}
