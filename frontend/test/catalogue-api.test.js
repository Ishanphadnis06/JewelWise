/* Contract & Batch 1 validation tests for the JewelWise REST API -> frontend catalogue adapter. */
const fs = require('fs');
const path = require('path');
const vm = require('vm');
const assert = require('assert');

(async () => {
    const apiRow = {
        id: 'RIN-001',
        name: 'Shamsi Diamond Ring',
        category: 'Rings',
        audience: 'Women',
        finish: 'Yellow Gold',
        colour: 'Warm Yellow Gold with Clear Diamond Sparkle',
        purityKaratage: '18K Solid Gold (75% pure gold alloy)',
        isGold: true,
        price: 11740,
        currency: 'INR',
        description: 'A scalloped 18K yellow gold solitaire accent ring.',
        designDetails: 'Hand-contoured slim yellow gold shank with starburst gallery.',
        dimensions: 'Band width 1.7 mm; Crown diameter 4.6 mm',
        weight: '2.4 g (illustrative)',
        styleCharacteristics: 'Delicate, Heritage-inspired, Subtle Sparkle',
        careInstructions: 'Wipe gently with a dry lint-free microfibre cloth after wear.',
        collectionTag: 'BEST_SELLER',
        illustrativeSpecification: true,
        imageUrl: '/assets/products/rings-01.jpg',
        available: true,
        materials: ['Gold', 'Diamond/Stones'],
        outfits: ['Ethnic Wear'],
        types: ['Traditional/Festive']
    };

    const nonGoldRow = {
        id: 'BRA-004',
        name: 'Pure Sterling Silver Cuff',
        category: 'Bracelets',
        audience: 'Unisex',
        finish: 'High Polish Silver',
        colour: 'Cool Silver Mirror',
        purityKaratage: null,
        isGold: false,
        price: 1299,
        currency: 'INR',
        description: 'A clean 925 sterling silver bangle-style open cuff.',
        designDetails: 'Tapered oval silver bar hammered smoothly at terminals.',
        dimensions: '62 mm inner diameter',
        weight: '18.5 g (illustrative)',
        styleCharacteristics: 'Architectural, Unisex Minimal',
        careInstructions: 'Store in airtight zip pouch with anti-tarnish strip.',
        collectionTag: 'CORE_COLLECTION',
        illustrativeSpecification: true,
        imageUrl: '/assets/products/bracelets-04.jpg',
        available: true,
        materials: ['Silver'],
        outfits: ['Casual (Jeans & Top)'],
        types: ['Daily Wear']
    };

    let requestedUrl = '';
    const context = {
        console,
        URLSearchParams,
        SAMPLE_PRODUCTS: [],
        window: { JEWELWISE_API_BASE: 'http://localhost:8080/api', location: { search: '?q=diamond' } },
        fetch: async url => {
            requestedUrl = url;
            return { ok: true, json: async () => [apiRow, nonGoldRow] };
        }
    };
    vm.createContext(context);
    vm.runInContext(fs.readFileSync(path.join(__dirname, '../catalogue-api.js'), 'utf8'), context);

    let passed = 0;
    const ok = (cond, msg) => {
        assert.ok(cond, msg);
        passed++;
    };

    const products = await context.window.JewelWiseCatalogue.load();
    ok(products.length === 2, 'loads 2 API rows');
    ok(products[0].id === 'RIN-001', 'maps product ID');
    ok(products[0].categoryKey === 'ring', 'maps categoryKey ring');
    ok(products[0].isGold === true, 'gold item sets isGold true');
    ok(products[0].purityKaratage.includes('18K'), 'maps gold purityKaratage');
    ok(products[0].weight === '2.4 g (illustrative)', 'maps weight');
    ok(products[0].designDetails.includes('starburst gallery'), 'maps unique designDetails');
    ok(products[0].careInstructions.includes('microfibre'), 'maps careInstructions');
    ok(products[0].collectionTag === 'BEST_SELLER', 'maps collectionTag');
    ok(products[0].imageUrl === 'assets/products/rings-01.jpg', 'normalizes leading slash on /assets/products paths');
    ok(context.window.JewelWiseCatalogue.resolveImageUrl('./assets/products/bands-01.jpg') === 'assets/products/bands-01.jpg', 'normalizes ./assets/ path');
    ok(context.window.JewelWiseCatalogue.resolveImageUrl('frontend/assets/products/earrings-01.jpg') === 'assets/products/earrings-01.jpg', 'strips frontend/ prefix cleanly');
    ok(context.window.JewelWiseCatalogue.resolveImageUrl('necklaces-01.jpg') === 'assets/products/necklaces-01.jpg', 'normalizes bare catalogue image filename');
    ok(context.window.JewelWiseCatalogue.resolveImageUrl('http://127.0.0.1:8080/api/products/images/demo.jpg') === 'http://localhost:8080/api/products/images/demo.jpg', 'rewrites local uploaded image origin to active API base');
    ok(context.window.JewelWiseCatalogue.resolveImageUrl('assets\\products\\rings-02.jpg') === 'assets/products/rings-02.jpg', 'normalizes Windows backslashes on bundled assets paths');
    ok(context.window.JewelWiseCatalogue.resolveImageUrl('http://localhost:8080/assets/products/rings-03.jpg') === 'assets/products/rings-03.jpg', 'rewrites backend-origin /assets paths to frontend-relative assets paths');
    ok(context.window.JewelWiseCatalogue.resolveImageUrl('products/bands-02.jpg') === 'assets/products/bands-02.jpg', 'normalizes products/<file> relative paths');
    ok(context.window.JewelWiseCatalogue.resolveImageUrl('api/products/images/up-1.jpg?v=2') === 'http://localhost:8080/api/products/images/up-1.jpg?v=2', 'preserves query string and resolves api/products/images without leading slash');
    const aliasProduct = context.window.JewelWiseCatalogue.toProduct({
        id: 'TEST-ALIAS-01',
        name: 'Alias Image Ring',
        category: 'Rings',
        audience: 'Women',
        price: 2500,
        image_url: '/assets/products/rings-04.jpg',
        available: true
    });
    ok(aliasProduct.imageUrl === 'assets/products/rings-04.jpg', 'maps image_url snake_case field via toProduct');
    const filenameProduct = context.window.JewelWiseCatalogue.toProduct({
        id: 'TEST-FILE-01',
        name: 'Filename Fallback Bracelet',
        category: 'Bracelets',
        audience: 'Unisex',
        price: 3100,
        imageFilename: 'bracelets-04.jpg',
        available: true
    });
    ok(filenameProduct.imageUrl === 'assets/products/bracelets-04.jpg', 'maps imageFilename field via toProduct');
    ok(products[1].isGold === false && products[1].purityKaratage === '', 'non-gold silver product never receives gold karatage');
    ok(requestedUrl.includes('q=diamond'), 'keyword search is sent to the backend API');
    ok(context.window.JEWELWISE_CATALOGUE_SOURCE === 'mysql-api', 'records mysql-api catalogue source');

    await context.window.JewelWiseCatalogue.load({ query: '', collection: 'LIMITED_EDITION' });
    ok(requestedUrl.includes('collection=LIMITED_EDITION') && !requestedUrl.includes('q=diamond'), 'supports collection filter and query clearing');

    const manifestPath = path.join(__dirname, '../assets/products/image-manifest.json');
    const manifest = JSON.parse(fs.readFileSync(manifestPath, 'utf8'));
    ok(Array.isArray(manifest.products) && manifest.products.length === 70, 'image-manifest.json contains all 70 products');

    const adaptedAll70 = manifest.products.map(m => context.window.JewelWiseCatalogue.toProduct(m));
    const countsByCat = {};
    adaptedAll70.forEach(p => { countsByCat[p.categoryKey] = (countsByCat[p.categoryKey] || 0) + 1; });
    ok(Object.keys(countsByCat).length === 7 && Object.values(countsByCat).every(c => c === 10), 'every one of 7 categories has exactly 10 products');
    ok(adaptedAll70.every(p => p.designDetails && !p.designDetails.toLowerCase().startsWith('a simple ') && p.careInstructions && p.weight && p.dimensions), 'all 70 adapted products have rich non-generic specs');

    // Verify all 7 required material classification archetypes
    const byId = Object.fromEntries(adaptedAll70.map(p => [p.id, p]));

    // 1. 18K solid gold
    const solid18k = byId['RIN-001'];
    ok(solid18k.isGold === true && solid18k.isSolidGold === true && solid18k.isPlated === false && solid18k.isGoldPlatedFinish === false,
        '18K solid gold is classified as solid gold and not plated');
    ok(solid18k.specifications.purityKaratage.includes('18K Solid Gold') && solid18k.materialSummary.includes('18K Solid Gold'),
        '18K solid gold exposes actual solid-gold purity and summary');

    // 2. 22K solid gold
    const solid22k = byId['BAN-001'];
    ok(solid22k.isGold === true && solid22k.isSolidGold === true && solid22k.isPlated === false && solid22k.isGoldPlatedFinish === false,
        '22K solid gold is classified as solid gold and not plated');
    ok(solid22k.specifications.purityKaratage.includes('22K Solid Gold') && solid22k.materialSummary.includes('22K Solid Gold'),
        '22K solid gold exposes actual solid-gold purity and summary');

    // 3. 18K gold-plated brass
    const platedBrass18k = byId['NEC-001'];
    ok(platedBrass18k.isGold === true && platedBrass18k.isPlated === true && platedBrass18k.isGoldPlatedFinish === true && platedBrass18k.isSolidGold === false,
        '18K gold-plated brass sets isPlated true, preserves isGoldPlatedFinish true, and sets isSolidGold false');
    ok(platedBrass18k.specifications.purityKaratage === '',
        '18K gold-plated brass never exposes a solid-gold purity specification');
    ok(/Not Solid Gold/i.test(platedBrass18k.materialDisplay) && /Not Solid Gold/i.test(platedBrass18k.specifications.finish) && /Brass/i.test(platedBrass18k.materialSummary),
        '18K gold-plated brass clearly communicates plated brass and Not Solid Gold in Material and Finish');

    // Every single gold-plated product across the 70-item catalogue sets isPlated=true & isSolidGold=false
    const allGoldPlated = adaptedAll70.filter(p => p.isGoldPlatedFinish);
    ok(allGoldPlated.length === 28 && allGoldPlated.every(p => p.isPlated === true && p.isSolidGold === false && p.specifications.purityKaratage === ''),
        'all 28 gold-plated items consistently set isPlated=true, isSolidGold=false, and omit solid-gold purity');

    // 4. Gold-tone jewellery with a non-gold core
    const goldToneManifestItem = byId['PEN-006'];
    ok(goldToneManifestItem.isGold === false && goldToneManifestItem.isSolidGold === false && goldToneManifestItem.isPlated === true && goldToneManifestItem.isGoldToneNonGoldCore === true,
        'gold-tone item in gold-plated brass halo is classified as non-gold plated with isGoldToneNonGoldCore=true');
    ok(/Gold-Plated Brass/i.test(goldToneManifestItem.materialDisplay) && /Non-Gold Core/i.test(goldToneManifestItem.materialDisplay),
        'gold-tone non-gold-core item retains useful base-metal details without hiding them');

    const goldToneSynthetic = context.window.JewelWiseCatalogue.toProduct({
        id: 'TEST-GT-01',
        name: 'Gold-Tone Brass Sculpt Ring',
        category: 'Rings',
        audience: 'Women',
        finish: 'Gold-Tone Satin',
        colour: 'Warm Gold-Tone',
        purityKaratage: 'Gold-Tone Brass Core (Non-Gold Jewellery)',
        isGold: false,
        price: 1199,
        currency: 'INR',
        materials: ['Diamond/Stones'],
        outfits: ['Casual (Jeans & Top)'],
        types: ['Daily Wear']
    });
    ok(goldToneSynthetic.isGold === false && goldToneSynthetic.isSolidGold === false && goldToneSynthetic.isGoldToneNonGoldCore === true && /Non-Gold Core/i.test(goldToneSynthetic.materialSummary),
        'synthetic gold-tone non-gold-core jewellery stays distinct from gold and preserves brass/non-gold info');

    // 5. 925 sterling silver
    const silver925 = byId['RIN-005'];
    ok(silver925.isGold === false && silver925.isSolidGold === false && silver925.isPlated === false && /925 Sterling Silver/i.test(silver925.materialDisplay),
        '925 sterling silver is classified as non-gold, non-plated sterling silver with full composition retained');
    const platedSilver = byId['BRA-002'];
    ok(platedSilver.isGold === false && platedSilver.isPlated === true && /925 Sterling Silver Plated/i.test(platedSilver.materialDisplay),
        'silver-plated core bracelet sets isPlated=true and keeps silver-plated detail');

    // 6. 950 platinum
    const plat950 = byId['RIN-009'];
    ok(plat950.isGold === false && plat950.isSolidGold === false && plat950.isPlated === false && /950 Solid Platinum/i.test(plat950.materialDisplay),
        '950 solid platinum retains 950 solid platinum classification and composition');
    const platClad = byId['BAN-008'];
    ok(platClad.isGold === false && platClad.isPlated === true && /950 Platinum-Clad/i.test(platClad.materialDisplay),
        '950 platinum-clad silver core is marked plated and keeps clad details');

    // 7. Pearl jewellery with a plated accessory
    const pearlPlated = byId['PEN-003'];
    ok(pearlPlated.isGold === false && pearlPlated.isSolidGold === false && pearlPlated.isPlated === true && pearlPlated.isGoldPlatedFinish === false,
        'pearl jewellery with plated alloy bail sets isPlated=true without marking gold-plated finish');
    ok(/Plated Alloy Bail/i.test(pearlPlated.materialDisplay) && /Non-Gold Core/i.test(pearlPlated.materialDisplay),
        'pearl with plated accessory preserves bail/non-gold details');

    // Verify Product Details Modal & card rendering logic in frontend/script.js across all 7 archetypes
    const makeEl = id => ({ id, textContent: '', innerHTML: '', className: '', value: '', hidden: false, style: {}, parentElement: null, focus: () => {}, querySelector: () => null, querySelectorAll: () => [], addEventListener: () => {} });
    const modalIds = [
        'productDetailsModal', 'modalProductVisual', 'modalProductCategory', 'modalAudienceBadge',
        'modalCollectionBadge', 'modalProductName', 'modalProductId', 'modalProductPrice',
        'modalProductDescription', 'modalSpecMaterial', 'modalSpecPurityRow', 'modalSpecPurity',
        'modalSpecDesign', 'modalSpecDimensions', 'modalSpecWeight', 'modalSpecFinish',
        'modalSpecColour', 'modalSpecOccasion', 'modalSpecOutfits', 'modalSpecStyle', 'modalSpecCare',
        'modalQuantityInput', 'modalCartFeedback', 'modalRelatedSection', 'modalRelatedGrid', 'modalCloseBtn'
    ];
    const domMap = Object.fromEntries(modalIds.map(id => [id, makeEl(id)]));
    let docErrorListener = null;
    const uploadedProduct = context.window.JewelWiseCatalogue.toProduct({
        id: 'UPL-001',
        name: 'Custom Studio Emerald Ring',
        category: 'Rings',
        audience: 'Women',
        price: 18500,
        imageUrl: 'api/products/images/upload-1.webp?v=2',
        available: true
    });
    const missingImageProduct = context.window.JewelWiseCatalogue.toProduct({
        id: 'MIS-001',
        name: 'Pending Studio Necklace',
        category: 'Necklaces',
        audience: 'Women',
        price: 4200,
        imageUrl: '',
        available: true
    });
    const scriptProducts = [...adaptedAll70, uploadedProduct, missingImageProduct];
    const scriptCtx = {
        console,
        URLSearchParams,
        SAMPLE_PRODUCTS: scriptProducts,
        window: {
            JEWELWISE_API_BASE: 'http://localhost:8080/api',
            JewelWiseCatalogue: context.window.JewelWiseCatalogue,
            location: { search: '', origin: 'http://localhost' },
            history: { length: 1 }
        },
        document: {
            body: { style: {} },
            activeElement: null,
            getElementById: id => domMap[id] || null,
            querySelectorAll: () => [],
            querySelector: () => null,
            addEventListener: (ev, cb) => {
                if (ev === 'DOMContentLoaded') scriptCtx._domReady = cb;
                if (ev === 'error') docErrorListener = cb;
            }
        }
    };
    vm.createContext(scriptCtx);
    vm.runInContext(
        fs.readFileSync(path.join(__dirname, '../script.js'), 'utf8')
            .replace('(function () {', 'window.__jwTestHooks = (function () {')
            .replace(/\}\)\(\);\s*$/, 'return { openProductDetailsModal, getSimpleMaterialLabel, renderCatalogueCardHtml, renderRecommendationCardHtml, getProductMediaSpec }; })();'),
        scriptCtx
    );
    const hooks = scriptCtx.window.__jwTestHooks;

    hooks.openProductDetailsModal('RIN-001');
    ok(domMap.modalSpecPurityRow.hidden === false && domMap.modalSpecPurity.textContent.includes('18K Solid Gold'),
        'modal displays Solid Gold Purity row for 18K solid gold');

    // Verify exact image parity between full catalogue cards and individual product-detail modal
    const extractImgSrc = html => {
        const m = String(html || '').match(/<img[^>]*src="([^"]+)"/i);
        return m ? m[1] : '';
    };
    ['RIN-001', 'RIN-002', 'UPL-001'].forEach(pid => {
        const prod = scriptProducts.find(item => item.id === pid);
        const cardHtml = hooks.renderCatalogueCardHtml(prod);
        hooks.openProductDetailsModal(pid);
        const cardSrc = extractImgSrc(cardHtml);
        const modalSrc = extractImgSrc(domMap.modalProductVisual.innerHTML);
        ok(Boolean(cardSrc) && cardSrc === modalSrc, `${pid} catalogue card renders the exact same real <img> URL (${cardSrc}) as modal`);
        ok(!cardHtml.includes('shop-svg-wrap') && !/<svg\b/i.test(cardHtml), `${pid} catalogue card emits real <img> without premature SVG placeholder or shop-svg-wrap`);
        ok(!domMap.modalProductVisual.className.includes('shop-svg-wrap'), `${pid} modal visual omits shop-svg-wrap when image exists`);
    });

    const recCardHtml = hooks.renderRecommendationCardHtml({
        rank: 1,
        matchScore: 95,
        matchTier: 'exact',
        tierLabel: 'Exact Match',
        product: byId['RIN-002'],
        satisfiedPreferences: [],
        partiallySatisfiedPreferences: [],
        unsatisfiedPreferences: []
    }, false, false);
    ok(extractImgSrc(recCardHtml) === 'assets/products/rings-02.jpg' && !recCardHtml.includes('shop-svg-wrap') && !/<svg\b/i.test(recCardHtml),
        'recommendation card resolves real image URL and omits premature SVG placeholder');

    const missingCardHtml = hooks.renderCatalogueCardHtml(missingImageProduct);
    hooks.openProductDetailsModal('MIS-001');
    ok(!/<img\b/i.test(missingCardHtml) && missingCardHtml.includes('shop-svg-wrap') && /<svg\b/i.test(missingCardHtml),
        'catalogue card uses category SVG fallback with shop-svg-wrap when product image URL is absent');
    ok(!/<img\b/i.test(domMap.modalProductVisual.innerHTML) && domMap.modalProductVisual.className.includes('shop-svg-wrap'),
        'modal view uses category SVG fallback cleanly when product image URL is absent');

    // Simulate broken image load failure to ensure fallback SVG triggers only on real error events
    const fakeContainer = {
        classList: { added: [], add(c) { this.added.push(c); } },
        innerHTML: '<img src="assets/products/missing.jpg">'
    };
    const fakeImg = {
        tagName: 'IMG',
        dataset: {},
        parentElement: fakeContainer,
        hasAttribute: attr => attr === 'data-jw-img',
        getAttribute: attr => (attr === 'data-svg-fallback' ? 'necklace' : '')
    };
    assert.ok(typeof docErrorListener === 'function', 'registers document error fallback listener');
    docErrorListener({ target: fakeImg });
    ok(fakeImg.dataset.jwFallbackDone === 'true' && fakeContainer.classList.added.includes('shop-svg-wrap') && /<svg\b/i.test(fakeContainer.innerHTML),
        'document error fallback listener swaps in category SVG and shop-svg-wrap only when <img> fails to load');

    hooks.openProductDetailsModal('BAN-001');
    ok(domMap.modalSpecPurityRow.hidden === false && domMap.modalSpecPurity.textContent.includes('22K Solid Gold'),
        'modal displays Solid Gold Purity row for 22K solid gold');

    hooks.openProductDetailsModal('NEC-001');
    ok(domMap.modalSpecPurityRow.hidden === true && domMap.modalSpecPurity.textContent === '',
        'modal hides Solid Gold Purity row for 18K gold-plated brass');
    ok(/18K Gold-Plated Brass Alloy/i.test(domMap.modalSpecMaterial.textContent) && /Not Solid Gold/i.test(domMap.modalSpecMaterial.textContent) && /Not Solid Gold/i.test(domMap.modalSpecFinish.textContent),
        'modal displays plated brass & Not Solid Gold clearly under Material and Finish');

    hooks.openProductDetailsModal('PEN-006');
    ok(domMap.modalSpecPurityRow.hidden === true && /Gold-Plated Brass Halo/i.test(domMap.modalSpecMaterial.textContent) && /Non-Gold Core/i.test(domMap.modalSpecFinish.textContent),
        'modal preserves Gold-Plated Brass Halo & Non-Gold Core info under Material and Finish for gold-tone stone items');

    hooks.openProductDetailsModal('RIN-005');
    ok(domMap.modalSpecPurityRow.hidden === true && /925 Sterling Silver/i.test(domMap.modalSpecMaterial.textContent),
        'modal shows 925 Sterling Silver composition under Material without hiding it');

    hooks.openProductDetailsModal('RIN-009');
    ok(domMap.modalSpecPurityRow.hidden === true && /950 Solid Platinum/i.test(domMap.modalSpecMaterial.textContent),
        'modal shows 950 Solid Platinum composition under Material without hiding it');

    hooks.openProductDetailsModal('PEN-003');
    ok(domMap.modalSpecPurityRow.hidden === true && /Plated Alloy Bail/i.test(domMap.modalSpecMaterial.textContent) && /plated accessory/i.test(domMap.modalSpecFinish.textContent),
        'modal displays Pearl with plated accessory details accurately under Material and Finish');

    const neckCardHtml = hooks.renderCatalogueCardHtml(byId['NEC-001']);
    ok(/18K Gold-Plated Brass.*Not Solid Gold/i.test(neckCardHtml),
        'Shop/Home catalogue card communicates 18K Gold-Plated Brass (Not Solid Gold)');

    console.log(`JewelWise Batch 1 API adapter tests: ${passed} passed, 0 failed`);
})().catch(error => {
    console.error(error);
    process.exitCode = 1;
});
