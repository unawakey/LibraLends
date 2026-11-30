# LibraLends

LibraLends is a Java desktop application for managing school library inventory and lending. Seven trainees built it as a group project for TESDA Java Programming NC III. The app opens directly to the Dashboard without a librarian login.

The native v1.0.0 release targets Windows x64. The Maven project and standalone JAR can be built and run on other platforms with JDK 21 and access to MySQL.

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

LibraLends checks `-Dlibralends.config` first, then `database.properties` in the working directory, then `.libralends/database.properties` in your home directory. An invalid explicit path produces an error. The home-directory file lets you launch the app from any directory without setting a JVM option.

Run `mvn test` for unit tests. See the developer guide for executable JAR startup and the separate database required for `mvn verify`. [Developer guide](docs/DEVELOPER_GUIDE.md)

## Documentation

- [User guide](docs/USER_GUIDE.md) for day-to-day library work
- [Product requirements](docs/PRD.md) and [business rules](docs/BUSINESS_RULES.md)
- [Architecture](docs/ARCHITECTURE.md) and [database diagram](docs/design/erd.md)
- [Original screen mockups](docs/mockups), preserved as design references

![Original LibraLends dashboard mockup](docs/mockups/dashboard.png)

*Dashboard mockup from the design phase.*
