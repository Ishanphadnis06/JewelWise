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
    for (const selector of [
        '[hidden]', '.account-auth-shell[hidden]', '.account-order-detail-card[hidden]',
        '.nav-account-link', '.nav-notif-badge', '.stock-badge.is-out',
        '.account-order-card', '.account-form-row-2', '.account-profile-card', '.account-password-card',
        '.admin-kpi-grid', '.admin-table'
    ]) {
        check(styleCss.includes(selector), `style.css must include ${selector}`);
    }
    check(/<div id="myOrderDetailCard" class="account-order-detail-card" hidden>/i.test(accountHtml), 'account.html #myOrderDetailCard must start hidden');
    for (const fieldId of ['profFullName', 'profPhone', 'profAddress', 'profCity', 'profState', 'profPincode', 'profMaterial', 'profCategory', 'profOutfit', 'profType', 'profBudget', 'saveProfileBtn', 'currentPasswordInput', 'newPasswordInput', 'changePasswordBtn']) {
        check(accountHtml.includes(`id="${fieldId}"`), `account.html must include #${fieldId}`);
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
        check(
            api.resolveImageUrl('http://127.0.0.1:8080/api/products/images/abc-123.jpg') === 'http://localhost:8080/api/products/images/abc-123.jpg',
            'Normalizes uploaded image origin across 127.0.0.1 and localhost'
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

    // 3. Test account.js unauthenticated/authenticated workspace flow, auth exclusivity & order detail drawer in VM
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
                querySelectorAll() { return []; },
                closest() { return null; },
                reset() { el.value = ''; }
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
        let slowFirstOrderDetail = false;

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
            if (url.endsWith('/api/auth/logout')) {
                signedInUser = null;
                return { ok: true, status: 200, json: async () => ({ authenticated: false }) };
            }
            if (url.endsWith('/api/account/profile')) {
                return { ok: true, status: 200, json: async () => signedInUser };
            }
            if (url.endsWith('/api/orders/my')) {
                return {
                    ok: true,
                    status: 200,
                    json: async () => ([
                        {
                            orderId: 'JW-20261215-TEST01',
                            createdAt: '2026-12-15T10:00:00Z',
                            orderStatus: 'SHIPPED',
                            paymentStatus: 'SUCCESS',
                            totalAmount: 2500,
                            trackingNote: 'In transit <script>xss</script>',
                            items: [{ productId: 'EAR-001', productName: 'Silver Leaf Studs', quantity: 1 }]
                        },
                        {
                            orderId: 'JW-20261216-TEST02',
                            createdAt: '2026-12-16T12:00:00Z',
                            orderStatus: 'CONFIRMED',
                            paymentStatus: 'SUCCESS',
                            totalAmount: 11740,
                            items: [{ productId: 'RIN-001', productName: 'Shamsi Diamond Ring', quantity: 1 }]
                        }
                    ])
                };
            }
            if (url.endsWith('/api/orders/my/JW-20261215-TEST01')) {
                if (slowFirstOrderDetail) {
                    await new Promise(r => setTimeout(r, 45));
                }
                return {
                    ok: true,
                    status: 200,
                    json: async () => ({
                        orderId: 'JW-20261215-TEST01',
                        createdAt: '2026-12-15T10:00:00Z',
                        orderStatus: 'SHIPPED',
                        paymentMethod: 'SIMULATED_UPI',
                        paymentStatus: 'SUCCESS',
                        totalAmount: 2500,
                        customerName: 'Ananya Rao',
                        deliveryAddress: '12 MG Road',
                        city: 'Pune',
                        state: 'Maharashtra',
                        pincode: '411001',
                        phone: '9876543210',
                        email: 'ananya@example.com',
                        items: [{ productId: 'EAR-001', productName: 'Silver Leaf Studs', quantity: 1, unitPrice: 2500, lineTotal: 2500 }],
                        statusHistory: [{ status: 'SHIPPED', createdAt: '2026-12-15T10:00:00Z', updatedBy: 'admin' }]
                    })
                };
            }
            if (url.endsWith('/api/orders/my/JW-20261216-TEST02')) {
                return {
                    ok: true,
                    status: 200,
                    json: async () => ({
                        orderId: 'JW-20261216-TEST02',
                        createdAt: '2026-12-16T12:00:00Z',
                        orderStatus: 'CONFIRMED',
                        paymentMethod: 'SIMULATED_CARD',
                        paymentStatus: 'SUCCESS',
                        totalAmount: 11740,
                        customerName: 'Ananya Rao',
                        deliveryAddress: '12 MG Road',
                        city: 'Pune',
                        state: 'Maharashtra',
                        pincode: '411001',
                        phone: '9876543210',
                        email: 'ananya@example.com',
                        items: [{ productId: 'RIN-001', productName: 'Shamsi Diamond Ring', quantity: 1, unitPrice: 11740, lineTotal: 11740 }],
                        statusHistory: [{ status: 'CONFIRMED', createdAt: '2026-12-16T12:00:00Z' }]
                    })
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
        check(byId.accountLoginForm.hidden === false && byId.accountRegisterForm.hidden === true, 'Shows only Sign In form initially without Register form stacked');
        check(byId.myOrderDetailCard.hidden === true && byId.myOrderDetailBody.innerHTML === '', 'Order detail card starts hidden and empty');

        await byId.authTabRegister.dispatchEvent('click');
        check(byId.accountLoginForm.hidden === true && byId.accountRegisterForm.hidden === false, 'Register tab toggles Sign In off and Register on');
        await byId.authTabSignIn.dispatchEvent('click');
        check(byId.accountLoginForm.hidden === false && byId.accountRegisterForm.hidden === true, 'Sign In tab toggles Register off and Sign In on');

        byId.loginEmail.value = 'ananya@example.com';
        byId.loginPassword.value = 'StrongPassword#1';
        await byId.accountLoginForm.dispatchEvent('submit');
        await new Promise(r => setTimeout(r, 30));

        check(byId.accountAuthSection.hidden === true && byId.accountWorkspace.hidden === false, 'Hides auth forms and shows workspace upon login');
        check(byId.accountWelcomeHeading.textContent.includes('Ananya Rao'), 'Displays authenticated customer name');
        check(byId.myOrdersList.innerHTML.includes('JW-20261215-TEST01'), 'Renders customer order history');
        check(!byId.myOrdersList.innerHTML.includes('<script>xss</script>'), 'Escapes XSS in tracking notes');
        check(byId.myNotificationsList.innerHTML.includes('Order Shipped'), 'Renders persistent notification inbox');
        check(byId.myOrderDetailCard.hidden === true && byId.myOrderDetailBody.innerHTML === '', 'Order detail drawer stays hidden after login until an order is selected');

        // Async race test: open slow Order 1, immediately switch to fast Order 2 -> Order 2 wins and Order 1 does not overwrite
        slowFirstOrderDetail = true;
        const clickOrder = (oid) => byId.myOrdersList.dispatchEvent('click', {
            target: { closest: (sel) => sel === '[data-view-order]' ? { getAttribute: () => oid } : null }
        });
        const p1 = clickOrder('JW-20261215-TEST01');
        const p2 = clickOrder('JW-20261216-TEST02');
        await Promise.all([p1, p2]);
        await new Promise(r => setTimeout(r, 65));
        check(byId.myOrderDetailCard.hidden === false && byId.detailOrderTitle.textContent.includes('JW-20261216-TEST02'), 'Switching orders displays latest clicked order');
        check(byId.myOrderDetailBody.innerHTML.includes('Shamsi Diamond Ring') && !byId.myOrderDetailBody.innerHTML.includes('Silver Leaf Studs'), 'Slow earlier order fetch does not overwrite current order details');

        // Close Details button hides and clears drawer, then Reopen works cleanly
        await byId.closeOrderDetailBtn.dispatchEvent('click');
        check(byId.myOrderDetailCard.hidden === true && byId.myOrderDetailBody.innerHTML === '', 'Close Details hides #myOrderDetailCard and clears body');
        slowFirstOrderDetail = false;
        await clickOrder('JW-20261215-TEST01');
        await new Promise(r => setTimeout(r, 30));
        check(byId.myOrderDetailCard.hidden === false && byId.myOrderDetailBody.innerHTML.includes('Silver Leaf Studs'), 'Reopening an order after Close Details renders cleanly');

        // Logout restores auth exclusivity and hides workspace + order drawer
        await byId.accountLogoutBtn.dispatchEvent('click');
        await new Promise(r => setTimeout(r, 20));
        check(byId.accountWorkspace.hidden === true && byId.accountAuthSection.hidden === false, 'Sign Out hides workspace and restores auth forms');
        check(byId.myOrderDetailCard.hidden === true && byId.myOrderDetailBody.innerHTML === '', 'Sign Out hides and clears order detail drawer');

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
