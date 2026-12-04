package com.opensw.library.loan;

import com.opensw.library.book.Book;
import com.opensw.library.common.ErrorCode;
import com.opensw.library.common.LibraryException;
import com.opensw.library.common.LibraryProperties;
import com.opensw.library.member.Member;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Component;

/** 모든 대출 전략이 공유하는 규칙: 대출 기간, 연체 회원 대출 금지, 같은 도서 중복 대출 금지. */
@Component
public class LoanPolicy {

	private static final String ACTIVE_LOAN_CONSTRAINT = "uk_loan_member_loaned_book";

	private final LoanRepository loanRepository;
	private final LibraryProperties properties;
	private final Clock clock;

	public LoanPolicy(LoanRepository loanRepository, LibraryProperties properties, Clock clock) {
		this.loanRepository = loanRepository;
		this.properties = properties;
		this.clock = clock;
	}

	public LocalDateTime now() {
		return LocalDateTime.now(clock);
	}

	public LocalDate today() {
		return LocalDate.now(clock);
	}

	public void checkNotOverdue(Long memberId) {
		if (loanRepository.existsByMemberIdAndStatusAndDueDateBefore(memberId, LoanStatus.LOANED, today())) {
			throw new LibraryException(ErrorCode.OVERDUE_MEMBER);
		}
	}

	/** 빠른 실패용 사전 검사. 동시에 들어온 같은 요청은 둘 다 통과할 수 있으므로 최종 판정은 {@link #save} 의 UNIQUE 제약. */
	public void checkNotBorrowing(Long memberId, Long bookId) {
		if (loanRepository.existsByMemberIdAndBookIdAndStatus(memberId, bookId, LoanStatus.LOANED)) {
			throw new LibraryException(ErrorCode.ALREADY_BORROWING);
		}
	}

	/** 대출 기록 INSERT. uk_loan_member_loaned_book 위반(같은 도서 동시 대출)을 도메인 오류로 바꾼다. 앞 단계는 트랜잭션이 롤백한다. */
	public Loan save(Loan loan) {
		try {
			return loanRepository.save(loan);
		} catch (DataIntegrityViolationException e) {
			String cause = String.valueOf(e.getMostSpecificCause().getMessage());
			if (cause.contains(ACTIVE_LOAN_CONSTRAINT)) {
				throw new LibraryException(ErrorCode.ALREADY_BORROWING);
			}
			throw e;
		}
	}

	public Loan newLoan(Member member, Book book) {
		LocalDateTime now = now();
		return new Loan(member, book, now, now.toLocalDate().plusDays(properties.loan().periodDays()));
	}
}
