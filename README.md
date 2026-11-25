# LibraLends

LibraLends is a desktop app in development for school librarians. The goal is to give them one place to manage student records, keep track of books and authors, and see which books are out on loan.

The project is built by seven trainees as part of TESDA Java Programming NC III.

## What we're building

- A dashboard for library activity at a glance
- Student records and clearance status
- A catalog of books and authors
- A borrower's card for loans, due dates, and returns
- Summary reports for availability, overdue books, and clearance holds

The Java project and a shared database connection helper are in place. The app currently prints a greeting when you run it. The library screens and MySQL integration are planned.

## How the project is organized

LibraLends uses Java and Maven, with Swing planned for the desktop screens and MySQL for storing library records. The code lives under `src/main/java/com/libralends` and is organized around four roles:

| Package | What goes there |
| --- | --- |
| `ui` | The screens librarians interact with |
| `model` | Java objects for records such as books and students |
| `dao` | Code that looks up and saves library records |
| `database` | The shared helper for opening database connections |

## Getting started

Open the repository as a Maven project in NetBeans or IntelliJ IDEA. Use JDK 27 for the project and Maven, then run the `LibraLends` class from your IDE. You can also run `mvn verify` from the project folder to check the build. The current project runs without a MySQL server.

## Project docs

- [Project requirements](docs/PRD.md)
- [Screen mockups](docs/mockups)
- [Database design](docs/design/erd.png)
- [Architecture](docs/ARCHITECTURE.md) and [developer guide](docs/DEVELOPER_GUIDE.md)
