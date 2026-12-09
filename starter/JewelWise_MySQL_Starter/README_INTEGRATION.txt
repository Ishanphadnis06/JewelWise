# JewelWise MySQL Starter

## Included
- `jewelwise_database.sql`: MySQL 8.0+ schema plus 70 seeded catalogue records.
- `catalogue_70_products.csv`: same 70 products in spreadsheet-friendly format.

## Catalogue composition
10 each: Rings, Bands, Necklaces, Earrings, Bracelets, Chains, Pendants.

## Import in MySQL Workbench
1. Open MySQL Workbench and connect to your local MySQL server.
2. Choose File > Open SQL Script and select `jewelwise_database.sql`.
3. Execute the full script (lightning icon).
4. Run:
   `USE jewelwise;`
   `SELECT c.category_name, COUNT(*) FROM products p JOIN categories c ON c.category_id=p.category_id GROUP BY c.category_name;`
5. Confirm every category count is 10.

## Important data model choices
- No `source` or `sample_status` fields exist.
- Material, outfit and type compatibility use separate many-to-many tables. A product can be compatible with more than one value without duplicating the product.
- Rose Gold is stored as `Gold` material with `Rose Gold` finish.
- Audience supports Men, Women and Unisex; Unisex products can match Men or Women audience selections.
- Prices are INR prototype catalogue values. Recheck retailer-specific prices/specifications before representing any item as a real retailer listing.
- `image_url` paths are placeholders. Add actual licensed/generated image files under the frontend's `assets/products` folder and update paths as needed.

## Frontend/API integration contract
Keep browser JavaScript away from MySQL. The browser calls Spring Boot REST endpoints.

Suggested endpoints:
- `GET /api/products` — all available products.
- `GET /api/products?category=Rings&material=Gold&outfit=Ethnic%20Wear&type=Traditional%2FFestive&maxBudget=3000&audience=Women`
- `GET /api/products/{productId}` — product detail.
- `POST /api/recommendations` — accepts JSON:
  {
    "category": "Rings",
    "audience": "Women",
    "materials": ["Gold", "Silver"],
    "outfits": ["Ethnic Wear"],
    "types": ["Traditional/Festive"],
    "maxBudget": 3000
  }

For any optional preference not supplied, do not add a SQL WHERE condition for it. For multi-select preferences, use `IN (...)`. Use parameterized queries/JPA Specifications; never concatenate raw user input into SQL.

## Recommendation behavior
1. Treat explicitly selected category, audience, and maximum budget as hard constraints when exact results are being requested.
2. Filter exact matches for selected material/outfit/type.
3. If no exact match exists, return a clearly separated alternative list ranked by number/weight of matched flexible preferences; explain each mismatch.
4. If a user leaves every preference blank, return the full available catalogue (or a default sorted list), not zero results.
5. Do not return unavailable products.
6. Use the database bridge tables as the source of truth for material/outfit/type compatibility. Do not hardcode every possible preference combination.

## Test combinations before demo
- no filters
- each individual filter separately
- every pair of filters
- category + audience + material + outfit + type
- budget below the cheapest product
- budget exactly equal to a product price
- budget above all product prices
- unsupported/unknown filter value
- no exact match (verify alternatives and explanation)
