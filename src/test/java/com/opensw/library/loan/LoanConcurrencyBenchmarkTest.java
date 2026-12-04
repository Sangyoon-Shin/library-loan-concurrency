package com.opensw.library.loan;

import com.opensw.library.loan.strategy.LoanStrategy;
import com.opensw.library.loan.strategy.LoanStrategyType;
import com.opensw.library.support.ConcurrencyRunner;
import com.opensw.library.support.ConcurrencyRunner.Result;
import com.opensw.library.support.IntegrationTest;
import com.opensw.library.support.ServerCluster;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/**
 * 모든 전략 × 시나리오를 측정해 build/reports/concurrency/benchmark.md 로 남긴다.
 * 정합성 검증(assert)은 하지 않는다. 깨지는 전략의 "얼마나 깨지는지"를 기록하는 것이 목적.
 * 실행: ./gradlew benchmark
 */
@Tag("benchmark")
class LoanConcurrencyBenchmarkTest extends IntegrationTest {

	private static final int ROUNDS = 3;
	private static final int THREADS = 50;

	private final List<Row> rows = new ArrayList<>();

	@Test
	void benchmark() throws Exception {
		for (LoanStrategyType type : LoanStrategyType.values()) {
			measure("A. 인기 도서: 재고 50권, 200명 동시 대출", type, () -> hotBook(type, 50, 200, 1));
			measure("B. 처리량: 재고 200권, 200명 동시 대출 (전원 성공해야 함)", type, () -> hotBook(type, 200, 200, 1));
			measure("C. 회원 한도: 1명이 서로 다른 30권 동시 대출 (한도 3)", type, () -> memberLimit(type));
			measure("D. 중복 반납: 같은 대출 20번 동시 반납", type, () -> doubleReturn(type));
			measure("E. 서버 2대: 재고 50권, 200명 동시 대출 (HTTP)", type, () -> hotBook(type, 50, 200, 2));
		}
		write();
	}

	private Measurement hotBook(LoanStrategyType type, int stock, int requests, int servers) throws Exception {
		long book = fixtures.createBook(stock);
		List<Long> members = fixtures.createMembers(requests);
		Result result;
		if (servers == 1) {
			LoanStrategy strategy = strategy(type);
			result = ConcurrencyRunner.run(requests, THREADS, i -> {
				strategy.borrow(members.get(i), book);
				return null;
			});
		} else {
			try (ServerCluster cluster = ServerCluster.start(servers, type)) {
				result = ConcurrencyRunner.run(requests, THREADS, i -> cluster.borrow(i, members.get(i), book));
			}
		}
		int expected = Math.min(stock, requests);
		int loans = fixtures.activeLoansOfBook(book);
		int decreased = stock - fixtures.availableQuantity(book);
		// 초과 대출: 재고보다 많이 나간 대출 / 재고 불일치: 실제 대출 건수와 차감된 재고의 차이 (Lost Update)
		String anomaly = "초과대출 " + Math.max(0, loans - stock) + ", 재고불일치 " + (loans - decreased);
		boolean ok = result.success() == expected && loans == expected && decreased == expected;
		return new Measurement(result, expected, ok, anomaly);
	}

	private Measurement memberLimit(LoanStrategyType type) throws Exception {
		long member = fixtures.createMember(3);
		List<Long> books = fixtures.createBooks(30, 1);
		LoanStrategy strategy = strategy(type);
		Result result = ConcurrencyRunner.run(30, 30, i -> {
			strategy.borrow(member, books.get(i));
			return null;
		});
		int loans = fixtures.activeLoansOfMember(member);
		int counter = fixtures.activeLoanCount(member);
		String anomaly = "한도초과 " + Math.max(0, loans - 3) + ", 카운터불일치 " + (loans - counter);
		return new Measurement(result, 3, result.success() == 3 && loans == 3 && counter == 3, anomaly);
	}

	private Measurement doubleReturn(LoanStrategyType type) throws Exception {
		long member = fixtures.createMember();
		long book = fixtures.createBook(5);
		fixtures.createLoan(member, fixtures.createBook(1), java.time.LocalDate.now().plusDays(7));
		LoanStrategy strategy = strategy(type);
		Long loanId = strategy.borrow(member, book);
		Result result = ConcurrencyRunner.run(20, 20, i -> {
			strategy.returnBook(loanId);
			return null;
		});
		int stock = fixtures.availableQuantity(book);
		int counter = fixtures.activeLoanCount(member);
		String anomaly = "중복반납 " + Math.max(0, result.success() - 1) + ", 재고 " + stock + "/5, 회원카운터 "
				+ counter + "/1";
		return new Measurement(result, 1, result.success() == 1 && stock == 5 && counter == 1, anomaly);
	}

	private void measure(String scenario, LoanStrategyType type, Callable task) throws Exception {
		List<Measurement> rounds = new ArrayList<>();
		for (int round = 0; round < ROUNDS; round++) {
			fixtures.truncateAll();
			rounds.add(task.call());
		}
		// 처리량은 중앙값, 정합성은 가장 나쁜 라운드 기준
		List<Measurement> byThroughput = rounds.stream()
				.sorted(Comparator.comparingDouble(m -> m.result().throughput()))
				.toList();
		Measurement median = byThroughput.get(byThroughput.size() / 2);
		long okRounds = rounds.stream().filter(Measurement::ok).count();
		Measurement worst = rounds.stream().filter(m -> !m.ok()).findFirst().orElse(median);
		Row row = new Row(scenario, type, median, worst, okRounds);
		rows.add(row);
	}

	private void write() throws Exception {
		StringBuilder md = new StringBuilder();
		md.append("# Loan Concurrency Benchmark\n\n");
		md.append("- 측정 시각: ").append(LocalDateTime.now().withNano(0)).append('\n');
		md.append("- 환경: MySQL 8.4 (Testcontainers), JDK ").append(System.getProperty("java.version"))
				.append(", ").append(Runtime.getRuntime().availableProcessors()).append(" cores, 클라이언트 스레드 ")
				.append(THREADS).append(", Hikari pool 30/서버\n");
		md.append("- 라운드 ").append(ROUNDS).append("회: 처리량·지연은 중앙값 라운드, 이상 현상은 가장 나쁜 라운드 기준\n\n");
		for (String scenario : rows.stream().map(Row::scenario).distinct().toList()) {
			md.append("\n## ").append(scenario).append("\n\n");
			md.append("| 전략 | 정합성 | 성공/기대 | 실패 사유 | 이상 현상 | 소요(ms) | TPS | p50(ms) | p95(ms) | p99(ms) |\n");
			md.append("|---|---|---|---|---|---:|---:|---:|---:|---:|\n");
			rows.stream().filter(row -> row.scenario().equals(scenario))
					.forEach(row -> md.append(row.toMarkdown()).append('\n'));
		}
		Path path = Path.of("build/reports/concurrency/benchmark.md");
		Files.createDirectories(path.getParent());
		Files.writeString(path, md.toString());
		System.out.println("\n" + md);
	}

	@FunctionalInterface
	private interface Callable {
		Measurement call() throws Exception;
	}

	private record Measurement(Result result, int expected, boolean ok, String anomaly) {
	}

	private record Row(String scenario, LoanStrategyType type, Measurement median, Measurement worst,
			long okRounds) {

		String toMarkdown() {
			Result r = median.result();
			Map<String, Integer> failures = worst.result().failures();
			return String.format("| %s | %s (%d/%d) | %d/%d | %s | %s | %.0f | %.0f | %.1f | %.1f | %.1f |",
					type, okRounds == ROUNDS ? "✅" : "❌", okRounds, ROUNDS, worst.result().success(),
					worst.expected(), failures.isEmpty() ? "-" : failures.toString().replace("|", "/"),
					worst.anomaly(), r.elapsedMillis(), r.throughput(), r.percentileMillis(50),
					r.percentileMillis(95), r.percentileMillis(99));
		}
	}
}
