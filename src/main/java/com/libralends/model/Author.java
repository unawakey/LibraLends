package com.libralends.model;

import java.util.Objects;

public final class Author {

    private final Integer authorId;
    private String firstName;
    private String lastName;

    public Author(String firstName, String lastName) {
        this(null, firstName, lastName);
    }

    public Author(Integer authorId, String firstName, String lastName) {
        this.authorId = authorId;
        this.firstName = requireNonBlank(firstName, "firstName");
        this.lastName = requireNonBlank(lastName, "lastName");
    }

    public Integer getAuthorId() {
        return authorId;
    }

    public String getFirstName() {
        return firstName;
    }

    public String getLastName() {
        return lastName;
    }

    public void setFirstName(String firstName) {
        this.firstName = requireNonBlank(firstName, "firstName");
    }

    public void setLastName(String lastName) {
        this.lastName = requireNonBlank(lastName, "lastName");
    }

    public String getFullName() {
        return firstName + " " + lastName;
    }

    private static String requireNonBlank(String value, String fieldName) {
        Objects.requireNonNull(value, fieldName + " must not be null");
        if (value.isBlank()) {
            throw new IllegalArgumentException(fieldName + " must not be blank");
        }
        return value;
    }

    @Override
    public boolean equals(Object obj) {
        if (this == obj) {
            return true;
        }

        if (!(obj instanceof Author)) {
            return false;
        }

        Author other = (Author) obj;

        return authorId != null && authorId.equals(other.authorId);
    }

    @Override
    public int hashCode() {
        return Objects.hashCode(authorId);
    }

    @Override
    public String toString() {
        return (authorId == null ? "Auto-generated" : authorId) + " - " + getFullName();
    }

}
