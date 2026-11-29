package com.libralends.model;

import java.util.List;

public final class Book {

    private final String bookId;
    private String title;
    private String isbn;
    private String genre;
    private List<Author> authors;

    public Book(String bookId, String title, String isbn, String genre, List<Author> authors) {
        this.bookId = bookId;
        this.title = title;
        this.isbn = isbn;
        this.genre = genre;
        this.authors = authors;
    }

    public String getBookId() {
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
        this.title = title;
    }

    public void setIsbn(String isbn) {
        this.isbn = isbn;
    }

    public void setGenre(String genre) {
        this.genre = genre;
    }

    public void setAuthors(List<Author> authors) {
        this.authors = authors;
    }
}
