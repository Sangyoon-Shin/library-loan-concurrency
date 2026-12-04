package com.opensw.library.support;

import java.sql.PreparedStatement;
import java.sql.Statement;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicLong;
import org.springframework.boot.test.context.TestComponent;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.support.GeneratedKeyHolder;

/**
 * 테스트 데이터는 JDBC 로 직접 넣는다 (BCrypt 해시 비용 없이 회원 수백 명을 빠르게 만들기 위해).
 * 검증용 조회도 JPA 1차 캐시를 거치지 않도록 JDBC 로 한다.
 */
@TestComponent
public class TestFixtures {

	private static final AtomicLong SEQ = new AtomicLong();

	private final JdbcTemplate jdbc;

	public TestFixtures(JdbcTemplate jdbc) {
		this.jdbc = jdbc;
	}

	public void truncateAll() {
		jdbc.execute("SET FOREIGN_KEY_CHECKS = 0");
		for (String table : List.of("review", "loan", "book", "member")) {
			jdbc.execute("TRUNCATE TABLE " + table);
		}
		jdbc.execute("SET FOREIGN_KEY_CHECKS = 1");
	}

	public long createMember() {
		return createMember(3);
	}

	public long createMember(int maxLoanCount) {
		long n = SEQ.incrementAndGet();
		return insert("INSERT INTO member (login_id, password_hash, name, email, status, active_loan_count, "
				+ "max_loan_count, created_at) VALUES (?, 'x', ?, ?, 'ACTIVE', 0, ?, ?)",
				"user" + n, "회원" + n, "user" + n + "@test.com", maxLoanCount, LocalDateTime.now());
	}

	public List<Long> createMembers(int count) {
		List<Long> ids = new ArrayList<>();
		for (int i = 0; i < count; i++) {
			ids.add(createMember());
		}
		return ids;
	}

	public long createBook(int quantity) {
		long n = SEQ.incrementAndGet();
		return insert("INSERT INTO book (isbn, title, author, publisher, published_year, total_quantity, "
				+ "available_quantity, created_at) VALUES (?, ?, '저자', '출판사', 2024, ?, ?, ?)",
				String.format("978%010d", n), "테스트 도서 " + n, quantity, quantity, LocalDateTime.now());
	}

	public List<Long> createBooks(int count, int quantity) {
		List<Long> ids = new ArrayList<>();
		for (int i = 0; i < count; i++) {
			ids.add(createBook(quantity));
		}
		return ids;
	}

	/** 연체 상태를 만들기 위해 반납 기한이 지난 대출을 직접 넣는다 (카운터도 함께 맞춘다). */
	public long createLoan(long memberId, long bookId, LocalDate dueDate) {
		jdbc.update("UPDATE member SET active_loan_count = active_loan_count + 1 WHERE id = ?", memberId);
		jdbc.update("UPDATE book SET available_quantity = available_quantity - 1 WHERE id = ?", bookId);
		return insert("INSERT INTO loan (member_id, book_id, status, loaned_at, due_date) "
				+ "VALUES (?, ?, 'LOANED', ?, ?)", memberId, bookId, LocalDateTime.now(), dueDate);
	}

	public int availableQuantity(long bookId) {
		return jdbc.queryForObject("SELECT available_quantity FROM book WHERE id = ?", Integer.class, bookId);
	}

	public int activeLoanCount(long memberId) {
		return jdbc.queryForObject("SELECT active_loan_count FROM member WHERE id = ?", Integer.class, memberId);
	}

	public int activeLoansOfBook(long bookId) {
		return jdbc.queryForObject("SELECT COUNT(*) FROM loan WHERE book_id = ? AND status = 'LOANED'",
				Integer.class, bookId);
	}

	public int activeLoansOfMember(long memberId) {
		return jdbc.queryForObject("SELECT COUNT(*) FROM loan WHERE member_id = ? AND status = 'LOANED'",
				Integer.class, memberId);
	}

	public int totalLoans() {
		return jdbc.queryForObject("SELECT COUNT(*) FROM loan", Integer.class);
	}

	private long insert(String sql, Object... args) {
		GeneratedKeyHolder keyHolder = new GeneratedKeyHolder();
		jdbc.update(connection -> {
			PreparedStatement ps = connection.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS);
			for (int i = 0; i < args.length; i++) {
				ps.setObject(i + 1, args[i]);
			}
			return ps;
		}, keyHolder);
		return keyHolder.getKey().longValue();
	}
}
