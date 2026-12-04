-- 한 회원이 같은 도서를 동시에 두 권 이상 대출하지 못하게 한다.
-- MySQL 에는 부분 유니크 인덱스(WHERE status = 'LOANED')가 없으므로, 대출 중일 때만 book_id 를 갖고
-- 반납되면 NULL 이 되는 생성 컬럼에 UNIQUE 를 건다 (UNIQUE 는 NULL 끼리 중복을 허용 → 반납 후 다시 대출 가능).
-- 애플리케이션의 사전 검사(LoanPolicy.checkNotBorrowing)는 빠른 실패용이고, 동시 요청의 최종 방어선은 이 제약이다.
-- ※ 이미 중복 대출 데이터가 있으면 인덱스 생성이 실패한다. 먼저 중복을 반납 처리할 것.
ALTER TABLE loan
    ADD COLUMN loaned_book_id BIGINT AS (IF(status = 'LOANED', book_id, NULL)) STORED,
    ADD CONSTRAINT uk_loan_member_loaned_book UNIQUE (member_id, loaned_book_id);
