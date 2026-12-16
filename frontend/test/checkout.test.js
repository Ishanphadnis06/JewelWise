/* Focused Stage 2 Checkout, Customer Validation, Idempotency & Simulated Payment tests. */
const fs = require('fs');
const path = require('path');
const vm = require('vm');
const assert = require('assert');

(async () => {
    const frontendDir = path.resolve(__dirname, '..');
    const checkoutHtml = fs.readFileSync(path.join(frontendDir, 'checkout.html'), 'utf8');
    const styleCss = fs.readFileSync(path.join(frontendDir, 'style.css'), 'utf8');
    const configJs = fs.readFileSync(path.join(frontendDir, 'config.js'), 'utf8');
    const catalogueApiJs = fs.readFileSync(path.join(frontendDir, 'catalogue-api.js'), 'utf8');
    const scriptJs = fs.readFileSync(path.join(frontendDir, 'script.js'), 'utf8');

    const requiredIds = [
        'cartCount', 'checkoutStatusBanner', 'checkoutFormWrapper', 'checkoutForm',
        'customerName', 'mobile', 'email', 'address', 'city', 'state', 'pincode',
        'checkoutFormError', 'checkoutSubmitBtn', 'checkoutFreeDeliveryNotice',
        'checkoutSummary', 'checkoutSubtotal', 'checkoutDeliveryFee', 'checkoutTotal',
        'simulatedPaymentSection', 'simOrderId', 'simOrderStatus', 'simPayMethodLabel',
        'simPayTotal', 'simPayMethodBody', 'simPayOutcomeBanner',
        'simPaySuccessBtn', 'simPayFailBtn', 'simPayCancelBtn',
        'simPostCancelActions', 'simRetryBtn', 'simBackToCheckoutBtn'
    ];

    for (const id of requiredIds) {
        assert.ok(checkoutHtml.includes(`id="${id}"`), `checkout.html must include id="${id}"`);
    }
    for (const methodEnum of ['SIMULATED_UPI', 'SIMULATED_CARD', 'SIMULATED_NETBANKING', 'SIMULATED_COD']) {
        assert.ok(checkoutHtml.includes(`value="${methodEnum}"`), `checkout.html must include radio value ${methodEnum}`);
        assert.ok(checkoutHtml.includes(`data-sim-method="${methodEnum}"`), `checkout.html must include switcher ${methodEnum}`);
    }
    for (const rule of ['.checkout-layout[hidden]', '.sim-payment-section[hidden]', '.form-error-banner[hidden]', '.sim-method-box', '.checkout-summary-items']) {
        assert.ok(styleCss.includes(rule), `style.css must define ${rule}`);
    }

    function makeElement(id, tag = 'div') {
        const listeners = {};
        const attrs = {};
        const el = {
            id,
            tagName: tag.toUpperCase(),
            hidden: false,
            disabled: false,
            value: '',
            textContent: '',
            _innerHTML: '',
            _className: '',
            style: {},
            classList: {
                add(c) {
                    const s = new Set(el._className.split(/\s+/).filter(Boolean));
                    s.add(c);
                    el._className = [...s].join(' ');
                },
                remove(c) {
                    const s = new Set(el._className.split(/\s+/).filter(Boolean));
                    s.delete(c);
                    el._className = [...s].join(' ');
                },
                toggle(c, f) {
                    const s = new Set(el._className.split(/\s+/).filter(Boolean));
                    const on = f !== undefined ? Boolean(f) : !s.has(c);
                    if (on) s.add(c);
                    else s.delete(c);
                    el._className = [...s].join(' ');
                    return on;
                },
                contains(c) {
                    return el._className.split(/\s+/).includes(c);
                }
            },
            get className() { return this._className; },
            set className(v) { this._className = String(v || ''); },
            get innerHTML() { return this._innerHTML; },
            set innerHTML(v) { this._innerHTML = String(v || ''); },
            setAttribute(k, v) { attrs[k] = String(v); },
            getAttribute(k) { return Object.prototype.hasOwnProperty.call(attrs, k) ? attrs[k] : null; },
            hasAttribute(k) { return Object.prototype.hasOwnProperty.call(attrs, k); },
            addEventListener(type, fn) {
                (listeners[type] = listeners[type] || []).push(fn);
            },
            dispatchEvent(type, ev = {}) {
                ev.preventDefault = ev.preventDefault || (() => { ev.defaultPrevented = true; });
                return Promise.all((listeners[type] || []).map(fn => fn.call(el, ev)));
            },
            querySelector(sel) {
                if (sel === 'input[name="paymentMethod"]:checked') {
                    return selectedPaymentRadio;
                }
                return null;
            },
            querySelectorAll(sel) {
                if (sel === '[data-sim-method]') {
                    return simMethodButtons;
                }
                return [];
            },
            focus() {},
            scrollIntoView() {}
        };
        return el;
    }

    let selectedPaymentRadio = { value: 'SIMULATED_UPI' };
    const simMethodButtons = ['SIMULATED_UPI', 'SIMULATED_CARD', 'SIMULATED_NETBANKING', 'SIMULATED_COD'].map(m => {
        const b = makeElement('sim_' + m, 'button');
        b.setAttribute('data-sim-method', m);
        return b;
    });

    function createCheckoutTestContext(initialCart, options = {}) {
        const elements = {};
        for (const id of requiredIds) {
            elements[id] = makeElement(id, id === 'checkoutForm' ? 'form' : 'div');
        }
        elements.simulatedPaymentSection.hidden = true;
        elements.simPostCancelActions.hidden = true;
        elements.checkoutFormError.hidden = true;
        elements.checkoutSubmitBtn.disabled = true;

        const localMap = new Map([['jewelwise_cart_token', 'jw_checkout_test_token']]);
        const sessionMap = new Map();
        if (options.savedSession) {
            sessionMap.set('jewelwise_active_checkout_session', JSON.stringify(options.savedSession));
        }

        let cartState = JSON.parse(JSON.stringify(initialCart));
        const ordersById = new Map();
        const ordersByKey = new Map();
        if (options.seedOrders) {
            for (const ord of options.seedOrders) {
                ordersById.set(ord.orderId, ord);
                if (ord.idempotencyKey) ordersByKey.set(ord.idempotencyKey, ord);
            }
        }

        const apiLog = [];
        let holdCreateOrderRelease = null;
        let forceCartOffline = Boolean(options.forceCartOffline);
        let orderSeq = 1;

        async function mockFetch(url, opts = {}) {
            const method = (opts.method || 'GET').toUpperCase();
            const parsedBody = opts.body ? JSON.parse(opts.body) : null;
            apiLog.push({ method, url, body: parsedBody });
            const parsedUrl = new URL(url, 'http://localhost:5500');

            if (parsedUrl.pathname === '/api/cart' && method === 'GET') {
                if (forceCartOffline) throw new TypeError('Failed to fetch');
                return { ok: true, status: 200, json: async () => JSON.parse(JSON.stringify(cartState)) };
            }

            if (parsedUrl.pathname === '/api/orders' && method === 'POST') {
                if (holdCreateOrderRelease) {
                    await new Promise(resolve => { holdCreateOrderRelease = resolve; });
                }
                if (ordersByKey.has(parsedBody.idempotencyKey)) {
                    const existing = ordersByKey.get(parsedBody.idempotencyKey);
                    return { ok: true, status: 200, json: async () => ({ ...existing, idempotentReplay: true }) };
                }
                const orderId = `JW-20261205-TEST0${orderSeq++}`;
                const order = {
                    orderId,
                    idempotencyKey: parsedBody.idempotencyKey,
                    customerName: parsedBody.customerName,
                    email: parsedBody.email,
                    phone: parsedBody.phone,
                    deliveryAddress: parsedBody.deliveryAddress,
                    city: parsedBody.city,
                    state: parsedBody.state,
                    pincode: parsedBody.pincode,
                    subtotal: cartState.subtotal,
                    deliveryFee: cartState.deliveryFee,
                    totalAmount: cartState.totalAmount,
                    currency: 'INR',
                    orderStatus: 'PENDING_PAYMENT',
                    paymentMethod: parsedBody.paymentMethod,
                    paymentStatus: 'PENDING',
                    paymentReference: null,
                    paymentNote: 'Awaiting simulated payment confirmation.',
                    simulatedDemo: true,
                    idempotentReplay: false,
                    createdAt: '2026-12-05T10:30:00Z',
                    items: cartState.items.map(i => ({
                        productId: i.productId,
                        productName: i.productName,
                        unitPrice: i.unitPrice,
                        quantity: i.quantity,
                        lineTotal: i.lineTotal,
                        imageUrl: i.imageUrl
                    })),
                    paymentHistory: []
                };
                ordersById.set(orderId, order);
                ordersByKey.set(parsedBody.idempotencyKey, order);
                return { ok: true, status: 201, json: async () => JSON.parse(JSON.stringify(order)) };
            }

            if (parsedUrl.pathname.startsWith('/api/orders/') && parsedUrl.pathname.endsWith('/payment') && method === 'POST') {
                const orderId = decodeURIComponent(parsedUrl.pathname.split('/')[3]);
                const order = ordersById.get(orderId);
                if (!order) return { ok: false, status: 404, json: async () => ({ message: 'Order not found' }) };
                const outcome = parsedBody.outcome;
                const payMethod = parsedBody.paymentMethod || order.paymentMethod;
                if (outcome === 'SUCCESS') {
                    order.orderStatus = 'CONFIRMED';
                    order.paymentStatus = 'SUCCESS';
                    order.paymentMethod = payMethod;
                    order.paymentReference = 'SIM-TEST1234';
                    order.paymentNote = 'Simulated payment succeeded.';
                    // Server clears cart ONLY after SUCCESS
                    cartState = {
                        cartToken: 'jw_checkout_test_token',
                        items: [],
                        unavailableItems: [],
                        totalItemCount: 0,
                        subtotal: 0,
                        deliveryFee: 0,
                        totalAmount: 0,
                        currency: 'INR'
                    };
                } else if (outcome === 'FAILED') {
                    order.orderStatus = 'PAYMENT_FAILED';
                    order.paymentStatus = 'FAILED';
                    order.paymentMethod = payMethod;
                    order.paymentReference = 'SIM-FAIL1234';
                    order.paymentNote = 'Simulated payment declined. Your cart remains preserved so you can retry.';
                } else if (outcome === 'CANCELLED') {
                    order.orderStatus = 'CANCELLED';
                    order.paymentStatus = 'CANCELLED';
                    order.paymentMethod = payMethod;
                    order.paymentReference = 'SIM-CANC1234';
                    order.paymentNote = 'Simulated payment was cancelled by the user. Cart remains preserved.';
                }
                return { ok: true, status: 200, json: async () => JSON.parse(JSON.stringify(order)) };
            }

            if (parsedUrl.pathname.startsWith('/api/orders/') && method === 'GET') {
                const orderId = decodeURIComponent(parsedUrl.pathname.split('/').pop());
                const order = ordersById.get(orderId);
                if (!order) return { ok: false, status: 404, json: async () => ({ message: 'Not found' }) };
                return { ok: true, status: 200, json: async () => JSON.parse(JSON.stringify(order)) };
            }

            return { ok: false, status: 404, json: async () => ({ message: 'Not found' }) };
        }

        let domLoaded = null;
        const locationObj = {
            href: 'http://localhost:5500/checkout.html',
            search: '',
            origin: 'http://localhost:5500',
            hostname: 'localhost',
            port: '5500',
            protocol: 'http:'
        };

        const sandbox = {
            console, setTimeout, clearTimeout, URL, URLSearchParams, Set, Math, Number, String, Array, JSON, Date, encodeURIComponent, Intl,
            crypto: { randomUUID: () => '11111111-2222-4333-8444-555555555555' },
            SAMPLE_PRODUCTS: [],
            fetch: mockFetch,
            localStorage: {
                getItem: (k) => (localMap.has(k) ? localMap.get(k) : null),
                setItem: (k, v) => localMap.set(k, String(v))
            },
            sessionStorage: {
                getItem: (k) => (sessionMap.has(k) ? sessionMap.get(k) : null),
                setItem: (k, v) => sessionMap.set(k, String(v)),
                removeItem: (k) => sessionMap.delete(k)
            },
            location: locationObj,
            history: { length: 1, replaceState() {} },
            document: {
                referrer: '',
                body: { style: {} },
                getElementById: (id) => elements[id] || null,
                querySelector: () => null,
                querySelectorAll: (sel) => (sel === '#cartCount' ? [elements.cartCount] : []),
                addEventListener(type, fn) { if (type === 'DOMContentLoaded') domLoaded = fn; }
            }
        };
        sandbox.window = sandbox;

        vm.runInNewContext(configJs, sandbox);
        vm.runInNewContext(catalogueApiJs, sandbox);
        vm.runInNewContext(scriptJs, sandbox);

        return {
            elements,
            apiLog,
            locationObj,
            sessionMap,
            setHoldCreateOrder: (fn) => { holdCreateOrderRelease = fn; },
            releaseCreateOrder: () => { if (holdCreateOrderRelease) { const r = holdCreateOrderRelease; holdCreateOrderRelease = null; r(); } },
            boot: async () => {
                await domLoaded();
                await new Promise(r => setTimeout(r, 25));
            },
            getCartState: () => cartState
        };
    }

    const twoItemCart = {
        cartToken: 'jw_checkout_test_token',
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

    let passed = 0;

    // 1. Empty cart blocks checkout cleanly and shows link to cart
    {
        const ctx = createCheckoutTestContext({
            cartToken: 'jw_checkout_test_token',
            items: [],
            unavailableItems: [],
            totalItemCount: 0,
            subtotal: 0,
            deliveryFee: 0,
            totalAmount: 0,
            currency: 'INR'
        });
        await ctx.boot();
        assert.strictEqual(ctx.elements.checkoutSubmitBtn.disabled, true);
        assert.ok(ctx.elements.checkoutSummary.innerHTML.includes('Return to Cart'));
        assert.strictEqual(ctx.elements.cartCount.textContent, '0');
        passed++;
    }

    // 2. Customer form validation checks (all 7 required fields including State)
    {
        const ctx = createCheckoutTestContext(twoItemCart);
        await ctx.boot();
        assert.strictEqual(ctx.elements.checkoutSubmitBtn.disabled, false);
        assert.strictEqual(ctx.elements.checkoutSubtotal.textContent, '₹40,165');
        assert.strictEqual(ctx.elements.checkoutDeliveryFee.textContent, 'FREE');
        assert.strictEqual(ctx.elements.checkoutTotal.textContent, '₹40,165');
        assert.ok(ctx.elements.checkoutSummary.innerHTML.includes('Shamsi Diamond Ring'));
        assert.ok(ctx.elements.checkoutSummary.innerHTML.includes('Rosebud Ruby Ring'));

        // Missing name
        await ctx.elements.checkoutForm.dispatchEvent('submit');
        assert.strictEqual(ctx.elements.checkoutFormError.hidden, false);
        assert.ok(ctx.elements.customerName.classList.contains('is-invalid'));

        // Invalid mobile (<10 digits)
        ctx.elements.customerName.value = 'Aarav Sharma';
        ctx.elements.mobile.value = '98765';
        await ctx.elements.checkoutForm.dispatchEvent('submit');
        assert.ok(ctx.elements.mobile.classList.contains('is-invalid'));

        // Invalid email
        ctx.elements.mobile.value = '9876543210';
        ctx.elements.email.value = 'not-an-email';
        await ctx.elements.checkoutForm.dispatchEvent('submit');
        assert.ok(ctx.elements.email.classList.contains('is-invalid'));

        // Short address
        ctx.elements.email.value = 'aarav@example.com';
        ctx.elements.address.value = '12';
        await ctx.elements.checkoutForm.dispatchEvent('submit');
        assert.ok(ctx.elements.address.classList.contains('is-invalid'));

        // Empty city
        ctx.elements.address.value = '42 MG Road, Indiranagar';
        ctx.elements.city.value = '';
        await ctx.elements.checkoutForm.dispatchEvent('submit');
        assert.ok(ctx.elements.city.classList.contains('is-invalid'));

        // Empty mandatory State
        ctx.elements.city.value = 'Bengaluru';
        ctx.elements.state.value = '';
        await ctx.elements.checkoutForm.dispatchEvent('submit');
        assert.ok(ctx.elements.state.classList.contains('is-invalid'));

        // Invalid 6-digit pincode
        ctx.elements.state.value = 'Karnataka';
        ctx.elements.pincode.value = '5600';
        await ctx.elements.checkoutForm.dispatchEvent('submit');
        assert.ok(ctx.elements.pincode.classList.contains('is-invalid'));
        assert.strictEqual(ctx.apiLog.filter(c => c.method === 'POST').length, 0, 'Validation failures must not call POST /api/orders');
        passed++;
    }

    // 3. Duplicate submit prevention, idempotency reuse across Edit->Back without changes, FAILED & CANCELLED preserve cart, SUCCESS confirms & redirects
    {
        const ctx = createCheckoutTestContext(twoItemCart);
        await ctx.boot();

        ctx.elements.customerName.value = 'Aarav Sharma';
        ctx.elements.mobile.value = '9876543210';
        ctx.elements.email.value = 'aarav@example.com';
        ctx.elements.address.value = '42 MG Road, Indiranagar';
        ctx.elements.city.value = 'Bengaluru';
        ctx.elements.state.value = 'Karnataka';
        ctx.elements.pincode.value = '560038';
        selectedPaymentRadio = { value: 'SIMULATED_CARD' };

        ctx.setHoldCreateOrder(() => {});
        const p1 = ctx.elements.checkoutForm.dispatchEvent('submit');
        const p2 = ctx.elements.checkoutForm.dispatchEvent('submit');
        await new Promise(r => setTimeout(r, 15));
        ctx.releaseCreateOrder();
        await Promise.all([p1, p2]);
        await new Promise(r => setTimeout(r, 20));

        const createCalls = ctx.apiLog.filter(c => c.url.endsWith('/api/orders') && c.method === 'POST');
        assert.strictEqual(createCalls.length, 1, 'Double click must submit only 1 POST /api/orders');
        const reqBody = createCalls[0].body;
        assert.strictEqual(reqBody.paymentMethod, 'SIMULATED_CARD');
        assert.strictEqual(reqBody.state, 'Karnataka');
        assert.strictEqual(reqBody.subtotal, undefined, 'Frontend must never submit totals');
        assert.ok(reqBody.idempotencyKey && reqBody.idempotencyKey.length <= 64);

        // Simulated payment screen shown
        assert.strictEqual(ctx.elements.checkoutFormWrapper.hidden, true);
        assert.strictEqual(ctx.elements.simulatedPaymentSection.hidden, false);
        assert.strictEqual(ctx.elements.simOrderStatus.textContent, 'PENDING_PAYMENT');
        assert.strictEqual(ctx.elements.simPayTotal.textContent, '₹40,165');

        // Simulate FAILED payment -> cart must remain intact!
        await ctx.elements.simPayFailBtn.dispatchEvent('click');
        await new Promise(r => setTimeout(r, 20));
        assert.strictEqual(ctx.elements.simOrderStatus.textContent, 'PAYMENT_FAILED');
        assert.strictEqual(ctx.elements.simPostCancelActions.hidden, false);
        assert.strictEqual(ctx.getCartState().items.length, 2, 'Failed payment must retain backend cart');
        assert.strictEqual(ctx.elements.cartCount.textContent, '2');

        // Switch to COD & simulate CANCELLED -> cart still intact!
        await simMethodButtons[3].dispatchEvent('click');
        assert.strictEqual(ctx.elements.simPayMethodLabel.textContent, 'Cash on Delivery (Simulated)');
        await ctx.elements.simPayCancelBtn.dispatchEvent('click');
        await new Promise(r => setTimeout(r, 20));
        assert.strictEqual(ctx.elements.simOrderStatus.textContent, 'CANCELLED');
        assert.strictEqual(ctx.getCartState().items.length, 2, 'Cancelled payment must retain backend cart');

        // Return to form and submit unchanged -> idempotency key is reused (replays existing order)
        await ctx.elements.simBackToCheckoutBtn.dispatchEvent('click');
        await new Promise(r => setTimeout(r, 20));
        assert.strictEqual(ctx.elements.checkoutFormWrapper.hidden, false);
        await ctx.elements.checkoutForm.dispatchEvent('submit');
        await new Promise(r => setTimeout(r, 25));
        const createCallsAfterBack = ctx.apiLog.filter(c => c.url.endsWith('/api/orders') && c.method === 'POST');
        assert.strictEqual(createCallsAfterBack.length, 2);
        assert.strictEqual(createCallsAfterBack[1].body.idempotencyKey, reqBody.idempotencyKey, 'Unchanged retry must reuse same idempotencyKey');

        // Simulate SUCCESS -> cart cleared by backend, session cleared, redirect to success.html
        await ctx.elements.simPaySuccessBtn.dispatchEvent('click');
        await new Promise(r => setTimeout(r, 25));
        assert.strictEqual(ctx.getCartState().items.length, 0);
        assert.strictEqual(ctx.elements.cartCount.textContent, '0');
        assert.ok(ctx.locationObj.href.startsWith('success.html?orderId=JW-20261205-TEST01'));
        assert.strictEqual(ctx.sessionMap.has('jewelwise_active_checkout_session'), false);
        passed++;
    }

    // 4. Refresh recovery resumes PENDING_PAYMENT order without duplicating order
    {
        const ctx = createCheckoutTestContext(twoItemCart, {
            savedSession: {
                idempotencyKey: 'jw-ord-existing',
                attemptSignature: 'sig',
                cartItemsSignature: 'RIN-001:1|RIN-002:1',
                orderId: 'JW-20261205-RESUME'
            },
            seedOrders: [{
                orderId: 'JW-20261205-RESUME',
                idempotencyKey: 'jw-ord-existing',
                customerName: 'Aarav Sharma',
                totalAmount: 40165,
                orderStatus: 'PENDING_PAYMENT',
                paymentMethod: 'SIMULATED_NETBANKING',
                paymentStatus: 'PENDING'
            }]
        });
        await ctx.boot();
        assert.strictEqual(ctx.elements.checkoutFormWrapper.hidden, true);
        assert.strictEqual(ctx.elements.simulatedPaymentSection.hidden, false);
        assert.strictEqual(ctx.elements.simOrderId.textContent, 'JW-20261205-RESUME');
        assert.strictEqual(ctx.elements.simPayMethodLabel.textContent, 'Net Banking (Simulated)');
        passed++;
    }

    // 5. Backend offline handling shows '—' instead of '₹0' and Retry button
    {
        const ctx = createCheckoutTestContext(twoItemCart, { forceCartOffline: true });
        await ctx.boot();
        assert.strictEqual(ctx.elements.checkoutSubmitBtn.disabled, true);
        assert.strictEqual(ctx.elements.checkoutSubtotal.textContent, '—');
        assert.ok(ctx.elements.checkoutSummary.innerHTML.includes('checkoutRetryLoadBtn'));
        assert.ok(ctx.elements.checkoutSummary.innerHTML.includes('Return to Cart'));
        passed++;
    }

    console.log(`JewelWise Stage 2 Checkout tests: ${passed} passed, 0 failed`);
})().catch(err => {
    console.error('Checkout test failure:', err);
    process.exit(1);
});
