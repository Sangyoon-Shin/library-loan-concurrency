package com.opensw.library.catalog;

import com.opensw.library.book.Book;
import com.opensw.library.book.BookRepository;
import com.opensw.library.common.LibraryProperties;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.List;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;

/**
 * 외부 API 로 받아온 도서를 적재한다. 책마다 개별 트랜잭션으로 저장해,
 * 다른 서버가 같은 ISBN 을 동시에 넣어 UNIQUE 위반이 나도 나머지 책은 계속 저장된다.
 */
@Service
public class BookImportService {

	private static final int PAGE_SIZE = 50;

	private final BookCatalogClient catalogClient;
	private final BookRepository bookRepository;
	private final LibraryProperties properties;
	private final Clock clock;

	public BookImportService(BookCatalogClient catalogClient, BookRepository bookRepository,
			LibraryProperties properties, Clock clock) {
		this.catalogClient = catalogClient;
		this.bookRepository = bookRepository;
		this.properties = properties;
		this.clock = clock;
	}

	public BookImportResponse importBooks(String query, int pages) {
		int fetched = 0;
		int inserted = 0;
		for (int page = 1; page <= pages; page++) {
			List<CatalogBook> books = catalogClient.search(query, page, PAGE_SIZE);
			fetched += books.size();
			for (CatalogBook book : books) {
				if (save(book)) {
					inserted++;
				}
			}
			if (books.size() < PAGE_SIZE) {
				break;
			}
		}
		return new BookImportResponse(fetched, inserted, fetched - inserted);
	}

	private boolean save(CatalogBook book) {
		String thumbnail = book.thumbnailUrl() != null && book.thumbnailUrl().length() <= 500
				? book.thumbnailUrl()
				: null;
		if (bookRepository.existsByIsbn(book.isbn())) {
			// 표지 컬럼 추가(V2) 전에 적재된 도서는 다시 적재할 때 표지만 채운다.
			if (thumbnail != null) {
				bookRepository.fillThumbnailIfMissing(book.isbn(), thumbnail);
			}
			return false;
		}
		try {
			Book entity = new Book(book.isbn(), truncate(book.title(), 500), truncate(book.author(), 300),
					truncate(book.publisher(), 200), book.publishedYear(), properties.catalog().defaultQuantity(),
					LocalDateTime.now(clock));
			entity.attachThumbnail(thumbnail);
			bookRepository.save(entity);
			return true;
		} catch (DataIntegrityViolationException e) {
			return false;
		}
	}

	private static String truncate(String value, int max) {
		return value == null || value.length() <= max ? value : value.substring(0, max);
	}
}
