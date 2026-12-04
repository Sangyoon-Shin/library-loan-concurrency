-- 회원: active_loan_count 는 원자적 UPDATE 로 대출 한도를 지키기 위한 카운터 컬럼
CREATE TABLE member (
    id                BIGINT       NOT NULL AUTO_INCREMENT,
    login_id          VARCHAR(50)  NOT NULL,
    password_hash     VARCHAR(100) NOT NULL,
    name              VARCHAR(50)  NOT NULL,
    email             VARCHAR(100) NOT NULL,
    status            VARCHAR(20)  NOT NULL,
    active_loan_count INT          NOT NULL DEFAULT 0,
    max_loan_count    INT          NOT NULL DEFAULT 3,
    created_at        DATETIME(6)  NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT uk_member_login_id UNIQUE (login_id),
    CONSTRAINT ck_member_loan_count CHECK (active_loan_count >= 0 AND active_loan_count <= max_loan_count)
);

-- 도서: 원본의 Available_rent(0/1) 플래그를 재고 수량(total/available)으로 확장
CREATE TABLE book (
    id                 BIGINT       NOT NULL AUTO_INCREMENT,
    isbn               VARCHAR(13)  NOT NULL,
    title              VARCHAR(500) NOT NULL,
    author             VARCHAR(300) NOT NULL,
    publisher          VARCHAR(200),
    published_year     INT,
    total_quantity     INT          NOT NULL,
    available_quantity INT          NOT NULL,
    created_at         DATETIME(6)  NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT uk_book_isbn UNIQUE (isbn),
    CONSTRAINT ck_book_quantity CHECK (available_quantity >= 0 AND available_quantity <= total_quantity),
    INDEX idx_book_title (title)
);

-- 대출: 원본은 반납 시 Rental 행을 DELETE 했지만, 이력 보존을 위해 status 로 관리
CREATE TABLE loan (
    id          BIGINT      NOT NULL AUTO_INCREMENT,
    member_id   BIGINT      NOT NULL,
    book_id     BIGINT      NOT NULL,
    status      VARCHAR(20) NOT NULL,
    loaned_at   DATETIME(6) NOT NULL,
    due_date    DATE        NOT NULL,
    returned_at DATETIME(6),
    PRIMARY KEY (id),
    CONSTRAINT fk_loan_member FOREIGN KEY (member_id) REFERENCES member (id),
    CONSTRAINT fk_loan_book FOREIGN KEY (book_id) REFERENCES book (id),
    INDEX idx_loan_member_status (member_id, status, due_date),
    INDEX idx_loan_book_status (book_id, status)
);

CREATE TABLE review (
    id         BIGINT        NOT NULL AUTO_INCREMENT,
    member_id  BIGINT        NOT NULL,
    book_id    BIGINT        NOT NULL,
    rating     INT           NOT NULL,
    comment    VARCHAR(1000),
    created_at DATETIME(6)   NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT fk_review_member FOREIGN KEY (member_id) REFERENCES member (id),
    CONSTRAINT fk_review_book FOREIGN KEY (book_id) REFERENCES book (id),
    CONSTRAINT uk_review_member_book UNIQUE (member_id, book_id),
    CONSTRAINT ck_review_rating CHECK (rating BETWEEN 1 AND 5)
);
