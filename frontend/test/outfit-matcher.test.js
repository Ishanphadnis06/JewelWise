/* Automated frontend tests for the JewelWise Multimodal AI Outfit Matcher UI & API integration. */
const fs = require('fs');
const path = require('path');
const vm = require('vm');
const assert = require('assert');

(async () => {
    let passed = 0;
    const ok = (cond, msg) => {
        assert.ok(cond, msg);
        passed++;
    };

    const makeEl = id => {
        const listeners = {};
        const attrs = {};
        const classes = new Set();
        return {
            id,
            textContent: '',
            innerHTML: '',
            className: '',
            value: '',
            src: '',
            hidden: false,
            disabled: false,
            files: [],
            style: {},
            dataset: {},
            parentElement: null,
            classList: {
                add: c => classes.add(c),
                remove: c => classes.delete(c),
                contains: c => classes.has(c)
            },
            setAttribute: (k, v) => { attrs[k] = String(v); },
            getAttribute: k => attrs[k] || null,
            removeAttribute: k => { delete attrs[k]; if (k === 'src') this.src = ''; },
            focus: () => {},
            scrollIntoView: function () { this._scrolled = true; },
            click: function () { this._clicked = true; },
            querySelector: () => null,
            querySelectorAll: () => [],
            addEventListener: (ev, cb) => {
                listeners[ev] = listeners[ev] || [];
                listeners[ev].push(cb);
            },
            trigger: async (ev, evObj = {}) => {
                const payload = { preventDefault: () => {}, ...evObj };
                for (const cb of listeners[ev] || []) {
                    await cb.call(elRef(id), payload);
                }
            }
        };
    };

    const ids = [
        'cameraInput', 'galleryInput', 'outfitDropZone', 'outfitPreviewContainer',
        'previewImage', 'outfitFileMeta', 'replaceOutfitBtn', 'removeOutfitBtn',
        'analyzeOutfitBtn', 'outfitLoadingState', 'outfitMatcherNotice',
        'outfitFallbackCta', 'useManualFinderFallbackBtn', 'outfitMatcherResults',
        'outfitRecognitionSummary', 'outfitTradeoffsPanel', 'outfitRecommendationsGrid',
        'outfitBudget', 'outfitPreferredCategory', 'outfitPreferredMaterial', 'outfitPreferredOccasion',
        'recommendationForm', 'budget', 'category', 'material', 'type'
    ];
    const domMap = Object.fromEntries(ids.map(id => [id, makeEl(id)]));
    function elRef(id) { return domMap[id]; }

    // Default initial states matching recommend.html
    domMap.outfitPreviewContainer.hidden = true;
    domMap.outfitLoadingState.hidden = true;
    domMap.outfitMatcherNotice.hidden = true;
    domMap.outfitFallbackCta.hidden = true;
    domMap.outfitMatcherResults.hidden = true;
    domMap.analyzeOutfitBtn.disabled = true;
    domMap.outfitPreferredCategory.value = 'any';
    domMap.outfitPreferredMaterial.value = 'any';
    domMap.outfitPreferredOccasion.value = 'any';

    const revokedUrls = [];
    let nextFetchHandler = async () => ({ ok: true, json: async () => ({}) });

    class FakeFormData {
        constructor() { this.entries = []; }
        append(k, v) { this.entries.push([k, v]); }
        get(k) { const found = this.entries.find(e => e[0] === k); return found ? found[1] : null; }
    }

    const catCtx = {
        console,
        URLSearchParams,
        SAMPLE_PRODUCTS: [],
        window: { JEWELWISE_API_BASE: 'http://localhost:8080/api', location: { search: '' } }
    };
    vm.createContext(catCtx);
    vm.runInContext(fs.readFileSync(path.join(__dirname, '../catalogue-api.js'), 'utf8'), catCtx);

    const scriptCtx = {
        console,
        URLSearchParams,
        FormData: FakeFormData,
        URL: {
            createObjectURL: f => `blob:jewelwise/${encodeURIComponent(f.name || 'outfit.jpg')}`,
            revokeObjectURL: u => revokedUrls.push(u)
        },
        SAMPLE_PRODUCTS: [],
        window: {
            JEWELWISE_API_BASE: 'http://localhost:8080/api',
            JewelWiseCatalogue: catCtx.window.JewelWiseCatalogue,
            location: { search: '', origin: 'http://localhost' },
            history: { length: 1 }
        },
        fetch: async (url, opts) => nextFetchHandler(url, opts),
        document: {
            body: { style: {} },
            activeElement: null,
            getElementById: id => domMap[id] || null,
            querySelectorAll: () => [],
            querySelector: () => null,
            addEventListener: () => {}
        }
    };
    vm.createContext(scriptCtx);
    vm.runInContext(
        fs.readFileSync(path.join(__dirname, '../script.js'), 'utf8')
            .replace('(function () {', 'window.__jwOutfitHooks = (function () {')
            .replace(/\}\)\(\);\s*$/, 'return { initOutfitPreview, validateOutfitImageFile, renderOutfitMatchedCardHtml, getProductMediaSpec }; })();'),
        scriptCtx
    );

    const hooks = scriptCtx.window.__jwOutfitHooks;

    // 1. Validate file checks
    ok(!hooks.validateOutfitImageFile(null).valid, 'rejects null file');
    ok(!hooks.validateOutfitImageFile({ name: 'empty.jpg', type: 'image/jpeg', size: 0 }).valid, 'rejects zero-byte image');
    ok(!hooks.validateOutfitImageFile({ name: 'huge.png', type: 'image/png', size: 6 * 1024 * 1024 }).valid, 'rejects >5 MB image');
    ok(!hooks.validateOutfitImageFile({ name: 'vector.svg', type: 'image/svg+xml', size: 1024 }).valid, 'rejects unsupported SVG format');
    ok(hooks.validateOutfitImageFile({ name: 'saree.webp', type: 'image/webp', size: 256000 }).valid, 'accepts valid WEBP <= 5 MB');

    // Initialize UI controller
    hooks.initOutfitPreview();
    ok(domMap.analyzeOutfitBtn.disabled === true, 'Analyse button starts disabled before image upload');

    // 2. Choose valid gallery photo -> preview shows & button enables
    const validFile = { name: 'emerald-saree.jpg', type: 'image/jpeg', size: 204800 };
    domMap.galleryInput.files = [validFile];
    await domMap.galleryInput.trigger('change');
    ok(domMap.outfitPreviewContainer.hidden === false, 'preview container becomes visible after image upload');
    ok(domMap.previewImage.src === 'blob:jewelwise/emerald-saree.jpg', 'sets blob preview URL on #previewImage');
    ok(domMap.outfitFileMeta.textContent.includes('emerald-saree.jpg') && domMap.outfitFileMeta.textContent.includes('200 KB'), 'renders file name & size metadata');
    ok(domMap.analyzeOutfitBtn.disabled === false, 'enables Analyse My Outfit button once valid image is loaded');

    // 3. Successful Gemini outfit analysis -> sends FormData & renders grounded results + real product images
    let capturedRequest = null;
    domMap.outfitBudget.value = '25000';
    domMap.outfitPreferredCategory.value = 'Necklaces';
    domMap.outfitPreferredMaterial.value = 'Gold';
    domMap.outfitPreferredOccasion.value = 'Traditional/Festive';

    nextFetchHandler = async (url, opts) => {
        capturedRequest = { url, opts };
        return {
            ok: true,
            status: 200,
            json: async () => ({
                aiPowered: true,
                model: 'gemini-4-hydrogen',
                recognition: {
                    outfitType: 'Emerald green embroidered silk saree',
                    dominantColors: ['Emerald Green', 'Gold'],
                    secondaryColors: ['Ivory'],
                    overallAesthetic: 'Regal Heritage Traditional',
                    style: 'Traditional',
                    pattern: 'Zari brocade embroidery',
                    visibleEmbellishments: ['Zari border', 'Sequin accents'],
                    formality: 'Festive Formal',
                    suggestedOccasion: 'Traditional/Festive',
                    recommendedMetalTones: ['Gold', 'Pearl'],
                    suitableFinishes: ['Antique Gold', 'High-Polish Gold'],
                    suggestedGemstoneColors: ['Clear/Diamond', 'Pearl White'],
                    stylingSuggestions: ['Pair a gold necklace cleanly with the zari neckline.'],
                    confidence: 0.92,
                    uncertaintyNote: null
                },
                tradeoffComparisons: [
                    { topic: 'Gold-Tone vs. Silver/Platinum-Tone', winner: 'Gold-Tone Recommended', summary: 'Warm gold reinforces zari warmth.' },
                    { topic: 'Minimal vs. Statement Jewellery', winner: 'Balanced Jewellery', summary: 'Balanced scale prevents visual competition.' }
                ],
                recommendations: [
                    {
                        product: {
                            id: 'NEC-001',
                            name: 'Zari Solitaire Gold-Plated Necklace',
                            category: 'Necklaces',
                            audience: 'Women',
                            price: 2999,
                            available: true,
                            stockQuantity: 12,
                            imageUrl: '/assets/products/necklaces-01.jpg',
                            materials: ['Gold'],
                            finish: '18K Gold-Plated Brass (Not Solid Gold)'
                        },
                        matchScore: 91.5,
                        matchTier: 'Strong Outfit Match',
                        visualPresence: 'Statement',
                        explanation: 'Complements your emerald green embroidered silk saree.',
                        matchedFactors: ['Metal tone: Warm gold complements the outfit palette'],
                        tradeoffNote: 'Gold-plated construction lowers cost versus solid gold.',
                        materialIntegrityNote: '18K Gold-Plated Brass (Not Solid Gold)'
                    }
                ],
                matchesFound: true,
                noMatchMessage: null,
                totalCatalogueEvaluated: 70,
                eligibleInStockCount: 68
            })
        };
    };

    await domMap.analyzeOutfitBtn.trigger('click');
    ok(capturedRequest && capturedRequest.url === 'http://localhost:8080/api/outfit-matcher/analyze', 'submits multipart request to /api/outfit-matcher/analyze');
    ok(capturedRequest.opts.method === 'POST' && capturedRequest.opts.credentials === 'include', 'uses POST with credentials');
    ok(capturedRequest.opts.body.get('image') === validFile, 'attaches actual uploaded image File');
    ok(capturedRequest.opts.body.get('budget') === '25000', 'includes optional budget parameter');
    ok(capturedRequest.opts.body.get('preferredCategory') === 'Necklaces', 'includes preferredCategory');
    ok(capturedRequest.opts.body.get('preferredMaterial') === 'Gold', 'includes preferredMaterial');
    ok(capturedRequest.opts.body.get('preferredOccasion') === 'Traditional/Festive', 'includes preferredOccasion');

    ok(domMap.outfitMatcherResults.hidden === false, 'reveals outfit results container');
    ok(domMap.outfitRecognitionSummary.innerHTML.includes('Emerald green embroidered silk saree') && domMap.outfitRecognitionSummary.innerHTML.includes('92%'), 'renders structured outfit recognition summary and confidence');
    ok(domMap.outfitTradeoffsPanel.innerHTML.includes('Gold-Tone Recommended'), 'renders structured styling trade-offs');
    ok(domMap.outfitRecommendationsGrid.innerHTML.includes('assets/products/necklaces-01.jpg') && !/<svg\b/i.test(domMap.outfitRecommendationsGrid.innerHTML), 'matched jewellery card renders real normalized product image instead of premature SVG placeholder');
    ok(scriptCtx.SAMPLE_PRODUCTS.some(p => p.id === 'NEC-001'), 'syncs matched product into SAMPLE_PRODUCTS so View Details modal opens cleanly');

    // 4. Backend AI unavailable error (503) -> honest error notice + manual fallback CTA, never fake recognition
    nextFetchHandler = async () => ({
        ok: false,
        status: 503,
        json: async () => ({
            code: 'AI_NOT_CONFIGURED',
            message: 'Gemini Vision outfit recognition is not configured on the server.',
            fallbackAvailable: true
        })
    });
    await domMap.analyzeOutfitBtn.trigger('click');
    ok(domMap.outfitMatcherResults.hidden === true, 'hides results when AI service returns 503');
    ok(domMap.outfitMatcherNotice.hidden === false && domMap.outfitMatcherNotice.textContent.includes('not configured'), 'displays honest backend unavailability message');
    ok(domMap.outfitFallbackCta.hidden === false, 'reveals Manual Preference Finder fallback CTA on fallbackAvailable=true');

    // Clicking Manual Fallback CTA copies preferences cleanly to manual finder inputs
    await domMap.useManualFinderFallbackBtn.trigger('click');
    ok(domMap.budget.value === '25000' && domMap.category.value === 'necklace' && domMap.material.value === 'gold' && domMap.type.value === 'traditional-festive',
        'manual fallback button pre-fills preference finder controls accurately');

    // 5. Drag & drop replaces image + Remove button clears state and revokes blob URL
    const droppedFile = { name: 'cocktail-gown.png', type: 'image/png', size: 150000 };
    await domMap.outfitDropZone.trigger('drop', { dataTransfer: { files: [droppedFile] } });
    ok(domMap.previewImage.src === 'blob:jewelwise/cocktail-gown.png', 'drag and drop updates outfit preview');
    ok(revokedUrls.includes('blob:jewelwise/emerald-saree.jpg'), 'revokes prior object URL when replacing image');

    await domMap.removeOutfitBtn.trigger('click');
    ok(domMap.outfitPreviewContainer.hidden === true && domMap.analyzeOutfitBtn.disabled === true, 'Remove button hides preview and disables Analyse button');
    ok(revokedUrls.includes('blob:jewelwise/cocktail-gown.png'), 'revokes current object URL on removal');

    console.log(`JewelWise AI Outfit Matcher frontend tests: ${passed} passed, 0 failed`);
})().catch(err => {
    console.error(err);
    process.exitCode = 1;
});
