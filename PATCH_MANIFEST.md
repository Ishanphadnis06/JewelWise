# JewelWise Preference Simplification Patch Manifest

- **Archive:** `JewelWise-Preference-Simplification-Patch.zip`
- **Scope:** Standalone frontend patch removing Flexible/Essential priority controls while preserving weighted scoring (`Budget 30%`, `Category 25%`, `Material 20%`, `Outfit 15%`, `Type 10%`), ranking, partial matches, and Trade-Off Analysis.
- **Total Modified Source Files:** 6
- **Excluded:** All unrelated files, backend files, database/SQL files, configuration files (`config.js`, `application.properties`), previous Batch 1 bundles, and secrets.

## Included Files

| # | Relative Path | Action | Size (Bytes) | SHA-256 | Summary of Changes |
|---|---|---|---:|---|---|
| 1 | `frontend/recommend.html` | Modified | 12699 | `f588c0b9e6fc71690c605cc0bd73b223b1a1c04eb52ac76a8ce88099142c4922` | Removed Preference Priority Guide box, all 5 Flexible/Essential toggle button groups and priority_* hidden inputs, and Flexible/Essential/exclusion helper copy while preserving all 5 preference inputs, weights, Find My Perfect Match, and Reset to Any. |
| 2 | `frontend/script.js` | Modified | 56811 | `471dcfcc4bbb16d958fffdb564f38ad95062c138e251d09df7ae3cf964f380ea` | Removed priority toggle listeners, setPriority/getPriority helpers, priority tags on chips/criteria, and excluded-item UI sections; passes clean flat preferences to RecommendationEngine.evaluateCatalogue while preserving weighted ranking and trade-offs. |
| 3 | `frontend/recommendation-engine.js` | Modified | 35224 | `dd41f43342f6534da2fcdd1adfee4d01087d16c626a67a40b7fa381ba3645215` | Updated 3 UI-facing explanation strings to remove 'Flexible' terminology while preserving all criteria weights (30/25/20/15/10), weighted scoring, ranking, and Trade-Off Analysis. |
| 4 | `frontend/style.css` | Modified | 46126 | `f024a028705fe0d787d1f97caf73a56fb61622607ed7e8e07b8c93e018d8ca02` | Removed unused priority-legend, priority-toggle, essential-chip, relax-essential-btn, and excluded-results CSS rules while keeping all active layout, chip, and recommendation card styles intact. |
| 5 | `frontend/index.html` | Modified | 16880 | `194bee64ef660912b3940aa4110c05a024ccd559823401fa4af54330855b0a5b` | Updated homepage recommendation preview and Clear Match Reasons copy to remove references to marking Essential or Flexible constraints without changing layout or design. |
| 6 | `frontend/shop.html` | Modified | 14114 | `ed375e737845540695b393967174f97e1498eaf36f9dbd6e68ae38f8aee1b932` | Updated Shop page recommendation CTA paragraph to remove references to marking Essential vs. Flexible constraints without changing layout or design. |

## How to Apply Locally

1. Back up your local `frontend/` directory.
2. Extract `JewelWise-Preference-Simplification-Patch.zip` into your JewelWise project root and allow overwriting the 6 files under `frontend/`.
3. Your `backend/`, `database/`, `frontend/config.js`, `frontend/data.js`, `frontend/catalogue-api.js`, and `application.properties` remain untouched.
4. Run frontend recommendation verification:
   - `node frontend/test/recommendation-engine.test.js`
   - `node frontend/test/catalogue-api.test.js`
