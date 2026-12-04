package com.opensw.library.loan.strategy;

import org.springframework.stereotype.Component;

/**
 * Step 3. JVM 모니터 락으로 직렬화.
 * - 락 안에서 트랜잭션이 "커밋까지" 끝나야 하므로 @Transactional 메서드에 synchronized 를 붙이지 않고,
 *   트랜잭션 프록시(TransactionalLoanStrategy) 호출 전체를 감싼다.
 *   (synchronized @Transactional 은 락 해제 후 커밋되어 그 사이에 다른 스레드가 옛 값을 읽는다.)
 * - 락이 JVM 안에만 존재하므로 서버가 2대 이상이면 무력하다.
 */
@Component
public class SynchronizedLoanStrategy implements LoanStrategy {

	private final TransactionalLoanStrategy transactional;
	private final Object lock = new Object();

	public SynchronizedLoanStrategy(TransactionalLoanStrategy transactional) {
		this.transactional = transactional;
	}

	@Override
	public LoanStrategyType type() {
		return LoanStrategyType.SYNCHRONIZED;
	}

	@Override
	public Long borrow(Long memberId, Long bookId) {
		synchronized (lock) {
			return transactional.borrow(memberId, bookId);
		}
	}

	@Override
	public void returnBook(Long loanId) {
		synchronized (lock) {
			transactional.returnBook(loanId);
		}
	}
}
