package com.opensw.library.catalog;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.BDDMockito.given;

import com.opensw.library.book.BookRepository;
import com.opensw.library.support.IntegrationTest;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

class BookImportServiceTest extends IntegrationTest {

	private static final String COVER = "https://search1.kakaocdn.net/thumb/R120x174/?fname=x";

	@MockitoBean
	private BookCatalogClient catalogClient;

	@Autowired
	private BookImportService importService;

	@Autowired
	private BookRepository bookRepository;

	@Test
	void 새_도서는_표지와_함께_적재하고_이미_있는_도서는_표지만_채운다() {
		given(catalogClient.search(anyString(), anyInt(), anyInt()))
				.willReturn(List.of(new CatalogBook("9788994492032", "자바의 정석", "남궁성", "도우출판", 2016, null)))
				.willReturn(List.of(new CatalogBook("9788994492032", "자바의 정석", "남궁성", "도우출판", 2016, COVER)));

		assertThat(importService.importBooks("자바", 1)).isEqualTo(new BookImportResponse(1, 1, 0));
		assertThat(bookRepository.findByIsbn("9788994492032").orElseThrow().getThumbnailUrl()).isNull();

		assertThat(importService.importBooks("자바", 1)).isEqualTo(new BookImportResponse(1, 0, 1));
		assertThat(bookRepository.findByIsbn("9788994492032").orElseThrow().getThumbnailUrl()).isEqualTo(COVER);
	}
}
