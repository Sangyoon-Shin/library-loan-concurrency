package com.opensw.library.catalog;

/** 외부 도서 API 응답을 우리 도메인에 맞게 정규화한 값. */
public record CatalogBook(String isbn, String title, String author, String publisher, Integer publishedYear,
		String thumbnailUrl) {
}
