# Library Manager

A Java 21 library system with admin and user panels, a plain HTML/CSS/JavaScript frontend and CSV storage.

## Features
Search, borrow (14 days), return, overdue tracking, dashboard counts, admin add/edit/delete.

## Run
Needs JDK 21, Maven and Python (or VS Code Live Server). Run from the project folder.

1. Backend: `mvn compile exec:java`
2. Frontend (second terminal): `python -m http.server 5500 --directory frontend`
3. Open http://localhost:5500

| Demo login | Password | Role |
|---|---|---|
| admin | admin123 | Admin |
| S101, S102 | pass123 | User |

## How it works
| File | Job | Java ideas |
|---|---|---|
| Book.java | Data for one book, availability and overdue checks | record, encapsulation, LocalDate |
| FileHandler.java | Reads and writes CSV, skips (but keeps) bad rows | file I/O, ArrayList, exceptions |
| Library.java | Borrow, return and edit rules | HashMap (LinkedHashMap), synchronized, custom exception |
| LibraryApi.java | Server, routes, login, permissions, CORS | HttpServer, streams, switch, Jackson |

A click in the browser calls `fetch()`. `LibraryApi` checks the token, `Library` applies the rules, `FileHandler` saves, and JSON comes back. The page then reloads the list.

## API
All except login need the header `Authorization: Bearer <token>`.

| Method and path | Body | Access |
|---|---|---|
| POST /api/login | username, password | Anyone |
| GET /api/books | - | Logged in |
| GET /api/books/overdue | - | Own books (admin: all) |
| POST /api/books/borrow | bookId, borrowerId (admin only) | Logged in |
| POST /api/books/return | bookId | Borrower or admin |
| POST /api/books | id, title, author, category | Admin |
| PUT /api/books/{id} | title, author, category | Admin |
| DELETE /api/books/{id} | - | Admin |

Status codes: 200, 201, 204, 400, 401, 403, 404, 409, 500.

## Test cases
| Test | Expected |
|---|---|
| Log in as admin | 5 books; 3 available, 2 borrowed |
| Search "clean" | Only Clean Code |
| Borrow B001 | Due date is today + 14 |
| Borrow B002 through the API | 409 already borrowed |
| Return B002 | Available, borrower and date cleared |
| Return B004 through the API | 409 not borrowed |
| Open Overdue before returning B002 | B002 listed |
| Rename the CSV, restart | New empty CSV created |
| Add the row `bad,row`, restart | Warning printed, other books load |
| Borrow, restart Java | Loan is still there (log in again) |

## Debugging
- **Cannot reach the server:** check the Java terminal is still running.
- **CORS error:** open the page on port 5500, not by double-clicking the file.
- **Address already in use:** close the old Java process on port 8080.
- **`mvn` not found:** install Maven, add it to PATH, reopen the terminal.
- **release version 21 not supported:** point JAVA_HOME to JDK 21 (`mvn -v` shows which is used).

## Upload to GitHub
Create an empty repository on GitHub, then:

    echo "target/" > .gitignore
    git init
    git add .
    git commit -m "Library Manager"
    git branch -M main
    git remote add origin https://github.com/YOUR_NAME/LibraryManager.git
    git push -u origin main

## Screenshots
Add images of the login page, admin panel and user panel here.

## Limitations and future work
Demo passwords are in the source code and sessions end on restart. Future: hashed passwords, user registration, fines, borrowing history, a database.
