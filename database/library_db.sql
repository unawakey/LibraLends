-- Library database schema for MySQL 8.4.3

CREATE DATABASE IF NOT EXISTS library_db
  CHARACTER SET utf8mb4
  COLLATE utf8mb4_0900_ai_ci;

USE library_db;

CREATE TABLE IF NOT EXISTS Student (
  student_id VARCHAR(20) NOT NULL,
  first_name VARCHAR(50) NOT NULL,
  last_name VARCHAR(50) NOT NULL,
  date_of_birth DATE NOT NULL,
  course VARCHAR(50) NOT NULL,
  contact_no VARCHAR(20) NOT NULL,
  clearance_status VARCHAR(30) NOT NULL,
  PRIMARY KEY (student_id)
) ENGINE=InnoDB;

CREATE TABLE IF NOT EXISTS Author (
  author_id VARCHAR(20) NOT NULL,
  author_first_name VARCHAR(50) NOT NULL,
  author_last_name VARCHAR(50) NOT NULL,
  author_nationality VARCHAR(50) NOT NULL,
  PRIMARY KEY (author_id)
) ENGINE=InnoDB;

CREATE TABLE IF NOT EXISTS Book (
  book_id VARCHAR(20) NOT NULL,
  book_title VARCHAR(150) NOT NULL,
  author_id VARCHAR(20) NOT NULL,
  genre VARCHAR(50) NOT NULL,
  status VARCHAR(30) NOT NULL,
  PRIMARY KEY (book_id),
  KEY idx_book_author_id (author_id),
  CONSTRAINT fk_book_author
    FOREIGN KEY (author_id) REFERENCES Author (author_id)
    ON UPDATE CASCADE
    ON DELETE RESTRICT
) ENGINE=InnoDB;

CREATE TABLE IF NOT EXISTS Borrower (
  borrow_id INT NOT NULL AUTO_INCREMENT,
  student_id VARCHAR(20) NOT NULL,
  book_id VARCHAR(20) NOT NULL,
  borrow_date DATETIME NOT NULL,
  date_returned DATETIME NULL,
  due_date DATETIME NOT NULL,
  return_book_condition VARCHAR(100) NULL,
  librarian_notes TEXT NULL,
  PRIMARY KEY (borrow_id),
  KEY idx_borrower_student_id (student_id),
  KEY idx_borrower_book_id (book_id),
  CONSTRAINT fk_borrower_student
    FOREIGN KEY (student_id) REFERENCES Student (student_id)
    ON UPDATE CASCADE
    ON DELETE RESTRICT,
  CONSTRAINT fk_borrower_book
    FOREIGN KEY (book_id) REFERENCES Book (book_id)
    ON UPDATE CASCADE
    ON DELETE RESTRICT
) ENGINE=InnoDB;
