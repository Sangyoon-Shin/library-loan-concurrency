package com.opensw.library.loan.strategy;

import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Step 2. 같은 로직을 하나의 트랜잭션으로 묶었다.
 * - 원자성(All or Nothing) 확보: 중간 실패 시 전부 롤백.
 * - 격리 수준(MySQL 기본 REPEATABLE READ)만으로는 Lost Update 를 막지 못한다.
 *   일반 SELECT 는 스냅샷을 읽고, UPDATE 는 애플리케이션이 계산한 "고정 값"을 쓰기 때문.
 */
@Component
public class TransactionalLoanStrategy implements LoanStrategy {

	private final ReadModifyWriteLoanProcess process;

	public TransactionalLoanStrategy(ReadModifyWriteLoanProcess process) {
		this.process = process;
	}

	@Override
	public LoanStrategyType type() {
		return LoanStrategyType.TRANSACTIONAL;
	}

	@Override
	@Transactional
	public Long borrow(Long memberId, Long bookId) {
		return process.borrow(memberId, bookId);
	}

	@Override
	@Transactional
	public void returnBook(Long loanId) {
		process.returnBook(loanId);
	}
}
