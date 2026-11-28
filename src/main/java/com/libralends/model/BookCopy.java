package com.libralends.model;

import com.libralends.model.enums.CirculationPolicy;
import com.libralends.model.enums.PhysicalCondition;

import java.util.Objects;

public final class BookCopy {

    private final String copyId;
    private final Book book;
    private CirculationPolicy circulationPolicy;
    private PhysicalCondition physicalCondition;

    public BookCopy(String copyId, Book book) {
        this(copyId, book, CirculationPolicy.BORROWABLE, PhysicalCondition.GOOD);
    }

    public BookCopy(String copyId, Book book, CirculationPolicy circulationPolicy, PhysicalCondition physicalCondition) {
        Objects.requireNonNull(copyId, "copyId must not be null");
        if (copyId.isBlank()) {
            throw new IllegalArgumentException("copyId must not be blank");
        }
        this.copyId = copyId;
        this.book = Objects.requireNonNull(book, "book");
        this.circulationPolicy = Objects.requireNonNull(circulationPolicy, "circulationPolicy");
        this.physicalCondition = Objects.requireNonNull(physicalCondition, "physicalCondition");
    }

    public String getCopyId() {
        return copyId;
    }

    public Book getBook() {
        return book;
    }

    public CirculationPolicy getCirculationPolicy() {
        return circulationPolicy;
    }

    public PhysicalCondition getPhysicalCondition() {
        return physicalCondition;
    }

    public void setCirculationPolicy(CirculationPolicy circulationPolicy) {
        this.circulationPolicy = Objects.requireNonNull(circulationPolicy, "circulationPolicy");
    }

    public void setPhysicalCondition(PhysicalCondition physicalCondition) {
        this.physicalCondition = Objects.requireNonNull(physicalCondition, "physicalCondition");
    }

    @Override
    public boolean equals(Object obj) {
        if (this == obj) {
            return true;
        }

        if (!(obj instanceof BookCopy)) {
            return false;
        }

        BookCopy other = (BookCopy) obj;

        return copyId.equals(other.copyId);
    }

    @Override
    public int hashCode() {
        return copyId.hashCode();
    }

    @Override
    public String toString() {
        return copyId + " - " + book.getTitle() + " (" + physicalCondition + ")";
    }

}
