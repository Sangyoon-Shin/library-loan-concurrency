package com.opensw.library.catalog;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.opensw.library.common.ErrorCode;
import com.opensw.library.common.LibraryException;
import com.opensw.library.common.LibraryProperties;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

/**
 * Kakao 책 검색 API. GET /v3/search/book?query=...&page=1..50&size=1..50
 * 인증 헤더: {@code Authorization: KakaoAK {REST_API_KEY}}
 */
@Component
public class KakaoBookClient implements BookCatalogClient {

	private final RestClient restClient;
	private final String apiKey;

	public KakaoBookClient(RestClient.Builder builder, LibraryProperties properties) {
		LibraryProperties.Kakao kakao = properties.catalog().kakao();
		this.restClient = builder.baseUrl(kakao.baseUrl()).build();
		this.apiKey = kakao.restApiKey() == null ? "" : kakao.restApiKey();
	}

	@Override
	public List<CatalogBook> search(String query, int page, int size) {
		if (apiKey.isBlank()) {
			throw new LibraryException(ErrorCode.CATALOG_API_KEY_MISSING);
		}
		KakaoResponse response;
		try {
			response = restClient.get()
					.uri(uri -> uri.path("/v3/search/book")
							.queryParam("query", query)
							.queryParam("page", page)
							.queryParam("size", size)
							.build())
					.header("Authorization", "KakaoAK " + apiKey)
					.retrieve()
					.body(KakaoResponse.class);
		} catch (RestClientException e) {
			throw new LibraryException(ErrorCode.CATALOG_API_FAILED);
		}
		if (response == null || response.documents() == null) {
			return List.of();
		}
		return response.documents().stream().map(KakaoBookClient::toCatalogBook).filter(Objects::nonNull).toList();
	}

	/** isbn 필드는 "ISBN10 ISBN13" 처럼 공백으로 구분되어 오며, 둘 중 하나가 비어 있을 수 있다. */
	private static CatalogBook toCatalogBook(Document doc) {
		String isbn13 = Arrays.stream(doc.isbn() == null ? new String[0] : doc.isbn().split(" "))
				.map(String::strip)
				.filter(value -> value.matches("\\d{13}"))
				.findFirst()
				.orElse(null);
		if (isbn13 == null || doc.title() == null || doc.title().isBlank()) {
			return null;
		}
		String author = doc.authors() == null || doc.authors().isEmpty() ? "미상" : String.join(", ", doc.authors());
		Integer year = doc.datetime() != null && doc.datetime().length() >= 4
				? Integer.valueOf(doc.datetime().substring(0, 4))
				: null;
		String thumbnail = doc.thumbnail() == null || doc.thumbnail().isBlank() ? null : doc.thumbnail();
		return new CatalogBook(isbn13, doc.title(), author, doc.publisher(), year, thumbnail);
	}

	record KakaoResponse(Meta meta, List<Document> documents) {
	}

	record Meta(@JsonProperty("total_count") int totalCount, @JsonProperty("is_end") boolean isEnd) {
	}

	record Document(String title, String isbn, List<String> authors, String publisher, String datetime,
			String thumbnail) {
	}
}
