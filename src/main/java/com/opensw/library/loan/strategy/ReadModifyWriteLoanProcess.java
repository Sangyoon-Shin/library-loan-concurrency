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

/**
 * 원본 Python 의 흐름 (읽기 → 애플리케이션에서 검사 → 계산한 값 쓰기).
 * 트랜잭션 경계를 갖지 않으며, NAIVE / TRANSACTIONAL / SYNCHRONIZED 전략이 감싸는 방식만 달리해 재사용한다.
 */
@Component
class ReadModifyWriteLoanProcess {

	private final MemberRepository memberRepository;
	private final BookRepository bookRepository;
	private final LoanRepository loanRepository;
	private final LoanPolicy policy;

	ReadModifyWriteLoanProcess(MemberRepository memberRepository, BookRepository bookRepository,
			LoanRepository loanRepository, LoanPolicy policy) {
		this.memberRepository = memberRepository;
		this.bookRepository = bookRepository;
		this.loanRepository = loanRepository;
		this.policy = policy;
	}

	Long borrow(Long memberId, Long bookId) {
		Member member = memberRepository.findById(memberId)
				.orElseThrow(() -> new LibraryException(ErrorCode.MEMBER_NOT_FOUND));
		policy.checkNotOverdue(memberId);
		policy.checkNotBorrowing(memberId, bookId);
		Book book = bookRepository.findById(bookId)
				.orElseThrow(() -> new LibraryException(ErrorCode.BOOK_NOT_FOUND));

		member.increaseLoanCount(); // 읽어 둔 값으로 한도 검사 → 다른 요청이 사이에 끼면 무의미
		book.decreaseStock();

		// UPDATE 를 INSERT 보다 먼저 보낸다. 반대 순서면 INSERT 의 FK 검사가 book 행에 S 락을 먼저 잡고,
		// 이후 UPDATE 가 X 락으로 승격하려다 같은 상황의 다른 트랜잭션과 데드락이 난다.
		memberRepository.saveAndFlush(member);
		bookRepository.saveAndFlush(book);
		return policy.save(policy.newLoan(member, book)).getId();
	}

	void returnBook(Long loanId) {
		Loan loan = loanRepository.findById(loanId)
				.orElseThrow(() -> new LibraryException(ErrorCode.LOAN_NOT_FOUND));
		loan.markReturned(policy.now());
		loanRepository.saveAndFlush(loan);

		Member member = memberRepository.findById(loan.getMember().getId())
				.orElseThrow(() -> new LibraryException(ErrorCode.MEMBER_NOT_FOUND));
		member.decreaseLoanCount();
		memberRepository.saveAndFlush(member);

		Book book = bookRepository.findById(loan.getBook().getId())
				.orElseThrow(() -> new LibraryException(ErrorCode.BOOK_NOT_FOUND));
		book.increaseStock();
		bookRepository.saveAndFlush(book);
	}
}
