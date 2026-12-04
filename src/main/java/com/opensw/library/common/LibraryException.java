package com.opensw.library.common;

public class LibraryException extends RuntimeException {

	private final ErrorCode errorCode;

	public LibraryException(ErrorCode errorCode) {
		super(errorCode.message());
		this.errorCode = errorCode;
	}

	public ErrorCode errorCode() {
		return errorCode;
	}
}
