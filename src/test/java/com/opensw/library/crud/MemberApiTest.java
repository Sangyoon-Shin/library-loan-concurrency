package com.opensw.library.crud;

import static org.assertj.core.api.Assertions.assertThat;

import com.opensw.library.loan.strategy.LoanStrategyType;
import com.opensw.library.support.ConcurrencyRunner;
import com.opensw.library.support.IntegrationTest;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;

class MemberApiTest extends IntegrationTest {

	@Test
	void 회원_가입_로그인_조회_수정_탈퇴() {
		ResponseEntity<Map> signup = signup("reader1");
		assertThat(signup.getStatusCode()).isEqualTo(HttpStatus.CREATED);
		Number id = (Number) signup.getBody().get("id");

		assertThat(login("reader1", "password1")).isEqualTo(HttpStatus.OK);
		assertThat(login("reader1", "wrong")).isEqualTo(HttpStatus.UNAUTHORIZED);

		Map<?, ?> member = api().get().uri("/api/members/{id}", id).retrieve().body(Map.class);
		assertThat(member.get("remainingLoanCount")).isEqualTo(3);

		Map<?, ?> updated = api().put().uri("/api/members/{id}", id).contentType(MediaType.APPLICATION_JSON)
				.body(Map.of("name", "새이름", "email", "new@test.com")).retrieve().body(Map.class);
		assertThat(updated.get("name")).isEqualTo("새이름");

		assertThat(api().delete().uri("/api/members/{id}", id).retrieve().toBodilessEntity().getStatusCode())
				.isEqualTo(HttpStatus.NO_CONTENT);
		assertThat(login("reader1", "password1")).isEqualTo(HttpStatus.UNAUTHORIZED);
	}

	@Test
	void 대출_중인_회원은_탈퇴할_수_없다() {
		long member = fixtures.createMember();
		strategy(LoanStrategyType.ATOMIC_UPDATE).borrow(member, fixtures.createBook(1));

		assertThat(api().delete().uri("/api/members/{id}", member).retrieve().toBodilessEntity().getStatusCode())
				.isEqualTo(HttpStatus.CONFLICT);
	}

	@Test
	void 대출과_탈퇴가_동시에_일어나도_대출_중인_탈퇴_회원이_생기지_않는다() throws Exception {
		List<Long> members = fixtures.createMembers(30);
		List<Long> books = fixtures.createBooks(30, 1);

		ConcurrencyRunner.run(60, 20, i -> {
			int index = i / 2;
			if (i % 2 == 0) {
				strategy(LoanStrategyType.ATOMIC_UPDATE).borrow(members.get(index), books.get(index));
			} else {
				api().delete().uri("/api/members/{id}", members.get(index)).retrieve().toBodilessEntity();
			}
			return null;
		});

		for (long member : members) {
			Map<?, ?> found = api().get().uri("/api/members/{id}", member).retrieve().body(Map.class);
			if ("WITHDRAWN".equals(found.get("status"))) {
				assertThat(fixtures.activeLoansOfMember(member)).isZero();
			}
		}
	}

	@Test
	void 같은_아이디로_동시에_가입하면_하나만_성공한다() throws Exception {
		var result = ConcurrencyRunner.run(10, 10, i -> {
			HttpStatusCode status = signup("same-id").getStatusCode();
			return status.value() == 201 ? null : String.valueOf(status.value());
		});

		assertThat(result.success()).isEqualTo(1);
		assertThat(result.failures()).containsOnlyKeys("409");
	}

	private ResponseEntity<Map> signup(String loginId) {
		return api().post().uri("/api/members").contentType(MediaType.APPLICATION_JSON)
				.body(Map.of("loginId", loginId, "password", "password1", "name", "독자", "email", "a@test.com"))
				.retrieve().toEntity(Map.class);
	}

	private HttpStatusCode login(String loginId, String password) {
		return api().post().uri("/api/members/login").contentType(MediaType.APPLICATION_JSON)
				.body(Map.of("loginId", loginId, "password", password))
				.retrieve().toBodilessEntity().getStatusCode();
	}
}
