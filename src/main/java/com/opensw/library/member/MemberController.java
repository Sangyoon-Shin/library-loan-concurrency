package com.opensw.library.member;

import jakarta.validation.Valid;
import java.net.URI;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/members")
public class MemberController {

	private final MemberService memberService;

	public MemberController(MemberService memberService) {
		this.memberService = memberService;
	}

	@PostMapping
	public ResponseEntity<MemberResponse> signup(@Valid @RequestBody SignupRequest request) {
		MemberResponse member = memberService.signup(request);
		return ResponseEntity.created(URI.create("/api/members/" + member.id())).body(member);
	}

	@PostMapping("/login")
	public MemberResponse login(@Valid @RequestBody LoginRequest request) {
		return memberService.login(request);
	}

	@GetMapping("/{id}")
	public MemberResponse get(@PathVariable Long id) {
		return memberService.get(id);
	}

	@PutMapping("/{id}")
	public MemberResponse update(@PathVariable Long id, @Valid @RequestBody MemberUpdateRequest request) {
		return memberService.update(id, request);
	}

	@DeleteMapping("/{id}")
	public ResponseEntity<Void> withdraw(@PathVariable Long id) {
		memberService.withdraw(id);
		return ResponseEntity.noContent().build();
	}
}
