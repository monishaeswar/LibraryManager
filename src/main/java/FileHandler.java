import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.time.LocalDate;
import java.util.*;

/** Reads and writes the CSV file. */
public class FileHandler {
    private static final String HEADER = "id,title,author,category,borrowerId,dueDate";
    private final Path path;
    private final List<String> invalidRows = new ArrayList<>(); // kept so saving never deletes them

    public FileHandler(Path path) { this.path = path; }

    public Map<String, Book> load() throws IOException {
        Map<String, Book> books = new LinkedHashMap<>(); // a HashMap that keeps order
        invalidRows.clear();
        if (Files.notExists(path)) {
            System.out.println("CSV not found, creating " + path);
            save(books);
            return books;
        }
        List<String> lines = Files.readAllLines(path, StandardCharsets.UTF_8);
        for (int i = 1; i < lines.size(); i++) { // line 0 is the header
            String line = lines.get(i);
            if (line.isBlank()) continue;
            try {
                List<String> f = parse(line);
                if (f.size() != 6 || f.get(0).isBlank() || books.containsKey(f.get(0)))
                    throw new IllegalArgumentException("bad columns or duplicate ID");
                if (!f.get(4).isEmpty()) LocalDate.parse(f.get(5)); // checks the date
                books.put(f.get(0), new Book(f.get(0), f.get(1), f.get(2), f.get(3), f.get(4), f.get(5)));
            } catch (RuntimeException e) {
                System.out.println("Skipping invalid row " + (i + 1) + ": " + e.getMessage());
                invalidRows.add(line);
            }
        }
        return books;
    }

    public void save(Map<String, Book> books) throws IOException {
        List<String> lines = new ArrayList<>();
        lines.add(HEADER);
        for (Book b : books.values())
            lines.add(String.join(",", quote(b.id()), quote(b.title()), quote(b.author()),
                    quote(b.category()), quote(b.borrowerId()), quote(b.dueDate())));
        lines.addAll(invalidRows);
        Path parent = path.toAbsolutePath().getParent();
        Files.createDirectories(parent);
        Path temp = Files.createTempFile(parent, "books", ".tmp");
        Files.write(temp, lines, StandardCharsets.UTF_8);
        Files.move(temp, path, StandardCopyOption.REPLACE_EXISTING); // swap in the finished file
    }

    private static String quote(String s) {
        return s.contains(",") || s.contains("\"") ? "\"" + s.replace("\"", "\"\"") + "\"" : s;
    }

    private static List<String> parse(String line) {
        List<String> out = new ArrayList<>();
        StringBuilder field = new StringBuilder();
        boolean quoted = false;
        for (int i = 0; i < line.length(); i++) {
            char c = line.charAt(i);
            if (quoted && c == '"' && i + 1 < line.length() && line.charAt(i + 1) == '"') {
                field.append('"');
                i++;
            } else if (c == '"') quoted = !quoted;
            else if (c == ',' && !quoted) {
                out.add(field.toString());
                field.setLength(0);
            } else field.append(c);
        }
        if (quoted) throw new IllegalArgumentException("unclosed quote");
        out.add(field.toString());
        return out;
    }
}
