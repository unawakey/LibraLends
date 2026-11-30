# LibraLends Business Rules

## Records and inventory

| ID | Rule |
| --- | --- |
| BR-01 | MySQL generates numeric Author IDs, Book IDs, and Borrow IDs. The librarian enters a unique text Student ID and Copy ID, each up to 20 characters. The app keeps these IDs fixed after saving. |
| BR-02 | A book title records its title, genre, optional ISBN, and at least one saved author. A title can have multiple authors and an author can be linked to multiple titles. Each physical copy belongs to one title and has its own circulation policy and condition. |
| BR-03 | A copy is available only when its policy is **Borrowable**, its condition is **Good**, and it has no active loan. Reference-only, damaged, and lost copies are unavailable for checkout. |
| BR-04 | The app preserves borrowing history. A student or copy with any borrowing history, a title with copies, and an author linked to a title are protected from deletion. Deleting an eligible title also removes its author links. |
| BR-05 | An active loan blocks inventory edits to its copy. A pending obligation blocks changes to the copy's condition. Report a lost copy through **Returns** for its active loan. The inventory form supports **Good** and **Damaged** condition changes for eligible copies and provides no lost-copy recovery action. |

## Borrowing, returns, and clearance

| ID | Rule |
| --- | --- |
| BR-06 | A student can have up to three active loans and can start a loan only when none of their active loans is overdue. Each loan uses one available physical copy. Each copy can have at most one active loan. |
| BR-07 | The app sets the due date and time to the borrowing date and time plus seven calendar days, including weekends. An active loan becomes overdue when its due time has passed. Overdue is calculated from the due time and active status. |
| BR-08 | Completing an active loan with **Returned in good condition** records the return date, sets the copy to **Good**, and resolves that loan's obligation. |
| BR-09 | Completing an active loan with **Returned damaged** records the return date, sets the copy to **Damaged**, and leaves a pending damage obligation. |
| BR-10 | Completing an active loan with **Reported lost** ends the active loan, sets the loan and copy to **Lost**, and leaves a pending loss obligation. A loss has no return date or return condition. |
| BR-11 | The **Obligations** tab lists damage and loss cases. The librarian can resolve a pending case and append optional notes. After resolution, a damaged copy still needs a separate inventory update when it is fit to lend, and a lost copy stays unavailable. |
| BR-12 | Clearance is calculated from the student's loans. An active loan carries a pending obligation. Any pending record, including an active loan, damaged return, or reported loss, puts the student **On Hold**. The student is **Cleared** once all pending records are resolved. Borrowing eligibility is checked separately under BR-06. |
| BR-13 | Checkout, return, loss, and obligation resolution accept optional librarian notes. Notes added later are appended to the borrowing record and can be read in its history. |
