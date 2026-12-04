package com.opensw.library.loan.strategy;

import com.opensw.library.book.Book;
import com.opensw.library.book.BookRepository;
import com.opensw.library.common.ErrorCode;
import com.opensw.library.common.LibraryException;
import com.opensw.library.loan.Loan;
import com.opensw.library.loan.LoanPolicy;
import com.opensw.library.loan.LoanRepository;
import com.opensw.library.member.Member;
import com.opensw.library.member.MemberRepository;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Step 4. 행 단위 잠금 (SELECT ... FOR UPDATE).
 * - 락이 DB 에 있으므로 서버 대수와 무관하게 동작한다.
 * - 잠금 순서를 항상 loan → member → book 으로 고정해 데드락을 피한다.
 * - 대신 잠금을 쥔 채로 "조회 → 검사 → UPDATE → INSERT → COMMIT" 왕복을 모두 수행하므로
 *   인기 도서(핫 로우)에 요청이 몰리면 대기열이 길어진다.
 */
@Component
public class PessimisticLockLoanStrategy implements LoanStrategy {

	private final MemberRepository memberRepository;
	private final BookRepository bookRepository;
	private final LoanRepository loanRepository;
	private final LoanPolicy policy;

	public PessimisticLockLoanStrategy(MemberRepository memberRepository, BookRepository bookRepository,
			LoanRepository loanRepository, LoanPolicy policy) {
		this.memberRepository = memberRepository;
		this.bookRepository = bookRepository;
		this.loanRepository = loanRepository;
		this.policy = policy;
	}

	@Override
	public LoanStrategyType type() {
		return LoanStrategyType.PESSIMISTIC_LOCK;
	}

	@Override
	@Transactional
	public Long borrow(Long memberId, Long bookId) {
		Member member = memberRepository.findByIdForUpdate(memberId)
				.orElseThrow(() -> new LibraryException(ErrorCode.MEMBER_NOT_FOUND));
		policy.checkNotOverdue(memberId);
		policy.checkNotBorrowing(memberId, bookId);
		member.increaseLoanCount();

		Book book = bookRepository.findByIdForUpdate(bookId)
				.orElseThrow(() -> new LibraryException(ErrorCode.BOOK_NOT_FOUND));
		book.decreaseStock();

		// 두 부모 행의 X 락을 이미 쥐고 있으므로 INSERT 의 FK 검사(S 락)와 충돌하지 않는다.
		return policy.save(policy.newLoan(member, book)).getId();
	}

	@Override
	@Transactional
	public void returnBook(Long loanId) {
		Loan loan = loanRepository.findByIdForUpdate(loanId)
				.orElseThrow(() -> new LibraryException(ErrorCode.LOAN_NOT_FOUND));
		loan.markReturned(policy.now());

		memberRepository.findByIdForUpdate(loan.getMember().getId())
				.orElseThrow(() -> new LibraryException(ErrorCode.MEMBER_NOT_FOUND))
				.decreaseLoanCount();
		bookRepository.findByIdForUpdate(loan.getBook().getId())
				.orElseThrow(() -> new LibraryException(ErrorCode.BOOK_NOT_FOUND))
				.increaseStock();
	}
}
