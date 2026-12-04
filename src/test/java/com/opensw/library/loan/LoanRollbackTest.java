package com.opensw.library.loan;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.reset;

import com.opensw.library.book.BookRepository;
import com.opensw.library.common.ErrorCode;
import com.opensw.library.common.LibraryException;
import com.opensw.library.loan.strategy.LoanStrategyType;
import com.opensw.library.support.IntegrationTest;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;

/**
 * 대출은 member UPDATE → book UPDATE → loan INSERT 세 단계다.
 * 마지막 INSERT 에서 장애가 나면 앞의 두 UPDATE 도 취소되어야 한다.
 */
class LoanRollbackTest extends IntegrationTest {

	@MockitoSpyBean
	private LoanRepository loanRepository;

	@MockitoSpyBean
	private BookRepository bookRepository;

	@AfterEach
	void resetSpy() {
		reset(loanRepository, bookRepository);
	}

	@ParameterizedTest
	@EnumSource(value = LoanStrategyType.class, names = "NAIVE", mode = EnumSource.Mode.EXCLUDE)
	void 대출_기록_저장이_실패하면_재고와_회원_카운터가_롤백된다(LoanStrategyType type) {
		long member = fixtures.createMember();
		long book = fixtures.createBook(5);
		doThrow(new DataAccessResourceFailureException("DB 장애 주입")).when(loanRepository).save(any(Loan.class));

		assertThatThrownBy(() -> strategy(type).borrow(member, book))
				.isInstanceOf(DataAccessResourceFailureException.class);

		assertThat(fixtures.availableQuantity(book)).isEqualTo(5);
		assertThat(fixtures.activeLoanCount(member)).isZero();
		assertThat(fixtures.totalLoans()).isZero();
	}

	/** Step 1 의 문제를 고정해 두는 테스트: 트랜잭션이 없으면 앞 단계 변경이 커밋된 채 남는다. */
	@Test
	void NAIVE_는_대출_기록_저장이_실패해도_재고와_카운터가_이미_커밋되어_불일치가_남는다() {
		long member = fixtures.createMember();
		long book = fixtures.createBook(5);
		doThrow(new DataAccessResourceFailureException("DB 장애 주입")).when(loanRepository).save(any(Loan.class));

		assertThatThrownBy(() -> strategy(LoanStrategyType.NAIVE).borrow(member, book))
				.isInstanceOf(DataAccessResourceFailureException.class);

		assertThat(fixtures.availableQuantity(book)).isEqualTo(4); // 책은 줄었는데
		assertThat(fixtures.activeLoanCount(member)).isEqualTo(1); // 회원은 빌린 것으로 되어 있고
		assertThat(fixtures.totalLoans()).isZero(); // 대출 기록은 없다
	}

	@Test
	void ATOMIC_UPDATE_는_회원_카운터를_올린_뒤_재고_차감에_실패하면_카운터도_되돌린다() {
		long member = fixtures.createMember();
		long book = fixtures.createBook(0);

		assertThatThrownBy(() -> strategy(LoanStrategyType.ATOMIC_UPDATE).borrow(member, book))
				.isInstanceOf(LibraryException.class)
				.extracting(e -> ((LibraryException) e).errorCode())
				.isEqualTo(ErrorCode.OUT_OF_STOCK);

		assertThat(fixtures.activeLoanCount(member)).isZero();
	}

	@ParameterizedTest
	@EnumSource(value = LoanStrategyType.class, names = {"PESSIMISTIC_LOCK", "ATOMIC_UPDATE"})
	void 반납_중_예외가_나면_반납_상태도_롤백된다(LoanStrategyType type) {
		long member = fixtures.createMember();
		long book = fixtures.createBook(1);
		Long loanId = strategy(type).borrow(member, book);
		// 반납의 마지막 단계(재고 복구)에서 장애 주입
		DataAccessResourceFailureException failure = new DataAccessResourceFailureException("DB 장애 주입");
		doThrow(failure).when(bookRepository).increaseStockAtomically(anyLong());
		doThrow(failure).when(bookRepository).findByIdForUpdate(anyLong());

		assertThatThrownBy(() -> strategy(type).returnBook(loanId))
				.isInstanceOf(DataAccessResourceFailureException.class);

		assertThat(fixtures.activeLoansOfMember(member)).isEqualTo(1); // 대출 상태 LOANED 유지
		assertThat(fixtures.activeLoanCount(member)).isEqualTo(1);
		assertThat(fixtures.availableQuantity(book)).isZero();
	}
}
