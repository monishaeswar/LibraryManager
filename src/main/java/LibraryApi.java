import com.fasterxml.jackson.core.JacksonException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.*;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.file.Path;
import java.util.*;

/** The HTTP layer: routes, login, CORS and JSON. */
public class LibraryApi {
    record User(String username, String password, String role) {}

    // Demo accounts only. Real apps store hashed passwords.
    private static final Map<String, User> USERS = Map.of(
            "admin", new User("admin", "admin123", "admin"),
            "S101", new User("S101", "pass123", "user"),
            "S102", new User("S102", "pass123", "user"));

    private final Map<String, User> sessions = new HashMap<>(); // token -> user
    private final ObjectMapper json = new ObjectMapper();
    private final Library library;

    LibraryApi(Library library) { this.library = library; }

    public static void main(String[] args) throws IOException {
        Library library = new Library(new FileHandler(Path.of("data/library-records-sample.csv")));
        HttpServer server = HttpServer.create(new InetSocketAddress("localhost", 8080), 0);
        server.createContext("/api/", new LibraryApi(library)::handle);
        server.start();
        System.out.println("Library API running at http://localhost:8080");
    }

    private void handle(HttpExchange ex) throws IOException {
        String origin = ex.getRequestHeaders().getFirst("Origin");
        if ("http://localhost:5500".equals(origin) || "http://127.0.0.1:5500".equals(origin))
            ex.getResponseHeaders().set("Access-Control-Allow-Origin", origin);
        ex.getResponseHeaders().set("Access-Control-Allow-Methods", "GET, POST, PUT, DELETE, OPTIONS");
        ex.getResponseHeaders().set("Access-Control-Allow-Headers", "Content-Type, Authorization");
        try {
            if (ex.getRequestMethod().equals("OPTIONS")) { // browser "preflight" check
                ex.sendResponseHeaders(204, -1);
                return;
            }
            route(ex);
        } catch (Library.ApiException e) {
            send(ex, e.status, Map.of("error", e.getMessage()));
        } catch (JacksonException e) {
            send(ex, 400, Map.of("error", "Invalid JSON"));
        } catch (Exception e) {
            e.printStackTrace();
            send(ex, 500, Map.of("error", "Server error. Check the Java console."));
        } finally {
            ex.close();
        }
    }

    private void route(HttpExchange ex) throws IOException {
        String method = ex.getRequestMethod();
        String path = ex.getRequestURI().getPath();
        String action = method + " " + path;

        if (action.equals("POST /api/login")) {
            JsonNode body = body(ex);
            User u = USERS.get(text(body, "username"));
            if (u == null || !u.password().equals(text(body, "password")))
                throw new Library.ApiException(401, "Wrong username or password");
            String token = UUID.randomUUID().toString();
            sessions.put(token, u);
            send(ex, 200, Map.of("token", token, "username", u.username(), "role", u.role()));
            return;
        }

        String header = ex.getRequestHeaders().getFirst("Authorization");
        User user = header == null ? null : sessions.get(header.replace("Bearer ", ""));
        if (user == null) throw new Library.ApiException(401, "Please log in");
        boolean admin = user.role().equals("admin");

        switch (action) {
            case "GET /api/books" -> send(ex, 200, library.all().stream()
                    .map(b -> admin || b.isAvailable() || b.borrowerId().equals(user.username())
                            ? b : b.withLoan("Hidden", b.dueDate()))
                    .toList());
            case "GET /api/books/overdue" -> send(ex, 200, library.all().stream()
                    .filter(Book::isOverdue)
                    .filter(b -> admin || b.borrowerId().equals(user.username()))
                    .toList());
            case "POST /api/books/borrow" -> {
                JsonNode body = body(ex);
                String borrower = admin ? text(body, "borrowerId") : user.username();
                send(ex, 200, library.borrow(text(body, "bookId"), borrower));
            }
            case "POST /api/books/return" ->
                    send(ex, 200, library.giveBack(text(body(ex), "bookId"), user.username(), admin));
            default -> manage(ex, method, path, admin);
        }
    }

    private void manage(HttpExchange ex, String method, String path, boolean admin) throws IOException {
        boolean create = method.equals("POST") && path.equals("/api/books");
        boolean one = path.startsWith("/api/books/") && (method.equals("PUT") || method.equals("DELETE"));
        if (!create && !one) throw new Library.ApiException(404, "Endpoint not found");
        if (!admin) throw new Library.ApiException(403, "Admin access only");

        if (method.equals("DELETE")) {
            library.delete(path.substring("/api/books/".length()));
            send(ex, 200, Map.of("message", "Book deleted"));
            return;
        }
        JsonNode b = body(ex);
        if (create) {
            String id = text(b, "id");
            if (!id.matches("[A-Za-z0-9_-]+"))
                throw new Library.ApiException(400, "ID may use letters, numbers, - and _ only");
            send(ex, 201, library.add(id, text(b, "title"), text(b, "author"), text(b, "category")));
        } else {
            send(ex, 200, library.edit(path.substring("/api/books/".length()),
                    text(b, "title"), text(b, "author"), text(b, "category")));
        }
    }

    private JsonNode body(HttpExchange ex) throws IOException {
        return json.readTree(ex.getRequestBody().readNBytes(10_000));
    }

    private static String text(JsonNode node, String key) {
        return node.path(key).asText("").trim();
    }

    private void send(HttpExchange ex, int status, Object data) throws IOException {
        byte[] bytes = json.writeValueAsBytes(data);
        ex.getResponseHeaders().set("Content-Type", "application/json; charset=utf-8");
        ex.sendResponseHeaders(status, bytes.length);
        ex.getResponseBody().write(bytes);
    }
}
