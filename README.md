# FairClass

FairClass is a live classroom participation system. During the lecture the instructor sends a
question (True/False, MCQ or essay) with a timer. It shows on every student's screen at the same
time, closes when the time is up, and the instructor sees who answered right, wrong or did not
answer. The lecture also has a whiteboard, and every lecture is saved as a record (PDF / CSV)
that can be used for participation grades.

## Requirements

- Java 27 (also works on Java 21 or newer)
- Maven (built into NetBeans)

## How to run

**NetBeans:** File > Open Project > choose this folder > Run.
The browser opens on http://localhost:8080 (if 8080 is busy it uses 8081, 8082, ...).

**Terminal:**

```bash
mvn compile exec:java   # run the app
mvn test                # run the JUnit tests
```

Students on the same Wi-Fi can open the second address printed in the Output window
(for example http://192.168.1.5:8080) on their phones.

## Demo accounts

The first run creates sample data. Password for all accounts: `123456`

| Role | Email |
|---|---|
| Instructor | shady@fairclass.edu |
| Student | rewaa@fairclass.edu |
| Student | jana@fairclass.edu |
| Student | moemen@fairclass.edu |
| Student | youssef@fairclass.edu |

Data is saved in `fairclass-data-v2.dat`. Delete this file to start again from the sample data.

## Packages

| Package | What it has |
|---|---|
| `model` | the main classes and rules (User, Course, ClassSession, Question, Quiz, ...) |
| `exception` | our custom exceptions |
| `persistence` | saving / loading data (DataStore), CSV export, sample data |
| `web` | the web server and the REST API |
| `app` | main class (FairClassApp) and the timer (QuizTimer) |
| `src/main/resources/web` | the web pages (HTML, CSS, JavaScript) |

UML diagrams are in `docs/uml` (PlantUML source + PNG).

## Libraries

- Gson 2.15 (JSON)
- JUnit 5 (tests)
