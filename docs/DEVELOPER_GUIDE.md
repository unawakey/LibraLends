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

### Model

Model classes represent the objects used throughout the application.

For example, a `Student` class may contain student information, constructors, getters, and setters.

Model classes should not contain SQL queries or Swing components.

### DAO

DAO stands for Data Access Object.

DAO classes are responsible for communicating with the database and performing CRUD operations.

For example, a `StudentDAO` may contain methods for adding, retrieving, updating, and deleting student records.

### Database

This package contains the shared `DatabaseConnection` class.

All DAO classes should use this class when establishing database connections instead of creating their own connection configurations.

### UI

This package contains the application's Swing forms and components.

UI classes are responsible for displaying information, accepting user input, and calling the appropriate methods to perform operations.

SQL queries should not be written directly inside Swing forms.

## 3. How the Packages Work Together

Using student registration as an example:

1. The librarian enters information into a Swing form.
2. The form validates the input.
3. The information is stored in a `Student` object.
4. The form passes the object to `StudentDAO`.
5. The DAO obtains a connection through `DatabaseConnection`.
6. The DAO executes the SQL operation.
7. The UI displays the result.

Each class has its own responsibility but works together with other classes.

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