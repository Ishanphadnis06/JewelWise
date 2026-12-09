/* Focused Stage 1 Shopping Cart tests verifying the exact backend CartResponse schema, DOM rendering, and checkout controls. */
const fs = require('fs');
const path = require('path');
const vm = require('vm');
const assert = require('assert');

(async () => {
    const frontendDir = path.resolve(__dirname, '..');
    const cartHtml = fs.readFileSync(path.join(frontendDir, 'cart.html'), 'utf8');
    const styleCss = fs.readFileSync(path.join(frontendDir, 'style.css'), 'utf8');
    const configJs = fs.readFileSync(path.join(frontendDir, 'config.js'), 'utf8');
    const catalogueApiJs = fs.readFileSync(path.join(frontendDir, 'catalogue-api.js'), 'utf8');
    const scriptJs = fs.readFileSync(path.join(frontendDir, 'script.js'), 'utf8');

    const requiredIds = [
        'cartCount', 'cartItems', 'cartSummary', 'cartFeedbackBanner',
        'cartUnavailableSection', 'freeDeliveryNotice', 'cartSummaryItemCount',
        'cartSubtotal', 'freeDeliveryThreshold', 'deliveryCharge', 'cartTotal',
        'proceedCheckoutBtn', 'continueShoppingBtn', 'clearCartBtn'
    ];

    for (const id of requiredIds) {
        assert.ok(cartHtml.includes(`id="${id}"`), `cart.html must include id="${id}"`);
    }
    assert.ok(cartHtml.includes('src="config.js"'), 'cart.html must load config.js before script.js');
    assert.ok(cartHtml.includes('src="catalogue-api.js"'), 'cart.html must load catalogue-api.js before script.js');
    assert.ok(!cartHtml.includes('Your cart is currently empty'), 'cart.html must not hardcode legacy empty-cart text');

    for (const cssRule of [
        '.primary-button[hidden]',
        '.cart-summary-actions .primary-button[hidden]',
        '#proceedCheckoutBtn[hidden]',
        '.cart-items-list',
        '.cart-item-row',
        '.cart-item-thumb',
        '.cart-qty-control',
        '.is-free-delivery'
    ]) {
        assert.ok(styleCss.includes(cssRule), `style.css must include ${cssRule}`);
    }

    function createMockElement(id, tagName = 'div') {
        const listeners = {};
        const attrs = {};
        const el = {
            id,
            tagName: tagName.toUpperCase(),
            hidden: false,
            disabled: false,
            textContent: '',
            _innerHTML: '',
            _className: '',
            style: {},
            classList: {
                add(c) {
                    const set = new Set(el._className.split(/\s+/).filter(Boolean));
                    set.add(c);
                    el._className = [...set].join(' ');
                },
                remove(c) {
                    const set = new Set(el._className.split(/\s+/).filter(Boolean));
                    set.delete(c);
                    el._className = [...set].join(' ');
                },
                toggle(c, force) {
                    const set = new Set(el._className.split(/\s+/).filter(Boolean));
                    const active = force !== undefined ? Boolean(force) : !set.has(c);
                    if (active) set.add(c);
                    else set.delete(c);
                    el._className = [...set].join(' ');
                    return active;
                },
                contains(c) {
                    return el._className.split(/\s+/).includes(c);
                }
            },
            get className() { return this._className; },
            set className(val) { this._className = String(val || ''); },
            get innerHTML() { return this._innerHTML; },
            set innerHTML(val) { this._innerHTML = String(val || ''); },
            setAttribute(k, v) { attrs[k] = String(v); },
            getAttribute(k) { return Object.prototype.hasOwnProperty.call(attrs, k) ? attrs[k] : null; },
            hasAttribute(k) { return Object.prototype.hasOwnProperty.call(attrs, k); },
            addEventListener(type, fn) {
                (listeners[type] = listeners[type] || []).push(fn);
            },
            dispatchEvent(type, ev = {}) {
                ev.preventDefault = ev.preventDefault || (() => { ev.defaultPrevented = true; });
                (listeners[type] || []).forEach(fn => fn.call(el, ev));
            },
            querySelectorAll(selector) {
                if (selector === '.cart-item-row') {
                    return [...this._innerHTML.matchAll(/data-product-id="([^"]+)"/g)].map(m => ({
                        getAttribute: (k) => (k === 'data-product-id' ? m[1] : null),
                        classList: { toggle() {} },
                        setAttribute() {},
                        querySelectorAll() { return []; }
                    }));
                }
                if (selector === '[data-cart-remove]') {
                    return [...this._innerHTML.matchAll(/data-cart-remove="([^"]+)"/g)].map(m => ({
                        disabled: false,
                        getAttribute: (k) => (k === 'data-cart-remove' ? m[1] : null)
                    }));
                }
                return [];
            },
            querySelector() { return null; },
            focus() {}
        };
        return el;
    }

    const elements = {};
    for (const id of requiredIds) {
        elements[id] = createMockElement(id, id === 'proceedCheckoutBtn' || id === 'continueShoppingBtn' ? 'a' : 'div');
    }
    elements.proceedCheckoutBtn.hidden = true;
    elements.proceedCheckoutBtn.className = 'primary-button is-disabled';
    elements.proceedCheckoutBtn.setAttribute('aria-disabled', 'true');
    elements.clearCartBtn.hidden = true;

    let domLoadedHandler = null;
    const storage = new Map();
    storage.set('jewelwise_cart_token', 'INVALID TOKEN '.repeat(6));

    // Exact Spring Boot GET /api/cart?token=... schema reported in Stage 1 verification
    let activeMockResponse = {
        cartToken: 'jw_seed_token',
        items: [
            {
                productId: 'RIN-001',
                productName: 'Shamsi Diamond Ring',
                category: 'Rings',
                imageUrl: '/assets/products/rings-01.jpg',
                unitPrice: 11740,
                quantity: 1,
                lineTotal: 11740,
                finish: 'Yellow Gold',
                available: true,
                currency: 'INR'
            },
            {
                productId: 'RIN-002',
                productName: 'Rosebud Ruby Ring',
                category: 'Rings',
                imageUrl: '/assets/products/rings-02.jpg',
                unitPrice: 28425,
                quantity: 1,
                lineTotal: 28425,
                finish: 'Rose Gold',
                available: true,
                currency: 'INR'
            }
        ],
        unavailableItems: [],
        totalItemCount: 2,
        subtotal: 40165,
        deliveryFee: 0,
        totalAmount: 40165,
        currency: 'INR'
    };

    const fetchCalls = [];
    let forceOffline = false;
    let forceNextError = null;
    let holdPutRelease = null;

    async function mockFetch(url, opts = {}) {
        const method = (opts.method || 'GET').toUpperCase();
        fetchCalls.push({ method, url });
        if (forceOffline) {
            throw new TypeError('Failed to fetch');
        }
        if (forceNextError) {
            const err = forceNextError;
            forceNextError = null;
            return {
                ok: false,
                status: err.status || 500,
                json: async () => ({ message: err.message })
            };
        }

        const parsed = new URL(url, 'http://localhost:5500');
        if (parsed.pathname === '/api/cart' && method === 'GET') {
            return {
                ok: true,
                status: 200,
                json: async () => ({
                    ...activeMockResponse,
                    cartToken: parsed.searchParams.get('token')
                })
            };
        }

        if (parsed.pathname.startsWith('/api/cart/items/') && method === 'PUT') {
            if (holdPutRelease) {
                await new Promise(resolve => { holdPutRelease = resolve; });
            }
            const pid = decodeURIComponent(parsed.pathname.split('/').pop());
            const body = JSON.parse(opts.body);
            if (body.quantity <= 0) {
                activeMockResponse.items = activeMockResponse.items.filter(i => i.productId !== pid);
            } else {
                const target = activeMockResponse.items.find(i => i.productId === pid);
                if (target) {
                    target.quantity = body.quantity;
                    target.lineTotal = target.unitPrice * target.quantity;
                }
            }
            const subtotal = activeMockResponse.items.reduce((s, i) => s + i.lineTotal, 0);
            const totalItemCount = activeMockResponse.items.reduce((s, i) => s + i.quantity, 0);
            const deliveryFee = activeMockResponse.items.length === 0 ? 0 : (subtotal >= 2000 ? 0 : 99);
            activeMockResponse = {
                ...activeMockResponse,
                cartToken: body.cartToken,
                subtotal,
                totalItemCount,
                deliveryFee,
                totalAmount: subtotal + deliveryFee
            };
            return { ok: true, status: 200, json: async () => ({ ...activeMockResponse }) };
        }

        if (parsed.pathname.startsWith('/api/cart/items/') && method === 'DELETE') {
            const pid = decodeURIComponent(parsed.pathname.split('/').pop());
            activeMockResponse.items = activeMockResponse.items.filter(i => i.productId !== pid);
            activeMockResponse.unavailableItems = activeMockResponse.unavailableItems.filter(i => i.productId !== pid);
            const subtotal = activeMockResponse.items.reduce((s, i) => s + i.lineTotal, 0);
            const totalItemCount = activeMockResponse.items.reduce((s, i) => s + i.quantity, 0);
            const deliveryFee = activeMockResponse.items.length === 0 ? 0 : (subtotal >= 2000 ? 0 : 99);
            activeMockResponse = {
                ...activeMockResponse,
                cartToken: parsed.searchParams.get('token'),
                subtotal,
                totalItemCount,
                deliveryFee,
                totalAmount: subtotal + deliveryFee
            };
            return { ok: true, status: 200, json: async () => ({ ...activeMockResponse }) };
        }

        if (parsed.pathname === '/api/cart' && method === 'DELETE') {
            activeMockResponse = {
                cartToken: parsed.searchParams.get('token'),
                items: [],
                unavailableItems: [],
                totalItemCount: 0,
                subtotal: 0,
                deliveryFee: 0,
                totalAmount: 0,
                currency: 'INR'
            };
            return { ok: true, status: 200, json: async () => ({ ...activeMockResponse }) };
        }

        return { ok: false, status: 404, json: async () => ({ message: 'Not found' }) };
    }

    const sandbox = {
        console,
        setTimeout,
        clearTimeout,
        URL,
        URLSearchParams,
        Set,
        Math,
        Number,
        String,
        Array,
        JSON,
        Date,
        encodeURIComponent,
        Intl,
        SAMPLE_PRODUCTS: [],
        fetch: mockFetch,
        localStorage: {
            getItem: (k) => (storage.has(k) ? storage.get(k) : null),
            setItem: (k, v) => storage.set(k, String(v))
        },
        location: {
            href: 'http://localhost:5500/cart.html',
            search: '',
            origin: 'http://localhost:5500',
            hostname: 'localhost',
            port: '5500',
            protocol: 'http:'
        },
        history: { length: 1, replaceState() {} },
        document: {
            referrer: '',
            body: { style: {} },
            getElementById: (id) => elements[id] || null,
            querySelector: () => null,
            querySelectorAll: (sel) => (sel === '#cartCount' ? [elements.cartCount] : []),
            addEventListener(type, fn) {
                if (type === 'DOMContentLoaded') domLoadedHandler = fn;
            }
        }
    };
    sandbox.window = sandbox;

    vm.runInNewContext(configJs, sandbox);
    vm.runInNewContext(catalogueApiJs, sandbox);
    vm.runInNewContext(scriptJs, sandbox);

    let passed = 0;
    function pass(label) {
        passed++;
        if (typeof label === 'string') {
            // Track test progress silently for clean summary output
        }
    }

    // 1. Verify two-item CartResponse (RIN-001 & RIN-002) renders completely
    await domLoadedHandler();
    await new Promise(r => setTimeout(r, 30));

    const sanitizedToken = storage.get('jewelwise_cart_token');
    assert.match(sanitizedToken, /^[A-Za-z0-9_-]{4,64}$/);
    pass('token validation');

    assert.strictEqual(fetchCalls.length, 1, 'Expected single initial GET /api/cart call');
    assert.ok(elements.cartItems.innerHTML.includes('Shamsi Diamond Ring'), 'First item name must render');
    assert.ok(elements.cartItems.innerHTML.includes('Rosebud Ruby Ring'), 'Second item name must render');
    assert.ok(elements.cartItems.innerHTML.includes('assets/products/rings-01.jpg'), 'First imageUrl must resolve without leading slash');
    assert.ok(elements.cartItems.innerHTML.includes('assets/products/rings-02.jpg'), 'Second imageUrl must resolve without leading slash');
    assert.ok(elements.cartItems.innerHTML.includes('Material / Finish: Yellow Gold'), 'Finish must render');
    assert.ok(elements.cartItems.innerHTML.includes('₹11,740'), 'Unit price & lineTotal for RIN-001 must render');
    assert.ok(elements.cartItems.innerHTML.includes('₹28,425'), 'Unit price & lineTotal for RIN-002 must render');
    assert.ok(!elements.cartItems.innerHTML.includes('Your JewelWise Cart is Empty'), 'Non-empty cart must not render empty message');
    pass('two valid cart items rendered');

    assert.strictEqual(elements.cartCount.textContent, '2', 'Navbar badge must show 2');
    assert.strictEqual(elements.cartSummaryItemCount.textContent, '2');
    assert.strictEqual(elements.cartSubtotal.textContent, '₹40,165');
    assert.strictEqual(elements.deliveryCharge.textContent, 'FREE');
    assert.strictEqual(elements.deliveryCharge.className, 'is-free-delivery');
    assert.strictEqual(elements.cartTotal.textContent, '₹40,165');
    assert.ok(elements.freeDeliveryNotice.className.includes('is-unlocked'));
    assert.strictEqual(elements.proceedCheckoutBtn.hidden, false, 'Checkout button must be visible for valid non-empty cart');
    assert.strictEqual(elements.proceedCheckoutBtn.getAttribute('aria-disabled'), 'false');
    assert.strictEqual(elements.clearCartBtn.hidden, false);
    pass('order summary and checkout visibility for valid 2-item cart');

    // 2. Test rapid double-click lock on active cart item (only 1 PUT in-flight)
    holdPutRelease = () => {};
    const incTarget = {
        closest: (sel) => sel === '[data-cart-inc]'
            ? { getAttribute: (a) => (a === 'data-cart-inc' ? 'RIN-001' : (a === 'data-next-qty' ? '2' : null)) }
            : null
    };
    elements.cartItems.dispatchEvent('click', { target: incTarget });
    elements.cartItems.dispatchEvent('click', { target: incTarget });
    await new Promise(r => setTimeout(r, 15));
    holdPutRelease();
    holdPutRelease = null;
    await new Promise(r => setTimeout(r, 20));
    assert.strictEqual(fetchCalls.filter(c => c.method === 'PUT').length, 1, 'Double click must only send 1 PUT');
    assert.strictEqual(elements.cartSubtotal.textContent, '₹51,905');
    assert.strictEqual(elements.cartCount.textContent, '3');
    pass('in-flight quantity update lock');

    // 3. Test below-threshold delivery calculation (remove RIN-002 and set RIN-001 to affordable ₹999 test price on server)
    activeMockResponse = {
        cartToken: sanitizedToken,
        items: [
            {
                productId: 'EAR-001',
                productName: 'Minimal Studs',
                category: 'Earrings',
                imageUrl: '/assets/products/earrings-01.jpg',
                unitPrice: 999,
                quantity: 1,
                lineTotal: 999,
                finish: 'Silver',
                available: true,
                currency: 'INR'
            }
        ],
        unavailableItems: [],
        totalItemCount: 1,
        subtotal: 999,
        deliveryFee: 99,
        totalAmount: 1098,
        currency: 'INR'
    };
    await elements.cartItems.dispatchEvent('click', {
        target: {
            closest: (sel) => sel === '[data-cart-remove]'
                ? { getAttribute: () => 'RIN-002' }
                : null
        }
    });
    await new Promise(r => setTimeout(r, 20));
    assert.strictEqual(elements.cartSubtotal.textContent, '₹999');
    assert.strictEqual(elements.deliveryCharge.textContent, '₹99');
    assert.strictEqual(elements.cartTotal.textContent, '₹1,098');
    assert.ok(elements.freeDeliveryNotice.textContent.includes('₹1,001'));
    pass('below-threshold delivery calculation');

    // 4. Verify SQL/Java exception sanitization on mutation failure
    forceNextError = { status: 500, message: 'java.sql.SQLException: Connection refused at org.springframework.jdbc' };
    await elements.cartItems.dispatchEvent('click', {
        target: {
            closest: (sel) => sel === '[data-cart-inc]'
                ? { getAttribute: (a) => (a === 'data-cart-inc' ? 'EAR-001' : (a === 'data-next-qty' ? '2' : null)) }
                : null
        }
    });
    await new Promise(r => setTimeout(r, 20));
    assert.ok(elements.cartFeedbackBanner.className.includes('is-error'));
    assert.ok(!elements.cartFeedbackBanner.textContent.includes('SQLException'));
    pass('friendly error sanitization');

    // 5. Verify unavailableItems AND item.available === false hide/disable checkout
    activeMockResponse = {
        cartToken: sanitizedToken,
        items: [
            {
                productId: 'RIN-001',
                productName: 'Shamsi Diamond Ring',
                category: 'Rings',
                imageUrl: '/assets/products/rings-01.jpg',
                unitPrice: 11740,
                quantity: 1,
                lineTotal: 11740,
                finish: 'Yellow Gold',
                available: true,
                currency: 'INR'
            },
            {
                productId: 'BAN-009',
                productName: 'Archived Band',
                category: 'Bands',
                imageUrl: '/assets/products/bands-01.jpg',
                unitPrice: 2500,
                quantity: 1,
                lineTotal: 2500,
                finish: 'Platinum',
                available: false,
                currency: 'INR'
            }
        ],
        unavailableItems: [],
        totalItemCount: 1,
        subtotal: 11740,
        deliveryFee: 0,
        totalAmount: 11740,
        currency: 'INR'
    };
    await elements.cartItems.dispatchEvent('click', {
        target: {
            closest: (sel) => sel === '[data-cart-inc]'
                ? { getAttribute: (a) => (a === 'data-cart-inc' ? 'EAR-001' : (a === 'data-next-qty' ? '2' : null)) }
                : null
        }
    });
    await new Promise(r => setTimeout(r, 20));
    assert.strictEqual(elements.cartUnavailableSection.hidden, false);
    assert.ok(elements.cartUnavailableSection.innerHTML.includes('Archived Band'));
    assert.strictEqual(elements.proceedCheckoutBtn.hidden, true, 'Checkout must stay hidden when any item is unavailable');
    assert.strictEqual(elements.proceedCheckoutBtn.getAttribute('aria-disabled'), 'true');
    pass('unavailable item checkout guard');

    // 6. Verify empty cart hides checkout and syncs cart badge to 0
    await elements.clearCartBtn.dispatchEvent('click');
    await new Promise(r => setTimeout(r, 20));
    assert.ok(elements.cartItems.innerHTML.includes('Your JewelWise Cart is Empty'));
    assert.strictEqual(elements.cartCount.textContent, '0');
    assert.strictEqual(elements.cartSubtotal.textContent, '₹0');
    assert.strictEqual(elements.deliveryCharge.textContent, '—');
    assert.strictEqual(elements.proceedCheckoutBtn.hidden, true);
    assert.strictEqual(elements.clearCartBtn.hidden, true);
    pass('empty cart state and checkout hidden');

    // 7. Verify backend offline view in a clean page boot is distinguished from empty cart
    forceOffline = true;
    const offlineSandbox = {
        ...sandbox,
        document: {
            ...sandbox.document,
            addEventListener(type, fn) {
                if (type === 'DOMContentLoaded') domLoadedHandler = fn;
            }
        }
    };
    offlineSandbox.window = offlineSandbox;
    vm.runInNewContext(configJs, offlineSandbox);
    vm.runInNewContext(catalogueApiJs, offlineSandbox);
    vm.runInNewContext(scriptJs, offlineSandbox);
    await domLoadedHandler();
    await new Promise(r => setTimeout(r, 25));
    assert.ok(elements.cartItems.innerHTML.includes('Cart Service Unavailable'));
    assert.ok(!elements.cartItems.innerHTML.includes('Your JewelWise Cart is Empty'));
    assert.strictEqual(elements.cartSubtotal.textContent, '—');
    assert.strictEqual(elements.proceedCheckoutBtn.hidden, true);
    pass('backend offline recovery distinction');

    console.log(`JewelWise Stage 1 Cart tests: ${passed} passed, 0 failed`);
})().catch(err => {
    console.error('Cart test failure:', err);
    process.exit(1);
});
