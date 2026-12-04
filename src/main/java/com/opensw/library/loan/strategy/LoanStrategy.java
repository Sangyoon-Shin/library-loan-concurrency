package com.opensw.library.loan.strategy;

public interface LoanStrategy {

	LoanStrategyType type();

	/** @return 생성된 대출 ID */
	Long borrow(Long memberId, Long bookId);

	void returnBook(Long loanId);
}
