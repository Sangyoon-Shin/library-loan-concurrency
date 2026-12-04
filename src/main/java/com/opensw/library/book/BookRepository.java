package com.opensw.library.book;

import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.transaction.annotation.Transactional;

public interface BookRepository extends JpaRepository<Book, Long> {

	Optional<Book> findByIsbn(String isbn);

	boolean existsByIsbn(String isbn);

	Page<Book> findByTitleContaining(String title, Pageable pageable);

	Page<Book> findByAvailableQuantityGreaterThan(int quantity, Pageable pageable);

	Page<Book> findByTitleContainingAndAvailableQuantityGreaterThan(String title, int quantity, Pageable pageable);

	/** 대출 가능한 도서 중 무작위 추천 (원본 홈 화면의 ORDER BY RANDOM() LIMIT 10). 테이블 전체를 정렬하므로 소규모 데이터용. */
	@Query(value = "select * from book where available_quantity > 0 order by rand() limit :size", nativeQuery = true)
	List<Book> findRandomAvailable(int size);

	/** 이미 적재된 도서에 표지가 없을 때만 채운다. 적재는 책마다 트랜잭션 없이 저장하므로 자체 트랜잭션을 연다. */
	@Transactional
	@Modifying(clearAutomatically = true, flushAutomatically = true)
	@Query("update Book b set b.thumbnailUrl = :thumbnailUrl where b.isbn = :isbn and b.thumbnailUrl is null")
	int fillThumbnailIfMissing(String isbn, String thumbnailUrl);

	/** SELECT ... FOR UPDATE : 행 단위 배타 잠금. 커밋/롤백 전까지 다른 트랜잭션의 잠금 읽기·수정이 대기한다. */
	@Lock(LockModeType.PESSIMISTIC_WRITE)
	@Query("select b from Book b where b.id = :id")
	Optional<Book> findByIdForUpdate(Long id);

	/** 조건부 원자적 UPDATE : 재고 확인과 차감을 한 문장으로. 영향받은 행 수 0 = 실패. */
	@Modifying(clearAutomatically = true, flushAutomatically = true)
	@Query("update Book b set b.availableQuantity = b.availableQuantity - 1 "
			+ "where b.id = :id and b.availableQuantity > 0")
	int decreaseStockAtomically(Long id);

	@Modifying(clearAutomatically = true, flushAutomatically = true)
	@Query("update Book b set b.availableQuantity = b.availableQuantity + 1 "
			+ "where b.id = :id and b.availableQuantity < b.totalQuantity")
	int increaseStockAtomically(Long id);

	/** 총 재고 변경. 대출 중인 수량(total - available)보다 작게 줄일 수 없다. */
	@Modifying(clearAutomatically = true, flushAutomatically = true)
	@Query("update Book b set b.availableQuantity = b.availableQuantity + (:newTotal - b.totalQuantity), "
			+ "b.totalQuantity = :newTotal "
			+ "where b.id = :id and b.availableQuantity + (:newTotal - b.totalQuantity) >= 0")
	int changeTotalQuantityAtomically(Long id, int newTotal);

	/** 대출 중인 재고가 없을 때만 삭제 */
	@Modifying(clearAutomatically = true, flushAutomatically = true)
	@Query("delete from Book b where b.id = :id and b.availableQuantity = b.totalQuantity")
	int deleteIfNoActiveLoans(Long id);
}
