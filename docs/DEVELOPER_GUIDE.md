# LibraLends — Developer Guide

## 1. Introduction

This guide helps team members understand the LibraLends project structure, development workflow, and responsibilities when implementing features.

LibraLends is an academic project focused on demonstrating Object-Oriented Programming (OOP) and CRUD operations using Java, Swing, JDBC, and MySQL.

The goal is to build a functional application while maintaining an organized and understandable codebase.

## 2. Project Structure

The application follows a simple layered architecture.

| Package | Responsibility |
|---|---|
| `model` | Represents application data as Java objects. |
| `dao` | Handles SQL queries and database operations. |
| `database` | Manages database connections. |
| `ui` | Contains Swing forms and user interface components. |
| `service` | Applies rules that span multiple database changes in circulation. |

### Model

Model classes represent the objects used throughout the application.

For example, a `Student` class may contain student information, constructors, getters, and setters.

Model classes should not contain SQL queries or Swing components.

### DAO

DAO stands for Data Access Object.

DAO classes are responsible for communicating with the database and performing CRUD operations.

For example, `StudentDao` contains methods for adding, retrieving, updating, and deleting student records.

### Database

This package contains the shared `DatabaseConnection` class.

All DAO classes should use this class when establishing database connections instead of creating their own connection configurations.

### UI

This package contains the application's Swing forms and components.

UI classes are responsible for displaying information, accepting user input, and calling the appropriate methods to perform operations.

SQL queries should not be written directly inside Swing forms.

## 3. How the Packages Work Together

When a librarian adds a student, `StudentsPanel` reads the form and constructs a `Student`. A `SwingWorker` saves the student and loads the updated students and clearance statuses in `doInBackground`. Its `done` method calls `get()` for the result and updates the table on Swing's Event Dispatch Thread. Keeping JDBC off this thread allows Swing to keep responding while MySQL works. When debugging a failed worker, inspect the cause of the `ExecutionException` to see the underlying database error.

Edit screen layouts in the NetBeans GUI Builder and keep the `.form` file with its Java class. Put event handling and database-worker logic outside the generated layout blocks.

### Build the project one feature at a time

Start each feature with its model and SQL. Run the DAO or service tests before wiring up the buttons. For each feature, implement a successful action and reproduce one failure with the test database.

| Feature | Where to start | What to learn and try |
|---|---|---|
| Database setup | `DatabaseConfig`, `DatabaseConnection`, and `database/schema.sql` | Load connection settings from a properties file. Open a JDBC connection and close it with try-with-resources. Run the tests with the dedicated test configuration. |
| Authors | `AuthorDao` and `AuthorsPanel` | Bind the names to a prepared statement and read the generated ID after the insert. Add an author and select the saved row to see its ID. Try deleting an author linked to a book and see how the foreign key protects the link. |
| Students and clearance | `StudentDao`, `StudentsPanel`, and `BorrowingRecordDao.findStudentIdsWithPendingObligations` | Reuse the author workflow for students. Use a set of student IDs to display clearance from existing pending obligations. Check what happens when the last obligation is resolved. |
| Books and authors | `BookDao` and `BooksPanel` | Use the generated book ID to link the book to its authors in `book_author`. Save the book and its links in the same transaction, then try saving a link to an author that no longer exists. Assemble joined rows into complete books. |
| Physical copies | `BookCopyDao.updateInventory` and `BookCopiesPanel` | Use the book ID as a foreign key. Work out availability from the policy, condition, and active loan. Recheck the copy in a transaction when the user saves. Load a copy, change it in a second session, and see how the first session rejects the stale edit and refreshes the table. |
| Borrowing | `BorrowingService.borrowBook` and `BorrowingServiceIT` | Use `SELECT … FOR UPDATE` to make requests that share a student or copy wait for one another. Run the existing tests for two requests on the same copy and two requests near a student's limit. The unique index in the schema also protects the copy. |
| Returns and losses | `BorrowingService.returnBook` and `markAsLost` | Use the model's lifecycle methods to set the loan status, then save the loan, notes, and copy condition on one connection. Trace the commit for a damaged return and the rollback test when saving the copy fails. |
| Obligation resolution | `BorrowingService.resolveObligation` and `ObligationsPanel` | Lock the loan before checking whether its obligation is pending. Save the new status and appended notes together. Try resolving the same obligation twice. |
| Dashboard and reports | `DashboardPanel` and `ReportDao` | Use joins, `COUNT`, and `GROUP BY` for totals and lists. Use a read transaction so queries on the same screen can see one snapshot of the database while other sessions make changes. Compare the totals with the rows on screen. |
| Navigation and refresh | `MainFrame` and `AuthorsPanel` | Use `CardLayout` for screen navigation and listeners for button clicks. Read the form on the Event Dispatch Thread, run JDBC in `doInBackground()`, and call `get()` in `done()` before updating the table. Sort the table and confirm that editing a displayed row updates the right record. |

The DAO methods use `Optional` for lookups that may find no row. Some workers return a Java record to carry several related values back to the screen. When reading the tests for rollback and concurrency, start with the test assertions. `BorrowingService.ConnectionFactory` lets those tests open their own connections and simulate failures.

Author, book, and borrowing IDs come from MySQL `AUTO_INCREMENT` columns. Java uses `Integer` for these model fields so a new object can have a `null` ID before saving. `Statement.RETURN_GENERATED_KEYS` tells JDBC to make the assigned ID available after `executeUpdate()`. `getGeneratedKeys()` returns a result set. Call `next()` and then `getInt(1)` to read the ID from its first column. The DAO returns a new object with that ID. Student and copy IDs are strings entered by the librarian.

### Run the tests

- `mvn test` runs the unit tests without MySQL.
- `mvn verify` also runs the DAO and borrowing-service integration tests. Create a dedicated `libralends_test` database using a copy of `database/schema.sql` with its `CREATE DATABASE` and `USE` statements pointed at `libralends_test`. Copy `database-test.properties.example` to `database-test.properties` and fill in credentials for the test database. The test connection helper checks both the URL and the connected database name.

## 4. Before Starting a Task

Before implementing an assigned feature:

1. Check your assigned task on GitHub Projects.
2. Read the relevant requirements in `docs/PRD.md`.
3. Review the ERD and UI mockups.
4. Understand which classes and packages are involved.
5. Update your local repository.
6. Create a branch for your task.

Ask the team if any requirements are unclear before implementing them.

## 5. Implementing a Feature

For a typical CRUD module, the recommended implementation order is:

### Step 1 — Understand the requirements

Identify what information the feature manages and what operations are required.

### Step 2 — Create the model

Create the Java class representing the entity based on the agreed database design.

### Step 3 — Create the DAO

Implement the required database operations using JDBC and the shared database connection class.

### Step 4 — Test the database operations

Verify that the DAO methods work correctly before connecting them to the graphical interface.

### Step 5 — Create the UI

Implement the Swing interface based on the agreed mockup.

### Step 6 — Connect the UI and DAO

Connect buttons, forms, and tables to the appropriate DAO methods.

### Step 7 — Test the feature

Verify that the feature works correctly, including invalid inputs and unsuccessful operations.

## 6. Git Workflow

The `main` branch contains the shared, stable version of the application.

Once collaborative development begins, team members should work on separate branches.

### Starting a task

```bash
git switch main
git pull origin main
git switch -c feat/student-management
```

Replace the branch name with the feature you are working on.

### Saving changes

```bash
git status
git add .
git commit -m "feat: implement student registration"
```

Review your changes before staging and committing them.

### Uploading changes

```bash
git push -u origin feat/student-management
```

Create a pull request on GitHub when your changes are ready for review.

Do not merge unfinished or untested features into `main`.

## 7. Commit Message Conventions

Use Conventional Commits to make changes easier to understand.

| Prefix | Purpose |
|---|---|
| `feat:` | New functionality |
| `fix:` | Bug fixes |
| `docs:` | Documentation changes |
| `refactor:` | Code restructuring without changing functionality |
| `test:` | Adding or updating tests |
| `chore:` | Project setup and maintenance |

Examples:

```text
feat: implement student registration
fix: validate empty book title
docs: update database design
refactor: simplify student DAO
```

## 8. Coding Guidelines

- Use meaningful class, method, and variable names.
- Use PascalCase for class names.
- Use camelCase for methods and variables.
- Keep each class focused on its responsibility.
- Apply encapsulation where appropriate.
- Avoid unnecessary duplication.
- Use prepared statements for SQL queries.
- Close database resources properly.
- Do not commit database credentials.
- Do not modify unrelated features without informing the team.
- Understand the code you contribute, including AI-generated code.

## 9. Task Completion Checklist

Before submitting a pull request:

- [ ] The assigned requirements are implemented.
- [ ] The code follows the project structure.
- [ ] The application builds successfully.
- [ ] The feature has been tested.
- [ ] Invalid inputs are handled appropriately.
- [ ] No database credentials are committed.
- [ ] Unrelated files have not been modified.
- [ ] The contributor can explain their implementation.
- [ ] A pull request has been created.

## 10. Project References

- `README.md` — Project overview and setup instructions.
- `docs/PRD.md` — Project requirements and scope.
- `docs/ARCHITECTURE.md` — Application architecture.
- `docs/design/` — Database design and UI mockups.

This guide may be updated as the team agrees on additional development practices.
