package com.opensw.library.loan;

import com.opensw.library.book.Book;
import com.opensw.library.common.ErrorCode;
import com.opensw.library.common.LibraryException;
import com.opensw.library.member.Member;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;

/** 원본 Rental 테이블. RentalID 를 MAX(id)+1 로 직접 계산하던 부분은 AUTO_INCREMENT 로 대체했다. */
@Entity
@Table(name = "loan")
public class Loan {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "member_id", nullable = false)
	private Member member;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "book_id", nullable = false)
	private Book book;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false, length = 20)
	private LoanStatus status;

	@Column(nullable = false)
	private LocalDateTime loanedAt;

	@Column(nullable = false)
	private LocalDate dueDate;

	private LocalDateTime returnedAt;

	protected Loan() {
	}

	public Loan(Member member, Book book, LocalDateTime loanedAt, LocalDate dueDate) {
		this.member = member;
		this.book = book;
		this.status = LoanStatus.LOANED;
		this.loanedAt = loanedAt;
		this.dueDate = dueDate;
	}

	public void markReturned(LocalDateTime now) {
		if (status == LoanStatus.RETURNED) {
			throw new LibraryException(ErrorCode.ALREADY_RETURNED);
		}
		status = LoanStatus.RETURNED;
		returnedAt = now;
	}

	public long overdueDays(LocalDate today) {
		if (status != LoanStatus.LOANED || !today.isAfter(dueDate)) {
			return 0;
		}
		return ChronoUnit.DAYS.between(dueDate, today);
	}

	public Long getId() {
		return id;
	}

	public Member getMember() {
		return member;
	}

	public Book getBook() {
		return book;
	}

	public LoanStatus getStatus() {
		return status;
	}

	public LocalDateTime getLoanedAt() {
		return loanedAt;
	}

	public LocalDate getDueDate() {
		return dueDate;
	}

	public LocalDateTime getReturnedAt() {
		return returnedAt;
	}
}
