# LibraLends User Guide

LibraLends opens to the **Dashboard** without a login. Use the left sidebar to switch modules.

## Dashboard

Check total physical copies, available copies, currently borrowed copies, and overdue loans. The active borrowing list shows what is still out. Use **New Borrow Transaction** to open **Borrow Book**, **Process Book Returns** to open **Returns**, and **Refresh** to reload the dashboard.

## Students

1. Enter the student's unique **Student ID**, first and last names, course, and contact number. Click **Add**.
2. Search by Student ID or name. Select a row to view or edit its details, then click **Update**. The saved Student ID stays fixed.
3. Read the student's **Clearance Status**. **On Hold** means the student has an active loan or a pending damage or loss obligation. **Cleared** means they have no pending records.
4. Use **Delete** for a student without borrowing history. Use **Clear** to start a fresh entry.

## Books & Authors

- **Authors.** Enter the author's first and last names and click **Save**. The app assigns the Author ID. Search by ID or name. Select an existing row to **Update** it or **Delete** it if it has no books linked to it.
- **Books.** Enter the title and genre, and enter the ISBN if available. Select a saved author and click **Add Author**. Repeat for coauthors, then click **Save**. The app assigns the Book ID. Search by ID, title, ISBN, or author. Select a row to update its details or author list. Keep at least one author on each title. Use **Delete** only for titles without physical copies.
- **Book Copies.** Select a saved title, enter the unique **Copy ID** for the physical item, choose **Borrowable** or **Reference Only**, and record its **Good** or **Damaged** condition. Click **Save**. Search by Copy ID, Book ID, or title. Select a copy to view its availability and update its policy or condition when permitted. **Delete** is for copies without borrowing history.

## Borrowers Card

### Borrow Book

1. Search by Student ID or name and select the student. Check the displayed active loans, overdue count, and eligibility. A student can have up to three active loans and must return or close any overdue loan before borrowing again.
2. Search by title, ISBN, or Copy ID. Choose the title and verify that the selected available Copy ID matches the physical book you are lending.
3. Add notes if needed and click **Save Borrow**. The confirmation shows the Borrow ID and due date. The copy is due seven calendar days after checkout at the same time of day.
4. Use **Borrowing History** to search or filter active, overdue, returned, and lost records. Select a row and click **View Notes** to read its notes.

### Returns

1. Search active loans by Borrow ID, student, Copy ID, or title. Select the matching record and verify the Copy ID.
2. Choose **Returned in good condition**, **Returned damaged**, or **Reported lost** under **Transaction Outcome**. Add any notes and click **Complete Borrowing**. Review the confirmation before saving.
3. A good return makes a borrowable copy available again. A damaged return or reported loss makes the copy unavailable and leaves a pending obligation for follow-up.

### Obligations

1. Search by Borrow ID, student, Copy ID, or title. Filter by **Pending**, **Resolved**, or **All**.
2. Select a pending damage or loss case and review its details and previous notes. Once the case is settled, add any notes and click **Resolve Obligation**, then confirm.
3. Recheck clearance in **Students**. Other active loans or pending cases can still put the student on hold. After a damaged copy is ready to lend, update its condition in **Book Copies**. A lost copy stays unavailable in this release.

## Summary Reports

Click **Refresh** to load current figures. The summary shows active loans, overdue loans, and students on hold.

| Tab | What to check |
| --- | --- |
| **Active Borrowings** | Open loans, their due times, and which are overdue |
| **Book Availability** | Each title's total, available, borrowed, and unavailable copies |
| **Clearance & Overdue** | Students with pending records or overdue loans and their clearance status |

See the [business rules](BUSINESS_RULES.md) for the full borrowing, inventory, and clearance rules.
