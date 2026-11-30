# LibraLends — Product Requirements Document

**Version:** 0.1  
**Status:** Draft  
**Program:** TESDA Java Programming NC III  
**Team Size:** 7 members

## 1. Project Overview

LibraLends is a desktop-based school library lending system developed as a group project for TESDA Java Programming NC III.

The main purpose of this project is to demonstrate Object-Oriented Programming (OOP), CRUD (Create, Read, Update, and Delete) operations, and MySQL database connectivity using Java.

The system is based on a hypothetical school library that uses manual recordkeeping.

## 2. Problem Statement

Managing library records manually can be time-consuming and may lead to errors, missing records, and difficulties in tracking borrowed and returned books.

LibraLends aims to provide a simple application where librarians can manage library records and lending activities in one place.

## 3. Project Objectives

- Apply Object-Oriented Programming concepts in Java.
- Perform CRUD operations on library records.
- Connect a Java application to a MySQL database using JDBC.
- Apply basic relational database concepts.
- Create a functional graphical user interface using Java Swing.
- Manage basic book borrowing and returning activities.
- Practice teamwork and version control using Git and GitHub.

## 4. Intended Users

The main user of the system is a school librarian who is responsible for managing student records, books, authors, and lending activities.

Students are recorded in the system but do not directly use the application.

## 5. Functional Requirements

### 5.1 Dashboard

- Display basic library statistics.
- Display active borrowing records.
- Provide shortcuts for borrowing and returning books.

### 5.2 Student Management

- Add student records.
- View and search student records.
- Update student information.
- Delete student records where allowed.
- Display student clearance status.

### 5.3 Books and Authors Management

- Add, view, update, and delete book records.
- Add, view, update, and delete author records.
- Associate books with their authors.
- Display book availability status.

#### Catalog identifier and deletion rules

- MySQL assigns integer Author IDs and Book IDs. The forms display **Auto-generated** for a new record and show the assigned ID when a saved record is selected. Both ID fields are read-only.
- The librarian enters Student IDs and Copy IDs as text. MySQL assigns integer Borrow IDs.
- A book must have at least one saved author. Creating the book and linking its authors succeeds or rolls back as one operation.
- An author linked to a book and a book with physical copies are protected from deletion. Deleting a book removes its author links.

### 5.4 Borrower's Card

- Record book borrowing activities.
- Associate borrowing records with students and books.
- Record borrowing dates and due dates.
- Update records when books are returned.
- Record book conditions and librarian notes.
- View and search borrowing records.
- Display borrowing status and history.

### 5.5 Summary Reports

- Display basic library statistics.
- Display available and unavailable books.
- Display active and overdue borrowing records.
- Display students with library clearance holds.

## 6. Non-Functional Requirements

- The application should be simple and easy to use.
- The interface should be consistent across all screens.
- User inputs should be validated before saving.
- Database records should remain accurate and consistent.
- The application should display understandable error messages.
- The source code should be organized and readable.
- The project should be compatible with NetBeans and IntelliJ IDEA.

## 7. Project Scope and Limitations

LibraLends is an academic project focused on demonstrating OOP, CRUD operations, and database connectivity. It is not intended to be a complete library management system for actual school use.

The project focuses on basic library record management and lending activities.

The following features are outside the current scope:

- Online and mobile access
- Student self-service portal
- Automated notifications
- Online payments and fines
- Barcode scanning
- Integration with other school systems

Additional features may be considered if required by the instructor or agreed upon by the team.

## 8. Technology Stack

| Technology | Purpose |
|---|---|
| Java | Main programming language |
| Java Swing | Graphical user interface |
| MySQL | Database management |
| JDBC | Java and MySQL connectivity |
| Apache Maven | Project and dependency management |
| Git | Version control |
| GitHub | Code sharing and team collaboration |
| Apache NetBeans / IntelliJ IDEA | Development environments |

## 9. Existing Project Materials

The team has already prepared the following:

- Initial project concept
- Preliminary UI mockups
- Preliminary Entity Relationship Diagram (ERD)
- GitHub repository
- Initialized Maven project

The existing UI mockups and ERD will be reviewed and updated based on the agreed project requirements.

## 10. Pending Decisions

The following still need to be discussed by the team:

- Required information for each record
- Book borrowing and returning rules
- Book availability status
- Student clearance rules
- Handling the deletion of related records
- Whether a login system is needed
- Final database structure
- Final UI design
- Instructor requirements and submission deadline

## 11. Success Criteria

The project will be considered complete when:

- OOP concepts are properly applied in the source code.
- CRUD operations work correctly.
- The application successfully connects to MySQL.
- Database relationships work correctly.
- Basic borrowing and returning operations work.
- All required screens are functional.
- The application handles common invalid inputs.
- Team members can build, run, demonstrate, and explain the application.

## 12. Revision History

| Version | Description |
|---|---|
| 0.1 | Initial draft based on the project concept, UI mockups, and ERD. |
