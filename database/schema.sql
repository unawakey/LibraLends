-- LibraLends - Schema v2 (MySQL 8.4)
-- Run on a fresh database. This script does not drop existing tables.
CREATE DATABASE IF NOT EXISTS libralends
    CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci;
USE libralends;

CREATE TABLE student (
    student_id VARCHAR(20) PRIMARY KEY,
    first_name VARCHAR(50) NOT NULL,
    last_name VARCHAR(50) NOT NULL,
    course VARCHAR(50) NOT NULL,
    contact_no VARCHAR(20) NOT NULL
) ENGINE=InnoDB;

CREATE TABLE author (
    author_id INT AUTO_INCREMENT PRIMARY KEY,
    first_name VARCHAR(50) NOT NULL,
    last_name VARCHAR(50) NOT NULL
) ENGINE=InnoDB;

CREATE TABLE book (
    book_id INT AUTO_INCREMENT PRIMARY KEY,
    title VARCHAR(150) NOT NULL,
    isbn VARCHAR(17) NULL,
    genre VARCHAR(50) NOT NULL
) ENGINE=InnoDB;

-- Many-to-many relationship between books and authors.
CREATE TABLE book_author (
    book_id INT NOT NULL,
    author_id INT NOT NULL,
    PRIMARY KEY (book_id, author_id),
    FOREIGN KEY (book_id) REFERENCES book(book_id) ON DELETE CASCADE,
    FOREIGN KEY (author_id) REFERENCES author(author_id) ON DELETE RESTRICT
) ENGINE=InnoDB;

CREATE TABLE book_copy (
    copy_id VARCHAR(20) PRIMARY KEY,
    book_id INT NOT NULL,
    circulation_policy ENUM('BORROWABLE', 'REFERENCE_ONLY') NOT NULL DEFAULT 'BORROWABLE',
    physical_condition ENUM('GOOD', 'DAMAGED', 'LOST') NOT NULL DEFAULT 'GOOD',
    FOREIGN KEY (book_id) REFERENCES book(book_id) ON DELETE RESTRICT
) ENGINE=InnoDB;

CREATE TABLE borrowing_record (
    borrow_id INT AUTO_INCREMENT PRIMARY KEY,
    student_id VARCHAR(20) NOT NULL,
    copy_id VARCHAR(20) NOT NULL,
    borrow_date DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    due_date DATETIME NOT NULL,
    return_date DATETIME NULL,
    return_condition ENUM('GOOD', 'DAMAGED') NULL,
    borrowing_status ENUM('ACTIVE', 'RETURNED', 'LOST') NOT NULL DEFAULT 'ACTIVE',
    obligation_status ENUM('PENDING', 'RESOLVED') NOT NULL DEFAULT 'PENDING',
    librarian_notes TEXT NULL,

    -- NULL values may repeat in a unique index; active copy IDs may not.
    active_copy_id VARCHAR(20) GENERATED ALWAYS AS (
        CASE WHEN borrowing_status = 'ACTIVE' THEN copy_id ELSE NULL END
    ) STORED,
    UNIQUE KEY uq_active_copy (active_copy_id),
    INDEX idx_student_status (student_id, borrowing_status),
    INDEX idx_status_due (borrowing_status, due_date),
    FOREIGN KEY (student_id) REFERENCES student(student_id) ON DELETE RESTRICT,
    FOREIGN KEY (copy_id) REFERENCES book_copy(copy_id) ON DELETE RESTRICT,
    CONSTRAINT chk_due_date CHECK (due_date > borrow_date),
    CONSTRAINT chk_return_date CHECK (return_date IS NULL OR return_date >= borrow_date),
    CONSTRAINT chk_borrowing_lifecycle CHECK (
        (borrowing_status = 'ACTIVE' AND return_date IS NULL AND return_condition IS NULL AND obligation_status = 'PENDING')
        OR (borrowing_status = 'RETURNED' AND return_date IS NOT NULL AND return_condition IS NOT NULL
            AND (return_condition = 'DAMAGED' OR obligation_status = 'RESOLVED'))
        OR (borrowing_status = 'LOST' AND return_date IS NULL AND return_condition IS NULL)
    )
) ENGINE=InnoDB;

-- Application rules (not fully enforced by this schema):
-- 1. Save a book with at least one existing author. Use the generated book ID
--    to insert its author links in the same transaction.
-- 2. Before borrowing, lock the student and copy rows in a transaction;
--    check maximum 3 active records, no overdue active records, and copy
--    policy/condition. Set due_date = borrow_date + INTERVAL 7 DAY.
-- 3. Process returns/losses and copy condition changes atomically.
--    Good returns resolve obligations; damaged returns may remain pending.
--    Lost copies remain unavailable until explicitly recovered or resolved
--    through an appropriate inventory workflow; settlement alone does not
--    make a lost copy available.
-- 4. Clearance is derived: no records with obligation_status = 'PENDING'.
-- 5. Overdue means ACTIVE and due_date < CURRENT_TIMESTAMP.
-- 6. Availability means BORROWABLE, GOOD, and no active borrowing record.
-- 7. Do not delete borrowing history; restrict deletion in application code
--    and database user permissions. Validate nonblank input in Java.
