# JewelWise — MySQL + Product Search Integration

This is the newly adopted JewelWise frontend connected to the reusable Spring Boot foundation from the discontinued prototype. The old project has not been restored; the backend has been adapted for this version's pages, catalogue and preference options.

## What is included

- Existing purple, ivory, champagne and gold frontend design, pages and recommendation engine retained.
- MySQL 8+ database schema and 70 catalogue records: exactly 10 each for Rings, Bands, Necklaces, Earrings, Bracelets, Chains and Pendants.
- Relational tables for categories, materials, outfits and usage types, with bridge tables to support multiple values per product.
- Spring Boot REST API using parameterized JDBC queries.
- Product search in the website header. Search is sent to the API and searches names, descriptions, categories, finishes, materials, outfit tags and usage-type tags.
- Shop and recommendation pages load the database catalogue from the API. The existing recommendation engine therefore evaluates the current database products instead of the old 15-item hardcoded sample list.
- Optional API filters can be combined; omitted preferences do not add SQL conditions.

The catalogue is for academic demonstration. Prices, descriptions and availability are prototype records, not confirmed live inventory. Verify all product details and obtain permission for any third-party images before commercial/public use. Image URL values are placeholders; the current cards continue to use the site's built-in SVG illustrations.

## Project layout

- `frontend/` — website files. Serve this folder with a local web server; do not open HTML directly using `file://`.
- `backend/jewelwise-backend/` — Java 21 / Spring Boot API.
- `database/jewelwise_database.sql` — schema and 70 catalogue rows.
- `database/catalogue_70_products.csv` — spreadsheet version of the 70 records.

## One-time MySQL setup (MySQL Workbench)

1. Start your local MySQL server and open MySQL Workbench.
2. Open `database/jewelwise_database.sql`.
3. Read the SQL before executing: it drops and recreates the JewelWise tables in the `jewelwise` database. Back up any existing JewelWise database first.
4. Execute the complete script.
5. Run this verification query:

```sql
USE jewelwise;
SELECT c.category_name, COUNT(*) AS product_count
FROM products p
JOIN categories c ON c.category_id = p.category_id
GROUP BY c.category_name
ORDER BY c.category_name;
```

Expected result: seven categories, each with 10 products (70 total).

## Configure and start the backend

1. Open `backend/jewelwise-backend/src/main/resources/application.properties`.
2. If your MySQL root account has a password, set `DB_PASSWORD` in your environment or replace the empty default in the `spring.datasource.password` line with your local password. Do not publish or share a file containing your database password.
3. Open a terminal in `backend/jewelwise-backend`.
4. Run:

```powershell
.\mvnw.cmd spring-boot:run
```

The backend uses port `8080`. The first Maven Wrapper run may need an internet connection to download Maven dependencies.

### Backend checks

Open these in a browser:

- `http://localhost:8080/api/health`
- `http://localhost:8080/api/products`
- `http://localhost:8080/api/products?q=diamond`

The products endpoint should return JSON records from MySQL.

## Start the frontend

1. Open a second terminal in the `frontend` folder.
2. Run:

```powershell
python -m http.server 5500
```

3. Open `http://localhost:5500/index.html`.
4. Click **Search** in the header, enter a product name/material/category/keyword, and submit. Results open on the Shop page.
5. Shop and Find Jewellery need the backend and MySQL server running. If the API is unavailable, the page displays a connection message rather than silently showing outdated hardcoded sample records.

## REST API contract

- `GET /api/health` — backend health check.
- `GET /api/products` — all available products.
- `GET /api/products/{productId}` — one product.
- `GET /api/products?q=diamond` — keyword search.
- `GET /api/products?category=Rings&material=Gold,Diamond%2FStones&outfit=Ethnic%20Wear&type=Traditional%2FFestive&maxBudget=30000&audience=Women` — combined filters.

Filter parameters are optional. Multiple values for `material`, `outfit` and `type` can be comma-separated. For Men or Women audience filters, Unisex items are included. Budget is a maximum price boundary. Queries use bound parameters; user input is not concatenated into SQL.

## Important architecture note

The browser never connects directly to MySQL. The flow is:

`Website (HTML/CSS/JavaScript) → Spring Boot REST API → MySQL`

The website's existing transparent recommendation engine remains in JavaScript, but its product input is loaded from the database API. This keeps the recommendation scoring and trade-off explanations intact while making the catalogue database-driven. A future deployment must host the frontend, backend and MySQL database and update the API URL/CORS configuration accordingly; this package is configured for local demonstration.
