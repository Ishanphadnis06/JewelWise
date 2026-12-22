/* JewelWise runtime API configuration.
 * Precedence:
 *   1. window.JEWELWISE_API_BASE (set by env-config.js or hosting wrapper before loading config.js)
 *   2. <meta name="jewelwise-api-base" content="https://api.example.com/api"> (if non-empty)
 *   3. http://localhost:8080/api when served from a separate local dev server (e.g. port 5500)
 *   4. Same-origin /api when served by Spring Boot or behind a reverse proxy (Docker/Nginx/CDN)
 */
(function () {
    "use strict";
    if (window.JEWELWISE_API_BASE) {
        window.JEWELWISE_API_BASE = String(window.JEWELWISE_API_BASE).trim().replace(/\/+$/, "");
        return;
    }
    if (typeof document !== "undefined" && typeof document.querySelector === "function") {
        var meta = document.querySelector('meta[name="jewelwise-api-base"]');
        var metaContent = meta && typeof meta.getAttribute === "function" ? meta.getAttribute("content") : "";
        if (metaContent && metaContent.trim()) {
            window.JEWELWISE_API_BASE = metaContent.trim().replace(/\/+$/, "");
            return;
        }
    }
    var host = (window.location && window.location.hostname) || "";
    var port = (window.location && window.location.port) || "";
    var isLocal = host === "localhost" || host === "127.0.0.1";
    if (isLocal && port !== "8080") {
        window.JEWELWISE_API_BASE = "http://" + host + ":8080/api";
    } else {
        window.JEWELWISE_API_BASE = "/api";
    }
})();
