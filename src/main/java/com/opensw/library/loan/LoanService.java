package com.opensw.library.loan;

import com.opensw.library.common.ErrorCode;
import com.opensw.library.common.LibraryException;
import com.opensw.library.common.LibraryProperties;
import com.opensw.library.loan.strategy.LoanStrategy;
import com.opensw.library.loan.strategy.LoanStrategyType;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class LoanService {

	private final LoanStrategy strategy;
	private final LoanRepository loanRepository;
	private final LoanPolicy policy;
	private final LibraryProperties.Loan loanProperties;

	public LoanService(List<LoanStrategy> strategies, LibraryProperties properties, LoanRepository loanRepository,
			LoanPolicy policy) {
		Map<LoanStrategyType, LoanStrategy> byType = new EnumMap<>(LoanStrategyType.class);
		strategies.forEach(candidate -> byType.put(candidate.type(), candidate));
		this.strategy = byType.get(properties.loan().strategy());
		this.loanRepository = loanRepository;
		this.policy = policy;
		this.loanProperties = properties.loan();
	}

	public LoanStrategyType strategyType() {
		return strategy.type();
	}

	public LoanPolicyResponse policy() {
		return new LoanPolicyResponse(loanProperties.periodDays(), loanProperties.maxPerMember(), policy.today());
	}

	public LoanResponse borrow(LoanRequest request) {
		Long loanId = strategy.borrow(request.memberId(), request.bookId());
		return get(loanId);
	}

	public LoanResponse returnBook(Long loanId) {
		strategy.returnBook(loanId);
		return get(loanId);
	}

	@Transactional(readOnly = true)
	public LoanResponse get(Long loanId) {
		Loan loan = loanRepository.findWithBookById(loanId)
				.orElseThrow(() -> new LibraryException(ErrorCode.LOAN_NOT_FOUND));
		return LoanResponse.of(loan, policy.today());
	}

	@Transactional(readOnly = true)
	public List<LoanResponse> findByMember(Long memberId, LoanStatus status) {
		return loanRepository.findWithBookByMemberId(memberId, status).stream()
				.map(loan -> LoanResponse.of(loan, policy.today()))
				.toList();
	}
}
