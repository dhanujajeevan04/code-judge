# Code Judge

An online code judge (a mini LeetCode) built with Spring Boot, MySQL, React and Docker. Users pick a problem, submit Java code, and get a verdict after the code is compiled and run against hidden test cases inside a locked-down container.

## Features

- **Six verdicts:** `ACCEPTED`, `WRONG_ANSWER`, `COMPILATION_ERROR`, `RUNTIME_ERROR`, `TIME_LIMIT_EXCEEDED`, and `INTERNAL_ERROR` (used when the judge itself fails, so a server problem is never blamed on the user's code).
- **Sandboxed execution:** every run happens in a fresh Docker container with no network access, a 512 MB memory cap, 1 CPU, a process limit of 64, and a per-problem time limit.
- **Asynchronous judging:** `POST /api/submissions` returns `202 Accepted` immediately. A bounded queue with 2 workers judges submissions in the background, and extra submissions are rejected with `503` when the queue is full instead of overloading the machine.
- **Hidden test cases:** only sample test cases are exposed through the API, so answers cannot be read from the endpoints.
- **Input validation:** malformed requests are rejected with `400`.
- **Tested verdict logic:** the Docker sandbox sits behind a `CodeExecutor` interface, so the judging rules are unit-tested with JUnit and Mockito without needing Docker.
- **React UI:** pick a problem, write code, submit, and watch the verdict update live.

## Architecture

```mermaid
flowchart LR
    UI[React UI] -->|POST /api/submissions| API[Spring Boot API]
    API -->|save as PENDING| DB[(MySQL)]
    API -->|enqueue id| Q[Bounded queue]
    Q --> W1[Worker 1]
    Q --> W2[Worker 2]
    W1 & W2 -->|docker run| C[Sandboxed container]
    W1 & W2 -->|save verdict| DB
    UI -->|poll GET /api/submissions/id| API
```

## How a submission is judged

1. The API validates the request, stores the submission as `PENDING`, puts its id on the queue, and replies `202`.
2. A worker marks it `RUNNING` and writes the code to a temporary directory.
3. The code is compiled inside a container. If `javac` reports errors in `Main.java`, the verdict is `COMPILATION_ERROR`.
4. Each test case runs in its own container under `timeout`. A non-zero exit gives `RUNTIME_ERROR`, and exit code 124 gives `TIME_LIMIT_EXCEEDED`.
5. The program's output is compared with the expected output. The first mismatch gives `WRONG_ANSWER`.
6. If every test case passes, the verdict is `ACCEPTED`. Unexpected infrastructure failures (for example Docker being unavailable) give `INTERNAL_ERROR`.

## Tech stack

| Layer | Technology |
|---|---|
| Backend | Java 17, Spring Boot, Spring Data JPA, Spring Security |
| Database | MySQL 8 |
| Sandbox | Docker (`eclipse-temurin:17-jdk`) |
| Frontend | React, Vite |
| Tests | JUnit 5, Mockito |

## API

| Method | Endpoint | Description |
|---|---|---|
| GET | `/api/problems` | List problems |
| GET | `/api/problems/{id}` | Get one problem |
| POST | `/api/problems` | Create a problem |
| GET | `/api/problems/{id}/testcases` | List the sample test cases of a problem |
| POST | `/api/problems/{id}/testcases` | Add a test case |
| POST | `/api/submissions` | Submit code (returns `202`, judged in the background) |
| GET | `/api/submissions/{id}` | Get a submission and its current verdict |

Example submission request:

```json
{
  "problemId": 1,
  "language": "java",
  "sourceCode": "public class Main { public static void main(String[] a) { java.util.Scanner s = new java.util.Scanner(System.in); System.out.println(s.nextInt() + s.nextInt()); } }"
}
```

Submitted classes must be named `Main` and read from standard input.

## Running locally

**Prerequisites:** JDK 17, MySQL 8, Docker Desktop (running), Node.js 18 or newer.

1. Create the database:
   ```sql
   CREATE DATABASE code_judge;
   ```
2. Start the backend. The database password is read from an environment variable, so nothing secret is stored in the repository:
   ```powershell
   $env:DB_PASSWORD="your_mysql_root_password"
   .\mvnw.cmd spring-boot:run
   ```
   Tables are created automatically on first start.
3. Start the frontend in a second terminal:
   ```powershell
   cd frontend
   npm install
   npm run dev
   ```
4. Open http://localhost:5173/.
5. Add a problem and its test cases through the API (see the table above), then submit a solution from the page.

## Running the tests

```powershell
.\mvnw.cmd test -Dtest=JudgeServiceTest
```

## Known limitations and roadmap

- Java only, and the class must be named `Main`.
- All endpoints are currently open, so do **not** expose this to the public internet. The sandbox is designed to contain untrusted code but has not been hardened or tested against a determined attacker.
- The queue is in memory, so submissions still waiting when the server restarts are not recovered.
- The reported runtime includes container start-up time.
- Planned: JWT login with per-user submission history, a Redis-backed queue, a Docker Compose file, and measured throughput numbers.