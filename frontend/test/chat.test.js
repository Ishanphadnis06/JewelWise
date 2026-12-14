/* JewelWise AI Chatbot Frontend Integration Tests */
const fs = require('fs');
const path = require('path');
const vm = require('vm');
const assert = require('assert');

(async () => {
    const frontendDir = path.resolve(__dirname, '..');
    const styleCss = fs.readFileSync(path.join(frontendDir, 'style.css'), 'utf8');
    const configJs = fs.readFileSync(path.join(frontendDir, 'config.js'), 'utf8');
    const catalogueApiJs = fs.readFileSync(path.join(frontendDir, 'catalogue-api.js'), 'utf8');
    const scriptJs = fs.readFileSync(path.join(frontendDir, 'script.js'), 'utf8');

    for (const selector of [
        '.jw-chatbot-root',
        '.jw-chat-launcher',
        '.jw-chat-panel[hidden]',
        '.jw-chat-product-card',
        '.jw-chat-typing[hidden]',
        '.jw-chat-error-bar[hidden]'
    ]) {
        assert.ok(styleCss.includes(selector), `style.css must define ${selector}`);
    }

    function createDomNode(tagName, ownerDoc) {
        const listeners = {};
        const attrs = {};
        const children = [];
        let innerHTMLValue = '';
        let textContentValue = '';
        let idValue = '';
        let classNameValue = '';

        const node = {
            tagName: tagName.toUpperCase(),
            nodeType: 1,
            hidden: false,
            disabled: false,
            value: '',
            style: {},
            scrollTop: 0,
            scrollHeight: 240,
            parentElement: null,
            children,
            get id() { return idValue; },
            set id(v) {
                if (idValue && ownerDoc._byId[idValue] === node) delete ownerDoc._byId[idValue];
                idValue = String(v || '');
                if (idValue) ownerDoc._byId[idValue] = node;
            },
            get className() { return classNameValue; },
            set className(v) { classNameValue = String(v || ''); },
            classList: {
                add(c) {
                    const s = new Set(classNameValue.split(/\s+/).filter(Boolean));
                    s.add(c);
                    classNameValue = [...s].join(' ');
                },
                remove(c) {
                    const s = new Set(classNameValue.split(/\s+/).filter(Boolean));
                    s.delete(c);
                    classNameValue = [...s].join(' ');
                },
                toggle(c, f) {
                    const s = new Set(classNameValue.split(/\s+/).filter(Boolean));
                    const on = f !== undefined ? Boolean(f) : !s.has(c);
                    if (on) s.add(c); else s.delete(c);
                    classNameValue = [...s].join(' ');
                    return on;
                },
                contains(c) {
                    return classNameValue.split(/\s+/).includes(c);
                }
            },
            get textContent() { return textContentValue; },
            set textContent(v) {
                textContentValue = String(v == null ? '' : v);
                innerHTMLValue = textContentValue
                    .replace(/&/g, '&amp;')
                    .replace(/</g, '&lt;')
                    .replace(/>/g, '&gt;');
            },
            get innerHTML() { return innerHTMLValue; },
            set innerHTML(html) {
                innerHTMLValue = String(html || '');
                children.length = 0;
                const ids = [...innerHTMLValue.matchAll(/id="([^"]+)"/g)];
                for (const m of ids) {
                    const cid = m[1];
                    if (!ownerDoc._byId[cid]) {
                        let tag = 'div';
                        if (cid.includes('Btn') || cid === 'jwChatLauncher') tag = 'button';
                        else if (cid.includes('Input')) tag = 'textarea';
                        else if (cid.includes('Form')) tag = 'form';
                        const stub = createDomNode(tag, ownerDoc);
                        stub.id = cid;
                        if (cid === 'jwChatPanel' || cid === 'jwChatTyping' || cid === 'jwChatErrorBar') {
                            stub.hidden = true;
                        }
                    }
                }
            },
            appendChild(child) {
                child.parentElement = node;
                children.push(child);
                if (child.id) ownerDoc._byId[child.id] = child;
                const combinedHtml = child.innerHTML || child.textContent || '';
                if (combinedHtml) {
                    innerHTMLValue += combinedHtml;
                }
                return child;
            },
            setAttribute(k, v) {
                attrs[k] = String(v);
                if (k === 'id') node.id = v;
                if (k === 'class') node.className = v;
            },
            getAttribute(k) {
                if (k === 'id') return idValue || null;
                if (k === 'class') return classNameValue || null;
                return Object.prototype.hasOwnProperty.call(attrs, k) ? attrs[k] : null;
            },
            hasAttribute(k) {
                return Object.prototype.hasOwnProperty.call(attrs, k);
            },
            addEventListener(type, fn) {
                (listeners[type] = listeners[type] || []).push(fn);
            },
            dispatchEvent(type, ev = {}) {
                ev.preventDefault = ev.preventDefault || (() => { ev.defaultPrevented = true; });
                return Promise.all((listeners[type] || []).map(fn => fn.call(node, ev)));
            },
            querySelector() { return null; },
            querySelectorAll() { return []; },
            closest() { return null; },
            focus() { ownerDoc.activeElement = node; }
        };
        return node;
    }

    function createChatHarness(fetchHandler) {
        const storage = { local: {}, session: {} };
        const docListeners = {};
        const doc = {
            _byId: {},
            activeElement: null,
            referrer: '',
            createElement(tag) { return createDomNode(tag, doc); },
            getElementById(id) { return doc._byId[id] || null; },
            querySelectorAll() { return []; },
            querySelector() { return null; },
            addEventListener(type, fn) {
                (docListeners[type] = docListeners[type] || []).push(fn);
            },
            dispatchDocumentEvent(type, ev = {}) {
                ev.preventDefault = ev.preventDefault || (() => { ev.defaultPrevented = true; });
                return Promise.all((docListeners[type] || []).map(fn => fn.call(doc, ev)));
            }
        };
        doc.body = createDomNode('body', doc);

        const win = {
            location: { hostname: 'localhost', port: '5500', origin: 'http://localhost:5500', search: '', href: 'http://localhost:5500/index.html' },
            history: { length: 1, back() {} },
            JEWELWISE_API_BASE: 'http://localhost:8080/api',
            localStorage: {
                getItem(k) { return Object.prototype.hasOwnProperty.call(storage.local, k) ? storage.local[k] : null; },
                setItem(k, v) { storage.local[k] = String(v); },
                removeItem(k) { delete storage.local[k]; }
            },
            sessionStorage: {
                getItem(k) { return Object.prototype.hasOwnProperty.call(storage.session, k) ? storage.session[k] : null; },
                setItem(k, v) { storage.session[k] = String(v); },
                removeItem(k) { delete storage.session[k]; }
            },
            AbortController,
            URLSearchParams,
            Intl,
            console,
            setTimeout,
            clearTimeout
        };
        win.window = win;
        win.document = doc;
        win.fetch = fetchHandler;

        const ctx = vm.createContext({
            window: win,
            document: doc,
            SAMPLE_PRODUCTS: [],
            fetch: fetchHandler,
            AbortController,
            URLSearchParams,
            Intl,
            console,
            setTimeout,
            clearTimeout
        });
        vm.runInContext(configJs, ctx);
        vm.runInContext(catalogueApiJs, ctx);
        vm.runInContext(scriptJs, ctx);

        return { win, doc, storage };
    }

    let passed = 0;
    function pass(name) {
        passed++;
        void name;
    }

    async function flushAsync() {
        for (let i = 0; i < 6; i++) {
            await new Promise(resolve => setImmediate(resolve));
        }
    }

    // 1. Mounts launcher, welcome prompt, 5 starter chips, toggles open/close & Escape
    {
        const { doc } = createChatHarness(async (url) => {
            if (url.includes('/cart')) return { ok: true, status: 200, json: async () => ({ totalItemCount: 0 }) };
            return { ok: true, status: 200, json: async () => ({ reply: 'ok', suggestions: [], quickLinks: [] }) };
        });

        await doc.dispatchDocumentEvent('DOMContentLoaded');
        await flushAsync();

        const root = doc.getElementById('jwChatbotRoot');
        const launcher = doc.getElementById('jwChatLauncher');
        const panel = doc.getElementById('jwChatPanel');
        const messages = doc.getElementById('jwChatMessages');

        assert.ok(root, 'Chatbot root must mount');
        assert.ok(launcher, 'Launcher button must exist');
        assert.ok(panel && panel.hidden === true, 'Panel must start hidden');
        assert.ok(messages.innerHTML.includes('Welcome to JewelWise AI!'), 'Welcome message must render');
        assert.ok(messages.innerHTML.includes('Gold rings under ₹15,000'), 'Starter prompt chip must render');
        assert.ok(messages.innerHTML.includes('Solid gold vs gold-plated?'), 'Material clarity chip must render');

        await launcher.dispatchEvent('click');
        assert.strictEqual(panel.hidden, false, 'Clicking launcher opens chat panel');
        assert.strictEqual(launcher.getAttribute('aria-expanded'), 'true');

        await doc.dispatchDocumentEvent('keydown', { key: 'Escape' });
        assert.strictEqual(panel.hidden, true, 'Escape closes chat panel');
        assert.strictEqual(launcher.getAttribute('aria-expanded'), 'false');
        pass('mount_and_toggle');
    }

    // 2. Sends message with bounded multi-turn history, renders Gemini badge + verified product card + XSS escaping + safe links
    {
        const calls = [];
        const { doc } = createChatHarness(async (url, opts) => {
            if (url.includes('/cart')) return { ok: true, status: 200, json: async () => ({ totalItemCount: 0 }) };
            if (url.endsWith('/api/chat')) {
                calls.push(JSON.parse(opts.body));
                return {
                    ok: true,
                    status: 200,
                    json: async () => ({
                        reply: 'Here is our top pick <script>alert(1)</script> **Shamsi Diamond Ring**.',
                        mode: 'gemini',
                        model: 'gemini-4-hydrogen',
                        aiPowered: true,
                        tradeoffSummary: 'Fits budget cleanly <img src=x onerror=alert(2)>',
                        recommendedItems: [{
                            product: {
                                id: 'RIN-001',
                                name: 'Shamsi Diamond Ring <b>Test</b>',
                                category: 'Rings',
                                imageUrl: '/assets/products/rings-01.jpg',
                                price: 11740,
                                purityKaratage: '18K Solid Gold'
                            },
                            matchScore: 100,
                            matchTier: 'exact',
                            tierLabel: 'Exact Match',
                            reason: 'Under ₹15,000 limit.',
                            materialIntegrityNote: '18K Solid Gold (750)'
                        }],
                        suggestions: [],
                        quickLinks: [
                            { label: 'View Rings', url: 'shop.html?category=Rings' },
                            { label: 'Bad Link', url: 'javascript:alert(9)' }
                        ],
                        followUpPrompts: ['Compare RIN-001 vs RIN-002']
                    })
                };
            }
            throw new Error('Unexpected fetch ' + url);
        });

        await doc.dispatchDocumentEvent('DOMContentLoaded');
        await flushAsync();
        const input = doc.getElementById('jwChatInput');
        const form = doc.getElementById('jwChatForm');
        const messages = doc.getElementById('jwChatMessages');
        const badge = doc.getElementById('jwChatModeBadge');

        input.value = 'Gold rings under 15000';
        await form.dispatchEvent('submit');
        await flushAsync();

        assert.strictEqual(calls.length, 1);
        assert.strictEqual(calls[0].message, 'Gold rings under 15000');
        assert.deepStrictEqual(calls[0].history, []);
        assert.strictEqual(badge.textContent, 'Gemini AI');
        assert.ok(messages.innerHTML.includes('RIN-001'));
        assert.ok(messages.innerHTML.includes('18K Solid Gold (750)'));
        assert.ok(messages.innerHTML.includes('shop.html?q=RIN-001'));
        assert.ok(messages.innerHTML.includes('<strong>Shamsi Diamond Ring</strong>'));
        assert.ok(!messages.innerHTML.includes('<script>alert(1)</script>'), 'XSS script tag must be escaped');
        assert.ok(!messages.innerHTML.includes('<img src=x onerror=alert(2)>'), 'XSS img tag must be escaped');
        assert.ok(!messages.innerHTML.includes('javascript:alert(9)'), 'Unsafe javascript: quick link must be sanitized');

        // Second turn carries history forward
        input.value = 'What about silver?';
        await form.dispatchEvent('submit');
        await flushAsync();
        assert.strictEqual(calls.length, 2);
        assert.strictEqual(calls[1].history.length, 2);
        assert.strictEqual(calls[1].history[0].role, 'user');
        assert.strictEqual(calls[1].history[1].role, 'assistant');
        pass('gemini_response_cards_xss_and_history');
    }

    // 3. Error + Retry flow, Fallback mode, Clear conversation, Enter/Shift+Enter
    {
        let attempt = 0;
        const calls = [];
        const { doc, storage } = createChatHarness(async (url, opts) => {
            if (url.includes('/cart')) return { ok: true, status: 200, json: async () => ({ totalItemCount: 0 }) };
            if (url.endsWith('/api/chat')) {
                attempt++;
                calls.push(JSON.parse(opts.body));
                if (attempt === 1) {
                    return {
                        ok: false,
                        status: 503,
                        json: async () => ({ message: 'Gemini service temporarily busy.' })
                    };
                }
                return {
                    ok: true,
                    status: 200,
                    json: async () => ({
                        reply: 'Catalogue fallback pick: Silver Leaf Studs.',
                        mode: 'fallback',
                        aiPowered: false,
                        notice: 'Showing instant JewelWise catalogue results.',
                        suggestions: [{
                            id: 'EAR-002',
                            name: 'Silver Leaf Studs',
                            category: 'Earrings',
                            imageUrl: 'javascript:evil()',
                            price: 799,
                            purityKaratage: '925 Sterling Silver'
                        }],
                        quickLinks: [],
                        followUpPrompts: []
                    })
                };
            }
            return { ok: true, status: 200, json: async () => ({}) };
        });

        await doc.dispatchDocumentEvent('DOMContentLoaded');
        await flushAsync();
        const input = doc.getElementById('jwChatInput');
        const clearBtn = doc.getElementById('jwChatClearBtn');
        const retryBtn = doc.getElementById('jwChatRetryBtn');
        const errorBar = doc.getElementById('jwChatErrorBar');
        const errorText = doc.getElementById('jwChatErrorText');
        const badge = doc.getElementById('jwChatModeBadge');
        const messages = doc.getElementById('jwChatMessages');

        // Shift+Enter must NOT submit; Enter submits
        input.value = 'Earrings under 1000';
        await input.dispatchEvent('keydown', { key: 'Enter', shiftKey: true });
        await flushAsync();
        assert.strictEqual(calls.length, 0);

        await input.dispatchEvent('keydown', { key: 'Enter', shiftKey: false });
        await flushAsync();
        assert.strictEqual(calls.length, 1);
        assert.strictEqual(errorBar.hidden, false);
        assert.ok(errorText.textContent.includes('temporarily busy'));

        // Retry resends same message and hides error bar cleanly
        await retryBtn.dispatchEvent('click');
        await flushAsync();
        assert.strictEqual(calls.length, 2);
        assert.strictEqual(errorBar.hidden, true);
        assert.strictEqual(badge.textContent, 'Catalogue Mode');
        assert.ok(messages.innerHTML.includes('EAR-002'));
        assert.ok(!messages.innerHTML.includes('javascript:evil()'), 'Malicious imageUrl must be stripped');

        // Clear resets conversation & sessionStorage cleanly
        await clearBtn.dispatchEvent('click');
        await flushAsync();
        assert.ok(!messages.innerHTML.includes('EAR-002'));
        assert.strictEqual(storage.session['jewelwise_ai_chat_history_v1'], undefined);

        input.value = 'New question';
        await input.dispatchEvent('keydown', { key: 'Enter', shiftKey: false });
        await flushAsync();
        assert.strictEqual(calls.length, 3);
        assert.deepStrictEqual(calls[2].history, [], 'History must be empty after Clear');
        pass('retry_fallback_clear_and_keyboard');
    }

    // 4. Comparison answer with empty products, dual-material cards without 100% Exact Match, punctuation hygiene, and 35s timeout
    {
        assert.ok(scriptJs.includes('controller.abort(), 35000'), 'Frontend fetch timeout must align cleanly at 35000ms');

        const calls = [];
        let turn = 0;
        const { doc } = createChatHarness(async (url, opts) => {
            if (url.includes('/cart')) return { ok: true, status: 200, json: async () => ({ totalItemCount: 0 }) };
            if (url.endsWith('/api/chat')) {
                turn++;
                calls.push(JSON.parse(opts.body));
                if (turn === 1) {
                    // Comparison response with NO product IDs & UTF-8 mojibake em-dash to verify sanitization
                    return {
                        ok: true,
                        status: 200,
                        json: async () => ({
                            reply: '**Silver vs Platinum:** Silver is lightweight \u00e2\u20ac\u201d Platinum is denser, hypoallergenic, and non-tarnishing.',
                            mode: 'gemini',
                            model: 'gemini-4-hydrogen',
                            aiPowered: true,
                            recommendedItems: [],
                            suggestions: [],
                            quickLinks: [{ label: 'Compare in Finder', url: 'recommend.html' }],
                            followUpPrompts: ['Which is better for daily wear, silver or platinum?']
                        })
                    };
                }
                // Second turn: illustrative dual-side comparison items (matchScore: null, tier: comparison)
                return {
                    ok: true,
                    status: 200,
                    json: async () => ({
                        reply: 'Comparing **Silver** and **Platinum** for daily wear with real catalogue examples.',
                        mode: 'fallback',
                        aiPowered: false,
                        notice: 'Gemini AI took longer than expected; showing JewelWise catalogue guidance instead.',
                        recommendedItems: [
                            {
                                product: {
                                    id: 'BRA-004',
                                    name: 'Pure Sterling Silver Cuff',
                                    category: 'Bracelets',
                                    imageUrl: '/assets/products/bracelets-04.jpg',
                                    price: 1299
                                },
                                matchScore: null,
                                matchTier: 'comparison',
                                tierLabel: 'Comparison Example',
                                materialIntegrityNote: '925 Sterling Silver'
                            },
                            {
                                product: {
                                    id: 'BAN-008',
                                    name: 'Platinum-look Slim Band',
                                    category: 'Bands',
                                    imageUrl: '/assets/products/bands-08.jpg',
                                    price: 8999
                                },
                                matchScore: null,
                                matchTier: 'comparison',
                                tierLabel: 'Comparison Example',
                                materialIntegrityNote: '950 Platinum-Clad 925 Silver Core (Not solid platinum)'
                            }
                        ],
                        suggestions: [],
                        quickLinks: [],
                        followUpPrompts: []
                    })
                };
            }
            throw new Error('Unexpected fetch ' + url);
        });

        await doc.dispatchDocumentEvent('DOMContentLoaded');
        await flushAsync();
        const input = doc.getElementById('jwChatInput');
        const form = doc.getElementById('jwChatForm');
        const messages = doc.getElementById('jwChatMessages');

        input.value = 'Compare silver and platinum jewellery';
        await form.dispatchEvent('submit');
        await flushAsync();

        assert.strictEqual(calls.length, 1);
        assert.ok(messages.innerHTML.includes('<strong>Silver vs Platinum:</strong>'), 'Comparison bold formatting must render');
        assert.ok(!messages.innerHTML.includes('\u00e2\u20ac\u201d'), 'Mojibake punctuation must be normalized');
        assert.ok(messages.innerHTML.includes('—'), 'Normalized em-dash must render cleanly');
        assert.ok(!messages.innerHTML.includes('jw-chat-product-card'), 'Empty product array must not render product cards');
        assert.ok(!messages.innerHTML.includes('Exact Match'), 'Comparison must never show 100% Exact Match');

        // Turn 2 follows up with conversation history and renders dual comparison examples without percentages
        input.value = 'Which is better for daily wear?';
        await form.dispatchEvent('submit');
        await flushAsync();

        assert.strictEqual(calls.length, 2);
        assert.strictEqual(calls[1].history.length, 2, 'User + assistant comparison turn preserved in history');
        assert.ok(messages.innerHTML.includes('BRA-004'), 'Silver comparison example rendered');
        assert.ok(messages.innerHTML.includes('BAN-008'), 'Platinum-clad silver comparison example rendered');
        assert.ok(messages.innerHTML.includes('Comparison Example'), 'Comparison tier badge rendered without percentage');
        assert.ok(!messages.innerHTML.includes('100% Exact Match'), 'Never show 100% Exact Match on comparison cards');
        pass('comparison_empty_cards_mojibake_and_followup_history');
    }

    // 5. General jewellery knowledge & Help Centre responses (starter chips, about.html quickLink preserved, zero forced product cards)
    {
        const calls = [];
        let turn = 0;
        const { doc } = createChatHarness(async (url, opts) => {
            if (url.includes('/cart')) return { ok: true, status: 200, json: async () => ({ totalItemCount: 0 }) };
            if (url.endsWith('/api/chat')) {
                turn++;
                calls.push(JSON.parse(opts.body));
                if (turn === 1) {
                    return {
                        ok: true,
                        status: 200,
                        json: async () => ({
                            reply: '**Why Platinum Is Costlier Than Silver:** Rarity, complex high-temperature extraction/refining, industrial demand, double density, and tarnish-free durability.',
                            mode: 'fallback',
                            aiPowered: false,
                            notice: 'Instant catalogue assistant active.',
                            recommendedItems: [],
                            suggestions: [],
                            quickLinks: [{ label: 'Browse Platinum', url: 'shop.html?q=Platinum' }],
                            followUpPrompts: ['Is white gold the same as platinum?']
                        })
                    };
                }
                return {
                    ok: true,
                    status: 200,
                    json: async () => ({
                        reply: '**How Scoring Works:** Budget 30%, Category 25%, Material 20%, Outfit 15%, Usage Type 10%.',
                        mode: 'fallback',
                        aiPowered: false,
                        recommendedItems: [],
                        suggestions: [],
                        quickLinks: [
                            { label: 'Find Jewellery', url: 'recommend.html' },
                            { label: 'About JewelWise', url: 'about.html' }
                        ],
                        followUpPrompts: ['How do I use Shop filters?']
                    })
                };
            }
            throw new Error('Unexpected fetch ' + url);
        });

        await doc.dispatchDocumentEvent('DOMContentLoaded');
        await flushAsync();

        const messages = doc.getElementById('jwChatMessages');
        const input = doc.getElementById('jwChatInput');
        const form = doc.getElementById('jwChatForm');

        assert.ok(messages.innerHTML.includes('Why is platinum costlier than silver?'), 'Knowledge starter chip must render');
        assert.ok(messages.innerHTML.includes('How do recommendations work?'), 'Help Centre starter chip must render');

        input.value = 'Why is platinum costlier than silver?';
        await form.dispatchEvent('submit');
        await flushAsync();

        assert.ok(messages.innerHTML.includes('Rarity, complex high-temperature extraction/refining'));
        assert.ok(!messages.innerHTML.includes('jw-chat-product-card'), 'Knowledge reply must not render unrelated product cards');

        input.value = 'How does JewelWise calculate recommendation scores?';
        await form.dispatchEvent('submit');
        await flushAsync();

        assert.strictEqual(calls.length, 2);
        assert.ok(messages.innerHTML.includes('Budget 30%, Category 25%, Material 20%'));
        assert.ok(messages.innerHTML.includes('href="about.html"'), 'about.html quick link must be preserved');
        assert.ok(messages.innerHTML.includes('href="recommend.html"'), 'recommend.html quick link must be preserved');
        pass('knowledge_and_help_centre_rendering');
    }

    // 6. Similar products rendering, deduplication, reference exclusion, badge formatting & history ID retention
    {
        const calls = [];
        let turn = 0;
        const { doc, win } = createChatHarness(async (url, opts) => {
            if (url.includes('/cart')) return { ok: true, status: 200, json: async () => ({ totalItemCount: 0 }) };
            if (url.endsWith('/api/chat')) {
                turn++;
                calls.push(JSON.parse(opts.body));
                if (turn === 1) {
                    // Simulate search reply where reply text omits NEC-001 ID token; widget must retain ID in assistant history
                    return {
                        ok: true,
                        status: 200,
                        json: async () => ({
                            reply: 'Here is our luminous collarbone medallion necklace in warm gold tone.',
                            mode: 'fallback',
                            aiPowered: false,
                            notice: 'Instant catalogue assistant active (structured guide — not generated by live Gemini AI).',
                            recommendedItems: [
                                {
                                    product: {
                                        id: 'NEC-001',
                                        name: 'Golden Halo Necklace',
                                        category: 'Necklaces',
                                        audience: 'Women',
                                        finish: 'Yellow Gold',
                                        imageUrl: '/assets/products/necklaces-01.jpg',
                                        price: 2499,
                                        materials: ['Gold']
                                    },
                                    matchScore: 100,
                                    matchTier: 'exact',
                                    tierLabel: 'Exact Match',
                                    materialIntegrityNote: '18K Gold-Plated Brass Alloy (Not Solid Gold)'
                                }
                            ],
                            suggestions: [],
                            quickLinks: [{ label: 'Browse Necklaces', url: 'shop.html?category=Necklaces' }],
                            followUpPrompts: ['Show similar necklaces']
                        })
                    };
                }
                // Turn 2 returns similar alternatives AND intentionally injects duplicate NEC-003 + reference NEC-001 to verify frontend defense-in-depth
                return {
                    ok: true,
                    status: 200,
                    json: async () => ({
                        reply: 'Here are similar necklaces to Golden Halo Necklace (NEC-001).',
                        mode: 'fallback',
                        aiPowered: false,
                        intent: 'SIMILAR_PRODUCTS',
                        referenceProductId: 'NEC-001',
                        recommendedItems: [
                            {
                                product: {
                                    id: 'NEC-001',
                                    name: 'Golden Halo Necklace',
                                    category: 'Necklaces',
                                    imageUrl: '/assets/products/necklaces-01.jpg',
                                    price: 2499
                                },
                                matchScore: 100,
                                matchTier: 'exact',
                                tierLabel: 'Exact Match'
                            },
                            {
                                product: {
                                    id: 'NEC-003',
                                    name: 'Golden Leaf Necklace',
                                    category: 'Necklaces',
                                    imageUrl: '/assets/products/necklaces-03.jpg',
                                    price: 2199
                                },
                                matchScore: null,
                                matchTier: 'similar',
                                tierLabel: 'Similar Alternative',
                                reason: 'Similar necklaces: Gold-plated Yellow Gold • ₹300 less than Golden Halo Necklace.',
                                materialIntegrityNote: '18K Gold-Plated Brass Alloy (Not Solid Gold)'
                            },
                            {
                                product: {
                                    id: 'NEC-003',
                                    name: 'Golden Leaf Necklace',
                                    category: 'Necklaces',
                                    imageUrl: '/assets/products/necklaces-03.jpg',
                                    price: 2199
                                },
                                matchScore: null,
                                matchTier: 'similar',
                                tierLabel: 'Similar Alternative'
                            },
                            {
                                product: {
                                    id: 'NEC-002',
                                    name: 'Golden Heart Necklace',
                                    category: 'Necklaces',
                                    imageUrl: '/assets/products/necklaces-02.jpg',
                                    price: 1899
                                },
                                matchScore: null,
                                matchTier: 'similar',
                                tierLabel: 'Similar Alternative',
                                reason: 'Similar necklaces: Gold-plated Yellow Gold • ₹600 less than Golden Halo Necklace.',
                                materialIntegrityNote: '18K Gold-Plated Brass Alloy (Not Solid Gold)'
                            },
                            {
                                product: {
                                    id: 'NEC-004',
                                    name: 'Antique Temple Necklace',
                                    category: 'Necklaces',
                                    imageUrl: '/assets/products/necklaces-04.jpg',
                                    price: 4999
                                },
                                matchScore: null,
                                matchTier: 'similar',
                                tierLabel: 'Similar Alternative',
                                materialIntegrityNote: '22K Antique Gold-Plated Alloy (Not Solid Gold)'
                            }
                        ],
                        suggestions: [],
                        quickLinks: [{ label: 'View All Necklaces', url: 'shop.html?category=Necklaces' }],
                        followUpPrompts: ['Compare NEC-001 vs NEC-003']
                    })
                };
            }
            throw new Error('Unexpected fetch ' + url);
        });

        // Enable Quick View modal + JewelWiseCatalogue.toProduct so Quick View renders on chat cards
        const modalStub = doc.createElement('div');
        modalStub.id = 'productDetailsModal';
        doc.body.appendChild(modalStub);
        win.JewelWiseCatalogue = {
            toProduct: (raw) => ({ ...raw, id: raw.id, categoryKey: String(raw.category || '').toLowerCase() }),
            resolveImageUrl: (u) => u,
            load: async () => []
        };

        await doc.dispatchDocumentEvent('DOMContentLoaded');
        await flushAsync();

        const messages = doc.getElementById('jwChatMessages');
        const input = doc.getElementById('jwChatInput');
        const form = doc.getElementById('jwChatForm');

        input.value = 'Show Golden Halo Necklace';
        await form.dispatchEvent('submit');
        await flushAsync();

        input.value = 'Show similar necklaces';
        await form.dispatchEvent('submit');
        await flushAsync();

        assert.strictEqual(calls.length, 2);
        assert.ok(
            calls[1].history.some(h => h.role === 'assistant' && h.content.includes('NEC-001')),
            'Assistant history must retain shown product ID NEC-001 even when reply omitted the ID'
        );

        const bubbles = messages.children;
        const similarBubbleHtml = bubbles[bubbles.length - 1].innerHTML;
        const renderedCardsCount = (similarBubbleHtml.match(/class="jw-chat-product-card"/g) || []).length;
        assert.strictEqual(renderedCardsCount, 3, 'Must deduplicate NEC-003 and exclude NEC-001, rendering 3 unique alternatives');
        assert.ok(!similarBubbleHtml.includes('shop.html?q=NEC-001'), 'Excluded reference NEC-001 card must never render in similar bubble');
        assert.ok(similarBubbleHtml.includes('NEC-003'), 'Similar card NEC-003 rendered');
        assert.ok(similarBubbleHtml.includes('NEC-002'), 'Similar card NEC-002 rendered');
        assert.ok(similarBubbleHtml.includes('NEC-004'), 'Similar card NEC-004 rendered');
        assert.ok(similarBubbleHtml.includes('Similar Alternative'), 'Similar Alternative badge must render');
        assert.ok(!similarBubbleHtml.includes('100% Exact Match'), 'Similar cards must never render 100% Exact Match');
        assert.ok(similarBubbleHtml.includes('href="shop.html?q=NEC-003"'), 'View in Shop link preserved');
        assert.ok(similarBubbleHtml.includes('data-chat-preview-id="NEC-003"'), 'Quick View button enabled for cached chat product');
        pass('similar_products_dedup_reference_exclusion_and_history');
    }

    console.log(`JewelWise AI Chatbot tests: ${passed} suites passed, 0 failed`);
})();
