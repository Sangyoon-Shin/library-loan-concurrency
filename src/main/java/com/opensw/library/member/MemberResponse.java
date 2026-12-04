package com.opensw.library.member;

public record MemberResponse(Long id, String loginId, String name, String email, MemberStatus status,
		int activeLoanCount, int maxLoanCount, int remainingLoanCount) {

	public static MemberResponse from(Member member) {
		return new MemberResponse(member.getId(), member.getLoginId(), member.getName(), member.getEmail(),
				member.getStatus(), member.getActiveLoanCount(), member.getMaxLoanCount(),
				Math.max(0, member.getMaxLoanCount() - member.getActiveLoanCount()));
	}
}
