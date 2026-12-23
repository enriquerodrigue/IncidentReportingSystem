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

### 1. Database and mail
Easiest — MySQL and Mailpit (catches outgoing email) in Docker:
```bash
docker compose up -d mysql mailpit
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

### Demo data
On first start the backend loads demo data (`backend/src/main/resources/db/demo/demo-data.sql`):
250 reports over the last 90 days with reviews, assignments, status changes, comments and timeline history.
Times are relative to when it loads, so the dashboard always shows recent activity.

| Username | Role | Notes |
|---|---|---|
| `dana.whitfield` | Admin | |
| `sup.martinez`, `sup.okafor`, `sup.lindqvist` | Supervisor | 4 officers each |
| `j.alvarez`, `a.haddad`, `r.patel`, … | Officer | |
| `n.romero` | Officer | new hire, must change password at first sign-in |
| `l.dubois` | Officer | disabled |
| `c.walsh` | Officer | no supervisor yet, so can't submit |

All demo accounts use the dev-only password `Demo!2026` (the existing `admin` account is unchanged).
It loads once, next to anything already in the database (it checks for the demo accounts). To start over with only demo data: `docker compose down -v`, `docker compose up -d mysql mailpit`, restart the backend.
Turn it off with `DEMO_DATA=false` (always do this for real deployments). Regenerate with `python scripts/generate_demo_data.py` (needs `pip install bcrypt`).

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

## CI/CD and deployment

`.github/workflows/ci.yml` runs on every push and pull request:

| Job | What it does |
|---|---|
| Backend tests | `mvn verify`: unit + integration tests, JaCoCo coverage (summary on the run page, report as an artifact) |
| Frontend | lint, Vitest, production build |
| Docker images | builds both images (pull requests) |
| Deploy to AWS | pushes to `main` only, once AWS is set up: builds both images, pushes them to ECR, deploys on EC2 through SSM, smoke-tests the live URL |

```
GitHub Actions ──OIDC──▶ IAM role ──▶ ECR (images)
        │                               │ pull
        └──── SSM Run Command ──▶ EC2 (Docker: nginx + Spring Boot) ──TLS──▶ RDS MySQL 8.4 (private subnets)
                                        └── reads DB password, JWT key from Secrets Manager
```
No AWS keys are stored in GitHub and the server has no SSH port: GitHub signs in with OIDC, the server is managed with SSM.
If a new version isn't healthy within 5 minutes, the server puts the previous version back and the run fails.

### Deploy to AWS

You need an AWS account, the [AWS CLI](https://aws.amazon.com/cli/) signed in (`aws configure` or `aws sso login`), and this repository on GitHub.
**This creates paid resources** (EC2, RDS, an Elastic IP, Secrets Manager, ECR). Small sizes are the default, and free-tier credits may cover them. See the teardown steps below.

1. **Create the infrastructure** (about 15 minutes, mostly the database). Use your own `owner/repo` and region:
   ```bash
   aws cloudformation deploy --region us-east-1 --stack-name incidents \
     --template-file deploy/aws/infrastructure.yml --capabilities CAPABILITY_NAMED_IAM \
     --parameter-overrides GitHubRepo=your-github-user/incident-reporting-system
   aws cloudformation describe-stacks --region us-east-1 --stack-name incidents --query "Stacks[0].Outputs" --output table
   ```
   If your account already has the GitHub identity provider (from another project), add `CreateGitHubOidcProvider=false`.
   New AWS accounts only work in their home region (shown at settings.aws.com → Projects → your project → Additional info), so use that region everywhere.
   On Windows PowerShell, end continued lines with a backtick `` ` `` instead of `\`.
2. **Connect GitHub.** In the repository's Settings:
   - Environments → New environment → `production` (optionally add yourself as a required reviewer to approve each deploy).
   - Secrets and variables → Actions → Variables: `AWS_REGION` (e.g. `us-east-1`) and `AWS_DEPLOY_ROLE_ARN` (the `DeployRoleArn` output).
     If you used another stack name, also set `AWS_STACK_NAME`.
3. **Deploy:** push to `main`, or Actions → CI/CD → Run workflow. The first deploy takes a few minutes longer while the new server finishes setting up.
4. **Sign in** at the `AppUrl` output as `admin` with the generated first password, then choose your own:
   ```bash
   aws secretsmanager get-secret-value --region us-east-1 --secret-id incidents/admin-initial-password --query SecretString --output text
   ```
   (The published development password for `admin` is replaced automatically on the first deploy.)

**Good to know**
- **HTTPS:** the app is served over plain HTTP on the Elastic IP, so passwords travel unencrypted. Before real use, point a domain at it and add TLS (e.g. Caddy or nginx with Let's Encrypt on port 443, or an Application Load Balancer with an ACM certificate).
- **Email:** off by default. To send reset links and notifications, verify a sender in Amazon SES, create SMTP credentials, put them in the `incidents/mail` secret, and redeploy.
- **Demo data** is off in AWS. The demo passwords are public in this README, so only set the GitHub variable `DEMO_DATA=true` for a throwaway environment.
- **Logs / shell:** `aws ssm start-session --target <InstanceId>`, then `cd /opt/incidents && sudo docker compose logs -f backend`.
- **Database:** private (reachable only from the app server), encrypted, deletion protection on. Automatic backups are kept 1 day by default, because free-plan accounts don't allow longer; on a paid plan add `DbBackupRetentionDays=7` to the deploy command.
- **Teardown:** turn off deletion protection (`aws rds modify-db-instance --db-instance-identifier incidents-db --no-deletion-protection --apply-immediately`), then `aws cloudformation delete-stack --stack-name incidents`. A final database snapshot is kept; delete it in the RDS console if you don't need it.

## Project layout
```
backend/      Spring Boot API (src/main/resources/db/migration holds Flyway SQL)
frontend/     React + TypeScript dashboard
deploy/       AWS CloudFormation template, production compose file, server deploy script
scripts/      Demo data generator
.github/      CI/CD pipeline
```

## Roles and workflows

| | Officer | Supervisor | Admin |
|---|---|---|---|
| Submit reports (officers need an assigned supervisor) | ✓ | ✓ | ✓ |
| My reports: written by me / assigned to me | ✓ | ✓ | ✓ |
| All reports + dashboard | | ✓ | ✓ |
| Supervisor review (own officers' reports only) | | ✓ | |
| Admin review (any time; skips the supervisor step if first) | | | ✓ |
| Assign, close, reopen | | ✓ | ✓ |
| Start / resolve | if assigned | ✓ | ✓ |
| Comment | on reports they can see | ✓ | ✓ |
| Users, roles, supervisors, reset links, locations & types | | | ✓ |

**Report status:** Open → In progress → Resolved (needs notes) → Closed; Reopen goes back to Open.
**Review:** officer reports go to their supervisor, then an admin. Every action appears on the report's timeline.
**Emails** (Mailpit at http://localhost:8025 in development): supervisor on officer submission; admins on supervisor review or supervisor submission; password reset links.
**New accounts** must replace their temporary password at first sign-in.
