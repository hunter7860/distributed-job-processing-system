# Distributed Job Processing System

A backend application for asynchronous job processing built using **Java, Spring Boot, PostgreSQL, and RabbitMQ**.

The system accepts job requests through REST APIs, stores them in PostgreSQL, and publishes job IDs to RabbitMQ. A background consumer processes jobs asynchronously and updates their execution status.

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
               /       \
              v         v
        PostgreSQL   Job Producer
                         |
                         v
                    RabbitMQ
                         |
                         v
                    Job Consumer
                         |
                         v
                   PostgreSQL
                  (Update Status)
```

## Tech Stack

- **Language:** Java 21
- **Backend:** Spring Boot
- **Database:** PostgreSQL
- **Message Broker:** RabbitMQ
- **ORM:** Spring Data JPA / Hibernate
- **Build Tool:** Maven
- **Containerization:** Docker Compose
- **API Testing:** Postman

## Features

- REST APIs to create and retrieve jobs.
- Persistent job storage using PostgreSQL.
- Asynchronous job execution using RabbitMQ.
- Producer-consumer messaging architecture.
- Background job processing using Spring AMQP.
- Job status tracking:
  - `PENDING`
  - `PROCESSING`
  - `COMPLETED`
  - `FAILED` (defined status; failure handling is planned).
- Pagination and sorting for job retrieval.
- Filtering jobs by status.
- Request validation.
- Centralized exception handling.
- Docker Compose configuration for RabbitMQ.

## Project Structure

```text
src/main/java/com/jobprocessor/
├── config/
│   └── RabbitMQConfig.java
├── controller/
│   └── JobController.java
├── dto/
│   ├── CreateJobRequest.java
│   └── JobResponse.java
├── entity/
│   ├── Job.java
│   └── JobStatus.java
├── exception/
│   ├── GlobalExceptionHandler.java
│   └── JobNotFoundException.java
├── messaging/
│   ├── JobProducer.java
│   └── JobConsumer.java
├── repository/
│   └── JobRepository.java
└── service/
    └── JobService.java

src/main/resources/
└── application.properties

docker-compose.yml
pom.xml
```

## Getting Started

### Prerequisites

Make sure you have installed:

- Java 21
- Docker Desktop
- PostgreSQL
- Git

### 1. Clone the repository

```bash
git clone https://github.com/hunter7860/distributed-job-processing-system.git

cd distributed-job-processing-system
```

### 2. Configure PostgreSQL

Create a PostgreSQL database:

```sql
CREATE DATABASE job_processor;
```

Set your database password as an environment variable.

**Windows PowerShell:**

```powershell
$env:DB_PASSWORD="your_postgres_password"
```

Keep your actual password private. Do not commit credentials to GitHub.

### 3. Start RabbitMQ

Run:

```bash
docker compose up -d
```

RabbitMQ Management Dashboard:

http://localhost:15672

Default development credentials:

```text
Username: guest
Password: guest
```

### 4. Run the application

**Windows:**

```powershell
.\mvnw.cmd spring-boot:run
```

**Linux/macOS:**

```bash
./mvnw spring-boot:run
```

The application starts at:

```text
http://localhost:8080
```

## API Documentation

Base URL:

```text
http://localhost:8080/api/v1/jobs
```

### 1. Create a Job

**POST** `/api/v1/jobs`

Request body:

```json
{
  "taskName": "SEND_EMAIL",
  "payload": "{\"to\":\"test@example.com\",\"subject\":\"Hello\"}"
}
```

The API saves the job in PostgreSQL and publishes its ID to RabbitMQ.

A successful request returns HTTP `201 Created`.

### 2. Get Job by ID

**GET** `/api/v1/jobs/{id}`

Example:

```text
GET /api/v1/jobs/5
```

Returns the job details and its current execution status.

### 3. Get All Jobs

**GET** `/api/v1/jobs`

Supports pagination and sorting.

Example:

```text
GET /api/v1/jobs?page=0&size=5&sort=createdAt,desc
```

### 4. Filter Jobs by Status

**GET** `/api/v1/jobs?status=PENDING`

Example:

```text
GET /api/v1/jobs?status=COMPLETED&page=0&size=5
```

Supported statuses:

```text
PENDING
PROCESSING
COMPLETED
FAILED
```

## How It Works

1. A client submits a job through the REST API.
2. The controller validates the incoming request.
3. The service saves the job in PostgreSQL with `PENDING` status.
4. The producer publishes the job ID to RabbitMQ.
5. The consumer receives the job ID from the queue.
6. The consumer retrieves the job from PostgreSQL.
7. The job status changes to `PROCESSING`.
8. The consumer executes the task.
9. After successful execution, the status changes to `COMPLETED`.

This allows job submission and execution to happen asynchronously.

## Future Enhancements

- Retry mechanism for failed jobs.
- Dead Letter Queue (DLQ).
- Idempotent message processing.
- Multiple concurrent worker instances.
- Improved failure handling and error tracking.
- Transactional Outbox Pattern.
- Unit and integration testing.
- Dockerized application deployment.
- Monitoring and observability.

## Author

**Shahbaz Ansari**

GitHub: [@hunter7860](https://github.com/hunter7860)



git add README.md
git commit -m "Add project documentation"
git push origin main

---

*This project is being developed incrementally to explore distributed systems concepts, asynchronous processing, message queues, and reliable backend architecture.*
