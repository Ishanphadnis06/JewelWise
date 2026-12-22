# JewelWise — Setup & Deployment Quickstart

JewelWise is a Java 21 / Spring Boot 4.1.2 + MySQL 8+ + Vanilla HTML/CSS/JavaScript jewellery recommendation and e-commerce platform.

> For production hosting, Docker Compose, external MySQL upgrades, Flyway migrations, persistent uploads/S3, GitHub Actions CI/CD, backups, and rollbacks, see **`DEPLOYMENT_AND_OPERATIONS.md`**.

---

## 1. Prerequisites
- **Java JDK 21** (`java -version`)
- **Apache Maven 3.9+** (`mvn -version`)
- **MySQL 8.0+** (running locally on port `3306` or external managed MySQL)
- **Static HTTP server** for `frontend/` (VS Code Live Server on port `5500`, `npx serve frontend -l 5500`, or Docker Nginx via `docker-compose.yml`)
- **Node.js 18+** (optional, to run the automated vanilla JS test suites in `frontend/test/`)
- **Docker & Docker Compose** (optional, for containerized builds and deployment)

---

## 2. Database Setup (MySQL)

### Recommended: Automatic Flyway Migrations (`V1` -> `V3`)
1. Create the empty schema in MySQL:
   ```sql
   CREATE DATABASE IF NOT EXISTS jewelwise CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;
   ```
2. Start the Spring Boot backend (`FLYWAY_ENABLED=true`, default). Flyway automatically executes `backend/src/main/resources/db/migration/V1__...`, `V2__...`, and `V3__...`, seeding all 70 products and creating accounts, sessions, order history, and notifications tables.

### Upgrading an Existing Pre-Flyway MySQL Database
1. Back up your database with `mysqldump`.
2. Run `database/migrations/verify_existing_db_before_flyway.sql` to inspect existing tables and rows.
3. Start the backend once with `FLYWAY_BASELINE_ON_MIGRATE=true` and `FLYWAY_BASELINE_VERSION=0`, then revert `FLYWAY_BASELINE_ON_MIGRATE=false`. See `DEPLOYMENT_AND_OPERATIONS.md` Section 4 for details.

### Manual Legacy SQL Scripts (Preserved)
The standalone reference SQL files remain intact under `database/jewelwise_database_fixed.sql`, `database/migrations/batch1_extend_products.sql`, and `database/migrations/batch2_accounts_admin_orders_notifications.sql`.

---

## 3. Local Backend & Frontend Startup

1. Copy `backend/src/main/resources/application.properties.example` to `backend/src/main/resources/application.properties` (git-ignored) and set your MySQL username/password.
2. Optional Gemini AI setup (deterministic catalogue mode runs automatically when omitted):
   ```powershell
   $env:GEMINI_API_KEY="YOUR_GOOGLE_AI_STUDIO_API_KEY"
   $env:GEMINI_MODEL="gemini-4-hydrogen"
   ```
3. Run backend H2 tests and start Spring Boot:
   ```powershell
   cd backend
   mvn test
   mvn spring-boot:run
   ```
4. Verify health endpoint:
   - `http://localhost:8080/api/health` -> `"status": "UP"`, `"availableProducts": 70`.
5. Serve `frontend/` over HTTP:
   ```powershell
   npx serve frontend -l 5500
   ```
6. **Initial Administrator Setup (First Run Only):**
   - Open `http://localhost:5500/admin.html` and complete the **First-Run Admin Setup** form (`POST /api/auth/bootstrap-admin`), or supply `JEWELWISE_ADMIN_EMAIL` and `JEWELWISE_ADMIN_PASSWORD` in your environment.

---

## 4. Containerized Startup (`docker-compose.yml`)

1. Copy `.env.example` to `.env` and configure `DB_URL`, `DB_USERNAME`, `DB_PASSWORD`, and optional `GEMINI_API_KEY`.
2. Build and launch `backend` + `frontend` containers connected to your external MySQL 8+ database:
   ```bash
   docker compose --env-file .env up -d --build
   ```
3. Product images uploaded via Admin persist in the `jewelwise_product_uploads` volume (or an S3-compatible bucket if `JEWELWISE_STORAGE_MODE=s3`).

---

## 5. Automated Verification Commands

### Backend Tests (requires JDK 21 + Maven)
```powershell
cd backend
mvn test
```
Suites included:
- `com.jewelwise.JewelwiseBackendApplicationTests`
- `com.jewelwise.chat.ChatChatbotTests`
- `com.jewelwise.JewelwiseFeatureIntegrationTests`
- `com.jewelwise.DeploymentReadinessTests`

### Frontend Tests (Node.js)
```bash
node frontend/test/account-admin.test.js
node frontend/test/cart.test.js
node frontend/test/catalogue-api.test.js
node frontend/test/chat.test.js
node frontend/test/checkout.test.js
node frontend/test/deployment-config.test.js
node frontend/test/recommendation-engine.test.js
node frontend/test/ui-polish.test.js
```
