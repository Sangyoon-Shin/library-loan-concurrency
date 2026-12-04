package com.opensw.library.loan;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.opensw.library.common.ErrorCode;
import com.opensw.library.common.LibraryException;
import com.opensw.library.loan.strategy.LoanStrategy;
import com.opensw.library.loan.strategy.LoanStrategyType;
import com.opensw.library.support.IntegrationTest;
import java.time.LocalDate;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

/** 단일 요청 기준 비즈니스 규칙. 모든 전략이 순차 실행에서는 같은 결과를 내야 한다. */
class LoanRulesTest extends IntegrationTest {

	@ParameterizedTest
	@EnumSource(LoanStrategyType.class)
	void 대출하면_재고와_회원_대출수가_바뀌고_반납하면_되돌아온다(LoanStrategyType type) {
		LoanStrategy strategy = strategy(type);
		long member = fixtures.createMember();
		long book = fixtures.createBook(2);

		Long loanId = strategy.borrow(member, book);

		assertThat(fixtures.availableQuantity(book)).isEqualTo(1);
		assertThat(fixtures.activeLoanCount(member)).isEqualTo(1);
		assertThat(fixtures.activeLoansOfBook(book)).isEqualTo(1);

		strategy.returnBook(loanId);

		assertThat(fixtures.availableQuantity(book)).isEqualTo(2);
		assertThat(fixtures.activeLoanCount(member)).isZero();
		assertThat(fixtures.activeLoansOfBook(book)).isZero();
	}

	@ParameterizedTest
	@EnumSource(LoanStrategyType.class)
	void 재고가_없으면_대출할_수_없다(LoanStrategyType type) {
		long book = fixtures.createBook(1);
		strategy(type).borrow(fixtures.createMember(), book);

		assertError(() -> strategy(type).borrow(fixtures.createMember(), book), ErrorCode.OUT_OF_STOCK);
	}

	@ParameterizedTest
	@EnumSource(LoanStrategyType.class)
	void 최대_대출_권수를_넘길_수_없다(LoanStrategyType type) {
		long member = fixtures.createMember(3);
		for (long book : fixtures.createBooks(3, 1)) {
			strategy(type).borrow(member, book);
		}

		assertError(() -> strategy(type).borrow(member, fixtures.createBook(1)), ErrorCode.LOAN_LIMIT_EXCEEDED);
	}

	@ParameterizedTest
	@EnumSource(LoanStrategyType.class)
	void 같은_도서를_반납하기_전에_또_대출할_수_없다(LoanStrategyType type) {
		long member = fixtures.createMember();
		long book = fixtures.createBook(3);
		Long loanId = strategy(type).borrow(member, book);

		assertError(() -> strategy(type).borrow(member, book), ErrorCode.ALREADY_BORROWING);
		assertThat(fixtures.availableQuantity(book)).isEqualTo(2);
		assertThat(fixtures.activeLoanCount(member)).isEqualTo(1);

		strategy(type).returnBook(loanId);
		strategy(type).borrow(member, book); // 반납 후에는 다시 빌릴 수 있다
		assertThat(fixtures.activeLoansOfMember(member)).isEqualTo(1);
	}

	@ParameterizedTest
	@EnumSource(LoanStrategyType.class)
	void 연체_중이면_대출할_수_없다(LoanStrategyType type) {
		long member = fixtures.createMember();
		fixtures.createLoan(member, fixtures.createBook(1), LocalDate.now().minusDays(3));

		assertError(() -> strategy(type).borrow(member, fixtures.createBook(1)), ErrorCode.OVERDUE_MEMBER);
	}

	@ParameterizedTest
	@EnumSource(LoanStrategyType.class)
	void 이미_반납한_대출은_다시_반납할_수_없다(LoanStrategyType type) {
		Long loanId = strategy(type).borrow(fixtures.createMember(), fixtures.createBook(1));
		strategy(type).returnBook(loanId);

		assertError(() -> strategy(type).returnBook(loanId), ErrorCode.ALREADY_RETURNED);
	}

	@ParameterizedTest
	@EnumSource(LoanStrategyType.class)
	void 없는_회원이나_도서는_대출할_수_없다(LoanStrategyType type) {
		long member = fixtures.createMember();
		long book = fixtures.createBook(1);

		assertError(() -> strategy(type).borrow(9_999L, book), ErrorCode.MEMBER_NOT_FOUND);
		assertError(() -> strategy(type).borrow(member, 9_999L), ErrorCode.BOOK_NOT_FOUND);
	}

	private static void assertError(Runnable action, ErrorCode expected) {
		assertThatThrownBy(action::run)
				.isInstanceOf(LibraryException.class)
				.extracting(e -> ((LibraryException) e).errorCode())
				.isEqualTo(expected);
	}
}
