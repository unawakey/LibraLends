package com.libralends.model;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.Objects;

public final class Book {

    private final Integer bookId;
    private String title;
    private String isbn;
    private String genre;
    private List<Author> authors;

    public Book(String title, String isbn, String genre, List<Author> authors) {
        this(null, title, isbn, genre, authors);
    }

    public Book(Integer bookId, String title, String isbn, String genre, List<Author> authors) {
        this.bookId = bookId;
        this.title = requireNonBlank(title, "title");
        this.isbn = isbn;
        this.genre = requireNonBlank(genre, "genre");
        setAuthors(authors);
    }

    public Integer getBookId() {
        return bookId;
    }

    public String getTitle() {
        return title;
    }

    public String getIsbn() {
        return isbn;
    }

    public String getGenre() {
        return genre;
    }

    public List<Author> getAuthors() {
        return authors;
    }

    public void setTitle(String title) {
        this.title = requireNonBlank(title, "title");
    }

    public void setIsbn(String isbn) {
        this.isbn = isbn;
    }

    public void setGenre(String genre) {
        this.genre = requireNonBlank(genre, "genre");
    }

    public void setAuthors(List<Author> authors) {
        Objects.requireNonNull(authors, "authors must not be null");
        if (authors.isEmpty()) {
            throw new IllegalArgumentException("A book must have at least one author");
        }

        Set<Author> uniqueAuthors = new HashSet<>();
        for (Author author : authors) {
            Objects.requireNonNull(author, "authors must not contain null entries");
            if (author.getAuthorId() == null) {
                throw new IllegalArgumentException("Save each author before adding them to a book");
            }
            if (!uniqueAuthors.add(author)) {
                throw new IllegalArgumentException("Duplicate author ID: " + author.getAuthorId());
            }
        }

        this.authors = List.copyOf(authors);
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

        if (!(obj instanceof Book)) {
            return false;
        }

        Book other = (Book) obj;

        return bookId != null && bookId.equals(other.bookId);
    }

    @Override
    public int hashCode() {
        return Objects.hashCode(bookId);
    }

    @Override
    public String toString() {
        return (bookId == null ? "Auto-generated" : bookId) + " - " + title;
    }

}
