package com.libralends.service;

/** A borrowing rule violation with a message suitable for a librarian. */
public final class BorrowingException extends Exception {

    public BorrowingException(String message) {
        super(message);
    }
}
