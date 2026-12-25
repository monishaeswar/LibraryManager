const API = "http://localhost:8080/api";
const $ = (id) => document.getElementById(id);
let session = JSON.parse(sessionStorage.getItem("session"));
let books = [],
    overdue = [],
    view = "all";

// One helper for every request: adds the token and turns errors into exceptions
async function api(path, method = "GET", body) {
    const res = await fetch(API + path, {
        method,
        headers: {
            "Content-Type": "application/json",
            Authorization: "Bearer " + (session?.token ?? ""),
        },
        body: body && JSON.stringify(body),
    });
    const data = await res.json();
    if (!res.ok) {
        if (res.status === 401) logout();
        throw new Error(data.error);
    }
    return data;
}

function toast(message, isError = false) {
    const t = $("toast");
    t.textContent = message;
    t.className = "show" + (isError ? " error" : "");
    clearTimeout(t.timer);
    t.timer = setTimeout(() => (t.className = ""), 3500);
}

const fail = (e) =>
    toast(
        e instanceof TypeError
            ? "Cannot reach the server. Is Java running on port 8080?"
            : e.message,
        true,
    );

// Escape text so a book title can never run as HTML
const esc = (s) =>
    String(s).replace(/[&<>"']/g, (c) => `&#${c.charCodeAt(0)};`);

function show() {
    $("login").hidden = !!session;
    $("app").hidden = !session;
    if (!session) return;
    $("who").textContent = `${session.username} (${session.role})`;
    $("add").hidden = session.role !== "admin";
    refresh();
}

function logout() {
    session = null;
    sessionStorage.removeItem("session");
    show();
}

async function refresh() {
    try {
        [books, overdue] = await Promise.all([
            api("/books"),
            api("/books/overdue"),
        ]);
        render();
    } catch (e) {
        fail(e);
    }
}

function render() {
    const admin = session.role === "admin";
    const mine = (b) =>
        !b.available && (admin || b.borrowerId === session.username);
    const counts = {
        "Total books": books.length,
        Available: books.filter((b) => b.available).length,
        Borrowed: books.filter((b) => !b.available).length,
        [admin ? "Overdue" : "My overdue"]: overdue.length,
    };
    $("stats").innerHTML = Object.entries(counts)
        .map(([k, v]) => `<div><strong>${v}</strong>${k}</div>`)
        .join("");
    $("heading").textContent = {
        all: "All books",
        borrowed: "Borrowed books",
        overdue: "Overdue books",
    }[view];
    document
        .querySelectorAll("[data-view]")
        .forEach((b) => b.classList.toggle("active", b.dataset.view === view));

    const q = $("search").value.toLowerCase();
    const source =
        view === "overdue"
            ? overdue
            : view === "borrowed"
              ? books.filter(mine)
              : books;
    const list = source.filter((b) =>
        [b.id, b.title, b.author].some((v) => v.toLowerCase().includes(q)),
    );
    const button = (act, b, label) =>
        `<button data-act="${act}" data-id="${esc(b.id)}">${label}</button>`;

    $("rows").innerHTML =
        list
            .map(
                (b) => `<tr class="${b.overdue ? "late" : ""}">
    ${[b.id, b.title, b.author, b.category].map((v) => `<td>${esc(v)}</td>`).join("")}
    <td>${b.available ? "Available" : b.overdue ? "Overdue" : "Borrowed"}</td>
    <td>${esc(b.borrowerId || "-")}</td><td>${esc(b.dueDate || "-")}</td>
    <td>${b.available ? button("borrow", b, "Borrow") : mine(b) ? button("return", b, "Return") : ""}
    ${admin ? button("edit", b, "Edit") + button("delete", b, "Delete") : ""}</td></tr>`,
            )
            .join("") || '<tr><td colspan="8">No books to show.</td></tr>';
}

async function change(path, method, body, message) {
    try {
        await api(path, method, body);
        toast(message);
        await refresh();
    } catch (e) {
        fail(e);
    }
}

// Opens a dialog; "done" runs only if the user presses the OK button
function ask(dialog, done) {
    dialog.returnValue = "";
    dialog.onclose = () => {
        if (dialog.returnValue === "ok")
            done(
                Object.fromEntries(new FormData(dialog.querySelector("form"))),
            );
    };
    dialog.showModal();
}

function bookForm(book) {
    const form = $("bookBox").querySelector("form");
    form.reset();
    if (book)
        for (const key of ["title", "author", "category"])
            form.elements[key].value = book[key];
    form.elements.bookId.value = book?.id ?? "";
    form.elements.bookId.readOnly = !!book;
    ask($("bookBox"), ({ bookId, ...rest }) =>
        book
            ? change(
                  "/books/" + encodeURIComponent(book.id),
                  "PUT",
                  rest,
                  "Book updated",
              )
            : change("/books", "POST", { id: bookId, ...rest }, "Book added"),
    );
}

$("rows").onclick = (e) => {
    const { act, id } = e.target.dataset;
    if (!act) return;
    const borrow = (borrowerId) =>
        change(
            "/books/borrow",
            "POST",
            { bookId: id, borrowerId },
            "Book borrowed for 14 days",
        );
    if (act === "borrow") {
        if (session.role !== "admin") return borrow(session.username);
        $("borrowBox").querySelector("form").reset();
        ask($("borrowBox"), (data) => borrow(data.borrowerId));
    }
    if (act === "return")
        change("/books/return", "POST", { bookId: id }, "Book returned");
    if (act === "edit") bookForm(books.find((b) => b.id === id));
    if (act === "delete" && confirm("Delete this book?"))
        change(
            "/books/" + encodeURIComponent(id),
            "DELETE",
            undefined,
            "Book deleted",
        );
};

$("login").onsubmit = async (e) => {
    e.preventDefault();
    try {
        session = await api(
            "/login",
            "POST",
            Object.fromEntries(new FormData(e.target)),
        );
        sessionStorage.setItem("session", JSON.stringify(session));
        e.target.reset();
        view = "all";
        show();
    } catch (err) {
        fail(err);
    }
};

document.querySelectorAll("[data-view]").forEach(
    (b) =>
        (b.onclick = () => {
            view = b.dataset.view;
            render();
        }),
);
$("search").oninput = render;
$("add").onclick = () => bookForm();
$("logout").onclick = logout;
show();
