package com.opensw.library.common;

import org.springframework.http.HttpStatus;

public enum ErrorCode {
	BOOK_NOT_FOUND(HttpStatus.NOT_FOUND, "도서를 찾을 수 없습니다."),
	MEMBER_NOT_FOUND(HttpStatus.NOT_FOUND, "회원을 찾을 수 없습니다."),
	LOAN_NOT_FOUND(HttpStatus.NOT_FOUND, "대출 기록을 찾을 수 없습니다."),
	REVIEW_NOT_FOUND(HttpStatus.NOT_FOUND, "리뷰를 찾을 수 없습니다."),
	OUT_OF_STOCK(HttpStatus.CONFLICT, "대출 가능한 재고가 없습니다."),
	LOAN_LIMIT_EXCEEDED(HttpStatus.CONFLICT, "최대 대출 권수를 초과할 수 없습니다."),
	OVERDUE_MEMBER(HttpStatus.CONFLICT, "연체 중인 도서가 있어 대출할 수 없습니다."),
	ALREADY_BORROWING(HttpStatus.CONFLICT, "이미 대출 중인 도서입니다."),
	MEMBER_WITHDRAWN(HttpStatus.CONFLICT, "탈퇴한 회원입니다."),
	ALREADY_RETURNED(HttpStatus.CONFLICT, "이미 반납된 대출입니다."),
	MEMBER_HAS_ACTIVE_LOANS(HttpStatus.CONFLICT, "대출 중인 도서가 있어 탈퇴할 수 없습니다."),
	BOOK_HAS_ACTIVE_LOANS(HttpStatus.CONFLICT, "대출 중인 재고보다 적게 줄이거나 삭제할 수 없습니다."),
	DUPLICATE_LOGIN_ID(HttpStatus.CONFLICT, "이미 사용 중인 아이디입니다."),
	DUPLICATE_ISBN(HttpStatus.CONFLICT, "이미 등록된 ISBN 입니다."),
	DUPLICATE_REVIEW(HttpStatus.CONFLICT, "이미 리뷰를 작성한 도서입니다."),
	DATA_INTEGRITY_VIOLATION(HttpStatus.CONFLICT, "데이터 무결성 제약을 위반했습니다."),
	INVALID_CREDENTIALS(HttpStatus.UNAUTHORIZED, "아이디 또는 비밀번호가 올바르지 않습니다."),
	FORBIDDEN(HttpStatus.FORBIDDEN, "권한이 없습니다."),
	INVALID_REQUEST(HttpStatus.BAD_REQUEST, "요청 값이 올바르지 않습니다."),
	CATALOG_API_KEY_MISSING(HttpStatus.SERVICE_UNAVAILABLE, "KAKAO_REST_API_KEY 가 설정되지 않았습니다."),
	CATALOG_API_FAILED(HttpStatus.BAD_GATEWAY, "외부 도서 API 호출에 실패했습니다.");

	private final HttpStatus status;
	private final String message;

	ErrorCode(HttpStatus status, String message) {
		this.status = status;
		this.message = message;
	}

	public HttpStatus status() {
		return status;
	}

	public String message() {
		return message;
	}
}
