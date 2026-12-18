# Incident Reporting System

Full-stack app for security officers to log, track and resolve incidents.

| Layer    | Stack |
|----------|-------|
| Backend  | Java 21, Spring Boot 3.5, Spring Data JPA/Hibernate, Spring Security + JWT, Flyway |
| Database | MySQL 8 |
| Frontend | React 19 + TypeScript, Vite, React Router, TanStack Query, Recharts |
| Tests    | JUnit 5, Mockito, JaCoCo (backend); Vitest + Testing Library (frontend) |
| Ops      | Docker / Docker Compose, GitHub Actions, AWS EC2 + RDS |

## Prerequisites

| Tool | Version | macOS (Homebrew) | Windows (winget) | Ubuntu |
|------|---------|------------------|------------------|--------|
| JDK  | 21      | `brew install openjdk@21` | `winget install EclipseAdoptium.Temurin.21.JDK` | `sudo apt install openjdk-21-jdk` |
| Maven| 3.9+    | `brew install maven` | `winget install Apache.Maven` | `sudo apt install maven` |
| Node | 22 LTS  | `brew install node@22` | `winget install OpenJS.NodeJS.LTS` | via nvm |
| Docker Desktop | latest | `brew install --cask docker` | `winget install Docker.DockerDesktop` | `sudo apt install docker.io docker-compose-v2` |
| MySQL 8 | optional if using Docker | `brew install mysql@8.0` | `winget install Oracle.MySQL` | `sudo apt install mysql-server` |

## Run locally

### 1. Database
Easiest — MySQL in Docker:
```bash
docker compose up -d mysql
```
Or with a native MySQL install:
```sql
CREATE DATABASE incident_db CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;
CREATE USER 'incident'@'localhost' IDENTIFIED BY 'incident_dev';
GRANT ALL ON incident_db.* TO 'incident'@'localhost';
```

### 2. Backend (http://localhost:8080)
```bash
cd backend
mvn spring-boot:run          # Flyway creates the schema on first start
mvn verify                   # tests + coverage report in target/site/jacoco/
```
Health check: `curl localhost:8080/actuator/health`

### 3. Frontend (http://localhost:5173)
```bash
cd frontend
npm install
npm run dev                  # /api is proxied to :8080
npm test
```

### Everything in Docker
```bash
cp .env.example .env
docker compose up --build    # UI on http://localhost:3000, API on :8080
```

## Project layout
```
backend/   Spring Boot API (src/main/resources/db/migration holds Flyway SQL)
frontend/  React + TypeScript dashboard
.github/   CI pipeline
```

## Roles
`OFFICER` logs and updates own incidents · `SUPERVISOR` assigns, resolves, sees all · `ADMIN` manages users, locations and incident types.
