# LibraLends Architecture

LibraLends is a Java Swing desktop app that talks directly to MySQL through JDBC. `com.libralends.ui.MainFrame` starts Swing on the Event Dispatch Thread and opens the Dashboard. Its `CardLayout` switches between the five main modules. There is no librarian authentication step.

## Package responsibilities

All application packages are under `src/main/java/com/libralends`.

| Package | Responsibility |
| --- | --- |
| `ui` | Swing screens and forms. Panels read and validate input, run database work in a `SwingWorker`, and update the screen on Swing's Event Dispatch Thread. Catalog and student panels call DAOs directly. Checkout, returns, and obligations call the borrowing service. |
| `model` | Java objects for students, authors, titles, physical copies, and loans. Enums represent copy policy, condition, and loan outcomes. `BorrowingRecord` checks and applies loan status changes. |
| `dao` | Data access objects that run SQL using JDBC prepared statements and turn rows into Java objects. `ReportDao` reads summary reports, while the Dashboard uses copy and borrowing DAOs for its counts and active loan list. |
| `service` | `BorrowingService` checks borrowing eligibility and manages transactions for checkout, returns, loss, and obligation resolution. |
| `database` | `DatabaseConfig` checks the `libralends.config` JVM property, then the working directory, then the home directory's `.libralends` subdirectory. `DatabaseConnection` opens JDBC connections and provides a shared rollback helper. |

## How writes stay consistent

- **Catalog.** MySQL generates the Author ID or Book ID on insert. The DAO reads the ID through JDBC. `BookDao` saves the title and its author links in one transaction.
- **Checkout.** `BorrowingService` locks the student and copy rows before checking the student's active loans and the copy's availability. MySQL also enforces one active loan per copy through a unique index.
- **Returns and loss.** The service locks the loan and copy, then saves the loan outcome, notes, and any new copy condition together. If a write fails, it rolls back the transaction.
- **Inventory and obligations.** `BookCopyDao` locks the copy and checks its current state before applying an inventory edit. Resolving an obligation locks the loan and saves the new obligation status with any additional notes.

A DAO method that accepts a JDBC `Connection` uses the caller's transaction. The caller is responsible for committing, rolling back, and closing the connection.

## How reads reach the screen

`BorrowersCardPanel` refreshes the shared data for **Borrow Book**, **Returns**, and **Obligations** after a circulation change. The card, Dashboard, and Summary Reports use read transactions so related queries can see a consistent view. Catalog, inventory, and borrowing queries that join authors can return several SQL rows for the same title, copy, or loan. The DAOs group those rows into an object with a complete author list.

See the [database diagram](design/erd.md) for the relationships and the [business rules](BUSINESS_RULES.md) for the conditions applied by the UI, service, and database.
