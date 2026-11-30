# LibraLends

LibraLends is a Java desktop application for managing school library inventory and lending. Seven trainees built it as a group project for TESDA Java Programming NC III. The app opens directly to the Dashboard without a librarian login.

## Features

- **Dashboard** shows total copies, available copies, current loans, and overdue loans, with shortcuts for borrowing and returns.
- **Students** manages student records and shows clearance status.
- **Books & Authors** manages authors, book titles, and individual physical copies. MySQL assigns Author IDs and Book IDs. Librarians enter Student IDs and Copy IDs.
- **Borrowers Card** has **Borrow Book**, **Returns**, and **Obligations** tabs for checkout, returns, lost copies, and damage or loss follow-up. A student can have up to three active loans, each due in seven calendar days.
- **Summary Reports** shows active and overdue loans, availability by title, and students with clearance holds.

## Development setup

Use JDK 21, Apache Maven, and MySQL 8.4. The interface uses Java Swing, database access uses JDBC with MySQL Connector/J, and tests use JUnit 5.

1. Initialize a fresh local database with [database/schema.sql](database/schema.sql).
2. Copy [database.properties.example](database.properties.example) to `database.properties` in the repository root and enter your MySQL connection details.
3. Open the repository as a Maven project and run `com.libralends.ui.MainFrame` with the repository root as the working directory.

Run `mvn test` for unit tests. The [developer guide](docs/DEVELOPER_GUIDE.md) covers command-line startup and the separate database required for `mvn verify`.

## Documentation

- [User guide](docs/USER_GUIDE.md) for day-to-day library work
- [Product requirements](docs/PRD.md) and [business rules](docs/BUSINESS_RULES.md)
- [Architecture](docs/ARCHITECTURE.md) and [database diagram](docs/design/erd.md)
- [Original screen mockups](docs/mockups), preserved as design references

![Original LibraLends dashboard mockup](docs/mockups/dashboard.png)

*Dashboard mockup from the design phase.*
