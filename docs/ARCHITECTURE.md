# LibraLends Architecture

LibraLends is a small Java Swing application for practicing object-oriented programming and CRUD with MySQL. Its Java sources live under the `com.libralends` base package in Maven's standard `src/main/java` directory.

## Package responsibilities

| Package | Responsibility |
| --- | --- |
| `model` | Holds Java objects that represent library records such as books and students. These objects are shared by the UI and DAOs. |
| `dao` | Uses JDBC connections to run SQL and maps query results to model objects. |
| `database` | Opens JDBC connections through `DatabaseConnection` using database settings supplied by the application. |
| `ui` | Holds Swing forms and components. These display data and call DAOs in response to user actions. |

`com.libralends.LibraLends` is the application entry point.

## How the packages will work together

For a future book search, a Swing form in `ui` will pass the search term to a DAO. The DAO will open a connection through `DatabaseConnection`, run the query, and return book objects from `model`. The form will display those objects. The DAO will close the connection and other JDBC resources with try-with-resources.

`DatabaseConnection.open` accepts a JDBC URL, username, and password. When MySQL integration begins, the team will need to supply those settings from outside the source code and add the MySQL JDBC driver to the Maven project.

## Building in NetBeans or IntelliJ IDEA

Open the repository as a Maven project using its root `pom.xml`. Configure both the project and the Maven runner to use JDK 27, as specified by the POM. Run `mvn verify` to check the skeleton. The build does not require a running database.
