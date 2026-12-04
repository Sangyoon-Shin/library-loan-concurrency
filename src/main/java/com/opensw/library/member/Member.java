package com.opensw.library.member;

import com.opensw.library.common.ErrorCode;
import com.opensw.library.common.LibraryException;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.LocalDateTime;
import org.hibernate.annotations.DynamicUpdate;

@Entity
@Table(name = "member")
@DynamicUpdate
public class Member {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@Column(nullable = false, length = 50, unique = true, updatable = false)
	private String loginId;

	@Column(nullable = false, length = 100)
	private String passwordHash;

	@Column(nullable = false, length = 50)
	private String name;

	@Column(nullable = false, length = 100)
	private String email;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false, length = 20)
	private MemberStatus status;

	@Column(nullable = false)
	private int activeLoanCount;

	@Column(nullable = false)
	private int maxLoanCount;

	@Column(nullable = false, updatable = false)
	private LocalDateTime createdAt;

	protected Member() {
	}

	public Member(String loginId, String passwordHash, String name, String email, int maxLoanCount,
			LocalDateTime createdAt) {
		this.loginId = loginId;
		this.passwordHash = passwordHash;
		this.name = name;
		this.email = email;
		this.status = MemberStatus.ACTIVE;
		this.maxLoanCount = maxLoanCount;
		this.createdAt = createdAt;
	}

	public void changeProfile(String name, String email) {
		this.name = name;
		this.email = email;
	}

	/** 읽은 값을 기준으로 검사·증가 (NAIVE / TRANSACTIONAL / PESSIMISTIC_LOCK 전략이 사용). */
	public void increaseLoanCount() {
		if (status != MemberStatus.ACTIVE) {
			throw new LibraryException(ErrorCode.MEMBER_WITHDRAWN);
		}
		if (activeLoanCount >= maxLoanCount) {
			throw new LibraryException(ErrorCode.LOAN_LIMIT_EXCEEDED);
		}
		activeLoanCount++;
	}

	public void decreaseLoanCount() {
		if (activeLoanCount > 0) {
			activeLoanCount--;
		}
	}

	public boolean isActive() {
		return status == MemberStatus.ACTIVE;
	}

	public Long getId() {
		return id;
	}

	public String getLoginId() {
		return loginId;
	}

	public String getPasswordHash() {
		return passwordHash;
	}

	public String getName() {
		return name;
	}

	public String getEmail() {
		return email;
	}

	public MemberStatus getStatus() {
		return status;
	}

	public int getActiveLoanCount() {
		return activeLoanCount;
	}

	public int getMaxLoanCount() {
		return maxLoanCount;
	}

	public LocalDateTime getCreatedAt() {
		return createdAt;
	}
}
