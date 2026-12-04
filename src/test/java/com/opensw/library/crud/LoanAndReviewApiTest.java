package com.opensw.library.crud;

import static org.assertj.core.api.Assertions.assertThat;

import com.opensw.library.support.IntegrationTest;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;

class LoanAndReviewApiTest extends IntegrationTest {

	@Test
	void 대출_조회_반납_API() {
		long member = fixtures.createMember();
		long book = fixtures.createBook(1);

		ResponseEntity<Map> borrowed = api().post().uri("/api/loans").contentType(MediaType.APPLICATION_JSON)
				.body(Map.of("memberId", member, "bookId", book)).retrieve().toEntity(Map.class);
		assertThat(borrowed.getStatusCode()).isEqualTo(HttpStatus.CREATED);
		Number loanId = (Number) borrowed.getBody().get("id");

		List<?> loans = api().get().uri("/api/members/{id}/loans?status=LOANED", member).retrieve().body(List.class);
		assertThat(loans).hasSize(1);

		ResponseEntity<Map> again = api().post().uri("/api/loans").contentType(MediaType.APPLICATION_JSON)
				.body(Map.of("memberId", fixtures.createMember(), "bookId", book)).retrieve().toEntity(Map.class);
		assertThat(again.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
		assertThat(again.getBody().get("code")).isEqualTo("OUT_OF_STOCK");

		Map<?, ?> returned = api().post().uri("/api/loans/{id}/return", loanId).retrieve().body(Map.class);
		assertThat(returned.get("status")).isEqualTo("RETURNED");
	}

	@Test
	void 리뷰_작성_조회_삭제() {
		long member = fixtures.createMember();
		long book = fixtures.createBook(1);

		ResponseEntity<Map> created = api().post().uri("/api/books/{id}/reviews", book)
				.contentType(MediaType.APPLICATION_JSON)
				.body(Map.of("memberId", member, "rating", 5, "comment", "좋아요")).retrieve().toEntity(Map.class);
		assertThat(created.getStatusCode()).isEqualTo(HttpStatus.CREATED);

		ResponseEntity<Map> duplicated = api().post().uri("/api/books/{id}/reviews", book)
				.contentType(MediaType.APPLICATION_JSON)
				.body(Map.of("memberId", member, "rating", 4)).retrieve().toEntity(Map.class);
		assertThat(duplicated.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);

		ResponseEntity<Map> invalid = api().post().uri("/api/books/{id}/reviews", book)
				.contentType(MediaType.APPLICATION_JSON)
				.body(Map.of("memberId", member, "rating", 6)).retrieve().toEntity(Map.class);
		assertThat(invalid.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);

		List<?> reviews = api().get().uri("/api/books/{id}/reviews", book).retrieve().body(List.class);
		assertThat(reviews).hasSize(1);

		Number reviewId = (Number) created.getBody().get("id");
		assertThat(api().delete().uri("/api/reviews/{id}?memberId={m}", reviewId, member + 1)
				.retrieve().toBodilessEntity().getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
		assertThat(api().delete().uri("/api/reviews/{id}?memberId={m}", reviewId, member)
				.retrieve().toBodilessEntity().getStatusCode()).isEqualTo(HttpStatus.NO_CONTENT);
	}
}
