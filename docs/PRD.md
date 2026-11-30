# LibraLends Product Requirements

Release v1.0.0 · TESDA Java Programming NC III · Seven trainees

## Purpose and users

LibraLends replaces manual recordkeeping for a hypothetical school library with a desktop app for the circulation desk. The project demonstrates object-oriented programming, record management, and relational database access in Java. Librarians operate the app. Students are recorded as borrowers.

## Functional requirements

| Module | Release requirements |
| --- | --- |
| Dashboard | Show total and available physical copies, current and overdue loan counts, and the active loan list. Provide shortcuts to checkout and returns. |
| Students | Add, search, and update students. Show their calculated clearance status. Allow deletion for students without borrowing history. |
| Books & Authors | Manage authors and book titles, with at least one saved author per title. Manage physical copies separately, each with its own Copy ID, circulation policy, condition, and derived availability. Protect records referenced by other library records. |
| Borrowers Card · Borrow Book | Search for students and books, select an available physical copy, and save an eligible loan. Set the due date seven calendar days from checkout. Enforce a maximum of three active loans and block borrowing while any active loan is overdue. Show searchable borrowing history and saved notes. |
| Borrowers Card · Returns | Find an active loan and finish it by recording a good return, a damaged return, or a reported loss. Update the physical copy and record any additional notes. |
| Borrowers Card · Obligations | Find pending or resolved damage and loss obligations, read prior notes, and resolve pending cases. Derive clearance from all pending records, including active loans. |
| Summary Reports | Show active and overdue loans, copy counts by title and availability, and students with pending obligations or overdue loans. |

MySQL generates Author IDs, Book IDs, and Borrow IDs. Librarians assign Student IDs and Copy IDs when creating those records. See the [business rules](BUSINESS_RULES.md) for the exact conditions and outcomes.

## Operating scope

- Run as a Java Swing desktop app backed by MySQL. Open directly to the Dashboard without librarian authentication.
- Validate required inputs and display errors when a record cannot be saved. Keep related writes together, such as a book and its author links or a return and its copy condition.
- Web or mobile access, student self-service, automated notifications, fines and payments, barcode scanning, and school system integrations are outside the release scope.

## Revision history

| Version | Description |
| --- | --- |
| 0.1 | Initial project concept, screen mockups, and ERD. |
| 1.0.0 | Finalized requirements for the implemented desktop application. |
