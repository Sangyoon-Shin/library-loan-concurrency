package com.opensw.library.review;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface ReviewRepository extends JpaRepository<Review, Long> {

	@Query("select r from Review r join fetch r.member where r.book.id = :bookId order by r.createdAt desc")
	List<Review> findWithMemberByBookId(Long bookId);
}
