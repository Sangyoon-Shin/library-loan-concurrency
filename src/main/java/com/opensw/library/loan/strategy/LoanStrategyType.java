package com.opensw.library.loan.strategy;

/** 단계적 개선 순서 그대로 나열 (Step 1 ~ 5). */
public enum LoanStrategyType {
	/** Step 1. 원본 Python 그대로: 트랜잭션 없이 단계마다 커밋 */
	NAIVE,
	/** Step 2. @Transactional : 실패 시 롤백은 보장, 경쟁 조건은 그대로 */
	TRANSACTIONAL,
	/** Step 3. JVM synchronized : 서버 1대에서만 안전 */
	SYNCHRONIZED,
	/** Step 4. SELECT ... FOR UPDATE 행 단위 잠금 */
	PESSIMISTIC_LOCK,
	/** Step 5. 조건부 원자적 UPDATE (영향받은 행 수로 성공 판정) */
	ATOMIC_UPDATE
}
