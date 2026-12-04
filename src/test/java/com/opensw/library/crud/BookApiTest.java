package com.opensw.library.crud;

import static org.assertj.core.api.Assertions.assertThat;

import com.opensw.library.loan.strategy.LoanStrategyType;
import com.opensw.library.support.ConcurrencyRunner;
import com.opensw.library.support.IntegrationTest;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;

class BookApiTest extends IntegrationTest {

	@Test
	void 도서_CRUD() {
		ResponseEntity<Map> created = api().post().uri("/api/books").contentType(MediaType.APPLICATION_JSON)
				.body(Map.of("isbn", "9788930230513", "title", "코딩 워크북", "author", "홍지연",
						"publisher", "예림당", "publishedYear", 2016, "quantity", 3))
				.retrieve().toEntity(Map.class);
		assertThat(created.getStatusCode()).isEqualTo(HttpStatus.CREATED);
		Number id = (Number) created.getBody().get("id");

		Map<?, ?> found = api().get().uri("/api/books/{id}", id).retrieve().body(Map.class);
		assertThat(found.get("availableQuantity")).isEqualTo(3);

		Map<?, ?> searched = api().get().uri("/api/books?query=워크북").retrieve().body(Map.class);
		assertThat(searched.toString()).contains("코딩 워크북");

		Map<?, ?> updated = api().put().uri("/api/books/{id}", id).contentType(MediaType.APPLICATION_JSON)
				.body(Map.of("title", "코딩 워크북 2판", "author", "홍지연", "totalQuantity", 5))
				.retrieve().body(Map.class);
		assertThat(updated.get("title")).isEqualTo("코딩 워크북 2판");
		assertThat(updated.get("availableQuantity")).isEqualTo(5);

		assertThat(api().delete().uri("/api/books/{id}", id).retrieve().toBodilessEntity().getStatusCode())
				.isEqualTo(HttpStatus.NO_CONTENT);
		assertThat(api().get().uri("/api/books/{id}", id).retrieve().toBodilessEntity().getStatusCode())
				.isEqualTo(HttpStatus.NOT_FOUND);
	}

	@Test
	void 대출_중인_권수보다_총_재고를_줄일_수_없다() {
		long book = fixtures.createBook(3);
		strategy(LoanStrategyType.ATOMIC_UPDATE).borrow(fixtures.createMember(), book);
		strategy(LoanStrategyType.ATOMIC_UPDATE).borrow(fixtures.createMember(), book);

		ResponseEntity<Map> response = api().put().uri("/api/books/{id}", book)
				.contentType(MediaType.APPLICATION_JSON)
				.body(Map.of("title", "t", "author", "a", "totalQuantity", 1))
				.retrieve().toEntity(Map.class);

		assertThat(response.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
		assertThat(fixtures.availableQuantity(book)).isEqualTo(1);
	}

	@Test
	void 제목_수정이_동시에_일어난_대출을_덮어쓰지_않는다() throws Exception {
		long book = fixtures.createBook(50);
		var members = fixtures.createMembers(40);

		// 20개는 대출, 20개는 제목 수정. @DynamicUpdate 가 없으면 수정 쪽이 available_quantity 를 옛 값으로 덮어쓴다.
		ConcurrencyRunner.run(40, 16, i -> {
			if (i % 2 == 0) {
				strategy(LoanStrategyType.ATOMIC_UPDATE).borrow(members.get(i), book);
			} else {
				api().put().uri("/api/books/{id}", book).contentType(MediaType.APPLICATION_JSON)
						.body(Map.of("title", "수정 " + i, "author", "a")).retrieve().toBodilessEntity();
			}
			return null;
		});

		assertThat(fixtures.availableQuantity(book)).isEqualTo(50 - fixtures.activeLoansOfBook(book));
		assertThat(fixtures.activeLoansOfBook(book)).isEqualTo(20);
	}

	@Test
	void 대출_중인_도서는_삭제할_수_없다() {
		long book = fixtures.createBook(1);
		strategy(LoanStrategyType.ATOMIC_UPDATE).borrow(fixtures.createMember(), book);

		assertThat(api().delete().uri("/api/books/{id}", book).retrieve().toBodilessEntity().getStatusCode())
				.isEqualTo(HttpStatus.CONFLICT);
	}

	@Test
	void 같은_ISBN_을_동시에_등록하면_하나만_성공한다() throws Exception {
		var result = ConcurrencyRunner.run(10, 10, i -> {
			HttpStatus status = (HttpStatus) api().post().uri("/api/books").contentType(MediaType.APPLICATION_JSON)
					.body(Map.of("isbn", "9780000000001", "title", "t", "author", "a", "quantity", 1))
					.retrieve().toBodilessEntity().getStatusCode();
			return status == HttpStatus.CREATED ? null : status.name();
		});

		assertThat(result.success()).isEqualTo(1);
		assertThat(result.failures()).containsOnlyKeys("CONFLICT");
	}

	@Test
	void 추천은_대출_가능한_도서만_돌려준다() {
		long available1 = fixtures.createBook(2);
		long available2 = fixtures.createBook(1);
		fixtures.createBook(0);

		List<Map> books = api().get().uri("/api/books/recommendations?size=10").retrieve()
				.body(new ParameterizedTypeReference<List<Map>>() {
				});

		assertThat(books).extracting(book -> ((Number) book.get("id")).longValue())
				.containsExactlyInAnyOrder(available1, available2);
	}
}
