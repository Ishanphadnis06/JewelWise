# JewelWise – Stage 2 Completion Report

## Implemented
- Added Back buttons to Shop, Find Jewellery, About, Cart, Checkout and Success. They return to the previous same-site page when possible and fall back to Home on direct entry.
- Replaced product details copy with concise customer-facing descriptions and simple labels. Technical data remains structured in `data.js` for future database integration.
- Added Women's, Men's and Unisex audience filters in Shop. They combine with the seven existing category filters. All 15 sample records and the original category distribution are retained.
- Changed the homepage “You” font to italic Playfair Display.
- Updated Material choices to Gold, Silver, Platinum, Pearl and Diamond / Stones.
- Replaced Colour with Outfit: Casual (Jeans & Top), Ethnic Wear and Party Wear (Western).
- Replaced Occasion with Type: Daily Wear, Professional / Work, Traditional / Festive and Partywear.
- Connected the updated preferences to recommendation scoring and explanations. Result cards now show Material, Outfit and Type instead of Colour.
- Replaced outdated recommendation tests with Stage 2 regression tests.

## Catalogue note
All 15 products remain fictional academic sample data. The current sample catalogue does not contain a pearl product, so choosing Pearl returns ranked alternatives rather than an exact match. Add pearl products when the real catalogue is created. Product data remains separate in `data.js` for future database integration.

## Verification
- `node --check data.js` – passed.
- `node --check recommendation-engine.js` – passed.
- `node --check script.js` – passed.
- `node test/recommendation-engine.test.js` – 42 passed, 0 failed.
- Parsed all seven HTML pages: every inner page has one Back button; homepage has none.
- Confirmed Shop and Find Jewellery load `data.js`, `recommendation-engine.js` and `script.js` in the correct order.
- Confirmed removed Colour/Occasion form IDs are no longer referenced in the UI JavaScript.

A full interactive browser test could not be completed in this environment because Chromium navigation was blocked. Please perform a quick visual check locally after replacing your working copy.

## Files updated
`about.html`, `shop.html`, `recommend.html`, `cart.html`, `checkout.html`, `success.html`, `index.html`, `data.js`, `recommendation-engine.js`, `script.js`, `style.css`, `test/recommendation-engine.test.js`, `README.md`.

Cart, checkout and backend business logic were not changed; only Back buttons were added to the relevant pages.
