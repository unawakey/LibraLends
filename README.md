# LibraLends

LibraLends is a desktop app in development for school librarians. The goal is to give them one place to manage student records, keep track of books and authors, and see which books are out on loan.

The project is built by seven trainees as part of TESDA Java Programming NC III.

## Features

- A dashboard for library activity at a glance
- Student records and clearance status
- A catalog of books and authors
- A borrower's card for loans, due dates, and returns
- Summary reports for availability, overdue books, and clearance holds

## How the project is organized

LibraLends uses Java and Maven, with Swing for the desktop screens and MySQL for storing library records. The code lives under `src/main/java/com/libralends`.

| Package | What goes there |
| --- | --- |
| `ui` | The screens librarians interact with |
| `model` | Java objects for records such as books and students |
| `dao` | Code that looks up and saves library records |
| `service` | Borrowing, return, loss, and obligation rules |
| `database` | The shared helper for opening database connections |

## Getting started

Open the repository as a Maven project in NetBeans or IntelliJ IDEA. Use JDK 21 for both the project and Maven.

For a fresh local app setup, initialize MySQL with `database/schema.sql`, copy `database.properties.example` to `database.properties`, and fill in your connection details. Run `com.libralends.ui.MainFrame` from the project directory.

Run `mvn test` for the unit tests. Run `mvn verify` for unit and integration tests after setting up a separate `libralends_test` database and `database-test.properties`. The developer guide describes the test setup.

## Project docs

- [Project requirements](docs/PRD.md)
- [Screen mockups](docs/mockups)
- [Database design](docs/design/erd.png)
- [Architecture](docs/ARCHITECTURE.md) and [developer guide](docs/DEVELOPER_GUIDE.md)
