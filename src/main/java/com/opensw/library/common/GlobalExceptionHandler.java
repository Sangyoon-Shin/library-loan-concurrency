package com.opensw.library.common;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@RestControllerAdvice
public class GlobalExceptionHandler {

	private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

	@ExceptionHandler(LibraryException.class)
	public ResponseEntity<ErrorResponse> handleLibrary(LibraryException e) {
		ErrorCode code = e.errorCode();
		return ResponseEntity.status(code.status()).body(ErrorResponse.of(code));
	}

	@ExceptionHandler(MethodArgumentNotValidException.class)
	public ResponseEntity<ErrorResponse> handleValidation(MethodArgumentNotValidException e) {
		String message = e.getBindingResult().getFieldErrors().stream()
				.map(error -> error.getField() + ": " + error.getDefaultMessage())
				.findFirst()
				.orElse(ErrorCode.INVALID_REQUEST.message());
		return ResponseEntity.badRequest().body(new ErrorResponse(ErrorCode.INVALID_REQUEST.name(), message));
	}

	@ExceptionHandler(DataIntegrityViolationException.class)
	public ResponseEntity<ErrorResponse> handleIntegrity(DataIntegrityViolationException e) {
		log.warn("data integrity violation: {}", e.getMostSpecificCause().getMessage());
		ErrorCode code = ErrorCode.DATA_INTEGRITY_VIOLATION;
		return ResponseEntity.status(code.status()).body(ErrorResponse.of(code));
	}
}
