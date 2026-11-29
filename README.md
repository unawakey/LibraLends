# LibraLends Design Milestone

The `demo/design-milestone` branch is an academic presentation snapshot of LibraLends, a school library lending system developed for TESDA Java Programming NC III. It demonstrates the finalized Swing interface, MySQL database design and connectivity, and planned Java class structure.

## Run the interface

Use JDK 21 or later and Maven. From the project directory, run:

```sh
mvn clean compile
java -cp target/classes com.libralends.ui.MainFrame
```

You can also open the Maven project in NetBeans and choose **Run Project**. Open the paired `.java` and `.form` views in the GUI Builder to present the layouts.

The Dashboard, Students, Books & Authors, Borrower's Card, and Summary Reports are available from the sidebar. The catalog, borrower's card, and reports retain their nested tabs. Tables are empty and dashes mark unavailable data. Form inputs and selectors show the layout and available choices. Record actions, search, refresh, borrowing transactions, obligation resolution, and report queries are disabled. The Dashboard's circulation shortcuts open the Borrower's Card.

## Demonstrate database connectivity

The Swing prototype starts without MySQL. For the separate JDBC demonstration, use a running MySQL instance with [the project schema](database/schema.sql) installed. Copy `database.properties.example` to `database.properties` in the project directory and set the JDBC URL and credentials for that instance. Then run:

```sh
mvn compile org.codehaus.mojo:exec-maven-plugin:3.6.3:exec \
  -Dexec.executable=java \
  "-Dexec.args=-classpath %classpath com.libralends.database.DatabaseConnectionTest"
```

The check opens and closes a connection and prints the connected database name. `DatabaseConfig` and `DatabaseConnection` contain the retained JDBC implementation.

## Java structure and design references

- `ui` contains the Swing layouts, CardLayout navigation, and shared styling.
- `model` contains the domain classes, relationships, constructors, accessors, and enums. The snapshot excludes DAO and service implementations, their integration tests, and model tests for removed runtime behavior. Basic model tests run with `mvn test`.
- The [requirements and business rules](docs/PRD.md), [architecture](docs/ARCHITECTURE.md), [developer guide](docs/DEVELOPER_GUIDE.md), [screen mockups](docs/mockups), and [database ERD](docs/design/erd.png) describe the full system design.
