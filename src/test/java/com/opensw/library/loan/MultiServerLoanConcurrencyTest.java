package com.opensw.library.loan;

import static org.assertj.core.api.Assertions.assertThat;

import com.opensw.library.loan.strategy.LoanStrategyType;
import com.opensw.library.support.ConcurrencyRunner;
import com.opensw.library.support.ConcurrencyRunner.Result;
import com.opensw.library.support.IntegrationTest;
import com.opensw.library.support.ServerCluster;
import java.util.List;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

/** 서버 2대(별도 스프링 컨텍스트 + 별도 톰캣)가 같은 DB 를 공유하고, 요청을 라운드 로빈으로 나눠 받는다. */
class MultiServerLoanConcurrencyTest extends IntegrationTest {

	@ParameterizedTest
	@EnumSource(value = LoanStrategyType.class, names = {"PESSIMISTIC_LOCK", "ATOMIC_UPDATE"})
	void 서버_2대에_100명이_동시에_대출해도_재고_10권만_나간다(LoanStrategyType type) throws Exception {
		long book = fixtures.createBook(10);
		List<Long> members = fixtures.createMembers(100);

		try (ServerCluster cluster = ServerCluster.start(2, type)) {
			Result result = ConcurrencyRunner.run(100, 32, i -> cluster.borrow(i, members.get(i), book));

			assertThat(result.success()).isEqualTo(10);
			assertThat(result.failures()).containsOnlyKeys("OUT_OF_STOCK");
		}
		assertThat(fixtures.availableQuantity(book)).isZero();
		assertThat(fixtures.activeLoansOfBook(book)).isEqualTo(10);
	}

	@ParameterizedTest
	@EnumSource(value = LoanStrategyType.class, names = {"PESSIMISTIC_LOCK", "ATOMIC_UPDATE"})
	void 서버_2대에서_같은_회원이_동시에_빌려도_한도_3권을_지킨다(LoanStrategyType type) throws Exception {
		long member = fixtures.createMember(3);
		List<Long> books = fixtures.createBooks(20, 1);

		try (ServerCluster cluster = ServerCluster.start(2, type)) {
			Result result = ConcurrencyRunner.run(20, 20, i -> cluster.borrow(i, member, books.get(i)));

			assertThat(result.success()).isEqualTo(3);
		}
		assertThat(fixtures.activeLoansOfMember(member)).isEqualTo(3);
		assertThat(fixtures.activeLoanCount(member)).isEqualTo(3);
	}

	@ParameterizedTest
	@EnumSource(value = LoanStrategyType.class, names = {"PESSIMISTIC_LOCK", "ATOMIC_UPDATE"})
	void 서버_2대에서_같은_대출을_동시에_반납해도_한_번만_처리된다(LoanStrategyType type) throws Exception {
		long member = fixtures.createMember();
		long book = fixtures.createBook(3);
		Long loanId = strategy(type).borrow(member, book);

		try (ServerCluster cluster = ServerCluster.start(2, type)) {
			Result result = ConcurrencyRunner.run(10, 10, i -> cluster.returnBook(i, loanId));

			assertThat(result.success()).isEqualTo(1);
		}
		assertThat(fixtures.availableQuantity(book)).isEqualTo(3);
		assertThat(fixtures.activeLoanCount(member)).isZero();
	}
}
