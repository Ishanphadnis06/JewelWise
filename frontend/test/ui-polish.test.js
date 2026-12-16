/* Phase 1 Frontend UI Audit & Polish regression checks (non-destructive). */
const fs = require('fs');
const path = require('path');
const assert = require('assert');

(() => {
    const frontendDir = path.resolve(__dirname, '..');
    const htmlPages = [
        'index.html',
        'shop.html',
        'recommend.html',
        'about.html',
        'cart.html',
        'checkout.html',
        'success.html'
    ];

    const styleCss = fs.readFileSync(path.join(frontendDir, 'style.css'), 'utf8');
    const recEngineJs = fs.readFileSync(path.join(frontendDir, 'recommendation-engine.js'), 'utf8');

    let passed = 0;
    function check(condition, message) {
        assert.ok(condition, message);
        passed++;
    }

    for (const file of htmlPages) {
        const html = fs.readFileSync(path.join(frontendDir, file), 'utf8');
        check(html.trim().length > 500, `${file} must be non-empty`);
        check(/<!DOCTYPE html>/i.test(html), `${file} must include DOCTYPE`);
        check(/<html lang="en">/i.test(html), `${file} must declare lang="en"`);
        check(/<meta name="viewport"/i.test(html), `${file} must declare responsive viewport meta`);
        check(/<meta name="description"\s+content="[^"]{20,}"/i.test(html), `${file} must include non-empty meta description`);
        check(/<link rel="stylesheet" href="style\.css">/i.test(html), `${file} must load style.css`);
        check(/class="skip-link"/.test(html) && /href="#mainContent"/.test(html), `${file} must include skip-link targeting #mainContent`);
        check(/<main[^>]*id="mainContent"[^>]*tabindex="-1"/i.test(html), `${file} must include <main id="mainContent" tabindex="-1">`);
        check(/<header class="navbar">/i.test(html) && /id="cartCount"/i.test(html), `${file} must include unified navbar and #cartCount`);
        check(/data-search-toggle/.test(html) && /data-header-search-form/.test(html), `${file} must include header search controls`);
        check(/<footer>[\s\S]*<h2>Jewel<span>Wise<\/span><\/h2>[\s\S]*class="footer-links"/i.test(html), `${file} must include unified footer branding and links`);

        const configIdx = html.indexOf('src="config.js"');
        const catIdx = html.indexOf('src="catalogue-api.js"');
        const scriptIdx = html.indexOf('src="script.js"');
        check(configIdx !== -1 && catIdx > configIdx && scriptIdx > catIdx, `${file} must load config.js -> catalogue-api.js -> script.js`);

        check(!/\sstyle="/i.test(html), `${file} must not contain inline style= attributes`);

        const ids = [...html.matchAll(/\bid="([^"]+)"/g)].map(m => m[1]);
        const uniqueIds = new Set(ids);
        check(ids.length === uniqueIds.size, `${file} must have unique element IDs`);
    }

    const aboutHtml = fs.readFileSync(path.join(frontendDir, 'about.html'), 'utf8');
    check(aboutHtml.includes('<h1>About JewelWise</h1>'), 'about.html must render About JewelWise heading');
    check(aboutHtml.includes('<h2>Our Story</h2>') && aboutHtml.includes('<h3>Our Mission</h3>'), 'about.html must preserve Our Story and Our Mission content');
    check(/<a href="about\.html"\s+aria-current="page">About<\/a>/.test(aboutHtml), 'about.html must mark About nav link with aria-current="page"');

    const recommendHtml = fs.readFileSync(path.join(frontendDir, 'recommend.html'), 'utf8');
    check(/<button[^>]*id="analyzeOutfitBtn"[^>]*type="button"|<button[^>]*type="button"[^>]*id="analyzeOutfitBtn"/.test(recommendHtml), 'recommend.html #analyzeOutfitBtn must explicitly use type="button"');
    check(!/[✨📸🖼️]/.test(recommendHtml), 'recommend.html must use clean SVG icons instead of raw emojis');

    const successHtml = fs.readFileSync(path.join(frontendDir, 'success.html'), 'utf8');
    check(successHtml.includes('<h2>Order Details</h2>') && successHtml.includes('<h3>Delivery Information</h3>'), 'success.html must maintain valid h2 -> h3 heading hierarchy');

    const openBraces = (styleCss.match(/\{/g) || []).length;
    const closeBraces = (styleCss.match(/\}/g) || []).length;
    check(openBraces === closeBraces && openBraces > 400, `style.css braces must balance (${openBraces} === ${closeBraces})`);

    for (const selector of [
        '.skip-link',
        '.success-order-item',
        '.success-item-media',
        '.success-item-info',
        '.success-item-total',
        '.success-totals-box',
        '@media (prefers-reduced-motion: reduce)',
        '@media (min-width: 901px)',
        '@media (max-width: 900px)',
        '@media (max-width: 680px)',
        '@media (max-width: 640px)',
        '@media (max-width: 520px)',
        '@media (max-width: 480px)'
    ]) {
        check(styleCss.includes(selector), `style.css must include ${selector}`);
    }

    check(
        styleCss.includes('[src$="rings-01.jpg"], [src$="bands-01.jpg"], [src$="necklaces-01.jpg"], [src$="earrings-01.jpg"], [src$="bracelets-04.jpg"], [src$="pendants-06.jpg"]') &&
        styleCss.includes('--jw-img-scale: 1 !important'),
        'style.css must preserve 1x scale lock on all 6 original product images'
    );

    check(
        /budget:\s*30,\s*category:\s*25,\s*material:\s*20,\s*outfit:\s*15,\s*type:\s*10/.test(recEngineJs),
        'recommendation-engine.js scoring weights (30/25/20/15/10) must remain unchanged'
    );

    console.log(`UI polish regression checks passed: ${passed} assertions.`);
})();
