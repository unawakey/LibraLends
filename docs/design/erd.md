# Database design

The editable diagram follows the six tables in [database/schema.sql](../../database/schema.sql). The [original ERD image](erd.png) is a design reference from before the schema was finalized.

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
        ENUM circulation_policy "BORROWABLE (default) or REFERENCE_ONLY"
        ENUM physical_condition "GOOD (default), DAMAGED, or LOST"
    }

    BORROWING_RECORD {
        INT borrow_id PK "AUTO_INCREMENT"
        VARCHAR(20) student_id FK
        VARCHAR(20) copy_id FK
        DATETIME borrow_date "Defaults to CURRENT_TIMESTAMP"
        DATETIME due_date
        DATETIME return_date "Optional"
        ENUM return_condition "Optional, GOOD or DAMAGED"
        ENUM borrowing_status "ACTIVE (default), RETURNED, or LOST"
        ENUM obligation_status "PENDING (default) or RESOLVED"
        TEXT librarian_notes "Optional"
        VARCHAR(20) active_copy_id UK "Stored copy ID for ACTIVE loans, NULL otherwise"
    }
```

- The diagram shows what the database permits. The app requires at least one author per book. The `book_author` primary key is the pair of `book_id` and `author_id`.
- Deleting a book cascades to its author links. All other foreign keys restrict deletion.
- The unique `active_copy_id` allows one active loan per copy and multiple past loans. Schema checks require the due date to follow the borrowing date and enforce valid combinations of loan status, return date, condition, and obligation status.
- The app calculates availability and clearance from copy settings and borrowing records. See the [business rules](../BUSINESS_RULES.md).
