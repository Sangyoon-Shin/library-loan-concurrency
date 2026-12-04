package com.opensw.library.loan;

import java.time.LocalDate;

/** today 는 서버 기준 날짜. 화면이 반납 예정일·D-day 를 서버와 같은 날짜로 계산하도록 함께 내려준다. */
public record LoanPolicyResponse(int periodDays, int maxPerMember, LocalDate today) {
}
