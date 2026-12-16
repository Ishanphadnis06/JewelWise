/* JewelWise Accounts, Admin Portal, Inventory Stock & Image Resolution Tests */
const fs = require('fs');
const path = require('path');
const vm = require('vm');
const assert = require('assert');

(async () => {
    const frontendDir = path.resolve(__dirname, '..');
    const styleCss = fs.readFileSync(path.join(frontendDir, 'style.css'), 'utf8');
    const accountHtml = fs.readFileSync(path.join(frontendDir, 'account.html'), 'utf8');
    const adminHtml = fs.readFileSync(path.join(frontendDir, 'admin.html'), 'utf8');
    const configJs = fs.readFileSync(path.join(frontendDir, 'config.js'), 'utf8');
    const catalogueApiJs = fs.readFileSync(path.join(frontendDir, 'catalogue-api.js'), 'utf8');
    const scriptJs = fs.readFileSync(path.join(frontendDir, 'script.js'), 'utf8');
    const accountJs = fs.readFileSync(path.join(frontendDir, 'account.js'), 'utf8');
    const adminJs = fs.readFileSync(path.join(frontendDir, 'admin.js'), 'utf8');

    let passed = 0;
    function check(cond, msg) {
        assert.ok(cond, msg);
        passed++;
    }

    // 1. Validate account.html and admin.html structure & zero inline styles
    for (const [name, html] of [['account.html', accountHtml], ['admin.html', adminHtml]]) {
        check(/<!DOCTYPE html>/i.test(html), `${name} must declare DOCTYPE`);
        check(/<html lang="en">/i.test(html), `${name} must declare lang="en"`);
        check(/class="skip-link"/.test(html) && /href="#mainContent"/.test(html), `${name} must include skip-link`);
        check(/<main[^>]*id="mainContent"[^>]*tabindex="-1"/i.test(html), `${name} must include #mainContent`);
        check(/<header class="navbar">/i.test(html) && /id="cartCount"/i.test(html), `${name} must include navbar + #cartCount`);
        check(!/\sstyle="/i.test(html), `${name} must not contain inline style= attributes`);
        const ids = [...html.matchAll(/\bid="([^"]+)"/g)].map(m => m[1]);
        check(ids.length === new Set(ids).size, `${name} element IDs must be unique`);
    }

    // Check style.css brace balance & new classes
    const openBraces = (styleCss.match(/\{/g) || []).length;
    const closeBraces = (styleCss.match(/\}/g) || []).length;
    check(openBraces === closeBraces && openBraces > 500, `style.css braces must balance (${openBraces} === ${closeBraces})`);
    for (const selector of ['.nav-account-link', '.nav-notif-badge', '.stock-badge.is-out', '.account-order-card', '.admin-kpi-grid', '.admin-table']) {
        check(styleCss.includes(selector), `style.css must include ${selector}`);
    }

    // 2. Test catalogue-api.js stockQuantity mapping & /api/products/images resolution
    {
        const ctx = vm.createContext({
            window: { JEWELWISE_API_BASE: 'http://localhost:8080/api', location: { hostname: 'localhost', search: '' } },
            URLSearchParams,
            Intl,
            console,
            SAMPLE_PRODUCTS: []
        });
        ctx.window.window = ctx.window;
        vm.runInContext(configJs, ctx);
        vm.runInContext(catalogueApiJs, ctx);

        const api = ctx.window.JewelWiseCatalogue;
        check(api.resolveImageUrl('/assets/products/rings-01.jpg') === 'assets/products/rings-01.jpg', 'Resolves bundled relative asset path');
        check(
            api.resolveImageUrl('/api/products/images/abc-123.jpg') === 'http://localhost:8080/api/products/images/abc-123.jpg',
            'Prefixes API origin onto backend-uploaded product images'
        );

        const mappedInStock = api.toProduct({
            id: 'RIN-001',
            name: 'Test Ring',
            category: 'Rings',
            materials: ['Gold'],
            outfits: ['Ethnic Wear'],
            types: ['Traditional/Festive'],
            price: 10000,
            stockQuantity: 4,
            available: true
        });
        check(mappedInStock.stockQuantity === 4 && mappedInStock.inStock === true, 'Maps stockQuantity=4 and inStock=true');

        const mappedOutStock = api.toProduct({
            id: 'RIN-099',
            name: 'Sold Out Ring',
            category: 'Rings',
            materials: ['Silver'],
            price: 1200,
            stockQuantity: 0,
            available: true
        });
        check(mappedOutStock.stockQuantity === 0 && mappedOutStock.inStock === false, 'Maps stockQuantity=0 as inStock=false');
    }

    // 3. Test account.js unauthenticated/authenticated workspace flow in VM
    {
        const docListeners = {};
        const byId = {};
        function mkNode(id, tag = 'div') {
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
                className: '',
                classList: {
                    contains(c) {
                        return el.className.split(/\s+/).includes(c);
                    },
                    toggle(c, on) {
                        const s = new Set(el.className.split(/\s+/).filter(Boolean));
                        if (on) s.add(c); else s.delete(c);
                        el.className = [...s].join(' ');
                    }
                },
                get innerHTML() { return this._innerHTML; },
                set innerHTML(v) { this._innerHTML = String(v || ''); },
                setAttribute(k, v) { attrs[k] = String(v); },
                getAttribute(k) { return attrs[k] || null; },
                addEventListener(t, fn) { (listeners[t] = listeners[t] || []).push(fn); },
                dispatchEvent(t, ev = {}) {
                    ev.preventDefault = ev.preventDefault || (() => {});
                    return Promise.all((listeners[t] || []).map(fn => fn.call(el, ev)));
                },
                closest() { return null; },
                reset() {}
            };
            byId[id] = el;
            return el;
        }

        [
            'accountGlobalBanner', 'accountAuthSection', 'accountWorkspace', 'authTabSignIn', 'authTabRegister',
            'accountLoginForm', 'accountRegisterForm', 'loginEmail', 'loginPassword', 'loginErrorBanner', 'loginSubmitBtn',
            'registerErrorBanner', 'accountWelcomeHeading', 'accountUserEmail', 'accountRoleBadge', 'accountAdminPortalBtn',
            'accountLogoutBtn', 'myOrdersList', 'myOrderDetailCard', 'detailOrderTitle', 'myOrderDetailBody',
            'closeOrderDetailBtn', 'refreshMyOrdersBtn', 'myNotificationsList', 'accNotifTabCount',
            'notifFilterUnreadBtn', 'markAllNotifsReadBtn', 'accountProfileForm', 'profileStatusBanner',
            'accountPasswordForm', 'passwordStatusBanner', 'navAccountLink', 'navNotifBadge'
        ].forEach(id => mkNode(id));

        byId.accountWorkspace.hidden = true;
        byId.accountAuthSection.hidden = true;

        const apiCalls = [];
        let signedInUser = null;

        async function mockFetch(url, opts = {}) {
            apiCalls.push({ url, opts });
            if (url.endsWith('/api/auth/me')) {
                return {
                    ok: true,
                    status: 200,
                    json: async () => signedInUser ? { authenticated: true, user: signedInUser } : { authenticated: false, user: null }
                };
            }
            if (url.endsWith('/api/auth/login')) {
                signedInUser = { userId: 1, fullName: 'Ananya Rao', email: 'ananya@example.com', phone: '9876543210', role: 'CUSTOMER' };
                return { ok: true, status: 200, json: async () => ({ authenticated: true, user: signedInUser }) };
            }
            if (url.endsWith('/api/account/profile')) {
                return { ok: true, status: 200, json: async () => signedInUser };
            }
            if (url.endsWith('/api/orders/my')) {
                return {
                    ok: true,
                    status: 200,
                    json: async () => ([{
                        orderId: 'JW-20261215-TEST01',
                        createdAt: '2026-12-15T10:00:00Z',
                        orderStatus: 'SHIPPED',
                        paymentStatus: 'SUCCESS',
                        totalAmount: 2500,
                        trackingNote: 'In transit <script>xss</script>',
                        items: [{ productName: 'Silver Leaf Studs', quantity: 1 }]
                    }])
                };
            }
            if (url.endsWith('/api/notifications')) {
                return {
                    ok: true,
                    status: 200,
                    json: async () => ({
                        unreadCount: 1,
                        notifications: [{
                            id: 7,
                            type: 'ORDER_STATUS',
                            title: 'Order Shipped',
                            message: 'Dispatched via courier.',
                            referenceOrderId: 'JW-20261215-TEST01',
                            read: false,
                            createdAt: '2026-12-15T10:05:00Z'
                        }]
                    })
                };
            }
            if (url.endsWith('/api/notifications/unread-count')) {
                return { ok: true, status: 200, json: async () => ({ unreadCount: 1 }) };
            }
            return { ok: true, status: 200, json: async () => ({}) };
        }

        const win = {
            JEWELWISE_API_BASE: 'http://localhost:8080/api',
            location: { hostname: 'localhost', search: '', origin: 'http://localhost:5500' },
            history: { length: 1 },
            localStorage: { getItem: () => null, setItem: () => {} },
            sessionStorage: { getItem: () => null, setItem: () => {}, removeItem: () => {} },
            fetch: mockFetch,
            URLSearchParams,
            Intl,
            console,
            setTimeout,
            clearTimeout
        };
        win.window = win;
        const doc = {
            referrer: '',
            body: null,
            getElementById: (id) => byId[id] || null,
            querySelector: () => null,
            querySelectorAll: () => [],
            addEventListener: (t, fn) => { (docListeners[t] = docListeners[t] || []).push(fn); }
        };

        const ctx = vm.createContext({
            window: win, document: doc, SAMPLE_PRODUCTS: [], fetch: mockFetch,
            URLSearchParams, Intl, console, setTimeout, clearTimeout, FormData: class {}
        });
        vm.runInContext(configJs, ctx);
        vm.runInContext(catalogueApiJs, ctx);
        vm.runInContext(scriptJs, ctx);
        vm.runInContext(accountJs, ctx);

        for (const fn of (docListeners.DOMContentLoaded || [])) {
            await fn();
        }
        await new Promise(r => setTimeout(r, 30));

        check(byId.accountAuthSection.hidden === false && byId.accountWorkspace.hidden === true, 'Shows login card when unauthenticated');

        byId.loginEmail.value = 'ananya@example.com';
        byId.loginPassword.value = 'StrongPassword#1';
        await byId.accountLoginForm.dispatchEvent('submit');
        await new Promise(r => setTimeout(r, 30));

        check(byId.accountAuthSection.hidden === true && byId.accountWorkspace.hidden === false, 'Switches to workspace upon login');
        check(byId.accountWelcomeHeading.textContent.includes('Ananya Rao'), 'Displays authenticated customer name');
        check(byId.myOrdersList.innerHTML.includes('JW-20261215-TEST01'), 'Renders customer order history');
        check(!byId.myOrdersList.innerHTML.includes('<script>xss</script>'), 'Escapes XSS in tracking notes');
        check(byId.myNotificationsList.innerHTML.includes('Order Shipped'), 'Renders persistent notification inbox');

        const loginCall = apiCalls.find(c => c.url.endsWith('/api/auth/login'));
        check(loginCall && loginCall.opts.credentials === 'include' && loginCall.opts.headers['X-Requested-With'] === 'XMLHttpRequest',
            'Login uses credentials:include and X-Requested-With');
    }

    // 4. Test admin.js bootstrap gate vs authenticated admin workspace
    {
        check(adminJs.includes('/auth/bootstrap-status'), 'admin.js checks first-run bootstrap status');
        check(adminJs.includes('/admin/products/upload-image'), 'admin.js wires multipart product image upload');
        check(adminJs.includes('/admin/orders/') && adminJs.includes('/status'), 'admin.js wires order status transition endpoint');
        check(adminJs.includes('/admin/customers/'), 'admin.js wires customer status management endpoint');
    }

    console.log(`Accounts & Admin frontend checks passed: ${passed} assertions.`);
})().catch(err => {
    console.error('Account/Admin frontend test failure:', err);
    process.exit(1);
});
