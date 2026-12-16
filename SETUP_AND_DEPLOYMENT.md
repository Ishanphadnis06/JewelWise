# JewelWise — Complete Integrated Setup & Deployment Guide

JewelWise is a Java 21 / Spring Boot 4.1.2 + MySQL 8+ + Vanilla HTML/CSS/JavaScript jewellery recommendation and e-commerce platform.

---

## 1. Prerequisites
- **Java JDK 21** (`java -version`)
- **Apache Maven 3.9+** (`mvn -version`)
- **MySQL 8.0+** (running locally on port `3306`)
- **Static HTTP server** for `frontend/` (e.g., VS Code Live Server on port `5500`, `npx serve frontend`, or `python -m http.server 5500 --directory frontend`)
- **Node.js 18+** (optional, to run the automated vanilla JS test suites in `frontend/test/`)

---

## 2. Database Setup (MySQL)

1. Run the base schema + 70-product seed script:
   ```sql
   SOURCE database/jewelwise_database_fixed.sql;
   ```
2. Run Batch 1 additive product columns (if upgrading an existing database):
   ```sql
   SOURCE database/migrations/batch1_extend_products.sql;
   ```
3. Run Batch 2 schema migration (accounts, sessions, inventory `stock_quantity`, order user/status tracking, notifications):
   ```sql
   SOURCE database/migrations/batch2_accounts_admin_orders_notifications.sql;
   ```

> Note: On backend startup, `SchemaInitializer` also verifies required tables/columns exist without altering existing product rows or pre-existing orders.

---

## 3. Backend Configuration & Startup

1. Copy `backend/src/main/resources/application.properties.example` to `backend/src/main/resources/application.properties`.
2. Set your local MySQL username and password inside `application.properties` (never commit `application.properties` — it is listed in `.gitignore`).
3. Optional: Set Gemini AI environment variables in Windows PowerShell before running:
   ```powershell
   $env:GEMINI_API_KEY="YOUR_GOOGLE_AI_STUDIO_API_KEY"
   $env:GEMINI_MODEL="gemini-4-hydrogen"
   ```
   *(If omitted, the chatbot automatically uses its deterministic catalogue & knowledge assistant.)*
4. Run the full Spring Boot + H2 test suite and start the backend:
   ```powershell
   cd backend
   mvn test
   mvn spring-boot:run
   ```
5. Verify health endpoint in a browser or curl:
   - `http://localhost:8080/api/health` -> `status: "UP"`, `availableProducts: 70`.

---

## 4. Frontend Serving & First-Run Admin Setup

1. Serve `frontend/` over HTTP (do not open via `file://` if using cookies/CORS):
   ```powershell
   npx serve frontend -l 5500
   ```
   *(Or open `frontend/index.html` with VS Code Live Server on `http://127.0.0.1:5500`.)*
2. **Initial Administrator Setup (First Run Only):**
   - No default admin password is hardcoded anywhere in the project.
   - Open `http://localhost:5500/admin.html`. Because zero `ADMIN` users exist yet, the **First-Run Admin Setup** form is displayed automatically via `POST /api/auth/bootstrap-admin`.
   - Alternatively, set `JEWELWISE_ADMIN_EMAIL` and `JEWELWISE_ADMIN_PASSWORD` in your environment before launching Spring Boot so `AdminBootstrapRunner` creates the initial admin account at startup.
3. **Customer Accounts, Orders, Notifications & Admin Console:**
   - Customer portal: `account.html` (register, sign in, profile & style preferences, password update, order history with timeline, unread notifications).
   - Admin portal: `admin.html` (KPI summary, full product CRUD + image upload to `/api/admin/products/upload-image`, activate/deactivate, stock editing, order status management, customer status/role management).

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
- `com.jewelwise.JewelwiseFeatureIntegrationTests` (accounts, RBAC, admin product CRUD & image upload, stock decrement & cancel restore, order timelines, notifications, personalized chatbot)

### Frontend Tests (Node.js)
*(Note: If running from a repository root whose `package.json` sets `"type": "module"`, copy/run inside `frontend/` or pass explicit Node invocation where `frontend/` uses CommonJS.)*
```bash
node frontend/test/account-admin.test.js
node frontend/test/cart.test.js
node frontend/test/catalogue-api.test.js
node frontend/test/chat.test.js
node frontend/test/checkout.test.js
node frontend/test/recommendation-engine.test.js
node frontend/test/ui-polish.test.js
```
