package com.opensw.library.book;

import com.opensw.library.common.ErrorCode;
import com.opensw.library.common.LibraryException;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.LocalDateTime;
import org.hibernate.annotations.DynamicUpdate;

/**
 * {@code @DynamicUpdate}: 변경된 컬럼만 UPDATE 한다.
 * 없으면 제목만 수정해도 available_quantity 까지 읽어둔 값으로 덮어써서 동시에 일어난 대출을 지워버린다.
 */
@Entity
@Table(name = "book")
@DynamicUpdate
public class Book {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@Column(nullable = false, length = 13, unique = true)
	private String isbn;

	@Column(nullable = false, length = 500)
	private String title;

	@Column(nullable = false, length = 300)
	private String author;

	@Column(length = 200)
	private String publisher;

	private Integer publishedYear;

	@Column(length = 500)
	private String thumbnailUrl;

	@Column(nullable = false)
	private int totalQuantity;

	@Column(nullable = false)
	private int availableQuantity;

	@Column(nullable = false, updatable = false)
	private LocalDateTime createdAt;

	protected Book() {
	}

	public Book(String isbn, String title, String author, String publisher, Integer publishedYear, int quantity,
			LocalDateTime createdAt) {
		this.isbn = isbn;
		this.title = title;
		this.author = author;
		this.publisher = publisher;
		this.publishedYear = publishedYear;
		this.totalQuantity = quantity;
		this.availableQuantity = quantity;
		this.createdAt = createdAt;
	}

	public void changeInfo(String title, String author, String publisher, Integer publishedYear) {
		this.title = title;
		this.author = author;
		this.publisher = publisher;
		this.publishedYear = publishedYear;
	}

	public void attachThumbnail(String thumbnailUrl) {
		this.thumbnailUrl = thumbnailUrl;
	}

	/** 읽은 값을 기준으로 계산하는 방식 (NAIVE / TRANSACTIONAL / PESSIMISTIC_LOCK 전략이 사용). */
	public void decreaseStock() {
		if (availableQuantity <= 0) {
			throw new LibraryException(ErrorCode.OUT_OF_STOCK);
		}
		availableQuantity--;
	}

	public void increaseStock() {
		if (availableQuantity < totalQuantity) {
			availableQuantity++;
		}
	}

	public Long getId() {
		return id;
	}

	public String getIsbn() {
		return isbn;
	}

	public String getTitle() {
		return title;
	}

	public String getAuthor() {
		return author;
	}

	public String getPublisher() {
		return publisher;
	}

	public Integer getPublishedYear() {
		return publishedYear;
	}

	public String getThumbnailUrl() {
		return thumbnailUrl;
	}

	public int getTotalQuantity() {
		return totalQuantity;
	}

	public int getAvailableQuantity() {
		return availableQuantity;
	}

	public LocalDateTime getCreatedAt() {
		return createdAt;
	}
}
