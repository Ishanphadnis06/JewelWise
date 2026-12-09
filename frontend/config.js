/* JewelWise runtime API configuration.
 * Defaults to http://localhost:8080/api when served from a separate local dev server (e.g. port 5500),
 * or same-origin /api when served directly by Spring Boot or deployed behind a unified domain.
 * Override window.JEWELWISE_API_BASE before loading this file if hosting frontend & backend on separate domains.
 */
(function () {
    "use strict";
    if (window.JEWELWISE_API_BASE) return;
    var host = window.location.hostname;
    var port = window.location.port;
    var isLocal = host === "localhost" || host === "127.0.0.1";
    if (isLocal && port !== "8080") {
        window.JEWELWISE_API_BASE = "http://localhost:8080/api";
    } else {
        window.JEWELWISE_API_BASE = "/api";
    }
})();
