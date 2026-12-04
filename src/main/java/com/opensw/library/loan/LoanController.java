package com.opensw.library.loan;

import jakarta.validation.Valid;
import java.net.URI;
import java.util.List;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class LoanController {

	private final LoanService loanService;

	public LoanController(LoanService loanService) {
		this.loanService = loanService;
	}

	@PostMapping("/api/loans")
	public ResponseEntity<LoanResponse> borrow(@Valid @RequestBody LoanRequest request) {
		LoanResponse loan = loanService.borrow(request);
		return ResponseEntity.created(URI.create("/api/loans/" + loan.id())).body(loan);
	}

	@PostMapping("/api/loans/{id}/return")
	public LoanResponse returnBook(@PathVariable Long id) {
		return loanService.returnBook(id);
	}

	/** 화면의 이용안내·대출 확인 창에서 쓰는 대출 기간과 1인 한도 (application.yml 의 library.loan). */
	@GetMapping("/api/loans/policy")
	public LoanPolicyResponse policy() {
		return loanService.policy();
	}

	@GetMapping("/api/loans/{id}")
	public LoanResponse get(@PathVariable Long id) {
		return loanService.get(id);
	}

	@GetMapping("/api/members/{memberId}/loans")
	public List<LoanResponse> findByMember(@PathVariable Long memberId,
			@RequestParam(required = false) LoanStatus status) {
		return loanService.findByMember(memberId, status);
	}
}
