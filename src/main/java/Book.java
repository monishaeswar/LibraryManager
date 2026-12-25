import com.fasterxml.jackson.annotation.JsonProperty;
import java.time.LocalDate;

/** One book. A record is an immutable class: to change a book, we make a new one. */
public record Book(String id, String title, String author, String category,
                   String borrowerId, String dueDate) {

    @JsonProperty("available")
    public boolean isAvailable() { return borrowerId.isEmpty(); }

    @JsonProperty("overdue")
    public boolean isOverdue() {
        return !isAvailable() && LocalDate.parse(dueDate).isBefore(LocalDate.now());
    }

    public Book withLoan(String borrower, String due) {
        return new Book(id, title, author, category, borrower, due);
    }
}
