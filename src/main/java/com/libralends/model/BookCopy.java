package com.libralends.model;

import com.libralends.model.enums.CirculationPolicy;
import com.libralends.model.enums.PhysicalCondition;

public final class BookCopy {

    private final String copyId;
    private final Book book;
    private CirculationPolicy circulationPolicy;
    private PhysicalCondition physicalCondition;

    public BookCopy(String copyId, Book book) {
        this(copyId, book, CirculationPolicy.BORROWABLE, PhysicalCondition.GOOD);
    }

    public BookCopy(String copyId, Book book, CirculationPolicy circulationPolicy, PhysicalCondition physicalCondition) {
        this.copyId = copyId;
        this.book = book;
        this.circulationPolicy = circulationPolicy;
        this.physicalCondition = physicalCondition;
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
        this.circulationPolicy = circulationPolicy;
    }

    public void setPhysicalCondition(PhysicalCondition physicalCondition) {
        this.physicalCondition = physicalCondition;
    }
}
