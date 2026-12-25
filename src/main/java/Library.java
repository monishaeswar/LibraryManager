import java.io.IOException;
import java.time.LocalDate;
import java.util.*;

/** Business rules. "synchronized" stops two requests changing data at once. */
public class Library {
    /** A custom exception that carries an HTTP status code. */
    public static class ApiException extends RuntimeException {
        final int status;
        ApiException(int status, String message) { super(message); this.status = status; }
    }

    private final FileHandler files;
    private Map<String, Book> books;

    public Library(FileHandler files) throws IOException {
        this.files = files;
        this.books = files.load();
    }

    public synchronized List<Book> all() { return new ArrayList<>(books.values()); }

    public synchronized Book borrow(String id, String borrower) throws IOException {
        Book b = find(id);
        validate(borrower);
        if (!b.isAvailable()) throw new ApiException(409, "Book is already borrowed");
        return put(b.withLoan(borrower, LocalDate.now().plusDays(14).toString()));
    }

    public synchronized Book giveBack(String id, String user, boolean admin) throws IOException {
        Book b = find(id);
        if (b.isAvailable()) throw new ApiException(409, "Book is not borrowed");
        if (!admin && !b.borrowerId().equals(user))
            throw new ApiException(403, "You can only return your own books");
        return put(b.withLoan("", ""));
    }

    public synchronized Book add(String id, String title, String author, String category) throws IOException {
        validate(id, title, author, category);
        if (books.containsKey(id)) throw new ApiException(409, "Book ID already exists");
        return put(new Book(id, title, author, category, "", ""));
    }

    public synchronized Book edit(String id, String title, String author, String category) throws IOException {
        Book old = find(id);
        validate(title, author, category);
        return put(new Book(id, title, author, category, old.borrowerId(), old.dueDate()));
    }

    public synchronized void delete(String id) throws IOException {
        if (!find(id).isAvailable()) throw new ApiException(409, "Return the book before deleting it");
        Map<String, Book> next = new LinkedHashMap<>(books);
        next.remove(id);
        commit(next);
    }

    private Book find(String id) {
        Book b = books.get(id);
        if (b == null) throw new ApiException(404, "Book not found");
        return b;
    }

    private static void validate(String... values) {
        for (String v : values)
            if (v.isBlank() || v.length() > 100 || v.contains("\n") || v.contains("\r"))
                throw new ApiException(400, "Fill in every field (100 characters maximum)");
    }

    private Book put(Book b) throws IOException {
        Map<String, Book> next = new LinkedHashMap<>(books);
        next.put(b.id(), b);
        commit(next);
        return b;
    }

    // Memory changes only after the file is saved successfully
    private void commit(Map<String, Book> next) throws IOException {
        files.save(next);
        books = next;
    }
}
