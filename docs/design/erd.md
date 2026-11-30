# Database design

The diagram follows [the MySQL schema](../../database/schema.sql).

```mermaid
erDiagram
    BOOK ||--o{ BOOK_AUTHOR : has
    AUTHOR ||--o{ BOOK_AUTHOR : contributes
    BOOK ||..o{ BOOK_COPY : has
    STUDENT ||..o{ BORROWING_RECORD : borrows
    BOOK_COPY ||..o{ BORROWING_RECORD : loan_history

    STUDENT {
        VARCHAR(20) student_id PK "Manual"
        VARCHAR(50) first_name
        VARCHAR(50) last_name
        VARCHAR(50) course
        VARCHAR(20) contact_no
    }

    AUTHOR {
        INT author_id PK "AUTO_INCREMENT"
        VARCHAR(50) first_name
        VARCHAR(50) last_name
    }

    BOOK {
        INT book_id PK "AUTO_INCREMENT"
        VARCHAR(150) title
        VARCHAR(17) isbn "Optional"
        VARCHAR(50) genre
    }

    BOOK_AUTHOR {
        INT book_id PK, FK "NOT NULL"
        INT author_id PK, FK "NOT NULL"
    }

    BOOK_COPY {
        VARCHAR(20) copy_id PK "Manual"
        INT book_id FK "NOT NULL"
        ENUM circulation_policy
        ENUM physical_condition
    }

    BORROWING_RECORD {
        INT borrow_id PK "AUTO_INCREMENT"
        VARCHAR(20) student_id FK
        VARCHAR(20) copy_id FK
        DATETIME borrow_date
        DATETIME due_date
        DATETIME return_date "Optional"
        ENUM return_condition "Optional"
        ENUM borrowing_status
        ENUM obligation_status
        TEXT librarian_notes "Optional"
        VARCHAR(20) active_copy_id UK "Generated from borrowing status"
    }
```

The application requires at least one author per book. The `book_author` primary key is the pair of `book_id` and `author_id`. The foreign key from `book_author` to `book` cascades on delete. The other foreign keys restrict deletion.
