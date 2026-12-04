package com.opensw.library.book;

import com.opensw.library.common.ErrorCode;
import com.opensw.library.common.LibraryException;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.List;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
public class BookService {

	private final BookRepository bookRepository;
	private final Clock clock;

	public BookService(BookRepository bookRepository, Clock clock) {
		this.bookRepository = bookRepository;
		this.clock = clock;
	}

	@Transactional
	public BookResponse create(BookRequest request) {
		Book book = new Book(request.isbn(), request.title(), request.author(), request.publisher(),
				request.publishedYear(), request.quantity(), LocalDateTime.now(clock));
		try {
			// 다른 서버가 같은 ISBN 을 동시에 등록해도 UNIQUE 제약이 최종 방어선이 된다.
			return BookResponse.from(bookRepository.saveAndFlush(book));
		} catch (DataIntegrityViolationException e) {
			throw new LibraryException(ErrorCode.DUPLICATE_ISBN);
		}
	}

	public BookResponse get(Long id) {
		return BookResponse.from(findBook(id));
	}

	public Page<BookResponse> search(String title, boolean availableOnly, Pageable pageable) {
		boolean all = title == null || title.isBlank();
		Page<Book> books;
		if (availableOnly) {
			books = all
					? bookRepository.findByAvailableQuantityGreaterThan(0, pageable)
					: bookRepository.findByTitleContainingAndAvailableQuantityGreaterThan(title.strip(), 0, pageable);
		} else {
			books = all ? bookRepository.findAll(pageable) : bookRepository.findByTitleContaining(title.strip(), pageable);
		}
		return books.map(BookResponse::from);
	}

	public List<BookResponse> recommend(int size) {
		return bookRepository.findRandomAvailable(Math.clamp(size, 1, 20)).stream().map(BookResponse::from).toList();
	}

	@Transactional
	public BookResponse update(Long id, BookUpdateRequest request) {
		Book book = findBook(id);
		book.changeInfo(request.title(), request.author(), request.publisher(), request.publishedYear());
		if (request.totalQuantity() != null && request.totalQuantity() != book.getTotalQuantity()) {
			if (bookRepository.changeTotalQuantityAtomically(id, request.totalQuantity()) == 0) {
				throw new LibraryException(ErrorCode.BOOK_HAS_ACTIVE_LOANS);
			}
		}
		return BookResponse.from(findBook(id));
	}

	@Transactional
	public void delete(Long id) {
		if (bookRepository.deleteIfNoActiveLoans(id) == 0) {
			findBook(id);
			throw new LibraryException(ErrorCode.BOOK_HAS_ACTIVE_LOANS);
		}
	}

	private Book findBook(Long id) {
		return bookRepository.findById(id).orElseThrow(() -> new LibraryException(ErrorCode.BOOK_NOT_FOUND));
	}
}
