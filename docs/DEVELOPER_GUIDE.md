# LibraLends Developer Guide

## Development environment

Install JDK 21, Apache Maven, and MySQL 8.4. Open the repository as a Maven project in NetBeans or IntelliJ IDEA. Run `java -version` and `mvn -v` to check that Java and Maven are using JDK 21.

Development and JAR execution are cross-platform. The native v1.0.0 release targets Windows x64.

## Set up the application database

1. Start MySQL. From the repository root, load [database/schema.sql](../database/schema.sql) with a MySQL account that can create the database and tables.

   ```sh
   mysql -u root -p
   ```

   Load the schema at the MySQL prompt.

   ```text
   SOURCE database/schema.sql
   ```

2. Use a MySQL account with read and write access to the application tables. The schema creates the `libralends` database and its tables. Set up the MySQL account separately.
3. Copy the example file to one of the locations below. Set `db.url`, `db.username`, and `db.password`. The example URL points to `jdbc:mysql://localhost:3306/libralends`. [Example configuration](../database.properties.example)

LibraLends looks for its configuration in this order.

1. The file specified by the JVM system property `libralends.config`. If you set this property, the file must be readable. An invalid path or unreadable file produces an error and stops the lookup. Use an absolute path for launches from different directories.
2. `database.properties` in the current working directory. Use the repository root for the IDE and Maven commands below.
3. `database.properties` in the `.libralends` directory in your home directory. Create the directory if needed.

Keep the credentials in the external file. The executable JAR excludes local database configuration. The schema is for a fresh database. Its table creation statements can fail if the tables already exist.

## Run from source

Run `com.libralends.ui.MainFrame` from your IDE with the repository root as the working directory. NetBeans uses the checked-in [run action](../nbactions.xml). To launch from a terminal, run Maven from the repository root.

```sh
mvn compile org.codehaus.mojo:exec-maven-plugin:3.6.3:java
```

The app opens on the Dashboard, which displays configuration file errors. If the file loads but the Dashboard cannot load data, check that MySQL is running and the schema exists. You can run `com.libralends.database.DatabaseConnectionTest` to check the connection independently of Swing.

## Run the executable JAR

Build it with `mvn package` and launch it from the repository root with Java 21.

```sh
java -jar target/LibraLends-1.0.0.jar
```

With the home-directory configuration in place, you can also launch the JAR by absolute path from any directory without a local `database.properties`. To select a specific configuration, pass its absolute path before `-jar`. This example uses PowerShell and assumes you are in the repository root.

```powershell
java "-Dlibralends.config=C:/path/to/database.properties" -jar "target/LibraLends-1.0.0.jar"
```

## Project layout

| Path | Contents |
| --- | --- |
| `src/main/java/com/libralends/ui` | Swing screens, event handlers, and NetBeans `.form` files |
| `src/main/java/com/libralends/model` | Library records and status enums |
| `src/main/java/com/libralends/dao` | SQL queries and database writes |
| `src/main/java/com/libralends/service` | Circulation rules and transactions |
| `src/main/java/com/libralends/database` | Connection settings and helpers |
| `src/test/java/com/libralends` | Model, DAO, report, and borrowing-service tests |
| `database/schema.sql` | MySQL tables, relationships, and constraints |
| `docs/design`, `docs/mockups` | Database diagram and original design references |

Keep each NetBeans `.form` file with its Java class when editing layouts and put event-handling logic outside the generated layout blocks. See the [architecture](ARCHITECTURE.md) for an example of how a screen action reaches the database.

## Run tests

- **Unit tests.** Run `mvn test`. Maven Surefire runs the JUnit model tests without MySQL.
- **Integration tests.** Run `mvn verify` after setting up the dedicated database below. Maven Failsafe runs the `*IT` classes, which cover DAO operations, report queries, and circulation rules, including rollbacks and concurrent borrowing.

1. Make a temporary copy of [database/schema.sql](../database/schema.sql). In that copy, replace `libralends` with `libralends_test` in the `CREATE DATABASE` and `USE` statements. Run the copy against MySQL.
2. Copy [database-test.properties.example](../database-test.properties.example) to `database-test.properties` in the repository root. Set the credentials for a test account with read and write access to `libralends_test`. The test helper checks both the JDBC URL and the connected database name.
3. Use a dedicated test database with no records you need to keep. Tests insert and delete data, and some assertions expect empty tables. Run `mvn verify` from the repository root.
