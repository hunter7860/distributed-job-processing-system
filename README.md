# Distributed Job Processing System

A distributed backend system for reliable asynchronous job processing, built using **Java 21, Spring Boot, PostgreSQL, RabbitMQ, and Docker**.

The system accepts jobs through REST APIs, persists them in PostgreSQL, and processes them asynchronously using RabbitMQ-based workers. It incorporates reliability mechanisms such as retry handling, dead-letter queues, transactional outbox publishing, crash recovery, and fencing tokens.

## Architecture

```text
                     Client
                       |
                       | REST API
                       v
                Job Controller
                       |
                       v
                 Job Service
                       |
                       v
                  PostgreSQL
                   (Jobs)
                       |
                       v
                Transactional
                   Outbox
                       |
                       v
                Outbox Publisher
                       |
                       v
                    RabbitMQ
                       |
                       v
                 Job Consumer
                       |
                       v
                 Job Claiming
                       |
                       v
                 Task Execution
                       |
                       v
                  PostgreSQL
                (Update Status)

       Retry Queue  <---->  Main Queue
            |
            v
       Dead Letter Queue

       Recovery Scheduler
              |
              v
       Detect Stale Jobs
              |
              v
       Retry or Permanently Fail
```

## Tech Stack

| Component | Technology |
|---|---|
| Language | Java 21 |
| Backend | Spring Boot |
| Database | PostgreSQL |
| Message Broker | RabbitMQ |
| ORM | Spring Data JPA / Hibernate |
| Messaging | Spring AMQP |
| Build Tool | Maven |
| Containerization | Docker & Docker Compose |
| Testing | JUnit 5, Mockito, Testcontainers |
| CI/CD | GitHub Actions |

## Features

### 1. Asynchronous Job Processing
- REST APIs for job creation and retrieval.
- Persistent job storage using PostgreSQL.
- Asynchronous execution through RabbitMQ.
- Producer-consumer architecture.
- Job lifecycle tracking:
  - `PENDING`
  - `PROCESSING`
  - `COMPLETED`
  - `FAILED`

### 2. Reliable Message Publishing
- Transactional Outbox Pattern for job creation and recovery-related events.
- Outbox publisher periodically publishes pending events to RabbitMQ.
- Publisher confirms to detect broker publishing failures.
- Failed outbox publications remain available for subsequent attempts.

### 3. Retry Mechanism and Dead Letter Queue
- Failed jobs can be retried through a dedicated retry queue.
- Retry queue uses message TTL and dead-letter exchange routing.
- Maximum processing attempts are limited.
- Jobs exceeding the retry limit are moved to the Dead Letter Queue (DLQ).

### 4. Duplicate Message Protection
- Atomic job claiming prevents multiple consumers from claiming the same pending job.
- Duplicate deliveries cannot claim jobs that are already processing or completed.
- Execution tokens protect database state from stale workers.

### 5. Crash Recovery
- Scheduled recovery detects jobs stuck in the `PROCESSING` state.
- Stale jobs are either retried or permanently marked as failed.
- Recovery operations update job state and create corresponding outbox events transactionally.

### 6. REST API Features
- Create and retrieve jobs.
- Pagination and sorting.
- Filter jobs by execution status.
- Request validation.
- Centralized exception handling.

## Job Lifecycle

```text
                  +---------+
                  | PENDING |
                  +----+----+
                       |
                       v
                +-------------+
                | PROCESSING  |
                +------+------+
                       |
              +--------+--------+
              |                 |
              v                 v
        +-----------+      +--------+
        | COMPLETED |      | FAILED |
        +-----------+      +--------+
```

Failed jobs may enter the retry workflow. Jobs that exceed the retry limit are permanently marked as failed and routed to the DLQ.

## Getting Started

### Prerequisites

- Java 21 (for running locally)
- Docker Desktop or Docker Engine
- Git

### 1. Clone the repository

```bash
git clone https://github.com/hunter7860/distributed-job-processing-system.git

cd distributed-job-processing-system
```

### 2. Configure environment variables

The Docker Compose configuration uses PostgreSQL credentials through environment variables.

Windows PowerShell:

```powershell
$env:DB_PASSWORD="postgres"
```

For local development, replace the example password with your own.

### 3. Start the application

Build and start all services:

```bash
docker compose up --build -d
```

This starts:

| Service | Address |
|---|---|
| Spring Boot API | http://localhost:8080 |
| PostgreSQL | localhost:5433 |
| RabbitMQ | localhost:5673 |
| RabbitMQ Management | http://localhost:15673 |

RabbitMQ development credentials:

```text
Username: guest
Password: guest
```

Check service status:

```bash
docker compose ps
```

View application logs:

```bash
docker compose logs -f app
```

Stop all services:

```bash
docker compose down
```

### 4. Run locally without Dockerizing the application

If PostgreSQL and RabbitMQ are already running with the expected application configuration, start Spring Boot using Maven:

Windows:

```powershell
.\mvnw.cmd spring-boot:run
```

Linux/macOS:

```bash
./mvnw spring-boot:run
```

## API Documentation

Base URL:

```text
http://localhost:8080/api/v1/jobs
```

### 1. Create a Job

**POST** `/api/v1/jobs`

Request:

```json
{
  "taskName": "SEND_EMAIL",
  "payload": "{\"to\":\"test@example.com\",\"subject\":\"Hello\"}"
}
```

The API persists the job and records an outbox event for asynchronous publishing.

Successful response: `201 Created`.

### 2. Get Job by ID

**GET** `/api/v1/jobs/{id}`

Example:

```http
GET /api/v1/jobs/5
```

Returns job details, including its current execution status.

### 3. Get All Jobs

**GET** `/api/v1/jobs`

Supports pagination and sorting.

Example:

```http
GET /api/v1/jobs?page=0&size=5&sort=createdAt,desc
```

### 4. Filter Jobs by Status

**GET** `/api/v1/jobs?status=PENDING`

Example:

```http
GET /api/v1/jobs?status=COMPLETED&page=0&size=5
```

Supported statuses:

```text
PENDING
PROCESSING
COMPLETED
FAILED
```

## Testing

The project includes unit, service, controller, and database integration tests.

Run the complete test suite:

Windows:

```powershell
.\mvnw.cmd -B clean verify
```

Linux/macOS:

```bash
./mvnw -B clean verify
```

### Test Coverage

- Job creation and retrieval.
- Job claiming and duplicate delivery handling.
- Retry and dead-letter queue behavior.
- Transactional outbox publishing.
- Crash recovery.
- Execution fencing tokens.
- REST controller validation.
- PostgreSQL integration using Testcontainers.

**Latest verified CI result: 45 tests passed, 0 failures, 0 errors, 0 skipped.**

## Continuous Integration

GitHub Actions automatically builds the project and runs the test suite.

The CI workflow includes:
- Java 21 setup.
- Maven build and verification.
- PostgreSQL service for integration testing.
- Testcontainers-based PostgreSQL tests.

## Project Structure

```text
job-processor/
├── .github/
│   └── workflows/
│       └── ci.yml
├── src/
│   ├── main/
│   │   ├── java/com/jobprocessor/
│   │   │   ├── config/
│   │   │   ├── controller/
│   │   │   ├── dto/
│   │   │   ├── entity/
│   │   │   ├── exception/
│   │   │   ├── messaging/
│   │   │   ├── repository/
│   │   │   └── service/
│   │   └── resources/
│   └── test/
│       ├── java/com/jobprocessor/
│       └── resources/
├── .mvn/
├── Dockerfile
├── docker-compose.yml
├── mvnw
├── mvnw.cmd
└── pom.xml
```

## Key Distributed Systems Concepts

This project explores practical backend engineering concepts:

- Asynchronous messaging and producer-consumer architecture.
- Transactional Outbox Pattern.
- At-least-once message delivery considerations.
- Idempotent job claiming and duplicate delivery protection.
- Retry queues and dead-letter exchanges.
- Crash recovery and stale job detection.
- Fencing tokens for preventing stale workers from overwriting newer execution state.
- Containerized integration testing and CI automation.

## Future Improvements

- Implement production-grade task handlers and external side-effect idempotency.
- Extend transactional outbox publishing to all message transitions.
- Add distributed tracing and metrics.
- Add authentication and authorization.
- Introduce configurable worker concurrency and backpressure.
- Add load testing and performance benchmarks.

## Author

**Shahbaz Ansari**

GitHub: [@hunter7860](https://github.com/hunter7860)

Repository: [Distributed Job Processing System](https://github.com/hunter7860/distributed-job-processing-system)
