# JewelWise — Production Deployment, Database Migration & Operations Guide

This guide covers everything needed to host JewelWise reliably in production and to perform **independent updates** to the frontend, backend, MySQL database schema, product catalogue, product imagery, and environment configuration without losing existing data or rebuilding unrelated layers.

---

## 1. Deployment Architecture Summary

JewelWise separates runtime responsibilities cleanly into four independent layers:

| Layer | Technology | Update Independently? | Persistent State |
| :--- | :--- | :--- | :--- |
| **Frontend** | Vanilla HTML/CSS/JS served via Nginx, CDN, or static host | Yes (`frontend/` only) | Stateless; runtime API URL injected via `env-config.js` / `config.js` |
| **Backend API** | Java 21 / Spring Boot 4.1.2 (`backend/`) | Yes (Docker image or JAR) | Stateless app logic; uploads stored on external volume or S3 |
| **Database** | External managed **MySQL 8.0+** (`jewelwise`) | Yes (Flyway `V1`, `V2`, `V3`, `V4+`) | All products, users, sessions, carts, orders, payments, notifications |
| **Product Media** | `/api/products/images/{filename}` | Yes (persistent volume or S3 bucket) | Admin-uploaded product photos (`JEWELWISE_UPLOAD_DIR` or `JEWELWISE_STORAGE_MODE=s3`) |

---

## 2. Hosting Topologies

### Option A — Unified Reverse-Proxy Stack (Recommended for Docker Hosts / VPS)
Use `docker-compose.yml`:
- `frontend` (Nginx on port `80` / `${FRONTEND_BIND_PORT:-5500}`) serves static pages AND proxies `/api/*` directly to `backend:8080` (`JEWELWISE_BACKEND_PROXY_URL=http://backend:8080`, `JEWELWISE_API_BASE=/api`).
- Same-origin cookies (`jw_session`) work seamlessly without cross-site CORS complexity.
- MySQL runs **outside** `docker-compose.yml` (managed cloud MySQL RDS/Cloud SQL/Aiven/PlanetScale-compatible MySQL 8+ or host-managed MySQL daemon), connected via `DB_URL`, `DB_USERNAME`, and `DB_PASSWORD`.

### Option B — Independent Frontend & Backend Domains
Deploy `frontend/` to Netlify, Cloudflare Pages, S3+CloudFront, Vercel Static, or standalone Nginx, and deploy `backend/` to Render, Railway, Fly.io, ECS, or a JVM VPS:
1. On Frontend container/host:
   - Set `JEWELWISE_API_BASE=https://api.your-domain.example/api` (in Docker via env var; on static hosts by writing `frontend/env-config.js` or `<meta name="jewelwise-api-base" content="https://api.your-domain.example/api">`), and leave `JEWELWISE_BACKEND_PROXY_URL=""`.
2. On Backend container/host:
   - Set `APP_CORS_ALLOWED_ORIGINS=https://shop.your-domain.example` (never leave `*` in production).
   - Ensure HTTPS termination forwards `X-Forwarded-Proto: https` (handled automatically via `server.forward-headers-strategy=framework` so `AuthController` emits `Secure; SameSite=None` session cookies).

---

## 3. Environment Variables Reference

Copy `.env.prod.example` to `.env` (for Docker Compose) or configure these variables in your cloud host's secret manager. **Never commit `.env` or `application.properties`.**

| Variable | Required | Default / Example | Purpose |
| :--- | :--- | :--- | :--- |
| `DB_URL` | **Yes** | `jdbc:mysql://host:3306/jewelwise?useSSL=true&requireSSL=true&serverTimezone=Asia/Kolkata&characterEncoding=UTF-8` | External MySQL 8+ JDBC URL |
| `DB_USERNAME` | **Yes** | `jewelwise_app` | MySQL application user |
| `DB_PASSWORD` | **Yes** | *(secret)* | MySQL password |
| `SERVER_PORT` | No | `8080` | Spring Boot HTTP bind port |
| `FLYWAY_ENABLED` | No | `true` | Enables automatic Flyway schema validation/migration |
| `FLYWAY_BASELINE_ON_MIGRATE` | Upgrade only | `false` | Set `true` **only** during first migration on an existing pre-Flyway DB |
| `FLYWAY_BASELINE_VERSION` | Upgrade only | `0` | Baseline version when adopting an existing DB |
| `APP_SCHEMA_VERIFY_ONLY` | Prod rec. | `true` (`false` local) | In production, verifies required tables/columns without executing fallback DDL |
| `APP_CORS_ALLOWED_ORIGINS` | **Yes (Prod)** | `https://shop.your-domain.example` | Comma-separated allowed browser origins |
| `JEWELWISE_STORAGE_MODE` | No | `filesystem` | `filesystem` (mounted volume) or `s3` (S3/R2/MinIO) |
| `JEWELWISE_UPLOAD_DIR` | Filesystem | `/var/jewelwise/uploads` | Persistent upload path outside `target/` and `/tmp` |
| `JEWELWISE_S3_BUCKET` | If `s3` | `jewelwise-media` | Target S3-compatible bucket |
| `JEWELWISE_S3_REGION` | If `s3` | `us-east-1` | Bucket region (`auto` for Cloudflare R2) |
| `JEWELWISE_S3_ENDPOINT` | Optional `s3` | `https://<acct>.r2.cloudflarestorage.com` | Custom S3-compatible endpoint (R2/MinIO); blank for AWS S3 |
| `JEWELWISE_S3_ACCESS_KEY` | If `s3` | *(secret)* | S3 access key ID |
| `JEWELWISE_S3_SECRET_KEY` | If `s3` | *(secret)* | S3 secret access key |
| `JEWELWISE_S3_PREFIX` | Optional `s3` | `products/` | Key prefix inside bucket |
| `GEMINI_API_KEY` | Optional | *(secret)* | Google AI Studio Gemini key (deterministic fallback runs if unset) |
| `GEMINI_MODEL` | No | `gemini-4-hydrogen` | Gemini model alias |
| `JEWELWISE_ADMIN_EMAIL` | Optional | `""` | Optional first-run bootstrap admin email |
| `JEWELWISE_ADMIN_PASSWORD` | Optional | *(secret)* | Optional first-run bootstrap admin password |
| `JEWELWISE_API_BASE` | Frontend | `/api` or `https://api.../api` | Written into `env-config.js` at frontend container boot |

---

## 4. Database Initialization & Upgrading an Existing JewelWise Database

Flyway migrations live under `backend/src/main/resources/db/migration/`:
- `V1__initial_jewelwise_schema_and_catalogue.sql`: Safe `CREATE TABLE IF NOT EXISTS` + `INSERT IGNORE INTO` for all base tables and all 70 seeded products. Never drops tables or deletes data.
- `V2__extend_products_batch1_specs.sql`: Conditional `ADD COLUMN` via `INFORMATION_SCHEMA` + null-only backfill (never overwrites admin edits).
- `V3__accounts_admin_orders_notifications_batch2.sql`: Safe additive columns (`stock_quantity`, `orders.user_id`, `tracking_note`, `updated_by`), indexes, and `users`, `user_sessions`, `order_status_history`, `notifications`.

### Case A — Brand-New Empty MySQL Database
1. Create database: `CREATE DATABASE IF NOT EXISTS jewelwise CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;`
2. Keep `FLYWAY_ENABLED=true` and `FLYWAY_BASELINE_ON_MIGRATE=false`.
3. Start the backend. Flyway automatically executes `V1 -> V2 -> V3` and records `flyway_schema_history`. Verify `/api/health` returns `availableProducts: 70`.

### Case B — Upgrading a Pre-Existing JewelWise MySQL Database (Zero Data Loss)
1. **Take a full MySQL backup first** (see Section 5.8).
2. Run the read-only inspection script against your existing database:
   ```bash
   mysql -h <host> -u <user> -p jewelwise < database/migrations/verify_existing_db_before_flyway.sql
   ```
   Confirm your existing product count (`>= 70`), existing orders, and whether Batch 1/Batch 2 columns exist.
3. On your first startup with Flyway enabled, set:
   ```env
   FLYWAY_ENABLED=true
   FLYWAY_BASELINE_ON_MIGRATE=true
   FLYWAY_BASELINE_VERSION=0
   ```
   Start the backend once. Flyway records baseline `0` and safely applies `V1` (`CREATE TABLE IF NOT EXISTS` + `INSERT IGNORE`), `V2` (adds any missing spec columns; skips non-null admin edits), and `V3` (adds `stock_quantity`, `users`, `notifications`, etc. without touching existing rows).
4. Once `flyway_schema_history` shows `V1`, `V2`, and `V3` succeeded (`success = 1`), change `FLYWAY_BASELINE_ON_MIGRATE=false` in `.env` for future deploys.

### Case C — Windows 11 Local Startup & Recovering a Failed V2 Migration Row
If an earlier startup left `version = '2'` in `flyway_schema_history` with `success = 0` after verifying a pre-startup backup exists:
1. Run `database/migrations/recover_failed_v2_flyway.sql` (or use `scripts/start-jewelwise.ps1`), which confirms `products >= 70` and all 10 Batch 1 specification columns exist before removing **only** the `version = '2' AND success = 0` row.
2. Start backend + frontend cleanly with:
   ```powershell
   .\scripts\start-jewelwise.ps1
   ```
   Spring Boot + Flyway automatically re-runs the repaired `V2` and executes `V3`, while preserving all 70 products and existing records.
3. Verify the full local stack with:
   ```powershell
   .\scripts\verify-jewelwise.ps1
   ```

---

## 5. Step-by-Step Operational Update Procedures

### 5.1 Updating the Frontend Only (HTML, CSS, JS)
- **Docker / Compose:**
  ```bash
  git pull
  docker compose --env-file .env up -d --build --no-deps frontend
  ```
- **Static Host / CDN:** Upload the updated `frontend/` files (excluding `frontend/test/`) and preserve your `env-config.js` / hosting env var `JEWELWISE_API_BASE`.
- **Zero Impact:** Backend JAR, Flyway migrations, MySQL data, and uploaded images are untouched.

### 5.2 Updating the Backend Only (Java / Spring Boot API)
- **Docker / Compose:**
  ```bash
  git pull
  docker compose --env-file .env up -d --build --no-deps backend
  curl -sf http://127.0.0.1:8080/api/health
  ```
- **Native JAR:** Build `mvn -f backend/pom.xml package -DskipTests`, replace the JAR, and restart the backend service. Uploaded images remain safe in `JEWELWISE_UPLOAD_DIR` (or S3), and MySQL remains intact.

### 5.3 Updating the Database Schema (Future Changes Without Losing Existing Data)
1. Never edit `V1`, `V2`, or `V3` after they have run in staging/production (Flyway checksum validation will catch modifications).
2. Create a new additive migration: e.g. `backend/src/main/resources/db/migration/V4__add_wishlist_table.sql` using only non-destructive DDL (`CREATE TABLE IF NOT EXISTS`, `ALTER TABLE ... ADD COLUMN`, conditional index creation).
3. Back up MySQL before deploying (see Section 5.8).
4. Deploy the updated backend (CI validates migrations against MySQL 8 before merge). Flyway automatically applies only `V4` and preserves all existing rows.

### 5.4 Adding, Editing, or Deactivating Products Without Rebuilding Anything
1. Sign in as an administrator on `admin.html`.
2. Use the **Products & Inventory** tab to add a new product, update price/description/stock, or toggle active/inactive availability.
3. Changes are committed directly to MySQL (`products`, `product_materials`, `product_outfits`, `product_usage_types`) and appear immediately in `/api/products`, `shop.html`, `recommend.html`, and the AI chatbot — zero frontend or backend rebuild required.

### 5.5 Uploading & Persisting Product Images Across Restarts
- In `admin.html`, upload JPG/PNG/WEBP images (up to 5 MB) via `POST /api/admin/products/upload-image`.
- Images receive unique UUID filenames (`prod-*.jpg`) and are served at `/api/products/images/{filename}`.
- **Filesystem volume mode (`JEWELWISE_STORAGE_MODE=filesystem`):** `docker-compose.yml` mounts the external named volume `jewelwise_product_uploads` to `/var/jewelwise/uploads`, so rebuilding or recreating the `backend` container never deletes uploaded images.
- **S3-compatible object storage (`JEWELWISE_STORAGE_MODE=s3`):** Set `JEWELWISE_S3_BUCKET`, `JEWELWISE_S3_REGION`, `JEWELWISE_S3_ENDPOINT` (for R2/MinIO), `JEWELWISE_S3_ACCESS_KEY`, and `JEWELWISE_S3_SECRET_KEY`. Images are written/read directly from your bucket while keeping `/api/products/images/{filename}` URLs unchanged.

### 5.6 Updating Environment Variables Without Code Changes
1. Edit `.env` (or your cloud platform's environment settings) — e.g. rotating `GEMINI_API_KEY`, updating `APP_CORS_ALLOWED_ORIGINS`, or changing `JEWELWISE_API_BASE`.
2. Recreate only the affected service without rebuilding images:
   ```bash
   docker compose --env-file .env up -d --no-build --force-recreate backend frontend
   ```

### 5.7 Restarting or Redeploying Without Losing Data
- **Safe restart:** `docker compose --env-file .env restart`
- **Safe full app redeploy:** `docker compose --env-file .env up -d --build --remove-orphans`
- **Critical safety rule:** NEVER run `docker compose down -v` in production (`-v` deletes Docker volumes including `jewelwise_product_uploads`). Use `docker compose down` without `-v` if tearing down containers.

### 5.8 Backing Up MySQL Before Migrations or Releases
Run an online, consistent logical backup before any Flyway migration or major release:
```bash
mkdir -p backups
mysqldump -h <DB_HOST> -P 3306 -u <DB_USER> -p \
  --single-transaction --routines --triggers --set-gtid-purged=OFF \
  jewelwise > "backups/jewelwise-pre-migration-$(date +%Y%m%d-%H%M%S).sql"
```
Also periodically back up the uploads volume if using `filesystem` mode:
```bash
docker run --rm -v jewelwise_product_uploads:/data -v "$(pwd)/backups":/backup alpine \
  tar czf "/backup/jewelwise-uploads-$(date +%Y%m%d).tar.gz" -C /data .
```

### 5.9 Rolling Back an Application Deployment
1. **Container tag rollback:** Point `.env` / Compose or your cloud service back to the previous verified image tag (e.g. `sha-<previous>`) and redeploy:
   ```bash
   docker compose --env-file .env up -d --no-build
   ```
2. **Additive DB compatibility:** Because JewelWise migrations are additive, the previous application version normally continues operating safely against newly added nullable/defaulted columns unless a breaking schema change was intentionally made. If database rollback is required, restore the pre-migration `mysqldump` snapshot.

### 5.10 Recovering Safely From a Failed Migration
If a future migration (`V4+`) fails partway through on MySQL:
1. Inspect Flyway state:
   ```sql
   SELECT installed_rank, version, description, success, installed_on
   FROM flyway_schema_history
   ORDER BY installed_rank;
   ```
2. Review backend startup logs to identify the failing SQL statement.
3. **Recommended safe recovery:** Restore your pre-migration backup (`mysql jewelwise < backups/jewelwise-pre-migration-*.sql`), fix the new `V4__*.sql` migration script, verify in CI/staging, and redeploy.
4. **If the partial DDL was safe to clean up manually** (e.g. fixing an incomplete table/index): manually revert or complete the partial change in MySQL, remove the failed history row (or run `flyway repair`), and restart with the corrected migration script.

---

## 6. GitHub Actions CI & Deployment Workflows

- `.github/workflows/ci.yml`: Automatically runs on every push / PR to `main`/`master`:
  1. Java 21 Maven H2 unit/integration tests + JAR packaging
  2. Node 20 JS syntax checks, all 8 `frontend/test/*.test.js` suites, and HTML inline-style/config ordering checks
  3. Live MySQL 8.0 container tests validating **both** fresh Flyway `V1 -> V3` migrations and pre-existing database upgrade/baseline preservation
  4. `docker compose config` check, Docker image builds (`backend` + `frontend`), and secret/config hygiene verification
- `.github/workflows/deploy.yml`: Manual `workflow_dispatch` workflow gated by GitHub Environments (`staging` / `production`) requiring secrets:
  - `DEPLOY_HOST` (server IP/hostname)
  - `DEPLOY_USER` (SSH deploy user)
  - `DEPLOY_SSH_KEY` (private SSH key)
  - `DEPLOY_PATH` (optional remote path, defaults to `/opt/jewelwise`)
  - Uses `GITHUB_TOKEN` (`packages: write`) to push images to GHCR (`ghcr.io/<owner>/jewelwise-*`).
