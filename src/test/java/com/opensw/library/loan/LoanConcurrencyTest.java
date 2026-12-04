package com.opensw.library.loan;

import static org.assertj.core.api.Assertions.assertThat;

import com.opensw.library.loan.strategy.LoanStrategy;
import com.opensw.library.loan.strategy.LoanStrategyType;
import com.opensw.library.support.ConcurrencyRunner;
import com.opensw.library.support.ConcurrencyRunner.Result;
import com.opensw.library.support.IntegrationTest;
import java.util.List;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

/**
 * 서버 1대 + 다수 사용자 동시 요청. 정합성을 보장해야 하는 전략만 검증한다.
 * (NAIVE / TRANSACTIONAL 이 깨지는 수치는 ./gradlew benchmark 로 측정)
 */
class LoanConcurrencyTest extends IntegrationTest {

	@ParameterizedTest
	@EnumSource(value = LoanStrategyType.class, names = {"SYNCHRONIZED", "PESSIMISTIC_LOCK", "ATOMIC_UPDATE"})
	void 재고_10권에_100명이_동시에_대출하면_정확히_10명만_성공한다(LoanStrategyType type) throws Exception {
		LoanStrategy strategy = strategy(type);
		long book = fixtures.createBook(10);
		List<Long> members = fixtures.createMembers(100);

		Result result = ConcurrencyRunner.run(100, 32, i -> {
			strategy.borrow(members.get(i), book);
			return null;
		});

		assertThat(result.success()).isEqualTo(10);
		assertThat(result.failures()).containsOnlyKeys("OUT_OF_STOCK");
		assertThat(fixtures.availableQuantity(book)).isZero();
		assertThat(fixtures.activeLoansOfBook(book)).isEqualTo(10);
	}

	@ParameterizedTest
	@EnumSource(value = LoanStrategyType.class, names = {"SYNCHRONIZED", "PESSIMISTIC_LOCK", "ATOMIC_UPDATE"})
	void 한_회원이_20권을_동시에_빌려도_최대_3권까지만_성공한다(LoanStrategyType type) throws Exception {
		LoanStrategy strategy = strategy(type);
		long member = fixtures.createMember(3);
		List<Long> books = fixtures.createBooks(20, 1);

		Result result = ConcurrencyRunner.run(20, 20, i -> {
			strategy.borrow(member, books.get(i));
			return null;
		});

		assertThat(result.success()).isEqualTo(3);
		assertThat(fixtures.activeLoansOfMember(member)).isEqualTo(3);
		assertThat(fixtures.activeLoanCount(member)).isEqualTo(3);
	}

	/** 사전 검사(SELECT)는 동시 요청을 모두 통과시킨다. 막는 것은 UNIQUE(member_id, loaned_book_id) 제약이다. */
	@ParameterizedTest
	@EnumSource(value = LoanStrategyType.class, names = {"SYNCHRONIZED", "PESSIMISTIC_LOCK", "ATOMIC_UPDATE"})
	void 한_회원이_같은_도서를_10번_동시에_빌려도_1권만_대출된다(LoanStrategyType type) throws Exception {
		LoanStrategy strategy = strategy(type);
		long member = fixtures.createMember(3);
		long book = fixtures.createBook(10);

		Result result = ConcurrencyRunner.run(10, 10, i -> {
			strategy.borrow(member, book);
			return null;
		});

		assertThat(result.success()).isEqualTo(1);
		assertThat(result.failures()).containsOnlyKeys("ALREADY_BORROWING");
		assertThat(fixtures.availableQuantity(book)).isEqualTo(9);
		assertThat(fixtures.activeLoanCount(member)).isEqualTo(1);
		assertThat(fixtures.activeLoansOfMember(member)).isEqualTo(1);
	}

	@ParameterizedTest
	@EnumSource(value = LoanStrategyType.class, names = {"SYNCHRONIZED", "PESSIMISTIC_LOCK", "ATOMIC_UPDATE"})
	void 같은_대출을_10번_동시에_반납해도_재고는_1권만_복구된다(LoanStrategyType type) throws Exception {
		LoanStrategy strategy = strategy(type);
		long member = fixtures.createMember();
		long book = fixtures.createBook(3);
		Long loanId = strategy.borrow(member, book);

		Result result = ConcurrencyRunner.run(10, 10, i -> {
			strategy.returnBook(loanId);
			return null;
		});

		assertThat(result.success()).isEqualTo(1);
		assertThat(result.failures()).containsOnlyKeys("ALREADY_RETURNED");
		assertThat(fixtures.availableQuantity(book)).isEqualTo(3);
		assertThat(fixtures.activeLoanCount(member)).isZero();
	}

	@ParameterizedTest
	@EnumSource(value = LoanStrategyType.class, names = {"PESSIMISTIC_LOCK", "ATOMIC_UPDATE"})
	void 대출과_반납이_뒤섞여도_재고와_대출_기록이_일치한다(LoanStrategyType type) throws Exception {
		LoanStrategy strategy = strategy(type);
		long book = fixtures.createBook(5);
		List<Long> members = fixtures.createMembers(40);

		// 각 요청은 빌렸다가 바로 반납한다. 끝나면 재고는 원래대로여야 한다.
		Result result = ConcurrencyRunner.run(40, 16, i -> {
			Long loanId = strategy.borrow(members.get(i), book);
			strategy.returnBook(loanId);
			return null;
		});

		assertThat(result.failures().keySet()).as("실패 사유: %s", result.failures()).isSubsetOf("OUT_OF_STOCK");
		assertThat(fixtures.availableQuantity(book)).isEqualTo(5);
		assertThat(fixtures.activeLoansOfBook(book)).isZero();
	}
}
