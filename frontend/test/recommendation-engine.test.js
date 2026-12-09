/* JewelWise Stage 2 + Batch 1 regression tests – Node.js and browser compatible. */
(function (root) {
  'use strict';
  let products, engine, manifestProducts = null;

  if (typeof require === 'function' && typeof module !== 'undefined' && module.exports) {
    const fs = require('fs');
    const path = require('path');
    const vm = require('vm');
    const ctx = {
      console,
      Date,
      URLSearchParams,
      SAMPLE_PRODUCTS: [],
      window: { JEWELWISE_API_BASE: 'http://localhost:8080/api', location: { search: '' } }
    };
    vm.createContext(ctx);
    vm.runInContext(fs.readFileSync(path.join(__dirname, '../data.js'), 'utf8').replace(/(?:const|let) /g, 'var '), ctx);
    vm.runInContext(fs.readFileSync(path.join(__dirname, '../recommendation-engine.js'), 'utf8').replace(/(?:const|let) /g, 'var '), ctx);
    vm.runInContext(fs.readFileSync(path.join(__dirname, '../catalogue-api.js'), 'utf8'), ctx);
    products = ctx.SAMPLE_PRODUCTS;
    engine = ctx.RecommendationEngine;
    root.PREFERENCE_OPTIONS = ctx.PREFERENCE_OPTIONS;

    const manifestPath = path.join(__dirname, '../assets/products/image-manifest.json');
    if (fs.existsSync(manifestPath)) {
      const rawManifest = JSON.parse(fs.readFileSync(manifestPath, 'utf8'));
      manifestProducts = rawManifest.products.map(m => ctx.window.JewelWiseCatalogue.toProduct(m));
    }
  } else {
    products = typeof SAMPLE_PRODUCTS !== 'undefined' ? SAMPLE_PRODUCTS : root.SAMPLE_PRODUCTS;
    engine = typeof RecommendationEngine !== 'undefined' ? RecommendationEngine : root.RecommendationEngine;
  }

  function runTests() {
    let passed = 0, failed = 0;
    const failures = [];
    function check(ok, msg) {
      if (ok) {
        passed++;
      } else {
        failed++;
        failures.push(msg);
      }
    }

    // 1. Baseline 15-item sample assertions (backward compatibility)
    check(Array.isArray(products) && products.length === 15, '15 sample products load');
    check(new Set(products.map(p => p.id)).size === 15, 'all product IDs are unique');
    check(products.every(p => p.isSampleData === true), 'all products carry sample-data flag');
    const counts = {};
    products.forEach(p => { counts[p.categoryKey] = (counts[p.categoryKey] || 0) + 1; });
    check(JSON.stringify(counts) === JSON.stringify({ ring: 3, band: 2, necklace: 2, earring: 2, bracelet: 2, chain: 2, pendant: 2 }), 'catalogue retains required seven-category distribution');
    check(products.every(p => ['men', 'women', 'unisex'].includes(p.audience)), 'every product has a valid audience');
    check(products.some(p => p.audience === 'men') && products.some(p => p.audience === 'women') && products.some(p => p.audience === 'unisex'), 'all three audience groups are represented');

    const opts = typeof PREFERENCE_OPTIONS !== 'undefined' ? PREFERENCE_OPTIONS : root.PREFERENCE_OPTIONS;
    check(opts.materials.map(x => x.key).join(',') === 'any,gold,silver,platinum,pearl,diamond-stones', 'material options match requested set');
    check(opts.outfits.map(x => x.key).join(',') === 'any,casual,ethnic,party-western', 'outfit options match requested set');
    check(opts.types.map(x => x.key).join(',') === 'any,daily,work,traditional-festive,partywear', 'type options match requested set');

    let r = engine.evaluateCatalogue({}, products);
    check(r.rankedRecommendations.length === 15, 'no-preference search returns all products');
    check(r.excludedRecommendations.length === 0, 'no-preference search excludes 0 items');
    check(r.hasActivePreferences === false && r.rankedRecommendations.every(x => x.matchScore === null), 'no fake match score without preferences');

    for (const mat of ['gold', 'silver', 'platinum', 'pearl', 'diamond-stones']) {
      const result = engine.evaluateCatalogue({ material: mat }, products);
      check(result.activeCriteriaCount === 1, `material ${mat} is recognized`);
      check(result.rankedRecommendations.length === 15, `flexible material ${mat} keeps alternatives visible`);
    }
    for (const outfit of ['casual', 'ethnic', 'party-western']) {
      const result = engine.evaluateCatalogue({ outfit }, products);
      check(result.activeCriteriaCount === 1, `outfit ${outfit} is recognized`);
      check(result.rankedRecommendations.some(x => x.matchScore > 0), `outfit ${outfit} has compatible sample products`);
    }
    for (const type of ['daily', 'work', 'traditional-festive', 'partywear']) {
      const result = engine.evaluateCatalogue({ type }, products);
      check(result.activeCriteriaCount === 1, `type ${type} is recognized`);
      check(result.rankedRecommendations.some(x => x.matchScore > 0), `type ${type} has compatible sample products`);
    }

    const platinum = products.find(p => p.materialKeys.includes('platinum'));
    check(engine.calculateMaterialSatisfaction('silver', platinum).satisfaction === 0, 'platinum is not incorrectly matched as silver');
    const silver = products.find(p => p.materialKeys.includes('silver'));
    check(engine.calculateMaterialSatisfaction('platinum', silver).satisfaction === 0, 'silver is not incorrectly matched as platinum');
    const gold = products.find(p => p.materialKeys.includes('gold'));
    check(engine.calculateMaterialSatisfaction('gold', gold).satisfaction === 1, 'solid gold matches gold preference');
    const stone = products.find(p => p.materialKeys.includes('diamond-stones'));
    check(engine.calculateMaterialSatisfaction('diamond-stones', stone).satisfaction === 1, 'diamond/stone product matches stone preference');

    const allFlexible = engine.evaluateCatalogue({ budget: { max: 20000 }, category: 'ring', material: 'gold', outfit: 'casual', type: 'daily' }, products);
    check(allFlexible.activeCriteriaCount === 5, 'all five preference dimensions can be combined');
    check(allFlexible.rankedRecommendations.length === 15, 'flexible preferences retain all products for trade-off comparison');
    check(allFlexible.excludedRecommendations.length === 0, 'flexible preferences exclude zero products');
    check(allFlexible.rankedRecommendations.every((x, i) => x.rank === i + 1), 'rank numbers are sequential');

    // 2. Batch 1 Essential vs Flexible Constraint Tests
    const essentialBudget = engine.evaluateCatalogue({
      budget: { max: 20000, priority: 'essential' },
      category: { value: 'ring', priority: 'flexible' }
    }, products);
    check(essentialBudget.hasEssentialConstraints === true, 'detects active essential constraint');
    check(essentialBudget.rankedRecommendations.every(x => x.product.price <= 20000), 'essential budget strictly keeps only items within <= 20000 in main results');
    check(essentialBudget.excludedRecommendations.length > 0 && essentialBudget.excludedRecommendations.every(x => x.product.price > 20000 && x.excludedByEssential === true), 'items exceeding essential budget move into excludedRecommendations with flag');
    check(essentialBudget.eligibleCount + essentialBudget.excludedCount === 15, 'eligible + excluded equals total catalogue size');

    const essentialCategory = engine.evaluateCatalogue({
      category: { value: 'ring', priority: 'essential' }
    }, products);
    check(essentialCategory.rankedRecommendations.length === 3 && essentialCategory.rankedRecommendations.every(x => x.product.categoryKey === 'ring'), 'essential ring category excludes partial band matches');
    check(essentialCategory.excludedRecommendations.length === 12, 'non-ring items move to excludedRecommendations when category is essential');

    // 3. Batch 1 70-Product Manifest & Material Classification Tests (Node.js)
    if (Array.isArray(manifestProducts)) {
      check(manifestProducts.length === 70, 'adapted manifest contains all 70 products');
      const fullSearch = engine.evaluateCatalogue({
        budget: { max: 3000, priority: 'essential' },
        category: { value: 'necklace', priority: 'essential' },
        material: { value: 'gold', priority: 'flexible' }
      }, manifestProducts);
      check(fullSearch.totalEvaluated === 70, 'evaluates all 70 database-structured products');
      check(fullSearch.rankedRecommendations.length > 0 && fullSearch.rankedRecommendations.every(x => x.product.categoryKey === 'necklace' && x.product.price <= 3000), 'filters 70-item catalogue strictly on essential budget + category');
      check(fullSearch.rankedRecommendations.some(x => x.matchTier === 'exact'), 'gold-plated necklaces under 3000 score exact match when gold is chosen');

      const byId = Object.fromEntries(manifestProducts.map(p => [p.id, p]));

      // 3a. 18K solid gold
      const r18k = engine.calculateMaterialSatisfaction('gold', byId['RIN-001']);
      check(r18k.satisfaction === 1 && /solid gold/i.test(r18k.explanation) && /18K Solid Gold/i.test(r18k.explanation),
        '18K solid gold matches Gold and explanation states solid gold karatage');

      // 3b. 22K solid gold
      const r22k = engine.calculateMaterialSatisfaction('gold', byId['BAN-001']);
      check(r22k.satisfaction === 1 && /solid gold/i.test(r22k.explanation) && /22K Solid Gold/i.test(r22k.explanation),
        '22K solid gold matches Gold and explanation states 22K solid gold');

      // 3c. 18K gold-plated brass
      const rPlatedGold = engine.calculateMaterialSatisfaction('gold', byId['NEC-001']);
      check(rPlatedGold.satisfaction === 1 && /gold-plated/i.test(rPlatedGold.explanation) && /not solid gold/i.test(rPlatedGold.explanation),
        '18K gold-plated brass explanation distinguishes plated finish and states not solid gold');

      // 3d. Gold-tone jewellery with a non-gold core
      const rGoldToneOnGold = engine.calculateMaterialSatisfaction('gold', byId['PEN-006']);
      const rGoldToneOnStone = engine.calculateMaterialSatisfaction('diamond-stones', byId['PEN-006']);
      check(rGoldToneOnGold.satisfaction === 0 && /non-gold core/i.test(rGoldToneOnGold.explanation) && /not solid gold/i.test(rGoldToneOnGold.explanation),
        'gold-tone jewellery with non-gold core does not match solid Gold and explains non-gold core');
      check(rGoldToneOnStone.satisfaction === 1 && /non-gold setting/i.test(rGoldToneOnStone.explanation),
        'gold-tone jewellery with stone core matches diamond-stones with non-gold setting explanation');

      // 3e. 925 sterling silver (solid and silver-plated)
      const rSilverSolid = engine.calculateMaterialSatisfaction('silver', byId['RIN-005']);
      const rSilverPlated = engine.calculateMaterialSatisfaction('silver', byId['BRA-002']);
      check(rSilverSolid.satisfaction === 1 && /925 sterling silver/i.test(rSilverSolid.explanation) && !/plated/i.test(rSilverSolid.explanation),
        '925 sterling silver matches Silver with solid 925 explanation');
      check(rSilverPlated.satisfaction === 1 && /silver-plated/i.test(rSilverPlated.explanation) && /not solid 925 sterling silver/i.test(rSilverPlated.explanation),
        'silver-plated bracelet matches Silver category while noting it is not solid 925 sterling silver');

      // 3f. 950 platinum (solid and clad)
      const rPlatSolid = engine.calculateMaterialSatisfaction('platinum', byId['RIN-009']);
      const rPlatClad = engine.calculateMaterialSatisfaction('platinum', byId['BAN-008']);
      check(rPlatSolid.satisfaction === 1 && /solid 950 platinum/i.test(rPlatSolid.explanation),
        '950 solid platinum matches Platinum with solid 950 explanation');
      check(rPlatClad.satisfaction === 1 && /platinum-clad\/bonded/i.test(rPlatClad.explanation) && /not solid 950 platinum/i.test(rPlatClad.explanation),
        '950 platinum-clad band distinguishes clad finish from solid 950 platinum');

      // 3g. Pearl jewellery with a plated accessory
      const rPearlOnPearl = engine.calculateMaterialSatisfaction('pearl', byId['PEN-003']);
      const rPearlOnGold = engine.calculateMaterialSatisfaction('gold', byId['PEN-003']);
      check(rPearlOnPearl.satisfaction === 1 && /plated accessory/i.test(rPearlOnPearl.explanation) && /non-gold core/i.test(rPearlOnPearl.explanation),
        'pearl jewellery with plated bail matches Pearl and notes plated accessory on non-gold core');
      check(rPearlOnGold.satisfaction === 0 && /not solid gold/i.test(rPearlOnGold.explanation),
        'pearl jewellery with plated gold-tone bail never matches Gold preference');

      // Verify weights remain unchanged (30/25/20/15/10)
      check(JSON.stringify(engine.CRITERIA_WEIGHTS) === JSON.stringify({ budget: 30, category: 25, material: 20, outfit: 15, type: 10 }),
        'recommendation criteria weights remain unchanged');
    }

    const result = { totalTests: passed + failed, passedTests: passed, failedTests: failed, logs: failures, total: passed + failed, passed, failed, failures };
    if (typeof document !== 'undefined') {
      const out = document.getElementById('testResults');
      if (out) out.textContent = `${passed} passed, ${failed} failed\n` + failures.join('\n');
    }
    if (typeof console !== 'undefined') console.log(`JewelWise Batch 1 tests: ${passed} passed, ${failed} failed`, failures);
    if (failed && typeof process !== 'undefined') process.exitCode = 1;
    return result;
  }

  if (typeof module !== 'undefined' && module.exports) {
    module.exports = { runTests };
    runTests();
  }
  if (typeof window !== 'undefined') window.runJewelWiseTests = runTests;
  if (typeof document !== 'undefined' && document.getElementById('testResults')) runTests();
})(typeof window !== 'undefined' ? window : globalThis);
