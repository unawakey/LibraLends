# LibraLends Architecture

LibraLends is a small Java Swing application for practicing object-oriented programming and CRUD with MySQL. Its Java sources live under the `com.libralends` base package in Maven's standard `src/main/java` directory.

## Package responsibilities

| Package | Responsibility |
| --- | --- |
| `model` | Holds Java objects that represent library records such as books and students. These objects are shared by the UI and DAOs. |
| `dao` | Uses JDBC connections to run SQL and maps query results to model objects. |
| `database` | Opens JDBC connections through `DatabaseConnection` using database settings supplied by the application. |
| `service` | Applies circulation rules and manages the transaction for each lending operation. |
| `ui` | Holds Swing forms and components. These read input, call DAOs or the borrowing service, and display the result. |

`com.libralends.ui.MainFrame` starts the Swing application on the Event Dispatch Thread.

## Save an author

1. The Save button calls `AuthorsPanel.saveAuthor`, which reads and validates the fields and creates an `Author`.
2. The worker's `doInBackground` calls `AuthorDao.create`. The DAO inserts the names with a prepared statement and asks JDBC for the generated ID. It returns an `Author` with that ID and closes the JDBC resources with try-with-resources.
3. The same worker loads the updated list after a successful write. Swing calls `done` on the Event Dispatch Thread, where the panel replaces the table rows and shows the result. If the write succeeds and the reload fails, the message reports both outcomes.

DAO methods that open their own connection are convenient for standalone calls. Methods that accept a `Connection` allow the service or integration tests to keep several calls in the same transaction. The caller owns that connection and decides when to commit, roll back, and close it.

## Save a book

`BookDao.create` inserts the book, reads its generated ID, and uses that ID in the `book_author` rows. The book and its author links are saved in one transaction. If an author link fails, the transaction rolls back the book insert too.

## Return a damaged copy

1. The Borrower's Card runs `BorrowingService.returnBook` in a worker. The service opens one connection and starts a transaction.
2. The service locks the borrowing record and then the physical copy. It checks that the loan is active, records the damage and notes, and saves the updated loan and copy on that connection.
3. The service commits when both updates succeed and rolls back on failure. A second worker reloads the Borrowing and Obligations tabs, then the card enables their actions.

Read the transaction from top to bottom in each service operation. Turning off auto-commit lets every write on that connection wait for one `commit()`. If a write or the commit throws, the catch block rolls back. Try-with-resources closes the connection when the method exits.

Borrowing locks the student before the copy and checks eligibility after acquiring both locks. Waiting for the student lock makes the three-loan limit hold during concurrent requests. The copy lock coordinates availability with other loans, returns, and inventory edits. The unique active-copy index in MySQL also enforces that each copy has at most one active loan. Obligation resolution locks the loan so concurrent requests cannot both append settlement notes.

## Reading books with multiple authors

The catalog, inventory, and borrowing queries return one SQL row per author. Keep each book, copy, or loan together in the `ORDER BY` when editing these queries. Each DAO uses a regular `while (results.next())` loop.

| Book ID | Author | What the loop does |
|---|---|---|
| 1 | Ada | Starts book 1 and remembers Ada. |
| 1 | Grace | Adds Grace to book 1's author list. |
| 2 | Mary | Stores both authors on book 1, then starts book 2 and remembers Mary. |

After the loop, store Mary's author list on book 2. The end of the results finishes the last book. Copy and borrowing queries follow the same steps using the copy ID or borrowing ID to detect the next group.
