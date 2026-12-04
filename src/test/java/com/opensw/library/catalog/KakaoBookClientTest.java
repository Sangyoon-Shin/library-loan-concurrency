package com.opensw.library.catalog;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import com.opensw.library.common.LibraryException;
import com.opensw.library.common.LibraryProperties;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

class KakaoBookClientTest {

	private static final String RESPONSE = """
			{
			  "meta": {"total_count": 2, "pageable_count": 2, "is_end": true},
			  "documents": [
			    {"title": "자바의 정석", "isbn": "8994492038 9788994492032", "authors": ["남궁성"],
			     "publisher": "도우출판", "datetime": "2016-01-27T00:00:00.000+09:00",
			     "thumbnail": "https://search1.kakaocdn.net/thumb/R120x174/?fname=x"},
			    {"title": "ISBN13 없음", "isbn": "8994492038 ", "authors": [], "publisher": "x", "datetime": ""}
			  ]
			}
			""";

	@Test
	void 응답을_ISBN13_기준으로_정규화한다() {
		RestClient.Builder builder = RestClient.builder();
		MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
		server.expect(requestTo("https://dapi.kakao.com/v3/search/book?query=%EC%9E%90%EB%B0%94&page=1&size=50"))
				.andExpect(header("Authorization", "KakaoAK test-key"))
				.andRespond(withSuccess(RESPONSE, MediaType.APPLICATION_JSON));

		List<CatalogBook> books = new KakaoBookClient(builder, properties("test-key")).search("자바", 1, 50);

		assertThat(books).containsExactly(
				new CatalogBook("9788994492032", "자바의 정석", "남궁성", "도우출판", 2016,
						"https://search1.kakaocdn.net/thumb/R120x174/?fname=x"));
		server.verify();
	}

	@Test
	void 키가_없으면_호출하지_않고_안내한다() {
		KakaoBookClient client = new KakaoBookClient(RestClient.builder(), properties(""));

		assertThatThrownBy(() -> client.search("자바", 1, 50)).isInstanceOf(LibraryException.class)
				.hasMessageContaining("KAKAO_REST_API_KEY");
	}

	private static LibraryProperties properties(String key) {
		return new LibraryProperties(null,
				new LibraryProperties.Catalog(3, new LibraryProperties.Kakao("https://dapi.kakao.com", key)));
	}
}
