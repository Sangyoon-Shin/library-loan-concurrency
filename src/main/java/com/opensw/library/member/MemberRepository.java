package com.opensw.library.member;

import jakarta.persistence.LockModeType;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

public interface MemberRepository extends JpaRepository<Member, Long> {

	Optional<Member> findByLoginId(String loginId);

	boolean existsByLoginId(String loginId);

	@Lock(LockModeType.PESSIMISTIC_WRITE)
	@Query("select m from Member m where m.id = :id")
	Optional<Member> findByIdForUpdate(Long id);

	/** 대출 한도 검사 + 증가를 한 문장으로. 탈퇴 회원이면 영향받은 행 수 0. */
	@Modifying(clearAutomatically = true, flushAutomatically = true)
	@Query("update Member m set m.activeLoanCount = m.activeLoanCount + 1 "
			+ "where m.id = :id and m.status = :active and m.activeLoanCount < m.maxLoanCount")
	int increaseLoanCountAtomically(Long id, MemberStatus active);

	@Modifying(clearAutomatically = true, flushAutomatically = true)
	@Query("update Member m set m.activeLoanCount = m.activeLoanCount - 1 "
			+ "where m.id = :id and m.activeLoanCount > 0")
	int decreaseLoanCountAtomically(Long id);

	/** 대출 중인 책이 없을 때만 탈퇴. 탈퇴 직전에 다른 서버에서 대출이 끼어드는 경우를 막는다. */
	@Modifying(clearAutomatically = true, flushAutomatically = true)
	@Query("update Member m set m.status = :withdrawn "
			+ "where m.id = :id and m.status = :active and m.activeLoanCount = 0")
	int withdrawIfNoActiveLoans(Long id, MemberStatus active, MemberStatus withdrawn);
}
