package com.opensw.library.loan.strategy;

import org.springframework.stereotype.Component;

/**
 * Step 1. 원본 Python 구현과 같은 구조. 트랜잭션이 없어 save 하나하나가 각자 커밋된다.
 * - 중간에 실패하면 앞 단계의 변경이 남는다 (재고는 줄었는데 대출 기록이 없음).
 * - 동시 요청이 같은 값을 읽고 덮어쓴다 (Lost Update).
 */
@Component
public class NaiveLoanStrategy implements LoanStrategy {

	private final ReadModifyWriteLoanProcess process;

	public NaiveLoanStrategy(ReadModifyWriteLoanProcess process) {
		this.process = process;
	}

	@Override
	public LoanStrategyType type() {
		return LoanStrategyType.NAIVE;
	}

	@Override
	public Long borrow(Long memberId, Long bookId) {
		return process.borrow(memberId, bookId);
	}

	@Override
	public void returnBook(Long loanId) {
		process.returnBook(loanId);
	}
}
