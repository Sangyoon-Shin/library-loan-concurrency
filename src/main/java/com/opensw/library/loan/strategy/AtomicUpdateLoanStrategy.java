package com.opensw.library.loan.strategy;

import com.opensw.library.book.BookRepository;
import com.opensw.library.common.ErrorCode;
import com.opensw.library.common.LibraryException;
import com.opensw.library.loan.Loan;
import com.opensw.library.loan.LoanPolicy;
import com.opensw.library.loan.LoanRepository;
import com.opensw.library.loan.LoanStatus;
import com.opensw.library.member.Member;
import com.opensw.library.member.MemberRepository;
import com.opensw.library.member.MemberStatus;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Step 5. 조건부 원자적 UPDATE.
 * <pre>UPDATE book SET available_quantity = available_quantity - 1 WHERE id = ? AND available_quantity > 0</pre>
 * - 검사와 변경이 한 문장이라 사이에 끼어들 틈이 없다. 영향받은 행 수가 0 이면 실패.
 * - 별도 SELECT ... FOR UPDATE 왕복이 없고, 핫 로우(book) 락은 마지막에 잡아 커밋까지 보유 시간이 가장 짧다.
 * - 여러 행을 바꾸므로 트랜잭션은 여전히 필요하다: 뒤 단계 실패 시 앞 단계 UPDATE 를 롤백.
 */
@Component
public class AtomicUpdateLoanStrategy implements LoanStrategy {

	private final MemberRepository memberRepository;
	private final BookRepository bookRepository;
	private final LoanRepository loanRepository;
	private final LoanPolicy policy;

	public AtomicUpdateLoanStrategy(MemberRepository memberRepository, BookRepository bookRepository,
			LoanRepository loanRepository, LoanPolicy policy) {
		this.memberRepository = memberRepository;
		this.bookRepository = bookRepository;
		this.loanRepository = loanRepository;
		this.policy = policy;
	}

	@Override
	public LoanStrategyType type() {
		return LoanStrategyType.ATOMIC_UPDATE;
	}

	@Override
	@Transactional
	public Long borrow(Long memberId, Long bookId) {
		policy.checkNotOverdue(memberId);
		policy.checkNotBorrowing(memberId, bookId);

		// 1) 회원 대출 한도 (경합이 적은 행 먼저)
		if (memberRepository.increaseLoanCountAtomically(memberId, MemberStatus.ACTIVE) == 0) {
			throw memberFailure(memberId);
		}
		// 2) 도서 재고 (경합이 심한 행은 최대한 늦게 잠근다). 실패하면 1) 도 롤백된다.
		if (bookRepository.decreaseStockAtomically(bookId) == 0) {
			throw new LibraryException(bookRepository.existsById(bookId)
					? ErrorCode.OUT_OF_STOCK
					: ErrorCode.BOOK_NOT_FOUND);
		}
		// 3) 이력 INSERT. UPDATE 가 먼저 X 락을 잡았으므로 FK 검사로 인한 락 승격 데드락이 없다.
		Loan loan = policy.newLoan(memberRepository.getReferenceById(memberId),
				bookRepository.getReferenceById(bookId));
		return policy.save(loan).getId();
	}

	@Override
	@Transactional
	public void returnBook(Long loanId) {
		Loan loan = loanRepository.findById(loanId)
				.orElseThrow(() -> new LibraryException(ErrorCode.LOAN_NOT_FOUND));
		Long memberId = loan.getMember().getId();
		Long bookId = loan.getBook().getId();

		// 부모 행(member → book)의 X 락을 먼저 잡고 loan 을 마지막에 갱신한다 (대출과 같은 잠금 순서).
		// loan 을 먼저 UPDATE 하면 status 가 FK 인덱스(book_id, status)에 포함되어 있어 InnoDB 가 FK 를 재검사하며
		// book 행에 S 락을 건다. 이어지는 book UPDATE 의 S→X 승격이 동시 반납끼리 데드락을 만든다.
		memberRepository.decreaseLoanCountAtomically(memberId);
		bookRepository.increaseStockAtomically(bookId);
		if (loanRepository.markReturnedAtomically(loanId, LoanStatus.LOANED, LoanStatus.RETURNED,
				policy.now()) == 0) {
			// 이미 반납됨: 위의 두 UPDATE 는 예외로 롤백된다.
			throw new LibraryException(ErrorCode.ALREADY_RETURNED);
		}
	}

	private LibraryException memberFailure(Long memberId) {
		Member member = memberRepository.findById(memberId)
				.orElseThrow(() -> new LibraryException(ErrorCode.MEMBER_NOT_FOUND));
		return new LibraryException(member.isActive() ? ErrorCode.LOAN_LIMIT_EXCEEDED : ErrorCode.MEMBER_WITHDRAWN);
	}
}
