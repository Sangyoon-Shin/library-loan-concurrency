package com.opensw.library.loan;

import jakarta.persistence.LockModeType;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

public interface LoanRepository extends JpaRepository<Loan, Long> {

	boolean existsByMemberIdAndStatusAndDueDateBefore(Long memberId, LoanStatus status, LocalDate date);

	@Query("select l from Loan l join fetch l.book where l.id = :id")
	Optional<Loan> findWithBookById(Long id);

	@Query("select l from Loan l join fetch l.book where l.member.id = :memberId "
			+ "and (:status is null or l.status = :status) order by l.loanedAt desc")
	List<Loan> findWithBookByMemberId(Long memberId, LoanStatus status);

	boolean existsByMemberIdAndBookIdAndStatus(Long memberId, Long bookId, LoanStatus status);

	@Lock(LockModeType.PESSIMISTIC_WRITE)
	@Query("select l from Loan l where l.id = :id")
	Optional<Loan> findByIdForUpdate(Long id);

	/** 같은 대출을 두 서버에서 동시에 반납해도 한 번만 성공한다. */
	@Modifying(clearAutomatically = true, flushAutomatically = true)
	@Query("update Loan l set l.status = :returned, l.returnedAt = :now where l.id = :id and l.status = :loaned")
	int markReturnedAtomically(Long id, LoanStatus loaned, LoanStatus returned, LocalDateTime now);
}
