package com.opensw.library.member;

import com.opensw.library.common.ErrorCode;
import com.opensw.library.common.LibraryException;
import com.opensw.library.common.LibraryProperties;
import java.time.Clock;
import java.time.LocalDateTime;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
public class MemberService {

	private final MemberRepository memberRepository;
	private final PasswordEncoder passwordEncoder;
	private final LibraryProperties properties;
	private final Clock clock;

	public MemberService(MemberRepository memberRepository, PasswordEncoder passwordEncoder,
			LibraryProperties properties, Clock clock) {
		this.memberRepository = memberRepository;
		this.passwordEncoder = passwordEncoder;
		this.properties = properties;
		this.clock = clock;
	}

	@Transactional
	public MemberResponse signup(SignupRequest request) {
		// exists 검사는 빠른 실패용일 뿐, 동시 가입의 최종 방어선은 UNIQUE(login_id) 제약이다.
		if (memberRepository.existsByLoginId(request.loginId())) {
			throw new LibraryException(ErrorCode.DUPLICATE_LOGIN_ID);
		}
		Member member = new Member(request.loginId(), passwordEncoder.encode(request.password()), request.name(),
				request.email(), properties.loan().maxPerMember(), LocalDateTime.now(clock));
		try {
			return MemberResponse.from(memberRepository.saveAndFlush(member));
		} catch (DataIntegrityViolationException e) {
			throw new LibraryException(ErrorCode.DUPLICATE_LOGIN_ID);
		}
	}

	public MemberResponse login(LoginRequest request) {
		Member member = memberRepository.findByLoginId(request.loginId())
				.filter(Member::isActive)
				.filter(found -> passwordEncoder.matches(request.password(), found.getPasswordHash()))
				.orElseThrow(() -> new LibraryException(ErrorCode.INVALID_CREDENTIALS));
		return MemberResponse.from(member);
	}

	public MemberResponse get(Long id) {
		return MemberResponse.from(findMember(id));
	}

	@Transactional
	public MemberResponse update(Long id, MemberUpdateRequest request) {
		Member member = findMember(id);
		member.changeProfile(request.name(), request.email());
		return MemberResponse.from(member);
	}

	@Transactional
	public void withdraw(Long id) {
		if (memberRepository.withdrawIfNoActiveLoans(id, MemberStatus.ACTIVE, MemberStatus.WITHDRAWN) == 0) {
			Member member = findMember(id);
			throw new LibraryException(member.isActive()
					? ErrorCode.MEMBER_HAS_ACTIVE_LOANS
					: ErrorCode.MEMBER_WITHDRAWN);
		}
	}

	private Member findMember(Long id) {
		return memberRepository.findById(id).orElseThrow(() -> new LibraryException(ErrorCode.MEMBER_NOT_FOUND));
	}
}
