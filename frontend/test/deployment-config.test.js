/* JewelWise Deployment Configuration & Production Error Hygiene Tests */
const fs = require('fs');
const path = require('path');
const vm = require('vm');
const assert = require('assert');

(() => {
    const frontendDir = path.resolve(__dirname, '..');
    const envConfigJs = fs.readFileSync(path.join(frontendDir, 'env-config.js'), 'utf8');
    const configJs = fs.readFileSync(path.join(frontendDir, 'config.js'), 'utf8');
    const scriptJs = fs.readFileSync(path.join(frontendDir, 'script.js'), 'utf8');

    let passed = 0;
    function check(cond, msg) {
        assert.ok(cond, msg);
        passed++;
    }

    // 1. All 9 HTML pages load env-config.js immediately before config.js and contain zero inline style=
    const htmlPages = fs.readdirSync(frontendDir).filter(f => f.endsWith('.html')).sort();
    check(htmlPages.length === 9, `Expected 9 HTML pages, found ${htmlPages.length}`);
    for (const page of htmlPages) {
        const html = fs.readFileSync(path.join(frontendDir, page), 'utf8');
        const idxEnv = html.indexOf('<script src="env-config.js"></script>');
        const idxCfg = html.indexOf('<script src="config.js"></script>');
        check(idxEnv !== -1 && idxCfg !== -1 && idxEnv < idxCfg, `${page} must load env-config.js before config.js`);
        check(!/\sstyle="/i.test(html), `${page} must not include inline style= attributes`);
    }

    // 2. Local dev (localhost:5500 and 127.0.0.1:5500) preserves matching hostname for SameSite session cookies
    {
        const ctx = vm.createContext({
            window: { location: { hostname: 'localhost', port: '5500' } },
            document: { querySelector: () => null }
        });
        ctx.window.window = ctx.window;
        vm.runInContext(envConfigJs, ctx);
        vm.runInContext(configJs, ctx);
        check(ctx.window.JEWELWISE_API_BASE === 'http://localhost:8080/api', 'Local dev localhost defaults to http://localhost:8080/api');
    }
    {
        const ctx = vm.createContext({
            window: { location: { hostname: '127.0.0.1', port: '5500' } },
            document: { querySelector: () => null }
        });
        ctx.window.window = ctx.window;
        vm.runInContext(envConfigJs, ctx);
        vm.runInContext(configJs, ctx);
        check(ctx.window.JEWELWISE_API_BASE === 'http://127.0.0.1:8080/api', 'Local dev 127.0.0.1 defaults to http://127.0.0.1:8080/api');
    }

    // 3. Hosted domain with same-origin proxy resolves to /api
    {
        const ctx = vm.createContext({
            window: { location: { hostname: 'shop.jewelwise.example', port: '' } },
            document: { querySelector: () => null }
        });
        ctx.window.window = ctx.window;
        vm.runInContext(envConfigJs, ctx);
        vm.runInContext(configJs, ctx);
        check(ctx.window.JEWELWISE_API_BASE === '/api', 'Hosted domain without override resolves to /api');
    }

    // 4. Container runtime env-config override wins over hostname detection and trims trailing slashes
    {
        const ctx = vm.createContext({
            window: {
                JEWELWISE_API_BASE: 'https://api.jewelwise.example/api///',
                location: { hostname: 'shop.jewelwise.example', port: '' }
            },
            document: { querySelector: () => null }
        });
        ctx.window.window = ctx.window;
        vm.runInContext(configJs, ctx);
        check(ctx.window.JEWELWISE_API_BASE === 'https://api.jewelwise.example/api', 'Explicit runtime override preserved and normalized');
    }

    // 5. Meta tag fallback works when window.JEWELWISE_API_BASE is unset
    {
        const ctx = vm.createContext({
            window: { location: { hostname: 'shop.jewelwise.example', port: '' } },
            document: {
                querySelector: (sel) => sel === 'meta[name="jewelwise-api-base"]'
                    ? { getAttribute: () => 'https://backend.jewelwise.example/api/' }
                    : null
            }
        });
        ctx.window.window = ctx.window;
        vm.runInContext(configJs, ctx);
        check(ctx.window.JEWELWISE_API_BASE === 'https://backend.jewelwise.example/api', 'Meta tag override works cleanly');
    }

    // 6. Production network error messages never tell hosted users to start localhost:8080
    {
        const doc = {
            referrer: '',
            getElementById: () => null,
            querySelector: () => null,
            querySelectorAll: () => [],
            addEventListener: () => {}
        };
        const ctx = vm.createContext({
            window: {
                JEWELWISE_API_BASE: 'https://api.jewelwise.example/api',
                location: { hostname: 'shop.jewelwise.example', port: '', search: '', origin: 'https://shop.jewelwise.example', href: 'https://shop.jewelwise.example/index.html' },
                history: { length: 1 },
                localStorage: { getItem: () => null, setItem: () => {} },
                sessionStorage: { getItem: () => null, setItem: () => {}, removeItem: () => {} }
            },
            document: doc,
            SAMPLE_PRODUCTS: [],
            URLSearchParams,
            Intl,
            console,
            setTimeout,
            clearTimeout
        });
        ctx.window.window = ctx.window;
        ctx.window.document = doc;
        vm.runInContext(configJs, ctx);
        vm.runInContext(scriptJs, ctx);

        const msg = ctx.window.JewelWiseUtils.toFriendlyApiError(new TypeError('Failed to fetch'));
        check(!/localhost:8080/i.test(msg), `Hosted network error must not mention localhost:8080 (got: ${msg})`);
    }

    console.log(`PASSED ${passed} deployment configuration assertions`);
})();
