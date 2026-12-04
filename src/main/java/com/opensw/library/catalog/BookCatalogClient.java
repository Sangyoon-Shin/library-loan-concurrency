package com.opensw.library.catalog;

import java.util.List;

/** 원본의 library.csv 를 대체하는 도서 데이터 공급원. 다른 API(알라딘, 국립중앙도서관 등)로 교체 가능하다. */
public interface BookCatalogClient {

	List<CatalogBook> search(String query, int page, int size);
}
