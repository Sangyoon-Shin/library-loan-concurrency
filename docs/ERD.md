# ERD 설계

DDL 원본: [`src/main/resources/db/migration/V1__init_schema.sql`](../src/main/resources/db/migration/V1__init_schema.sql) (Flyway 로 적용, JPA 는 `ddl-auto: validate`)

```mermaid
erDiagram
    MEMBER ||--o{ LOAN : borrows
    BOOK   ||--o{ LOAN : "is lent in"
    MEMBER ||--o{ REVIEW : writes
    BOOK   ||--o{ REVIEW : "is reviewed in"

    MEMBER {
        BIGINT id PK
        VARCHAR login_id UK
        VARCHAR password_hash "BCrypt"
        VARCHAR name
        VARCHAR email
        VARCHAR status "ACTIVE | WITHDRAWN"
        INT active_loan_count "CHECK 0..max"
        INT max_loan_count "기본 3"
        DATETIME created_at
    }
    BOOK {
        BIGINT id PK
        VARCHAR isbn UK "ISBN-13"
        VARCHAR title "INDEX"
        VARCHAR author
        VARCHAR publisher
        INT published_year
        VARCHAR thumbnail_url "V2, 표지 URL"
        INT total_quantity
        INT available_quantity "CHECK 0..total"
        DATETIME created_at
    }
    LOAN {
        BIGINT id PK
        BIGINT member_id FK
        BIGINT book_id FK
        VARCHAR status "LOANED | RETURNED"
        DATETIME loaned_at
        DATE due_date
        DATETIME returned_at "NULL = 대출 중"
        BIGINT loaned_book_id "V3 생성 컬럼: LOANED 면 book_id, 아니면 NULL"
    }
    REVIEW {
        BIGINT id PK
        BIGINT member_id FK
        BIGINT book_id FK
        INT rating "CHECK 1..5"
        VARCHAR comment
        DATETIME created_at
    }
```

## 원본(SQLite) 대비 변경점과 이유

| 원본 | 변경 | 이유 |
|---|---|---|
| `Book.ISBN TEXT PK`, `Available_rent 0/1` | `book.id` 대리키 + `isbn UNIQUE`, `total_quantity` / `available_quantity` | 같은 책을 여러 권 보유하는 상황을 표현. 재고가 여러 개여야 "초과 대출" 같은 동시성 문제가 의미를 가진다 |
| `User.id TEXT PK`, `password` 평문 | `member.id` 대리키 + `login_id UNIQUE`, `password_hash`(BCrypt) | 보안. UNIQUE 제약이 동시 가입의 최종 방어선 |
| `User.available`, `overdue_count` (로그인 시에만 갱신) | `status` + `active_loan_count` / `max_loan_count`, 연체는 대출 시 `loan.due_date` 로 즉시 판정 | 파생 값을 로그인 시점에 갱신하면 그 사이 값이 틀린다. 한도 카운터는 **원자적 UPDATE 를 위해** 회원 행에 둔다 |
| `Rental.RentalID = MAX(id)+1` 로 직접 계산 | `AUTO_INCREMENT` | MAX+1 은 동시 대출 시 PK 충돌 |
| 반납 시 `Rental` 행 DELETE | `status`, `returned_at` 으로 이력 보존 | 이력 보존 + "이미 반납됨" 판정을 조건부 UPDATE 로 할 수 있다 |
| `Review.anonymous_name = 익명(COUNT+1)` | 작성자 이름 마스킹으로 응답 시 생성, `UNIQUE(member_id, book_id)` | COUNT+1 도 동시 작성 시 중복 |
| 회원 탈퇴 = DELETE | `status = WITHDRAWN` (soft delete) | 대출·리뷰 이력의 FK 유지, 탈퇴와 대출이 동시에 일어날 때 조건부 UPDATE 로 판정 |

## 인덱스

| 인덱스 | 용도 |
|---|---|
| `uk_member_login_id` | 로그인 조회, 중복 가입 방지 |
| `uk_book_isbn` | 외부 API 적재 시 중복 방지 |
| `idx_book_title` | 제목 검색 (`LIKE '%q%'` 는 인덱스를 못 탄다 → 개선 후보: FULLTEXT ngram) |
| `idx_loan_member_status (member_id, status, due_date)` | 연체 여부 확인, 회원별 대출 목록 |
| `idx_loan_book_status (book_id, status)` | 도서별 대출 중 건수 |
| `uk_loan_member_loaned_book (member_id, loaned_book_id)` | V3. 한 회원이 같은 도서를 동시에 두 권 대출 금지. MySQL 에 부분 유니크 인덱스가 없어 생성 컬럼으로 표현 (반납 시 NULL → 재대출 가능) |

> 참고: `status` 가 FK 를 받치는 인덱스에 포함되어 있어서 `UPDATE loan SET status = ...` 가 일어나면 InnoDB 가 FK 를 다시 확인하며
> 부모(book, member) 행에 **S 락**을 건다. 반납 로직의 잠금 순서를 정할 때 이 점을 고려했다
