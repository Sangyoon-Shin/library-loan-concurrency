package com.opensw.library.book;

public record BookResponse(Long id, String isbn, String title, String author, String publisher,
		Integer publishedYear, String thumbnailUrl, int totalQuantity, int availableQuantity) {

	public static BookResponse from(Book book) {
		return new BookResponse(book.getId(), book.getIsbn(), book.getTitle(), book.getAuthor(),
				book.getPublisher(), book.getPublishedYear(), book.getThumbnailUrl(), book.getTotalQuantity(), book.getAvailableQuantity());
	}
}
