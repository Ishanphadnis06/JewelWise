// ======================================
// JEWELWISE - FRONTEND CATALOGUE, SHOP, MODAL & RECOMMENDATION ADAPTER
// ======================================

(function () {
    "use strict";

    const CART_TOKEN_KEY = "jewelwise_cart_token";

    function escapeHtml(value) {
        if (value === null || value === undefined) return "";
        return String(value)
            .replace(/&/g, "&amp;")
            .replace(/</g, "&lt;")
            .replace(/>/g, "&gt;")
            .replace(/"/g, "&quot;")
            .replace(/'/g, "&#39;");
    }

    function getJewellerySVG(type) {
        switch (type) {
            case "ring":
                return `
                    <svg class="product-svg-artwork" viewBox="0 0 120 120" fill="none" xmlns="http://www.w3.org/2000/svg" aria-hidden="true">
                        <ellipse cx="60" cy="68" rx="36" ry="34" stroke="#EAE0CE" stroke-width="7"/>
                        <ellipse cx="60" cy="68" rx="31" ry="29" stroke="#B59052" stroke-width="3"/>
                        <circle cx="60" cy="32" r="10" fill="#FDFCFE" stroke="#B59052" stroke-width="2.5"/>
                        <polygon points="60,26 66,32 60,38 54,32" fill="#C4A267"/>
                    </svg>
                `;
            case "band":
                return `
                    <svg class="product-svg-artwork" viewBox="0 0 120 120" fill="none" xmlns="http://www.w3.org/2000/svg" aria-hidden="true">
                        <ellipse cx="60" cy="60" rx="42" ry="42" stroke="#EAE0CE" stroke-width="8"/>
                        <ellipse cx="60" cy="60" rx="36" ry="36" stroke="#B59052" stroke-width="4"/>
                        <path d="M35 45 C45 35, 75 35, 85 45" stroke="#FFFFFF" stroke-width="2.5" stroke-linecap="round" opacity="0.85"/>
                    </svg>
                `;
            case "necklace":
                return `
                    <svg class="product-svg-artwork" viewBox="0 0 120 120" fill="none" xmlns="http://www.w3.org/2000/svg" aria-hidden="true">
                        <path d="M22 28 C28 85, 92 85, 98 28" stroke="#B59052" stroke-width="3" stroke-linecap="round"/>
                        <rect x="44" y="68" width="32" height="5" rx="2" fill="#B59052"/>
                        <circle cx="60" cy="70" r="2" fill="#FFFFFF"/>
                    </svg>
                `;
            case "earring":
                return `
                    <svg class="product-svg-artwork" viewBox="0 0 120 120" fill="none" xmlns="http://www.w3.org/2000/svg" aria-hidden="true">
                        <circle cx="45" cy="55" r="14" stroke="#EAE0CE" stroke-width="5"/>
                        <circle cx="45" cy="55" r="11" stroke="#B59052" stroke-width="2.5"/>
                        <circle cx="75" cy="55" r="14" stroke="#EAE0CE" stroke-width="5"/>
                        <circle cx="75" cy="55" r="11" stroke="#B59052" stroke-width="2.5"/>
                        <circle cx="45" cy="55" r="4" fill="#B59052"/>
                        <circle cx="75" cy="55" r="4" fill="#B59052"/>
                    </svg>
                `;
            case "bracelet":
            case "cuff":
                return `
                    <svg class="product-svg-artwork" viewBox="0 0 120 120" fill="none" xmlns="http://www.w3.org/2000/svg" aria-hidden="true">
                        <path d="M30 75 C18 55, 30 35, 60 35 C90 35, 102 55, 90 75" stroke="#EAE0CE" stroke-width="9" stroke-linecap="round"/>
                        <path d="M30 75 C18 55, 30 35, 60 35 C90 35, 102 55, 90 75" stroke="#B59052" stroke-width="3" stroke-linecap="round"/>
                    </svg>
                `;
            case "chain":
                return `
                    <svg class="product-svg-artwork" viewBox="0 0 120 120" fill="none" xmlns="http://www.w3.org/2000/svg" aria-hidden="true">
                        <path d="M25 35 C40 85, 80 85, 95 35" stroke="#B59052" stroke-width="4" stroke-dasharray="3 3"/>
                        <path d="M28 36 C42 83, 78 83, 92 36" stroke="#432D52" stroke-width="1.5"/>
                        <circle cx="60" cy="74" r="5" fill="#B59052"/>
                    </svg>
                `;
            case "signet":
                return `
                    <svg class="product-svg-artwork" viewBox="0 0 120 120" fill="none" xmlns="http://www.w3.org/2000/svg" aria-hidden="true">
                        <ellipse cx="60" cy="70" rx="38" ry="34" stroke="#EAE0CE" stroke-width="6"/>
                        <polygon points="44,38 76,38 72,56 48,56" fill="#C4A267" stroke="#432D52" stroke-width="1.5"/>
                        <rect x="49" y="42" width="22" height="10" fill="#F8F3EB" rx="1"/>
                    </svg>
                `;
            case "pendant":
                return `
                    <svg class="product-svg-artwork" viewBox="0 0 120 120" fill="none" xmlns="http://www.w3.org/2000/svg" aria-hidden="true">
                        <line x1="60" y1="20" x2="60" y2="45" stroke="#B59052" stroke-width="2"/>
                        <rect x="52" y="45" width="16" height="46" rx="2" fill="#432D52" stroke="#C4A267" stroke-width="2"/>
                        <line x1="56" y1="52" x2="64" y2="52" stroke="#C4A267" stroke-width="1.5"/>
                        <circle cx="60" cy="20" r="3" fill="#B59052"/>
                    </svg>
                `;
            default:
                return `
                    <svg class="product-svg-artwork" viewBox="0 0 120 120" fill="none" xmlns="http://www.w3.org/2000/svg" aria-hidden="true">
                        <circle cx="60" cy="60" r="40" stroke="#B59052" stroke-width="3"/>
                        <circle cx="60" cy="60" r="30" stroke="#EAE0CE" stroke-width="1.5"/>
                    </svg>
                `;
        }
    }

    function getProductMediaSpec(product) {
        const rawCandidate = product
            && (product.imageUrl
                || product.image_url
                || product.image
                || product.imagePath
                || (product.imageFilename ? `assets/products/${product.imageFilename}` : ""));
        const resolvedUrl = resolveProductImageUrl(rawCandidate);
        const svgType = (product && product.svgType)
            || inferSvgTypeFromCategory(
                product && (product.category || product.name || ""),
                product && product.id,
                resolvedUrl
            );
        return { resolvedUrl, svgType, hasImage: Boolean(resolvedUrl) };
    }

    function renderProductMediaInner(product) {
        const media = getProductMediaSpec(product);
        if (media.hasImage) {
            return `<img src="${escapeHtml(media.resolvedUrl)}" alt="${escapeHtml((product && product.name) || "JewelWise piece")}" decoding="async" referrerpolicy="no-referrer" data-jw-img="true" data-svg-fallback="${escapeHtml(media.svgType)}">`;
        }
        return getJewellerySVG(media.svgType);
    }

    // Graceful SVG fallback whenever any local product image file is missing on disk
    document.addEventListener("error", function (event) {
        const target = event.target;
        if (!target || target.tagName !== "IMG" || !target.hasAttribute("data-jw-img")) return;
        if (target.dataset && target.dataset.jwFallbackDone === "true") return;
        if (target.dataset) target.dataset.jwFallbackDone = "true";
        const container = target.parentElement;
        if (!container) return;
        const svgType = target.getAttribute("data-svg-fallback") || "ring";
        container.classList.add("shop-svg-wrap");
        container.innerHTML = getJewellerySVG(svgType);
    }, true);

    function isSolidGoldProduct(product) {
        if (!product) return false;
        if (typeof product.isSolidGold === "boolean") {
            return product.isSolidGold;
        }
        const combined = [
            product.purityKaratage,
            product.finishDisplay,
            product.finish,
            product.material,
            product.metal
        ].filter(Boolean).join(" ");
        const hasPlatingOrNonGold = product.isPlated === true ||
            product.isGoldPlatedFinish === true ||
            /\b(plated|plating|vermeil|electroplated|gold[\s-]*filled|flash[\s-]*plated|clad|bonded|coat(?:ed|ing)?|gold[\s-]*tone)\b/i.test(combined) ||
            /not\s+solid\s+gold|non[\s-]*gold/i.test(combined);
        return Boolean(product.isGold && !hasPlatingOrNonGold);
    }

    function getSimpleMaterialLabel(product) {
        if (!product) return "";
        if (product.materialSummary) {
            return product.materialSummary;
        }
        const raw = product.materialDisplay || product.material || product.metal || "";
        if (isSolidGoldProduct(product)) {
            return raw.replace(/\s*\((?:750|585)\)\s*/gi, " ").replace(/\s{2,}/g, " ").trim();
        }
        return raw.replace(/\s{2,}/g, " ").trim();
    }

    function formatCollectionBadge(collectionTag) {
        if (!collectionTag || collectionTag === "CORE_COLLECTION") return "";
        if (collectionTag === "BEST_SELLER") return "Best Seller";
        if (collectionTag === "NEW_ARRIVAL") return "New Arrival";
        if (collectionTag === "LIMITED_EDITION") return "Limited Edition";
        return "";
    }

    function normalizeCategoryParam(rawCategory) {
        if (!rawCategory) return "all";
        const val = String(rawCategory).trim().toLowerCase();
        const mapping = {
            "all": "all", "any": "all",
            "ring": "ring", "rings": "ring",
            "band": "band", "bands": "band",
            "necklace": "necklace", "necklaces": "necklace",
            "earring": "earring", "earrings": "earring",
            "bracelet": "bracelet", "bracelets": "bracelet",
            "chain": "chain", "chains": "chain",
            "pendant": "pendant", "pendants": "pendant"
        };
        return mapping[val] || "all";
    }

    // ======================================
    // CART, CHECKOUT & ORDER API INTEGRATION
    // ======================================

    const CHECKOUT_SESSION_KEY = "jewelwise_active_checkout_session";

    function getApiBase() {
        return (window.JewelWiseCatalogue && window.JewelWiseCatalogue.API_BASE)
            || window.JEWELWISE_API_BASE
            || "http://localhost:8080/api";
    }

    function formatInrCurrency(amount) {
        const numeric = Number(amount);
        const safe = Number.isFinite(numeric) ? numeric : 0;
        return new Intl.NumberFormat("en-IN", {
            style: "currency",
            currency: "INR",
            maximumFractionDigits: safe % 1 === 0 ? 0 : 2
        }).format(safe);
    }

    function resolveProductImageUrl(rawUrl) {
        if (!rawUrl || typeof rawUrl !== "string") return "";
        if (window.JewelWiseCatalogue && typeof window.JewelWiseCatalogue.resolveImageUrl === "function") {
            return window.JewelWiseCatalogue.resolveImageUrl(rawUrl);
        }
        const normalizedSlashes = rawUrl.trim().replace(/\\/g, "/");
        if (!normalizedSlashes) return "";
        const origin = String(getApiBase() || "").replace(/\/api\/?$/, "");
        if (/^https?:\/\/(?:localhost|127\.0\.0\.1)(?::\d+)?(\/.*)$/i.test(normalizedSlashes)) {
            const pathPart = normalizedSlashes.replace(/^https?:\/\/(?:localhost|127\.0\.0\.1)(?::\d+)?/i, "");
            if (/^\/(?:frontend\/)?assets\//i.test(pathPart)) {
                return pathPart.replace(/^\/(?:frontend\/)?/i, "");
            }
            if (/^\/api\/products\/images\/[^?#]+(?:\?.*)?$/i.test(pathPart)) {
                return origin ? `${origin}${pathPart}` : pathPart;
            }
        }
        const frontendAssetMatch = normalizedSlashes.match(/(?:^|\/)frontend\/(assets\/.+)$/i);
        if (frontendAssetMatch) return frontendAssetMatch[1];
        if (normalizedSlashes.startsWith("./assets/")) return normalizedSlashes.slice(2);
        if (normalizedSlashes.startsWith("/assets/")) return normalizedSlashes.slice(1);
        if (normalizedSlashes.startsWith("assets/")) return normalizedSlashes;
        if (/^\/?products\/(?:rings|bands|necklaces|earrings|bracelets|chains|pendants)-\d+\.(?:jpe?g|png|webp)$/i.test(normalizedSlashes)) {
            return `assets/${normalizedSlashes.replace(/^\/+/, "")}`;
        }
        if (/^(?:rings|bands|necklaces|earrings|bracelets|chains|pendants)-\d+\.(?:jpe?g|png|webp)$/i.test(normalizedSlashes)) {
            return `assets/products/${normalizedSlashes}`;
        }
        if (/^api\/products\/images\//i.test(normalizedSlashes)) {
            const withSlash = `/${normalizedSlashes}`;
            return origin ? `${origin}${withSlash}` : withSlash;
        }
        if (normalizedSlashes.startsWith("/api/")) {
            return origin ? `${origin}${normalizedSlashes}` : normalizedSlashes;
        }
        return normalizedSlashes;
    }

    function inferSvgTypeFromCategory(categoryName, productId, imageUrl) {
        const normalized = String(categoryName || "").trim().toLowerCase();
        const pid = String(productId || "").trim().toUpperCase();
        const urlLower = String(imageUrl || "").trim().toLowerCase();

        if (normalized.includes("earring") || /\b(studs?|drops?|hoops?|jhumkas?|chandbalis?|dangles?)\b/.test(normalized) || pid.startsWith("EAR-") || urlLower.includes("/earrings-")) return "earring";
        if (normalized.includes("necklace") || /\b(choker|mangalsutra|collar|haar|lariat)\b/.test(normalized) || pid.startsWith("NEC-") || urlLower.includes("/necklaces-")) return "necklace";
        if (normalized.includes("bracelet") || /\b(cuff|bangle|kada|wristlet)\b/.test(normalized) || pid.startsWith("BRA-") || urlLower.includes("/bracelets-")) return "bracelet";
        if (normalized.includes("pendant") || /\b(locket|charm|medallion|solitaire drop)\b/.test(normalized) || pid.startsWith("PEN-") || urlLower.includes("/pendants-")) return "pendant";
        if (normalized.includes("chain") || /\b(box chain|figaro|curb|rope chain|snake chain)\b/.test(normalized) || pid.startsWith("CHA-") || urlLower.includes("/chains-")) return "chain";
        if (normalized.includes("band") || pid.startsWith("BAN-") || urlLower.includes("/bands-")) return "band";
        if (normalized.includes("ring") || pid.startsWith("RIN-") || urlLower.includes("/rings-")) return "ring";
        return "ring";
    }

    function renderOrderItemMedia(imageUrl, altText, categoryHint, productId) {
        const resolved = resolveProductImageUrl(imageUrl);
        const svgType = inferSvgTypeFromCategory(categoryHint || altText, productId, resolved);
        if (resolved) {
            return `<img src="${escapeHtml(resolved)}" alt="${escapeHtml(altText || "Jewellery piece")}" loading="lazy" referrerpolicy="no-referrer" data-jw-img="true" data-svg-fallback="${escapeHtml(svgType)}">`;
        }
        return getJewellerySVG(svgType);
    }

    async function extractApiErrorMessage(response, fallbackMessage) {
        let message = fallbackMessage || `Request failed (HTTP ${response.status}).`;
        let fields = null;
        try {
            const body = await response.json();
            if (body) {
                if (body.message) message = body.message;
                if (body.fields && typeof body.fields === "object") fields = body.fields;
            }
        } catch (_err) {
            // Keep fallback message when response body is not JSON
        }
        const err = new Error(message);
        err.status = response.status;
        err.fields = fields;
        return err;
    }

    function toFriendlyApiError(error, fallbackMessage) {
        const raw = error && error.message ? String(error.message).trim() : "";
        if (!raw || /failed to fetch|networkerror|load failed|unexpected token/i.test(raw)) {
            if (fallbackMessage) return fallbackMessage;
            const apiBase = String(getApiBase() || "");
            return /localhost|127\.0\.0\.1/i.test(apiBase)
                ? "Unable to connect to the JewelWise backend. Please ensure MySQL and Spring Boot (http://localhost:8080) are running, then try again."
                : "Unable to connect to the JewelWise backend service right now. Please try again shortly.";
        }
        if (/exception|sql|jdbc|hibernate|stack|at com\.|org\.springframework|java\./i.test(raw)) {
            return fallbackMessage || "A temporary server error occurred. Please try again.";
        }
        return raw;
    }

    function formatPaymentMethodLabel(method) {
        const map = {
            SIMULATED_UPI: "UPI (Simulated)",
            SIMULATED_CARD: "Debit / Credit Card (Simulated)",
            SIMULATED_NETBANKING: "Net Banking (Simulated)",
            SIMULATED_COD: "Cash on Delivery (Simulated)"
        };
        return map[String(method || "").toUpperCase()] || String(method || "Simulated Payment");
    }

    function formatOrderTimestamp(isoString) {
        if (!isoString) return "Just now";
        const parsed = new Date(isoString);
        if (Number.isNaN(parsed.getTime())) return String(isoString);
        return parsed.toLocaleString("en-IN", {
            dateStyle: "medium",
            timeStyle: "short"
        });
    }

    function getCartToken() {
        try {
            let token = window.localStorage.getItem(CART_TOKEN_KEY);
            if (!token || !/^[A-Za-z0-9_-]{4,64}$/.test(token.trim())) {
                token = "jw_" + Date.now().toString(36) + "_" + Math.random().toString(36).slice(2, 10);
                window.localStorage.setItem(CART_TOKEN_KEY, token);
            } else {
                token = token.trim();
            }
            return token;
        } catch (_err) {
            return "jw_guest_session";
        }
    }

    function updateCartBadge(count) {
        document.querySelectorAll("#cartCount").forEach(el => {
            el.textContent = String(Math.max(0, Number(count) || 0));
        });
    }

    async function fetchCartApi() {
        const response = await fetch(`${getApiBase()}/cart?token=${encodeURIComponent(getCartToken())}`);
        if (!response.ok) {
            throw await extractApiErrorMessage(response, `Could not load cart (HTTP ${response.status}).`);
        }
        return response.json();
    }

    async function updateCartItemQuantityApi(productId, quantity) {
        const response = await fetch(`${getApiBase()}/cart/items/${encodeURIComponent(String(productId))}`, {
            method: "PUT",
            headers: { "Content-Type": "application/json" },
            body: JSON.stringify({
                cartToken: getCartToken(),
                quantity: quantity
            })
        });
        if (!response.ok) {
            throw await extractApiErrorMessage(response, `Could not update quantity (HTTP ${response.status}).`);
        }
        return response.json();
    }

    async function removeCartItemApi(productId) {
        const response = await fetch(
            `${getApiBase()}/cart/items/${encodeURIComponent(String(productId))}?token=${encodeURIComponent(getCartToken())}`,
            { method: "DELETE" }
        );
        if (!response.ok) {
            throw await extractApiErrorMessage(response, `Could not remove item (HTTP ${response.status}).`);
        }
        return response.json();
    }

    async function clearCartApi() {
        const response = await fetch(
            `${getApiBase()}/cart?token=${encodeURIComponent(getCartToken())}`,
            { method: "DELETE" }
        );
        if (!response.ok) {
            throw await extractApiErrorMessage(response, `Could not clear cart (HTTP ${response.status}).`);
        }
        return response.json();
    }

    async function createOrderApi(orderPayload) {
        const response = await fetch(`${getApiBase()}/orders`, {
            method: "POST",
            credentials: "include",
            headers: {
                "Content-Type": "application/json",
                "X-Requested-With": "XMLHttpRequest"
            },
            body: JSON.stringify(orderPayload)
        });
        if (!response.ok) {
            throw await extractApiErrorMessage(response, `Could not create order (HTTP ${response.status}).`);
        }
        return response.json();
    }

    async function processSimulatedPaymentApi(orderId, paymentPayload) {
        const response = await fetch(`${getApiBase()}/orders/${encodeURIComponent(String(orderId))}/payment`, {
            method: "POST",
            credentials: "include",
            headers: {
                "Content-Type": "application/json",
                "X-Requested-With": "XMLHttpRequest"
            },
            body: JSON.stringify(paymentPayload)
        });
        if (!response.ok) {
            throw await extractApiErrorMessage(response, `Simulated payment failed (HTTP ${response.status}).`);
        }
        return response.json();
    }

    async function fetchOrderApi(orderId) {
        const response = await fetch(`${getApiBase()}/orders/${encodeURIComponent(String(orderId))}`, {
            credentials: "include"
        });
        if (!response.ok) {
            throw await extractApiErrorMessage(response, `Could not retrieve order details (HTTP ${response.status}).`);
        }
        return response.json();
    }

    async function syncCartCount() {
        try {
            const cart = await fetchCartApi();
            if (cart && typeof cart.totalItemCount === "number") {
                updateCartBadge(cart.totalItemCount);
            }
        } catch (_err) {
            // Silent ignore when backend server is offline
        }
    }

    async function addToCartApi(productId, quantity, feedbackEl, triggerBtn) {
        const qty = Math.min(10, Math.max(1, parseInt(quantity, 10) || 1));
        const originalText = triggerBtn ? triggerBtn.textContent : "";

        if (triggerBtn) {
            triggerBtn.disabled = true;
            triggerBtn.textContent = "Adding...";
        }

        try {
            const response = await fetch(`${getApiBase()}/cart/items`, {
                method: "POST",
                headers: { "Content-Type": "application/json" },
                body: JSON.stringify({
                    cartToken: getCartToken(),
                    productId: String(productId),
                    quantity: qty
                })
            });

            if (!response.ok) {
                throw await extractApiErrorMessage(response, `Could not add item (HTTP ${response.status}).`);
            }

            const cart = await response.json();
            if (cart && typeof cart.totalItemCount === "number") {
                updateCartBadge(cart.totalItemCount);
            }

            if (triggerBtn) {
                triggerBtn.textContent = "Added";
                setTimeout(() => {
                    triggerBtn.textContent = originalText || "Add to Cart";
                    triggerBtn.disabled = false;
                }, 1300);
            }
            if (feedbackEl) {
                feedbackEl.hidden = false;
                feedbackEl.className = "jw-cart-feedback is-success";
                feedbackEl.textContent = `Added ${qty} piece${qty > 1 ? "s" : ""} to your cart. Cart now holds ${cart.totalItemCount || qty} item${(cart.totalItemCount || qty) === 1 ? "" : "s"}.`;
            }
        } catch (error) {
            if (triggerBtn) {
                triggerBtn.textContent = originalText || "Add to Cart";
                triggerBtn.disabled = false;
            }
            if (feedbackEl) {
                feedbackEl.hidden = false;
                feedbackEl.className = "jw-cart-feedback is-error";
                feedbackEl.textContent = error.message && !error.message.includes("Failed to fetch")
                    ? error.message
                    : "Cart service unavailable. Start the Spring Boot backend to save items to your cart.";
            }
        }
    }

    // ======================================
    // PRODUCT DETAILS MODAL (SHARED)
    // ======================================

    let lastFocusedElement = null;
    let activeModalProductId = null;
    let lastViewedModalProductId = null;

    function openProductDetailsModal(productId) {
        if (typeof SAMPLE_PRODUCTS === "undefined") return;
        const modal = document.getElementById("productDetailsModal");
        if (!modal) return;

        const product = SAMPLE_PRODUCTS.find(item => item.id === productId);
        if (!product) return;

        activeModalProductId = product.id;
        lastViewedModalProductId = product.id;
        lastFocusedElement = document.activeElement;

        const setText = (id, text) => {
            const el = document.getElementById(id);
            if (el) el.textContent = text || "—";
        };

        const visualEl = document.getElementById("modalProductVisual");
        if (visualEl) {
            const modalMedia = getProductMediaSpec(product);
            visualEl.className = modalMedia.hasImage ? "jw-modal-visual" : "jw-modal-visual shop-svg-wrap";
            visualEl.innerHTML = renderProductMediaInner(product);
        }

        setText("modalProductCategory", product.category);
        setText("modalAudienceBadge", product.audienceLabel || "Unisex");

        const collBadgeEl = document.getElementById("modalCollectionBadge");
        const collText = formatCollectionBadge(product.collectionTag);
        if (collBadgeEl) {
            if (collText) {
                collBadgeEl.textContent = collText;
                collBadgeEl.hidden = false;
            } else {
                collBadgeEl.hidden = true;
            }
        }

        setText("modalProductName", product.name);
        setText("modalProductId", product.id);
        setText("modalProductPrice", product.priceFormatted);
        setText("modalProductDescription", product.shortDescription || (product.customerDetails && product.customerDetails.customerDescription));

        const customer = product.customerDetails || {};
        const solidGold = isSolidGoldProduct(product);
        const modalMaterialText = product.materialDisplay || getSimpleMaterialLabel(product) || product.material;
        setText("modalSpecMaterial", modalMaterialText);

        // Only solid gold items display the Solid Gold Purity row; gold-plated & non-gold items present full details under Material & Finish
        const purityRow = document.getElementById("modalSpecPurityRow");
        const purityEl = document.getElementById("modalSpecPurity");
        if (purityRow && purityEl) {
            const solidPurityText = product.solidGoldPurity || (solidGold ? product.purityKaratage : "");
            if (solidGold && solidPurityText) {
                purityRow.hidden = false;
                purityEl.textContent = solidPurityText;
            } else {
                purityRow.hidden = true;
                purityEl.textContent = "";
            }
        }

        setText("modalSpecDesign", product.designDetails || customer.lookAndDesign || product.shortDescription);
        setText("modalSpecDimensions", product.dimensions || customer.size);
        setText("modalSpecWeight", product.weight || customer.weight || "Illustrative specification");
        setText("modalSpecFinish", product.finishDisplay || (product.specifications && product.specifications.finish) || product.finish);
        setText("modalSpecColour", product.colour);
        setText("modalSpecOccasion", (product.typeLabels || []).join(", ") || product.occasion);
        setText("modalSpecOutfits", (product.outfitLabels || []).join(", ") || "Versatile styling");
        setText("modalSpecStyle", product.styleCharacteristics || customer.style || (product.tags || []).slice(0, 4).join(", "));
        setText("modalSpecCare", product.careInstructions || customer.careTip);

        // Reset cart bar & stock state inside modal
        const qtyInput = document.getElementById("modalQuantityInput");
        const stockCount = typeof product.stockQuantity === "number" ? product.stockQuantity : 25;
        const isOutOfStock = product.available === false || stockCount <= 0;
        if (qtyInput) {
            qtyInput.value = "1";
            qtyInput.max = String(Math.max(1, Math.min(10, stockCount)));
            qtyInput.disabled = isOutOfStock;
        }
        const modalAddBtn = document.getElementById("modalAddToCartBtn");
        if (modalAddBtn) {
            modalAddBtn.disabled = isOutOfStock;
            modalAddBtn.textContent = isOutOfStock ? "Out of Stock" : "Add to Cart";
        }
        const modalPriceEl = document.getElementById("modalProductPrice");
        if (modalPriceEl) {
            const existingStock = document.getElementById("modalStockBadge");
            const badgeText = isOutOfStock
                ? "Out of Stock"
                : stockCount <= 5
                    ? `Only ${stockCount} left in stock`
                    : `In Stock (${stockCount} available)`;
            const badgeClass = isOutOfStock ? "stock-badge is-out" : stockCount <= 5 ? "stock-badge is-low" : "stock-badge is-in";
            if (existingStock) {
                existingStock.className = badgeClass;
                existingStock.textContent = badgeText;
            } else if (typeof document.createElement === "function" && typeof modalPriceEl.insertAdjacentElement === "function") {
                const span = document.createElement("span");
                span.id = "modalStockBadge";
                span.className = badgeClass;
                span.textContent = badgeText;
                modalPriceEl.insertAdjacentElement("afterend", span);
            }
        }
        const feedbackEl = document.getElementById("modalCartFeedback");
        if (feedbackEl) {
            feedbackEl.hidden = true;
            feedbackEl.textContent = "";
        }

        // Render Related Products (same category preferred, then same material)
        const relatedSection = document.getElementById("modalRelatedSection");
        const relatedGrid = document.getElementById("modalRelatedGrid");
        if (relatedSection && relatedGrid) {
            const related = SAMPLE_PRODUCTS
                .filter(candidate => candidate.id !== product.id)
                .map(candidate => {
                    let relevance = 0;
                    if (candidate.categoryKey === product.categoryKey) relevance += 4;
                    const sharedMats = (candidate.materialKeys || []).filter(m => (product.materialKeys || []).includes(m)).length;
                    relevance += sharedMats * 2;
                    if (candidate.audience === product.audience) relevance += 1;
                    return { candidate, relevance };
                })
                .sort((a, b) => b.relevance - a.relevance || a.candidate.price - b.candidate.price)
                .slice(0, 3)
                .map(x => x.candidate);

            if (related.length > 0) {
                relatedGrid.innerHTML = related.map(rel => `
                    <button type="button" class="jw-related-card" data-action="view-details" data-product-id="${escapeHtml(rel.id)}">
                        <div class="jw-related-thumb ${getProductMediaSpec(rel).hasImage ? "" : "shop-svg-wrap"}">${renderProductMediaInner(rel)}</div>
                        <div class="jw-related-info">
                            <span class="jw-related-cat">${escapeHtml(rel.category)}</span>
                            <strong>${escapeHtml(rel.name)}</strong>
                            <span>${escapeHtml(rel.priceFormatted)}</span>
                        </div>
                    </button>
                `).join("");
                relatedSection.hidden = false;
            } else {
                relatedSection.hidden = true;
            }
        }

        modal.hidden = false;
        modal.scrollTop = 0;
        const modalCard = modal.querySelector(".jw-modal-card");
        if (modalCard) modalCard.scrollTop = 0;
        document.body.style.overflow = "hidden";

        const closeBtn = document.getElementById("modalCloseBtn");
        if (closeBtn) closeBtn.focus();
    }

    function closeProductDetailsModal() {
        const modal = document.getElementById("productDetailsModal");
        if (!modal || modal.hidden) return;
        modal.hidden = true;
        document.body.style.overflow = "";
        if (lastFocusedElement && typeof lastFocusedElement.focus === "function") {
            lastFocusedElement.focus();
        }
    }

    function initProductDetailsModal() {
        const modal = document.getElementById("productDetailsModal");
        if (!modal) return;

        document.addEventListener("click", function (event) {
            const detailBtn = event.target.closest('[data-action="view-details"]');
            if (detailBtn) {
                const productId = detailBtn.getAttribute("data-product-id");
                openProductDetailsModal(productId);
                return;
            }

            const addBtn = event.target.closest('[data-action="add-to-cart"]');
            if (addBtn) {
                const productId = addBtn.getAttribute("data-product-id");
                addToCartApi(productId, 1, null, addBtn);
            }
        });

        const qtyInput = document.getElementById("modalQuantityInput");
        const minusBtn = document.getElementById("modalQtyMinus");
        const plusBtn = document.getElementById("modalQtyPlus");
        const modalAddBtn = document.getElementById("modalAddToCartBtn");
        const feedbackEl = document.getElementById("modalCartFeedback");

        if (minusBtn && qtyInput) {
            minusBtn.addEventListener("click", () => {
                const current = parseInt(qtyInput.value, 10) || 1;
                qtyInput.value = String(Math.max(1, current - 1));
            });
        }
        if (plusBtn && qtyInput) {
            plusBtn.addEventListener("click", () => {
                const current = parseInt(qtyInput.value, 10) || 1;
                qtyInput.value = String(Math.min(10, current + 1));
            });
        }
        if (modalAddBtn) {
            modalAddBtn.addEventListener("click", () => {
                if (!activeModalProductId) return;
                const qty = qtyInput ? parseInt(qtyInput.value, 10) || 1 : 1;
                addToCartApi(activeModalProductId, qty, feedbackEl, modalAddBtn);
            });
        }

        const closeBtn = document.getElementById("modalCloseBtn");
        if (closeBtn) {
            closeBtn.addEventListener("click", closeProductDetailsModal);
        }

        modal.addEventListener("click", function (event) {
            if (event.target === modal) {
                closeProductDetailsModal();
            }
        });

        document.addEventListener("keydown", function (event) {
            if (event.key === "Escape" && !modal.hidden) {
                closeProductDetailsModal();
            }
        });
    }

    // ======================================
    // SHARED PRODUCT CARD TEMPLATE (SHOP & HOME)
    // ======================================

    function renderStockBadgeHtml(product) {
        if (!product) return "";
        const qty = typeof product.stockQuantity === "number" ? product.stockQuantity : 25;
        if (product.available === false || qty <= 0) {
            return `<span class="stock-badge is-out">Out of Stock</span>`;
        }
        if (qty <= 5) {
            return `<span class="stock-badge is-low">Low Stock (${escapeHtml(qty)})</span>`;
        }
        return "";
    }

    function renderCatalogueCardHtml(product) {
        const simpleMaterial = getSimpleMaterialLabel(product);
        const collectionBadge = formatCollectionBadge(product.collectionTag);
        const stockCount = typeof product.stockQuantity === "number" ? product.stockQuantity : 25;
        const isOutOfStock = product.available === false || stockCount <= 0;
        const stockBadgeHtml = renderStockBadgeHtml(product);
        const cardMedia = getProductMediaSpec(product);
        return `
            <article class="product-card shop-product-card${isOutOfStock ? " is-out-of-stock" : ""}" data-product-id="${escapeHtml(product.id)}">
                <div class="product-image-wrap ${cardMedia.hasImage ? "" : "shop-svg-wrap"} clickable-media" data-action="view-details" data-product-id="${escapeHtml(product.id)}">
                    ${renderProductMediaInner(product)}
                </div>
                <div class="product-info">
                    <div class="card-badges-row">
                        <span class="product-category-pill">${escapeHtml(product.category)}</span>
                        <span class="audience-badge">${escapeHtml(product.audienceLabel || "Unisex")}</span>
                        ${collectionBadge ? `<span class="collection-badge">${escapeHtml(collectionBadge)}</span>` : ""}
                        ${stockBadgeHtml}
                    </div>
                    <h3>
                        <button type="button" class="card-title-btn" data-action="view-details" data-product-id="${escapeHtml(product.id)}">
                            ${escapeHtml(product.name)}
                        </button>
                    </h3>
                    <p class="product-meta-line">${escapeHtml(simpleMaterial)}</p>
                    <p class="product-colour-line">Colour: ${escapeHtml(product.colour)}</p>
                    <p class="product-price">${escapeHtml(product.priceFormatted)}</p>
                </div>
                <div class="product-card-actions product-card-actions-pair">
                    <button
                        type="button"
                        class="secondary-button view-details-btn"
                        data-action="view-details"
                        data-product-id="${escapeHtml(product.id)}">
                        View Details
                    </button>
                    <button
                        type="button"
                        class="primary-button add-cart-card-btn"
                        data-action="add-to-cart"
                        data-product-id="${escapeHtml(product.id)}"
                        ${isOutOfStock ? "disabled" : ""}>
                        ${isOutOfStock ? "Out of Stock" : "Add to Cart"}
                    </button>
                </div>
            </article>
        `;
    }

    // ======================================
    // HOMEPAGE INTERACTIVE COLLECTIONS
    // ======================================

    function initHomepageCollections(usedFallbackSamples) {
        const gridEl = document.getElementById("homeCollectionGrid");
        const tabsEl = document.getElementById("homeCollectionTabs");
        const statusEl = document.getElementById("homeCollectionStatus");

        if (!gridEl || typeof SAMPLE_PRODUCTS === "undefined") return;

        let activeCollection = "BEST_SELLER";

        function pickDiverseHighlights(collectionKey) {
            const matching = SAMPLE_PRODUCTS.filter(p => (p.collectionTag || "CORE_COLLECTION") === collectionKey);
            const pool = matching.length > 0 ? matching : SAMPLE_PRODUCTS;

            // Pick up to 6 spread cleanly across distinct categories first
            const selected = [];
            const seenCats = new Set();
            for (const p of pool) {
                if (!seenCats.has(p.categoryKey) && selected.length < 6) {
                    selected.push(p);
                    seenCats.add(p.categoryKey);
                }
            }
            for (const p of pool) {
                if (!selected.includes(p) && selected.length < 6) {
                    selected.push(p);
                }
            }
            return selected;
        }

        function renderCollection(collectionKey) {
            activeCollection = collectionKey;
            if (tabsEl) {
                tabsEl.querySelectorAll(".filter-pill").forEach(btn => {
                    const isActive = btn.getAttribute("data-collection") === activeCollection;
                    btn.classList.toggle("active", isActive);
                    btn.setAttribute("aria-selected", isActive ? "true" : "false");
                });
            }

            const highlights = pickDiverseHighlights(activeCollection);
            const labelMap = {
                BEST_SELLER: "Best Sellers",
                NEW_ARRIVAL: "New Arrivals",
                LIMITED_EDITION: "Limited Edition"
            };

            if (statusEl) {
                statusEl.textContent = usedFallbackSamples
                    ? `Showing ${highlights.length} sample highlights in ${labelMap[activeCollection] || activeCollection} (start the JewelWise backend for all 70 database items).`
                    : `Showing ${highlights.length} highlighted pieces from ${labelMap[activeCollection] || activeCollection} (${SAMPLE_PRODUCTS.length} total pieces in catalogue).`;
            }

            gridEl.innerHTML = highlights.map(renderCatalogueCardHtml).join("");
        }

        if (tabsEl) {
            tabsEl.addEventListener("click", event => {
                const btn = event.target.closest("[data-collection]");
                if (!btn) return;
                renderCollection(btn.getAttribute("data-collection"));
            });
        }

        renderCollection(activeCollection);
    }

    // ======================================
    // SHOP PAGE CATALOGUE & FILTERS
    // ======================================

    function initShopPage() {
        const gridEl = document.getElementById("shopProductGrid");
        const filterBarEl = document.getElementById("shopCategoryFilters");
        const audienceBarEl = document.getElementById("shopAudienceFilters");
        const countEl = document.getElementById("shopCountText");
        const inlineSearchForm = document.getElementById("shopInlineSearchForm");
        const inlineSearchInput = document.getElementById("shopSearchInput");
        const clearSearchBtn = document.getElementById("shopClearSearchBtn");
        const materialSelect = document.getElementById("shopMaterialFilter");
        const budgetSelect = document.getElementById("shopBudgetFilter");
        const sortSelect = document.getElementById("shopSortSelect");
        const resetAllBtn = document.getElementById("shopResetFiltersBtn");

        if (!gridEl || typeof SAMPLE_PRODUCTS === "undefined") return;

        const categoryLabels = {
            all: "All Products",
            ring: "Rings",
            band: "Bands",
            necklace: "Necklaces",
            earring: "Earrings",
            bracelet: "Bracelets",
            chain: "Chains",
            pendant: "Pendants"
        };

        const params = new URLSearchParams(window.location.search);
        let selectedCategory = normalizeCategoryParam(params.get("category"));
        let selectedAudience = "all";
        let selectedMaterial = "all";
        let selectedMaxBudget = "all";
        let selectedSort = "default";
        let searchQuery = (params.get("q") || "").trim();

        const headerSearchInput = document.querySelector('[data-header-search-form] input[name="q"]');
        if (headerSearchInput) headerSearchInput.value = searchQuery;
        if (inlineSearchInput) inlineSearchInput.value = searchQuery;

        function renderShopProducts(categoryOverride) {
            if (categoryOverride !== undefined) {
                selectedCategory = normalizeCategoryParam(categoryOverride);
            }

            let filtered = SAMPLE_PRODUCTS.slice();

            if (selectedCategory !== "all") {
                filtered = filtered.filter(p => p.categoryKey === selectedCategory);
            }
            if (selectedAudience !== "all") {
                filtered = filtered.filter(p => p.audience === selectedAudience || p.audience === "unisex");
            }
            if (selectedMaterial !== "all") {
                filtered = filtered.filter(p => Array.isArray(p.materialKeys) && p.materialKeys.includes(selectedMaterial));
            }
            if (selectedMaxBudget !== "all") {
                const ceiling = Number(selectedMaxBudget);
                if (Number.isFinite(ceiling) && ceiling > 0) {
                    filtered = filtered.filter(p => Number(p.price) <= ceiling);
                }
            }
            if (searchQuery) {
                const q = searchQuery.toLowerCase();
                filtered = filtered.filter(p => [
                    p.id, p.name, p.category, p.material, p.purityKaratage,
                    p.finish, p.colour, p.shortDescription, p.designDetails,
                    p.styleCharacteristics, p.collectionLabel,
                    ...(p.tags || []), ...(p.outfitLabels || []), ...(p.typeLabels || [])
                ].filter(Boolean).join(" ").toLowerCase().includes(q));
            }

            if (selectedSort === "price_asc") {
                filtered.sort((a, b) => a.price - b.price || a.name.localeCompare(b.name));
            } else if (selectedSort === "price_desc") {
                filtered.sort((a, b) => b.price - a.price || a.name.localeCompare(b.name));
            } else if (selectedSort === "name_asc") {
                filtered.sort((a, b) => a.name.localeCompare(b.name));
            }

            // Update pills and toggle visibility
            if (filterBarEl) {
                filterBarEl.querySelectorAll(".filter-pill").forEach(btn => {
                    const isActive = btn.getAttribute("data-category") === selectedCategory;
                    btn.classList.toggle("active", isActive);
                    btn.setAttribute("aria-selected", isActive ? "true" : "false");
                });
            }
            if (audienceBarEl) {
                audienceBarEl.querySelectorAll("[data-audience]").forEach(btn => {
                    const isActive = btn.getAttribute("data-audience") === selectedAudience;
                    btn.classList.toggle("active", isActive);
                    btn.setAttribute("aria-pressed", isActive ? "true" : "false");
                });
            }
            if (clearSearchBtn) {
                clearSearchBtn.hidden = searchQuery === "";
            }
            const hasAnyActiveFilter = selectedCategory !== "all" || selectedAudience !== "all" ||
                selectedMaterial !== "all" || selectedMaxBudget !== "all" ||
                selectedSort !== "default" || searchQuery !== "";
            if (resetAllBtn) {
                resetAllBtn.hidden = !hasAnyActiveFilter;
            }

            if (countEl) {
                const audienceLabel = selectedAudience === "all" ? "all audiences" : `${selectedAudience} jewellery`;
                const categoryLabel = selectedCategory === "all" ? "all categories" : (categoryLabels[selectedCategory] || selectedCategory);
                const extraParts = [];
                if (selectedMaterial !== "all") extraParts.push(selectedMaterial.replace("-", " / "));
                if (selectedMaxBudget !== "all") extraParts.push(`under ₹${Number(selectedMaxBudget).toLocaleString("en-IN")}`);
                const extraStr = extraParts.length > 0 ? ` (${extraParts.join(", ")})` : "";
                countEl.textContent = `Showing ${filtered.length} product${filtered.length === 1 ? "" : "s"} for ${audienceLabel} in ${categoryLabel}${extraStr}${searchQuery ? ` matching “${searchQuery}”` : ""}`;
            }

            if (filtered.length === 0) {
                gridEl.innerHTML = `
                    <div class="empty-search-state">
                        <h3>No matching pieces found</h3>
                        <p>No catalogue items matched your active filters${searchQuery ? ` for “${escapeHtml(searchQuery)}”` : ""}. Clear your search or widen your budget/material filter to explore all 70 pieces.</p>
                        <button type="button" class="secondary-button" data-reset-shop-filters>Show All 70 Pieces</button>
                    </div>
                `;
                return;
            }

            gridEl.innerHTML = filtered.map(renderCatalogueCardHtml).join("");
        }

        async function clearShopSearch() {
            searchQuery = "";
            if (inlineSearchInput) inlineSearchInput.value = "";
            if (headerSearchInput) headerSearchInput.value = "";
            const url = new URL(window.location.href);
            url.searchParams.delete("q");
            window.history.replaceState({}, "", url.toString());

            // Ensure complete 70-item dataset is loaded after a ?q= arrival
            if (window.JewelWiseCatalogue && SAMPLE_PRODUCTS.length < 70) {
                try {
                    await window.JewelWiseCatalogue.load({ query: "" });
                } catch (err) {
                    console.error("Failed to reload full catalogue:", err);
                }
            }
            renderShopProducts();
        }

        async function resetAllShopFilters() {
            selectedCategory = "all";
            selectedAudience = "all";
            selectedMaterial = "all";
            selectedMaxBudget = "all";
            selectedSort = "default";
            if (materialSelect) materialSelect.value = "all";
            if (budgetSelect) budgetSelect.value = "all";
            if (sortSelect) sortSelect.value = "default";
            const url = new URL(window.location.href);
            url.searchParams.delete("category");
            window.history.replaceState({}, "", url.toString());
            await clearShopSearch();
        }

        if (inlineSearchForm && inlineSearchInput) {
            inlineSearchForm.addEventListener("submit", async function (event) {
                event.preventDefault();
                searchQuery = inlineSearchInput.value.trim();
                if (headerSearchInput) headerSearchInput.value = searchQuery;
                const url = new URL(window.location.href);
                if (searchQuery) {
                    url.searchParams.set("q", searchQuery);
                } else {
                    url.searchParams.delete("q");
                }
                window.history.replaceState({}, "", url.toString());

                if (window.JewelWiseCatalogue && SAMPLE_PRODUCTS.length < 70) {
                    try {
                        await window.JewelWiseCatalogue.load({ query: "" });
                    } catch (_err) { /* ignore */ }
                }
                renderShopProducts();
            });

            inlineSearchInput.addEventListener("search", function () {
                if (this.value.trim() === "" && searchQuery !== "") {
                    clearShopSearch();
                }
            });
        }

        if (clearSearchBtn) {
            clearSearchBtn.addEventListener("click", clearShopSearch);
        }
        if (resetAllBtn) {
            resetAllBtn.addEventListener("click", resetAllShopFilters);
        }
        if (materialSelect) {
            materialSelect.addEventListener("change", () => {
                selectedMaterial = materialSelect.value || "all";
                renderShopProducts();
            });
        }
        if (budgetSelect) {
            budgetSelect.addEventListener("change", () => {
                selectedMaxBudget = budgetSelect.value || "all";
                renderShopProducts();
            });
        }
        if (sortSelect) {
            sortSelect.addEventListener("change", () => {
                selectedSort = sortSelect.value || "default";
                renderShopProducts();
            });
        }

        gridEl.addEventListener("click", function (event) {
            if (event.target.closest("[data-clear-search]")) {
                clearShopSearch();
            } else if (event.target.closest("[data-reset-shop-filters]")) {
                resetAllShopFilters();
            }
        });

        if (filterBarEl) {
            filterBarEl.addEventListener("click", function (event) {
                const pill = event.target.closest(".filter-pill");
                if (!pill) return;
                const cat = pill.getAttribute("data-category") || "all";
                renderShopProducts(cat);

                if (window.history && typeof window.history.replaceState === "function") {
                    const url = new URL(window.location.href);
                    if (cat === "all") {
                        url.searchParams.delete("category");
                    } else {
                        url.searchParams.set("category", cat);
                    }
                    window.history.replaceState({}, "", url.toString());
                }
            });
        }

        if (audienceBarEl) {
            audienceBarEl.addEventListener("click", function (event) {
                const button = event.target.closest("[data-audience]");
                if (!button) return;
                selectedAudience = button.getAttribute("data-audience") || "all";
                renderShopProducts();
            });
        }

        renderShopProducts(selectedCategory);
    }

    // ======================================
    // RECOMMENDATION PAGE (PREFERENCE FINDER + IMAGES + CART)
    // ======================================

    function renderCriteriaList(items, symbol, emptyLabel) {
        if (!items || items.length === 0) {
            return `<p class="criteria-empty">${escapeHtml(emptyLabel)}</p>`;
        }
        return `
            <ul class="criteria-list">
                ${items.map(item => `
                    <li>
                        <span class="criteria-icon" aria-hidden="true">${symbol}</span>
                        <span>
                            <strong>${escapeHtml(item.label)}:</strong>
                            ${escapeHtml(item.explanation)}
                        </span>
                    </li>
                `).join("")}
            </ul>
        `;
    }

    function buildNoExactMatchCompromiseSummary(topAlternative) {
        if (!topAlternative) return "";
        const compromises = []
            .concat(topAlternative.partiallySatisfiedPreferences || [])
            .concat(topAlternative.unsatisfiedPreferences || []);

        if (compromises.length === 0) {
            return "Review the closest ranked options below to compare available trade-offs.";
        }

        const itemsHtml = compromises.map(c => `
            <li><strong>${escapeHtml(c.label)}:</strong> ${escapeHtml(c.explanation)}</li>
        `).join("");

        return `
            <p class="alternatives-compromise-lead">
                For the top-ranked alternative (<strong>${escapeHtml(topAlternative.product.name)}</strong>, ${topAlternative.matchScore}% match), you would need to accept these trade-offs:
            </p>
            <ul class="alternatives-compromise-list">${itemsHtml}</ul>
        `;
    }

    function renderRecommendationCardHtml(rec, noExactMatches, hasActive) {
        const product = rec.product;

        let tierBadgeClass = "tier-catalogue";
        let tierDisplay = rec.tierLabel;
        if (rec.matchTier === "exact") {
            tierBadgeClass = "tier-exact";
            tierDisplay = "Exact Match";
        } else if (rec.matchTier === "close") {
            tierBadgeClass = "tier-close";
            tierDisplay = noExactMatches ? "Close Match (Alternative)" : "Close Match";
        } else if (rec.matchTier === "alternative") {
            tierBadgeClass = "tier-alternative";
            tierDisplay = "Alternative";
        }

        const scoreBadgeHtml = rec.matchScore !== null
            ? `<span class="match-score-badge">${escapeHtml(rec.matchScore)}% Match</span>`
            : "";

        const rankLabel = `Rank #${escapeHtml(rec.rank)}`;
        const collectionBadge = formatCollectionBadge(product.collectionTag);

        const preferenceDetailsHtml = hasActive
            ? `
                <div class="rec-breakdown">
                    <div class="rec-breakdown-group rec-satisfied">
                        <h4>Satisfied Preferences (${rec.satisfiedPreferences.length})</h4>
                        ${renderCriteriaList(rec.satisfiedPreferences, "✓", "None")}
                    </div>

                    <div class="rec-breakdown-group rec-partial">
                        <h4>Partially Satisfied Preferences (${rec.partiallySatisfiedPreferences.length})</h4>
                        ${renderCriteriaList(rec.partiallySatisfiedPreferences, "~", "None")}
                    </div>

                    <div class="rec-breakdown-group rec-unsatisfied">
                        <h4>Unsatisfied Preferences (${rec.unsatisfiedPreferences.length})</h4>
                        ${renderCriteriaList(rec.unsatisfiedPreferences, "✕", "None")}
                    </div>
                </div>
            `
            : "";

        return `
            <article class="product rec-card" data-product-id="${escapeHtml(product.id)}">
                <div class="rec-card-top">
                    <span class="rank-badge">${rankLabel}</span>
                    <div class="rec-badges">
                        <span class="tier-badge ${tierBadgeClass}">${escapeHtml(tierDisplay)}</span>
                        ${scoreBadgeHtml}
                    </div>
                </div>

                <div class="product-image-wrap ${getProductMediaSpec(product).hasImage ? "" : "shop-svg-wrap"} rec-svg-wrap clickable-media" data-action="view-details" data-product-id="${escapeHtml(product.id)}">
                    ${renderProductMediaInner(product)}
                </div>

                <div class="card-badges-row">
                    <span class="product-category-pill">${escapeHtml(product.category)}</span>
                    <span class="audience-badge">${escapeHtml(product.audienceLabel || "Unisex")}</span>
                    ${collectionBadge ? `<span class="collection-badge">${escapeHtml(collectionBadge)}</span>` : ""}
                </div>
                <h3>
                    <button type="button" class="card-title-btn" data-action="view-details" data-product-id="${escapeHtml(product.id)}">
                        ${escapeHtml(product.name)}
                    </button>
                </h3>
                <p class="product-price rec-price">${escapeHtml(product.priceFormatted)}</p>

                <dl class="rec-attrs">
                    <div>
                        <dt>Material</dt>
                        <dd>${escapeHtml(getSimpleMaterialLabel(product))}</dd>
                    </div>
                    <div>
                        <dt>Outfit</dt>
                        <dd>${escapeHtml((product.outfitLabels || []).join(", ") || "Not specified")}</dd>
                    </div>
                    <div>
                        <dt>Type</dt>
                        <dd>${escapeHtml((product.typeLabels || []).join(", ") || "Not specified")}</dd>
                    </div>
                </dl>

                ${preferenceDetailsHtml}

                <div class="rec-ranking-box">
                    <h4>Ranking Explanation</h4>
                    <p class="rec-rationale-text">${escapeHtml(rec.rankingRationale)}</p>
                    <p class="rec-rank-order-text">${escapeHtml(rec.rankExplanation)}</p>
                </div>

                <div class="product-card-actions product-card-actions-pair">
                    <button
                        type="button"
                        class="secondary-button view-details-btn"
                        data-action="view-details"
                        data-product-id="${escapeHtml(product.id)}">
                        View Details
                    </button>
                    <button
                        type="button"
                        class="primary-button add-cart-card-btn"
                        data-action="add-to-cart"
                        data-product-id="${escapeHtml(product.id)}">
                        Add to Cart
                    </button>
                </div>
            </article>
        `;
    }

    function displayRecommendations(evaluation) {
        const resultsEl = document.getElementById("results");
        if (!resultsEl || !evaluation) return;

        const items = evaluation.rankedRecommendations || [];
        const hasActive = evaluation.hasActivePreferences;
        const noExactMatches = hasActive && evaluation.tierCounts.exact === 0 && items.length > 0;

        let summaryBannerHtml = "";

        if (!hasActive) {
            summaryBannerHtml = `
                <div class="results-summary-card">
                    <h2>Full Catalogue Overview (Price Ascending)</h2>
                    <p class="results-summary-note">
                        No active preferences were selected. Displaying all ${items.length} products in price-ascending order without match percentages.
                    </p>
                </div>
            `;
        } else {
            const activeChipsHtml = (evaluation.activePreferencesSummary || []).map(pref => `
                <span class="active-pref-chip">
                    <strong>${escapeHtml(pref.label)}:</strong> ${escapeHtml(pref.value)}
                </span>
            `).join("");

            let noticeHtml = "";
            if (noExactMatches) {
                noticeHtml = `
                    <div class="alternatives-notice" role="status">
                        <h3>No Exact Matches — Closest Alternatives Shown</h3>
                        <p>
                            None of the ${items.length} evaluated pieces satisfied all selected criteria simultaneously.
                            Rather than hiding partial matches, all ${items.length} items remain ranked below so you can compare transparent trade-offs.
                        </p>
                        ${buildNoExactMatchCompromiseSummary(items[0])}
                    </div>
                `;
            }

            summaryBannerHtml = `
                <div class="results-summary-card">
                    <h2>${noExactMatches ? "Closest Alternative Recommendations" : "Your Jewellery Recommendations"}</h2>
                    <div class="active-prefs-row">${activeChipsHtml}</div>
                    <div class="tier-counts-row">
                        <span class="tier-count-pill tier-exact">${evaluation.tierCounts.exact} Exact Match</span>
                        <span class="tier-count-pill tier-close">${evaluation.tierCounts.close} Close Match</span>
                        <span class="tier-count-pill tier-alternative">${evaluation.tierCounts.alternative} Alternative</span>
                        <span class="tier-count-pill tier-total">${evaluation.totalEvaluated} Total Evaluated</span>
                    </div>
                    ${noticeHtml}
                </div>
            `;
        }

        const mainCardsHtml = items.length > 0
            ? `<div class="recommendation-grid">${items.map(rec => renderRecommendationCardHtml(rec, noExactMatches, hasActive)).join("")}</div>`
            : "";

        resultsEl.innerHTML = `
            ${summaryBannerHtml}
            ${mainCardsHtml}
        `;
    }

    function initRecommendationPage() {
        const form = document.getElementById("recommendationForm");
        const resetBtn = document.getElementById("resetPreferencesBtn");
        const errorBanner = document.getElementById("formError");

        if (!form) return;

        function hideError() {
            if (!errorBanner) return;
            errorBanner.hidden = true;
            errorBanner.textContent = "";
        }

        function showError(msg) {
            if (!errorBanner) return;
            errorBanner.textContent = msg;
            errorBanner.hidden = false;
        }

        function evaluateFromForm() {
            if (typeof RecommendationEngine === "undefined" || typeof SAMPLE_PRODUCTS === "undefined") {
                return;
            }

            hideError();

            const rawBudget = document.getElementById("budget").value.trim();
            let budgetValue = null;

            if (rawBudget !== "") {
                const parsed = Number(rawBudget);
                if (!Number.isFinite(parsed) || parsed <= 0) {
                    showError("Please enter a valid positive maximum budget in INR, or leave it blank.");
                    document.getElementById("budget").focus();
                    return;
                }
                budgetValue = parsed;
            }

            const preferences = {
                budget: budgetValue !== null ? { max: budgetValue } : null,
                category: document.getElementById("category").value || "any",
                material: document.getElementById("material").value || "any",
                outfit: document.getElementById("outfit").value || "any",
                type: document.getElementById("type").value || "any"
            };

            const evaluation = RecommendationEngine.evaluateCatalogue(preferences, SAMPLE_PRODUCTS);
            displayRecommendations(evaluation);
        }

        form.addEventListener("submit", function (event) {
            event.preventDefault();
            evaluateFromForm();
        });

        if (resetBtn) {
            resetBtn.addEventListener("click", function () {
                document.getElementById("budget").value = "";
                document.getElementById("category").value = "any";
                document.getElementById("material").value = "any";
                document.getElementById("outfit").value = "any";
                document.getElementById("type").value = "any";
                evaluateFromForm();
            });
        }
    }

    // ======================================
    // MULTIMODAL AI OUTFIT MATCHER
    // ======================================

    const OUTFIT_MAX_IMAGE_BYTES = 5 * 1024 * 1024;
    const OUTFIT_ALLOWED_EXTENSIONS = new Set(["jpg", "jpeg", "png", "webp"]);
    const OUTFIT_ALLOWED_MIMES = new Set(["image/jpeg", "image/jpg", "image/pjpeg", "image/png", "image/webp"]);

    function validateOutfitImageFile(file) {
        if (!file) {
            return { valid: false, message: "Please upload an outfit photo (JPG, PNG, or WEBP) before clicking Analyse My Outfit." };
        }
        const size = typeof file.size === "number" ? file.size : 0;
        if (size <= 0) {
            return { valid: false, message: "The selected image file is empty. Please choose a valid JPG, PNG, or WEBP photo." };
        }
        if (size > OUTFIT_MAX_IMAGE_BYTES) {
            return { valid: false, message: "Selected outfit image exceeds the 5 MB limit. Please choose a smaller photo." };
        }
        const name = typeof file.name === "string" ? file.name.trim() : "";
        const dotIdx = name.lastIndexOf(".");
        const ext = dotIdx > -1 && dotIdx < name.length - 1 ? name.slice(dotIdx + 1).toLowerCase() : "";
        const mime = typeof file.type === "string" ? file.type.split(";")[0].trim().toLowerCase() : "";

        if (ext && !OUTFIT_ALLOWED_EXTENSIONS.has(ext)) {
            return { valid: false, message: `Unsupported file extension (.${ext}). Please upload a JPG, PNG, or WEBP outfit photo.` };
        }
        if (mime && mime !== "application/octet-stream" && !OUTFIT_ALLOWED_MIMES.has(mime)) {
            return { valid: false, message: `Unsupported image format (${mime}). Please upload a JPG, PNG, or WEBP outfit photo.` };
        }
        if (!ext && !mime) {
            return { valid: false, message: "Unable to verify image format. Please upload a JPG, PNG, or WEBP outfit photo." };
        }
        return { valid: true };
    }

    function normalizeOutfitProduct(rawProduct) {
        if (!rawProduct) return null;
        const normalized = (window.JewelWiseCatalogue && typeof window.JewelWiseCatalogue.toProduct === "function")
            ? window.JewelWiseCatalogue.toProduct(rawProduct)
            : rawProduct;
        if (typeof SAMPLE_PRODUCTS !== "undefined" && Array.isArray(SAMPLE_PRODUCTS) && normalized.id) {
            const idx = SAMPLE_PRODUCTS.findIndex(item => item && item.id === normalized.id);
            if (idx === -1) {
                SAMPLE_PRODUCTS.push(normalized);
            } else {
                SAMPLE_PRODUCTS[idx] = normalized;
            }
        }
        return normalized;
    }

    function renderOutfitRecognitionHtml(data) {
        const rec = (data && data.recognition) || {};
        const pct = typeof rec.confidence === "number" ? Math.round(Math.max(0, Math.min(1, rec.confidence)) * 100) : null;
        const chipList = (items, emptyLabel) => {
            const list = Array.isArray(items) ? items.filter(Boolean) : [];
            if (list.length === 0) return `<span class="outfit-chip is-muted">${escapeHtml(emptyLabel || "Not specified")}</span>`;
            return list.map(item => `<span class="outfit-chip">${escapeHtml(item)}</span>`).join("");
        };
        const suggestions = Array.isArray(rec.stylingSuggestions) ? rec.stylingSuggestions.filter(Boolean) : [];

        return `
            <div class="outfit-recognition-card">
                <div class="outfit-recog-header">
                    <div>
                        <span class="outfit-ai-pill">Gemini Vision Analysis${data && data.model ? ` · ${escapeHtml(data.model)}` : ""}</span>
                        <h3>${escapeHtml(rec.outfitType || "Analysed Outfit")}</h3>
                        <p class="outfit-recog-meta">${escapeHtml(rec.overallAesthetic || "")}${rec.formality ? ` · ${escapeHtml(rec.formality)}` : ""}</p>
                    </div>
                    ${pct !== null ? `<span class="outfit-confidence-badge">Visual Confidence: ${escapeHtml(pct)}%</span>` : ""}
                </div>

                ${rec.uncertaintyNote ? `<div class="jw-status-banner is-warning outfit-uncertainty-note">${escapeHtml(rec.uncertaintyNote)}</div>` : ""}

                <dl class="outfit-recog-facts">
                    <div><dt>Dominant Colours</dt><dd class="outfit-chips-row">${chipList(rec.dominantColors, "Neutral")}</dd></div>
                    <div><dt>Secondary Tones</dt><dd class="outfit-chips-row">${chipList(rec.secondaryColors, "None noted")}</dd></div>
                    <div><dt>Pattern &amp; Detailing</dt><dd>${escapeHtml(rec.pattern || "Clean finish")}</dd></div>
                    <div><dt>Visible Embellishments</dt><dd class="outfit-chips-row">${chipList(rec.visibleEmbellishments, "Minimal / None detected")}</dd></div>
                    <div><dt>Recommended Metal Tones</dt><dd class="outfit-chips-row">${chipList(rec.recommendedMetalTones, "Versatile")}</dd></div>
                    <div><dt>Suitable Finishes</dt><dd class="outfit-chips-row">${chipList(rec.suitableFinishes, "Polished")}</dd></div>
                    <div><dt>Gemstone &amp; Accent Palette</dt><dd class="outfit-chips-row">${chipList(rec.suggestedGemstoneColors, "Clear / Pearl")}</dd></div>
                    <div><dt>Suggested Occasion</dt><dd>${escapeHtml(rec.suggestedOccasion || rec.formality || "Versatile styling")}</dd></div>
                </dl>

                ${suggestions.length > 0 ? `
                    <div class="outfit-styling-notes">
                        <h4>Styling Notes</h4>
                        <ul>${suggestions.map(s => `<li>${escapeHtml(s)}</li>`).join("")}</ul>
                    </div>
                ` : ""}
            </div>
        `;
    }

    function renderOutfitTradeoffsHtml(tradeoffs) {
        const list = Array.isArray(tradeoffs) ? tradeoffs.filter(Boolean) : [];
        if (list.length === 0) return "";
        return `
            <div class="outfit-tradeoffs-section">
                <h3>Outfit Styling Trade-Offs</h3>
                <div class="outfit-tradeoffs-grid">
                    ${list.map(t => `
                        <article class="outfit-tradeoff-card">
                            <span class="outfit-tradeoff-topic">${escapeHtml(t.topic || "Comparison")}</span>
                            <h4>${escapeHtml(t.winner || "")}</h4>
                            <p>${escapeHtml(t.summary || "")}</p>
                        </article>
                    `).join("")}
                </div>
            </div>
        `;
    }

    function renderOutfitMatchedCardHtml(item, idx) {
        const product = normalizeOutfitProduct(item && item.product);
        if (!product) return "";
        const media = getProductMediaSpec(product);
        const simpleMaterial = getSimpleMaterialLabel(product);
        const stockCount = typeof product.stockQuantity === "number" ? product.stockQuantity : 25;
        const isOutOfStock = product.available === false || stockCount <= 0;
        const factors = Array.isArray(item.matchedFactors) ? item.matchedFactors.filter(Boolean) : [];
        const score = typeof item.matchScore === "number" ? Math.round(item.matchScore) : null;

        return `
            <article class="product rec-card outfit-matched-card" data-product-id="${escapeHtml(product.id)}">
                <div class="rec-card-top">
                    <span class="rank-badge">Match #${escapeHtml(idx + 1)}</span>
                    <div class="rec-badges">
                        <span class="tier-badge tier-exact">${escapeHtml(item.matchTier || "Outfit Match")}</span>
                        ${score !== null ? `<span class="match-score-badge">${escapeHtml(score)}% Fit</span>` : ""}
                    </div>
                </div>

                <div class="product-image-wrap ${media.hasImage ? "" : "shop-svg-wrap"} clickable-media" data-action="view-details" data-product-id="${escapeHtml(product.id)}">
                    ${renderProductMediaInner(product)}
                </div>

                <div class="card-badges-row">
                    <span class="product-category-pill">${escapeHtml(product.category)}</span>
                    ${item.visualPresence ? `<span class="audience-badge">${escapeHtml(item.visualPresence)} Scale</span>` : ""}
                </div>

                <h3>
                    <button type="button" class="card-title-btn" data-action="view-details" data-product-id="${escapeHtml(product.id)}">
                        ${escapeHtml(product.name)}
                    </button>
                </h3>
                <p class="product-price rec-price">${escapeHtml(product.priceFormatted || formatInrCurrency(product.price))}</p>
                <p class="product-meta-line">${escapeHtml(simpleMaterial)}</p>

                ${item.explanation ? `<p class="outfit-match-explanation">${escapeHtml(item.explanation)}</p>` : ""}

                ${factors.length > 0 ? `
                    <ul class="outfit-factor-list">
                        ${factors.map(f => `<li>${escapeHtml(f)}</li>`).join("")}
                    </ul>
                ` : ""}

                ${item.tradeoffNote ? `<p class="outfit-item-tradeoff"><strong>Trade-off:</strong> ${escapeHtml(item.tradeoffNote)}</p>` : ""}
                ${item.materialIntegrityNote ? `<p class="outfit-item-integrity">${escapeHtml(item.materialIntegrityNote)}</p>` : ""}

                <div class="product-card-actions product-card-actions-pair">
                    <button type="button" class="secondary-button view-details-btn" data-action="view-details" data-product-id="${escapeHtml(product.id)}">
                        View Details
                    </button>
                    <button type="button" class="primary-button add-cart-card-btn" data-action="add-to-cart" data-product-id="${escapeHtml(product.id)}" ${isOutOfStock ? "disabled" : ""}>
                        ${isOutOfStock ? "Out of Stock" : "Add to Cart"}
                    </button>
                </div>
            </article>
        `;
    }

    function initOutfitPreview() {
        const cameraInput = document.getElementById("cameraInput");
        const galleryInput = document.getElementById("galleryInput");
        const dropZone = document.getElementById("outfitDropZone");
        const previewWrap = document.getElementById("outfitPreviewContainer");
        const previewImage = document.getElementById("previewImage");
        const fileMetaEl = document.getElementById("outfitFileMeta");
        const replaceBtn = document.getElementById("replaceOutfitBtn");
        const removeBtn = document.getElementById("removeOutfitBtn");
        const analyzeButton = document.getElementById("analyzeOutfitBtn");
        const loadingBox = document.getElementById("outfitLoadingState");
        const noticeEl = document.getElementById("outfitMatcherNotice");
        const fallbackCtaEl = document.getElementById("outfitFallbackCta");
        const fallbackBtn = document.getElementById("useManualFinderFallbackBtn");
        const resultsEl = document.getElementById("outfitMatcherResults");
        const recognitionEl = document.getElementById("outfitRecognitionSummary");
        const tradeoffsEl = document.getElementById("outfitTradeoffsPanel");
        const recommendationsGridEl = document.getElementById("outfitRecommendationsGrid");

        const budgetInput = document.getElementById("outfitBudget");
        const categorySelect = document.getElementById("outfitPreferredCategory");
        const materialSelect = document.getElementById("outfitPreferredMaterial");
        const occasionSelect = document.getElementById("outfitPreferredOccasion");

        if (!previewImage || !analyzeButton || (!cameraInput && !galleryInput)) {
            return;
        }

        if (analyzeButton.getAttribute("data-outfit-preview-bound") === "true") {
            return;
        }
        analyzeButton.setAttribute("data-outfit-preview-bound", "true");

        let selectedFile = null;
        let currentImageUrl = null;
        let isAnalyzing = false;
        analyzeButton.disabled = true;

        function setOutfitMatcherMessage(message, isWarning, showManualFallback) {
            if (noticeEl) {
                if (!message) {
                    noticeEl.hidden = true;
                    noticeEl.textContent = "";
                    noticeEl.className = "sample-disclaimer-banner";
                } else {
                    noticeEl.hidden = false;
                    noticeEl.className = isWarning ? "jw-status-banner is-warning" : "sample-disclaimer-banner";
                    noticeEl.textContent = message;
                }
            }
            if (fallbackCtaEl) {
                fallbackCtaEl.hidden = !showManualFallback;
            }
        }

        function clearResultsDisplay() {
            if (resultsEl) resultsEl.hidden = true;
            if (recognitionEl) recognitionEl.innerHTML = "";
            if (tradeoffsEl) tradeoffsEl.innerHTML = "";
            if (recommendationsGridEl) recommendationsGridEl.innerHTML = "";
        }

        function clearOutfitSelection(keepNotice) {
            selectedFile = null;
            if (currentImageUrl && typeof URL !== "undefined" && typeof URL.revokeObjectURL === "function") {
                URL.revokeObjectURL(currentImageUrl);
            }
            currentImageUrl = null;
            previewImage.removeAttribute("src");
            if (previewImage.style) previewImage.style.display = "none";
            if (previewWrap) previewWrap.hidden = true;
            if (fileMetaEl) fileMetaEl.textContent = "";
            if (cameraInput) cameraInput.value = "";
            if (galleryInput) galleryInput.value = "";
            analyzeButton.disabled = true;
            clearResultsDisplay();
            if (!keepNotice) {
                setOutfitMatcherMessage("", false, false);
            }
        }

        function setLoadingState(loading) {
            isAnalyzing = loading;
            analyzeButton.disabled = loading || !selectedFile;
            analyzeButton.textContent = loading ? "Analysing Outfit..." : "Analyse My Outfit";
            if (loadingBox) loadingBox.hidden = !loading;
        }

        function selectOutfitFile(file) {
            if (!file) {
                if (!selectedFile) clearOutfitSelection(false);
                return;
            }

            const check = validateOutfitImageFile(file);
            if (!check.valid) {
                if (!selectedFile) clearOutfitSelection(true);
                setOutfitMatcherMessage(check.message, true, false);
                return;
            }

            if (currentImageUrl && typeof URL !== "undefined" && typeof URL.revokeObjectURL === "function") {
                URL.revokeObjectURL(currentImageUrl);
            }

            currentImageUrl = (typeof URL !== "undefined" && typeof URL.createObjectURL === "function")
                ? URL.createObjectURL(file)
                : "";

            if (!currentImageUrl) {
                clearOutfitSelection(true);
                setOutfitMatcherMessage("Unable to preview the selected image in this browser.", true, false);
                return;
            }

            selectedFile = file;
            previewImage.src = currentImageUrl;
            if (previewImage.style) previewImage.style.display = "block";
            if (previewWrap) previewWrap.hidden = false;
            if (fileMetaEl) {
                const sizeKb = Math.max(1, Math.round((file.size || 0) / 1024));
                const displaySize = sizeKb >= 1024 ? `${(sizeKb / 1024).toFixed(2)} MB` : `${sizeKb} KB`;
                fileMetaEl.textContent = `${file.name || "outfit-photo"} (${displaySize}) — ready for in-memory AI analysis`;
            }
            analyzeButton.disabled = isAnalyzing;
            clearResultsDisplay();
            setOutfitMatcherMessage("", false, false);
        }

        if (cameraInput) {
            cameraInput.addEventListener("change", function () {
                selectOutfitFile(this.files && this.files[0]);
            });
        }

        if (galleryInput) {
            galleryInput.addEventListener("change", function () {
                selectOutfitFile(this.files && this.files[0]);
            });
        }

        if (replaceBtn && galleryInput && typeof galleryInput.click === "function") {
            replaceBtn.addEventListener("click", function () {
                galleryInput.click();
            });
        }

        if (removeBtn) {
            removeBtn.addEventListener("click", function () {
                clearOutfitSelection(false);
            });
        }

        if (dropZone) {
            ["dragenter", "dragover"].forEach(ev => {
                dropZone.addEventListener(ev, function (event) {
                    event.preventDefault();
                    if (dropZone.classList) dropZone.classList.add("is-dragover");
                });
            });
            ["dragleave", "drop"].forEach(ev => {
                dropZone.addEventListener(ev, function (event) {
                    event.preventDefault();
                    if (dropZone.classList) dropZone.classList.remove("is-dragover");
                });
            });
            dropZone.addEventListener("drop", function (event) {
                const dt = event.dataTransfer;
                const file = dt && dt.files && dt.files[0];
                if (file) selectOutfitFile(file);
            });
        }

        if (fallbackBtn) {
            fallbackBtn.addEventListener("click", function () {
                const manualForm = document.getElementById("recommendationForm");
                if (!manualForm) return;
                const manualBudget = document.getElementById("budget");
                const manualCategory = document.getElementById("category");
                const manualMaterial = document.getElementById("material");
                const manualType = document.getElementById("type");

                if (manualBudget && budgetInput && budgetInput.value.trim()) {
                    manualBudget.value = budgetInput.value.trim();
                }
                if (manualCategory && categorySelect) {
                    const catMap = {
                        any: "any", Rings: "ring", Bands: "band", Necklaces: "necklace",
                        Earrings: "earring", Bracelets: "bracelet", Chains: "chain", Pendants: "pendant"
                    };
                    manualCategory.value = catMap[categorySelect.value] || "any";
                }
                if (manualMaterial && materialSelect) {
                    const matMap = {
                        any: "any", Gold: "gold", Silver: "silver", Platinum: "platinum",
                        Pearl: "pearl", "Diamond/Stones": "diamond-stones"
                    };
                    manualMaterial.value = matMap[materialSelect.value] || "any";
                }
                if (manualType && occasionSelect) {
                    const typeMap = {
                        any: "any", "Daily Wear": "daily", "Professional/Work": "work",
                        "Traditional/Festive": "traditional-festive", Partywear: "partywear"
                    };
                    manualType.value = typeMap[occasionSelect.value] || "any";
                }
                if (typeof manualForm.scrollIntoView === "function") {
                    manualForm.scrollIntoView({ behavior: "smooth", block: "start" });
                }
            });
        }

        analyzeButton.addEventListener("click", async function () {
            if (isAnalyzing) return;

            const fileCheck = validateOutfitImageFile(selectedFile);
            if (!fileCheck.valid) {
                if (!selectedFile) clearOutfitSelection(true);
                setOutfitMatcherMessage(fileCheck.message, true, false);
                return;
            }

            const rawBudget = budgetInput ? budgetInput.value.trim() : "";
            if (rawBudget) {
                const parsedBudget = Number(rawBudget);
                if (!Number.isFinite(parsedBudget) || parsedBudget <= 0) {
                    setOutfitMatcherMessage("Optional maximum budget must be a positive INR amount.", true, false);
                    return;
                }
            }

            const formData = new FormData();
            formData.append("image", selectedFile);
            if (rawBudget) formData.append("budget", rawBudget);
            if (categorySelect && categorySelect.value && categorySelect.value !== "any") {
                formData.append("preferredCategory", categorySelect.value);
            }
            if (materialSelect && materialSelect.value && materialSelect.value !== "any") {
                formData.append("preferredMaterial", materialSelect.value);
            }
            if (occasionSelect && occasionSelect.value && occasionSelect.value !== "any") {
                formData.append("preferredOccasion", occasionSelect.value);
            }

            clearResultsDisplay();
            setOutfitMatcherMessage("", false, false);
            setLoadingState(true);

            try {
                const response = await fetch(`${getApiBase()}/outfit-matcher/analyze`, {
                    method: "POST",
                    credentials: "include",
                    body: formData
                });

                if (!response.ok) {
                    let body = null;
                    try {
                        body = await response.json();
                    } catch (_parseErr) {
                        body = null;
                    }
                    const msg = (body && body.message)
                        ? body.message
                        : `Outfit analysis failed (HTTP ${response.status}).`;
                    const canFallback = Boolean(body && body.fallbackAvailable) || response.status >= 500;
                    setOutfitMatcherMessage(msg, true, canFallback);
                    return;
                }

                const data = await response.json();
                if (!data || !data.recognition) {
                    setOutfitMatcherMessage("Received an incomplete outfit analysis response. Please try again or use the manual finder.", true, true);
                    return;
                }

                if (recognitionEl) {
                    recognitionEl.innerHTML = renderOutfitRecognitionHtml(data);
                }
                if (tradeoffsEl) {
                    tradeoffsEl.innerHTML = renderOutfitTradeoffsHtml(data.tradeoffComparisons);
                }
                if (recommendationsGridEl) {
                    const items = Array.isArray(data.recommendations) ? data.recommendations : [];
                    if (data.matchesFound && items.length > 0) {
                        recommendationsGridEl.innerHTML = `
                            <div class="outfit-matches-header">
                                <h3>Matched In-Stock Jewellery (${escapeHtml(items.length)} of ${escapeHtml(data.eligibleInStockCount || data.totalCatalogueEvaluated || items.length)} in-stock pieces evaluated)</h3>
                            </div>
                            <div class="recommendation-grid outfit-recommendation-grid">
                                ${items.map((item, idx) => renderOutfitMatchedCardHtml(item, idx)).join("")}
                            </div>
                        `;
                    } else {
                        recommendationsGridEl.innerHTML = `
                            <div class="empty-search-state outfit-no-match-box">
                                <h3>No Exact In-Stock Matches Within Strict Filters</h3>
                                <p>${escapeHtml(data.noMatchMessage || "No in-stock catalogue pieces matched all active constraints for this outfit. Try widening your budget or switching category/material to Any.")}</p>
                            </div>
                        `;
                        if (fallbackCtaEl) fallbackCtaEl.hidden = false;
                    }
                }
                if (resultsEl) {
                    resultsEl.hidden = false;
                }
            } catch (error) {
                const friendly = toFriendlyApiError(
                    error,
                    "Unable to reach the JewelWise AI Outfit Matcher service. You can continue immediately using the Manual Preference Finder above."
                );
                setOutfitMatcherMessage(friendly, true, true);
            } finally {
                setLoadingState(false);
            }
        });
    }

    // ======================================
    // CART PAGE (cart.html)
    // ======================================

    function initCartPage() {
        const itemsEl = document.getElementById("cartItems");
        const summaryEl = document.getElementById("cartSummary");
        if (!itemsEl || !summaryEl) return;

        const feedbackBanner = document.getElementById("cartFeedbackBanner");
        const unavailableSection = document.getElementById("cartUnavailableSection");
        const freeDeliveryNotice = document.getElementById("freeDeliveryNotice");
        const freeDeliveryThresholdEl = document.getElementById("freeDeliveryThreshold");
        const summaryItemCountEl = document.getElementById("cartSummaryItemCount");
        const subtotalEl = document.getElementById("cartSubtotal");
        const deliveryEl = document.getElementById("deliveryCharge");
        const totalEl = document.getElementById("cartTotal");
        const proceedBtn = document.getElementById("proceedCheckoutBtn") || summaryEl.querySelector('a[href="checkout.html"]');
        const clearCartBtn = document.getElementById("clearCartBtn");

        let currentCart = null;
        let isClearingCart = false;
        const busyProductIds = new Set();

        function toFriendlyCartError(error, fallbackMessage) {
            return toFriendlyApiError(error, fallbackMessage);
        }

        function setCartFeedback(type, message) {
            if (!feedbackBanner) return;
            if (!message) {
                feedbackBanner.hidden = true;
                feedbackBanner.textContent = "";
                feedbackBanner.className = "jw-status-banner";
                return;
            }
            feedbackBanner.hidden = false;
            feedbackBanner.className = `jw-status-banner ${type === "error" ? "is-error" : type === "success" ? "is-success" : "is-info"}`;
            feedbackBanner.textContent = message;
        }

        function updateControlsBusyState() {
            itemsEl.querySelectorAll(".cart-item-row").forEach(row => {
                const pid = row.getAttribute("data-product-id");
                const rowBusy = isClearingCart || (pid && busyProductIds.has(pid));
                row.classList.toggle("is-busy", Boolean(rowBusy));
                row.setAttribute("aria-busy", rowBusy ? "true" : "false");
                row.querySelectorAll("[data-cart-dec], [data-cart-inc], [data-cart-remove]").forEach(btn => {
                    if (rowBusy) {
                        btn.disabled = true;
                    } else if (btn.hasAttribute("data-cart-inc")) {
                        const nextQty = parseInt(btn.getAttribute("data-next-qty"), 10);
                        const atMax = btn.getAttribute("data-at-max") === "true" || Number.isNaN(nextQty);
                        btn.disabled = atMax;
                    } else {
                        btn.disabled = false;
                    }
                });
            });
            if (unavailableSection) {
                unavailableSection.querySelectorAll("[data-cart-remove]").forEach(btn => {
                    const pid = btn.getAttribute("data-cart-remove");
                    btn.disabled = isClearingCart || (pid && busyProductIds.has(pid));
                });
            }
            if (clearCartBtn) {
                clearCartBtn.disabled = isClearingCart || busyProductIds.size > 0;
            }
        }

        function resetSummaryForUnavailableState() {
            if (summaryItemCountEl) summaryItemCountEl.textContent = "0";
            if (subtotalEl) subtotalEl.textContent = "—";
            if (deliveryEl) {
                deliveryEl.textContent = "—";
                deliveryEl.className = "";
            }
            if (totalEl) totalEl.textContent = "—";
            if (freeDeliveryNotice) {
                freeDeliveryNotice.className = "free-delivery-notice";
                freeDeliveryNotice.textContent = "Free delivery on orders of ₹2,000 or more (standard fee: ₹99).";
            }
            if (proceedBtn) {
                proceedBtn.classList.add("is-disabled");
                proceedBtn.setAttribute("aria-disabled", "true");
                proceedBtn.hidden = true;
            }
            if (clearCartBtn) clearCartBtn.hidden = true;
        }

        function renderCartState(rawCart) {
            const cart = (rawCart && typeof rawCart === "object" && rawCart.data && !Array.isArray(rawCart.items) && Array.isArray(rawCart.data.items))
                ? rawCart.data
                : (rawCart && typeof rawCart === "object" ? rawCart : {});

            const rawItems = Array.isArray(cart.items) ? cart.items : [];
            const availableItems = rawItems.filter(item => item && item.available !== false);
            const markedUnavailable = rawItems.filter(item => item && item.available === false);
            const serverUnavailable = Array.isArray(cart.unavailableItems) ? cart.unavailableItems : [];
            const unavailableItems = serverUnavailable.concat(markedUnavailable);

            currentCart = {
                ...cart,
                items: availableItems,
                unavailableItems: unavailableItems
            };

            const computedItemCount = availableItems.reduce((sum, item) => sum + Math.max(1, Number(item.quantity) || 1), 0);
            const itemCount = (cart.totalItemCount !== null && cart.totalItemCount !== undefined && Number.isFinite(Number(cart.totalItemCount)))
                ? Number(cart.totalItemCount)
                : computedItemCount;
            const threshold = (cart.freeDeliveryThreshold !== null && cart.freeDeliveryThreshold !== undefined && Number.isFinite(Number(cart.freeDeliveryThreshold)) && Number(cart.freeDeliveryThreshold) > 0)
                ? Number(cart.freeDeliveryThreshold)
                : 2000;
            const computedSubtotal = availableItems.reduce((sum, item) => {
                const qty = Math.max(1, Number(item.quantity) || 1);
                const unitPrice = Number(item.unitPrice) || 0;
                const lineTotal = (item.lineTotal !== null && item.lineTotal !== undefined && Number.isFinite(Number(item.lineTotal)))
                    ? Number(item.lineTotal)
                    : unitPrice * qty;
                return sum + lineTotal;
            }, 0);
            const subtotal = (cart.subtotal !== null && cart.subtotal !== undefined && Number.isFinite(Number(cart.subtotal)))
                ? Number(cart.subtotal)
                : computedSubtotal;
            const hasDeliveryFee = cart.deliveryFee !== null && cart.deliveryFee !== undefined && Number.isFinite(Number(cart.deliveryFee));
            const deliveryFee = hasDeliveryFee
                ? Number(cart.deliveryFee)
                : (availableItems.length === 0 ? 0 : (subtotal >= threshold ? 0 : 99));
            const totalAmount = (cart.totalAmount !== null && cart.totalAmount !== undefined && Number.isFinite(Number(cart.totalAmount)))
                ? Number(cart.totalAmount)
                : (subtotal + deliveryFee);

            updateCartBadge(itemCount);

            if (unavailableSection) {
                if (unavailableItems.length > 0) {
                    unavailableSection.hidden = false;
                    unavailableSection.innerHTML = `
                        <h3>Unavailable items in your cart</h3>
                        <p>The following piece${unavailableItems.length === 1 ? " is" : "s are"} currently unavailable. Please remove ${unavailableItems.length === 1 ? "it" : "them"} before proceeding to checkout:</p>
                        <ul class="cart-unavailable-list">
                            ${unavailableItems.map(item => `
                                <li class="cart-unavailable-row">
                                    <span><strong>${escapeHtml(item.productName || "Jewellery Piece")}</strong> (${escapeHtml(item.category || "Jewellery")})</span>
                                    <button type="button" class="cart-remove-btn" data-cart-remove="${escapeHtml(item.productId)}">Remove</button>
                                </li>
                            `).join("")}
                        </ul>
                    `;
                } else {
                    unavailableSection.hidden = true;
                    unavailableSection.innerHTML = "";
                }
            }

            if (availableItems.length === 0) {
                itemsEl.innerHTML = `
                    <div class="cart-empty-state">
                        <h2>Your JewelWise Cart is Empty</h2>
                        <p>${unavailableItems.length > 0
                            ? "Only unavailable items remain in your cart. Remove them above or explore available pieces in our catalogue."
                            : "Explore our curated rings, bands, necklaces, earrings, bracelets, chains, and pendants to add your favourite pieces."}</p>
                        <div class="cart-empty-actions">
                            <a href="shop.html" class="primary-button">Continue Shopping</a>
                            <a href="recommend.html" class="secondary-button">Try Preference Finder</a>
                        </div>
                    </div>
                `;
            } else {
                itemsEl.innerHTML = availableItems.map(item => {
                    const pid = item.productId;
                    const pname = item.productName || "Jewellery Piece";
                    const pcat = item.category || "Jewellery";
                    const qty = Math.min(20, Math.max(1, Number(item.quantity) || 1));
                    const atMax = qty >= 20;
                    const unitPrice = Number(item.unitPrice) || 0;
                    const lineTotal = (item.lineTotal !== null && item.lineTotal !== undefined && Number.isFinite(Number(item.lineTotal)))
                        ? Number(item.lineTotal)
                        : unitPrice * qty;
                    const mediaResolved = resolveProductImageUrl(item.imageUrl);
                    return `
                        <article class="cart-item-row" data-product-id="${escapeHtml(pid)}">
                            <div class="cart-item-thumb ${mediaResolved ? "" : "shop-svg-wrap"}">
                                ${renderOrderItemMedia(item.imageUrl, pname, pcat)}
                            </div>
                            <div class="cart-item-info">
                                <span class="product-category-pill">${escapeHtml(pcat)}</span>
                                <h3>${escapeHtml(pname)}</h3>
                                ${item.finish ? `<p class="cart-item-finish">Material / Finish: ${escapeHtml(item.finish)}</p>` : ""}
                                <p class="cart-item-unit-price">Unit Price: ${escapeHtml(formatInrCurrency(unitPrice))}</p>
                            </div>
                            <div class="cart-item-controls">
                                <div class="cart-qty-control" role="group" aria-label="Quantity for ${escapeHtml(pname)}">
                                    <button
                                        type="button"
                                        class="cart-qty-btn"
                                        data-cart-dec="${escapeHtml(pid)}"
                                        data-next-qty="${qty - 1}"
                                        aria-label="${qty <= 1 ? `Remove ${escapeHtml(pname)}` : `Decrease quantity of ${escapeHtml(pname)}`}">
                                        &minus;
                                    </button>
                                    <span class="cart-qty-value" aria-live="polite">${qty}</span>
                                    <button
                                        type="button"
                                        class="cart-qty-btn"
                                        data-cart-inc="${escapeHtml(pid)}"
                                        data-next-qty="${Math.min(20, qty + 1)}"
                                        data-at-max="${atMax ? "true" : "false"}"
                                        ${atMax ? "disabled" : ""}
                                        aria-label="Increase quantity of ${escapeHtml(pname)}">
                                        +
                                    </button>
                                </div>
                                ${atMax ? `<span class="cart-qty-limit">Max 20 per item</span>` : ""}
                                <div class="cart-item-subtotal-wrap">
                                    <span class="cart-subtotal-label">Item Subtotal</span>
                                    <strong class="cart-item-subtotal">${escapeHtml(formatInrCurrency(lineTotal))}</strong>
                                </div>
                                <button
                                    type="button"
                                    class="cart-remove-btn"
                                    data-cart-remove="${escapeHtml(pid)}">
                                    Remove
                                </button>
                            </div>
                        </article>
                    `;
                }).join("");
            }

            if (summaryItemCountEl) summaryItemCountEl.textContent = String(itemCount);
            if (freeDeliveryThresholdEl) freeDeliveryThresholdEl.textContent = formatInrCurrency(threshold);
            if (subtotalEl) subtotalEl.textContent = formatInrCurrency(subtotal);
            if (deliveryEl) {
                if (availableItems.length === 0) {
                    deliveryEl.textContent = "—";
                    deliveryEl.className = "";
                } else if (deliveryFee === 0) {
                    deliveryEl.textContent = "FREE";
                    deliveryEl.className = "is-free-delivery";
                } else {
                    deliveryEl.textContent = formatInrCurrency(deliveryFee);
                    deliveryEl.className = "";
                }
            }
            if (totalEl) totalEl.textContent = formatInrCurrency(totalAmount);

            if (freeDeliveryNotice) {
                if (availableItems.length === 0) {
                    freeDeliveryNotice.className = "free-delivery-notice";
                    freeDeliveryNotice.textContent = `Free delivery on orders of ${formatInrCurrency(threshold)} or more (standard fee: ₹99).`;
                } else if (deliveryFee === 0 || subtotal >= threshold) {
                    freeDeliveryNotice.className = "free-delivery-notice is-unlocked";
                    freeDeliveryNotice.textContent = `You've unlocked free delivery! (Orders of ${formatInrCurrency(threshold)}+ qualify)`;
                } else {
                    const remaining = Math.max(0, threshold - subtotal);
                    freeDeliveryNotice.className = "free-delivery-notice";
                    freeDeliveryNotice.textContent = `Add ${formatInrCurrency(remaining)} more to enjoy free delivery (standard delivery: ${formatInrCurrency(deliveryFee)}).`;
                }
            }

            const canCheckout = availableItems.length > 0 && unavailableItems.length === 0;
            if (proceedBtn) {
                proceedBtn.classList.toggle("is-disabled", !canCheckout);
                proceedBtn.setAttribute("aria-disabled", String(!canCheckout));
                proceedBtn.hidden = !canCheckout;
            }
            if (clearCartBtn) {
                clearCartBtn.hidden = availableItems.length === 0 && unavailableItems.length === 0;
            }

            updateControlsBusyState();
        }

        async function loadAndRenderCart() {
            setCartFeedback(null, "");
            try {
                const cart = await fetchCartApi();
                renderCartState(cart);
            } catch (error) {
                const msg = toFriendlyCartError(error);
                setCartFeedback("error", msg);
                resetSummaryForUnavailableState();
                itemsEl.innerHTML = `
                    <div class="cart-empty-state">
                        <h2>Cart Service Unavailable</h2>
                        <p>${escapeHtml(msg)}</p>
                        <div class="cart-empty-actions">
                            <button type="button" id="retryLoadCartBtn" class="primary-button">Retry Loading Cart</button>
                            <a href="shop.html" class="secondary-button">Continue Shopping</a>
                        </div>
                    </div>
                `;
                const retryBtn = document.getElementById("retryLoadCartBtn");
                if (retryBtn) {
                    retryBtn.addEventListener("click", loadAndRenderCart);
                }
            }
        }

        async function runProductMutation(productId, actionFn, successMessage) {
            if (isClearingCart || busyProductIds.has(productId)) return;
            busyProductIds.add(productId);
            updateControlsBusyState();
            setCartFeedback(null, "");
            try {
                const updatedCart = await actionFn();
                renderCartState(updatedCart);
                if (successMessage) setCartFeedback("success", successMessage);
            } catch (error) {
                const msg = toFriendlyCartError(
                    error,
                    "Could not update your cart because the backend service is unavailable. Please try again."
                );
                setCartFeedback("error", msg);
            } finally {
                busyProductIds.delete(productId);
                updateControlsBusyState();
            }
        }

        async function runClearCartMutation() {
            if (isClearingCart || busyProductIds.size > 0) return;
            isClearingCart = true;
            updateControlsBusyState();
            setCartFeedback(null, "");
            try {
                const updatedCart = await clearCartApi();
                renderCartState(updatedCart);
                setCartFeedback("success", "Your shopping cart has been cleared.");
            } catch (error) {
                const msg = toFriendlyCartError(
                    error,
                    "Could not clear your cart because the backend service is unavailable. Please try again."
                );
                setCartFeedback("error", msg);
            } finally {
                isClearingCart = false;
                updateControlsBusyState();
            }
        }

        async function handleCartClick(event) {
            const decBtn = event.target.closest("[data-cart-dec]");
            if (decBtn) {
                const productId = decBtn.getAttribute("data-cart-dec");
                const nextQty = parseInt(decBtn.getAttribute("data-next-qty"), 10);
                if (!productId || Number.isNaN(nextQty)) return;
                await runProductMutation(
                    productId,
                    () => updateCartItemQuantityApi(productId, Math.max(0, nextQty)),
                    nextQty <= 0 ? "Item removed from your cart." : "Quantity updated."
                );
                return;
            }

            const incBtn = event.target.closest("[data-cart-inc]");
            if (incBtn) {
                const productId = incBtn.getAttribute("data-cart-inc");
                const nextQty = parseInt(incBtn.getAttribute("data-next-qty"), 10);
                if (!productId || Number.isNaN(nextQty)) return;
                await runProductMutation(
                    productId,
                    () => updateCartItemQuantityApi(productId, Math.min(20, nextQty)),
                    "Quantity updated."
                );
                return;
            }

            const removeBtn = event.target.closest("[data-cart-remove]");
            if (removeBtn) {
                const productId = removeBtn.getAttribute("data-cart-remove");
                if (!productId) return;
                await runProductMutation(
                    productId,
                    () => removeCartItemApi(productId),
                    "Item removed from your cart."
                );
            }
        }

        itemsEl.addEventListener("click", handleCartClick);
        if (unavailableSection) {
            unavailableSection.addEventListener("click", handleCartClick);
        }

        if (clearCartBtn) {
            clearCartBtn.addEventListener("click", runClearCartMutation);
        }

        if (proceedBtn) {
            proceedBtn.addEventListener("click", function (event) {
                const hasItems = currentCart && Array.isArray(currentCart.items) && currentCart.items.length > 0;
                const hasUnavailable = currentCart && Array.isArray(currentCart.unavailableItems) && currentCart.unavailableItems.length > 0;
                if (isClearingCart || busyProductIds.size > 0 || !hasItems || hasUnavailable) {
                    event.preventDefault();
                }
            });
        }

        loadAndRenderCart();
    }

    // ======================================
    // CHECKOUT & SIMULATED PAYMENT (checkout.html)
    // ======================================

    function initCheckoutPage() {
        const form = document.getElementById("checkoutForm");
        const simSection = document.getElementById("simulatedPaymentSection");
        if (!form || !simSection) return;

        const formWrapper = document.getElementById("checkoutFormWrapper");
        const statusBanner = document.getElementById("checkoutStatusBanner");
        const formErrorEl = document.getElementById("checkoutFormError");
        const submitBtn = document.getElementById("checkoutSubmitBtn");
        const summaryItemsEl = document.getElementById("checkoutSummary");
        const freeDeliveryNoticeEl = document.getElementById("checkoutFreeDeliveryNotice");
        const subtotalEl = document.getElementById("checkoutSubtotal");
        const deliveryFeeEl = document.getElementById("checkoutDeliveryFee");
        const totalEl = document.getElementById("checkoutTotal");

        const customerNameInput = document.getElementById("customerName");
        const mobileInput = document.getElementById("mobile");
        const emailInput = document.getElementById("email");
        const addressInput = document.getElementById("address");
        const cityInput = document.getElementById("city");
        const stateInput = document.getElementById("state");
        const pincodeInput = document.getElementById("pincode");

        const simOrderIdEl = document.getElementById("simOrderId");
        const simOrderStatusEl = document.getElementById("simOrderStatus");
        const simPayMethodLabelEl = document.getElementById("simPayMethodLabel");
        const simPayTotalEl = document.getElementById("simPayTotal");
        const simPayMethodBodyEl = document.getElementById("simPayMethodBody");
        const simPayOutcomeBannerEl = document.getElementById("simPayOutcomeBanner");
        const simPaySuccessBtn = document.getElementById("simPaySuccessBtn");
        const simPayFailBtn = document.getElementById("simPayFailBtn");
        const simPayCancelBtn = document.getElementById("simPayCancelBtn");
        const simPostCancelActionsEl = document.getElementById("simPostCancelActions");
        const simRetryBtn = document.getElementById("simRetryBtn");
        const simBackToCheckoutBtn = document.getElementById("simBackToCheckoutBtn");

        let activeCart = null;
        let currentOrder = null;
        let selectedSimMethod = "SIMULATED_UPI";
        let isSubmittingOrder = false;
        let isProcessingPayment = false;

        function readCheckoutSession() {
            try {
                const raw = window.sessionStorage.getItem(CHECKOUT_SESSION_KEY);
                return raw ? JSON.parse(raw) : null;
            } catch (_err) {
                return null;
            }
        }

        function writeCheckoutSession(data) {
            try {
                window.sessionStorage.setItem(CHECKOUT_SESSION_KEY, JSON.stringify(data));
            } catch (_err) {
                // Ignore storage quota errors
            }
        }

        function clearCheckoutSession() {
            try {
                window.sessionStorage.removeItem(CHECKOUT_SESSION_KEY);
            } catch (_err) {
                // Ignore storage errors
            }
        }

        function generateIdempotencyKey() {
            let key;
            if (window.crypto && typeof window.crypto.randomUUID === "function") {
                key = "jw-ord-" + window.crypto.randomUUID();
            } else {
                key = "jw-ord-" + Date.now().toString(36) + "-" + Math.random().toString(36).slice(2, 12);
            }
            return key.slice(0, 64);
        }

        function computeCartItemsSignature(cart) {
            const cartItems = Array.isArray(cart && cart.items) ? cart.items : [];
            return cartItems
                .filter(i => i && i.available !== false)
                .map(i => `${i.productId}:${i.quantity}`)
                .join("|");
        }

        function computeCheckoutSignature(cart, formValues) {
            const cartSig = computeCartItemsSignature(cart);
            const formSig = [
                formValues.customerName,
                formValues.phone,
                formValues.email,
                formValues.deliveryAddress,
                formValues.city,
                formValues.state,
                formValues.pincode,
                formValues.paymentMethod
            ].join("|");
            return `${cartSig}::${formSig}`;
        }

        function getOrCreateAttemptKey(attemptSignature, cartItemsSignature) {
            const existing = readCheckoutSession();
            if (existing && existing.idempotencyKey && existing.attemptSignature === attemptSignature) {
                return existing.idempotencyKey;
            }
            const freshKey = generateIdempotencyKey();
            writeCheckoutSession({
                idempotencyKey: freshKey,
                attemptSignature: attemptSignature,
                cartItemsSignature: cartItemsSignature,
                orderId: existing && existing.attemptSignature === attemptSignature ? existing.orderId : null
            });
            return freshKey;
        }

        function setStatusBanner(type, message) {
            if (!statusBanner) return;
            if (!message) {
                statusBanner.hidden = true;
                statusBanner.textContent = "";
                statusBanner.className = "jw-status-banner";
                return;
            }
            statusBanner.hidden = false;
            statusBanner.className = `jw-status-banner ${type === "error" ? "is-error" : type === "success" ? "is-success" : "is-info"}`;
            statusBanner.textContent = message;
        }

        function setFormError(message) {
            if (!formErrorEl) return;
            if (!message) {
                formErrorEl.hidden = true;
                formErrorEl.textContent = "";
                return;
            }
            formErrorEl.hidden = false;
            formErrorEl.textContent = message;
        }

        function clearInvalidInputs() {
            [customerNameInput, mobileInput, emailInput, addressInput, cityInput, stateInput, pincodeInput].forEach(el => {
                if (el) el.classList.remove("is-invalid");
            });
        }

        function resetSummaryForUnavailableState(errorMessage) {
            activeCart = null;
            if (subtotalEl) subtotalEl.textContent = "—";
            if (deliveryFeeEl) {
                deliveryFeeEl.textContent = "—";
                deliveryFeeEl.className = "";
            }
            if (totalEl) totalEl.textContent = "—";
            if (freeDeliveryNoticeEl) {
                freeDeliveryNoticeEl.className = "free-delivery-notice";
                freeDeliveryNoticeEl.textContent = "Free delivery on orders of ₹2,000 or more (standard fee: ₹99).";
            }
            if (summaryItemsEl) {
                summaryItemsEl.innerHTML = `
                    <div class="checkout-empty-summary">
                        <p class="form-error-banner">${escapeHtml(errorMessage)}</p>
                        <div class="checkout-empty-actions">
                            <button type="button" id="checkoutRetryLoadBtn" class="primary-button">Retry</button>
                            <a href="cart.html" class="secondary-button">Return to Cart</a>
                        </div>
                    </div>
                `;
                const retryLoadBtn = document.getElementById("checkoutRetryLoadBtn");
                if (retryLoadBtn) {
                    retryLoadBtn.addEventListener("click", loadCheckoutInitialState);
                }
            }
            if (submitBtn) submitBtn.disabled = true;
        }

        function renderCheckoutSummary(rawCart) {
            const cart = (rawCart && typeof rawCart === "object" && rawCart.data && !Array.isArray(rawCart.items) && Array.isArray(rawCart.data.items))
                ? rawCart.data
                : (rawCart && typeof rawCart === "object" ? rawCart : {});

            const rawItems = Array.isArray(cart.items) ? cart.items : [];
            const availableItems = rawItems.filter(item => item && item.available !== false);
            const markedUnavailable = rawItems.filter(item => item && item.available === false);
            const serverUnavailable = Array.isArray(cart.unavailableItems) ? cart.unavailableItems : [];
            const unavailableItems = serverUnavailable.concat(markedUnavailable);

            activeCart = {
                ...cart,
                items: availableItems,
                unavailableItems: unavailableItems
            };

            const computedItemCount = availableItems.reduce((sum, item) => sum + Math.max(1, Number(item.quantity) || 1), 0);
            const itemCount = (cart.totalItemCount !== null && cart.totalItemCount !== undefined && Number.isFinite(Number(cart.totalItemCount)))
                ? Number(cart.totalItemCount)
                : computedItemCount;
            const threshold = (cart.freeDeliveryThreshold !== null && cart.freeDeliveryThreshold !== undefined && Number.isFinite(Number(cart.freeDeliveryThreshold)) && Number(cart.freeDeliveryThreshold) > 0)
                ? Number(cart.freeDeliveryThreshold)
                : 2000;
            const computedSubtotal = availableItems.reduce((sum, item) => {
                const qty = Math.max(1, Number(item.quantity) || 1);
                const unitPrice = Number(item.unitPrice) || 0;
                const lineTotal = (item.lineTotal !== null && item.lineTotal !== undefined && Number.isFinite(Number(item.lineTotal)))
                    ? Number(item.lineTotal)
                    : unitPrice * qty;
                return sum + lineTotal;
            }, 0);
            const subtotal = (cart.subtotal !== null && cart.subtotal !== undefined && Number.isFinite(Number(cart.subtotal)))
                ? Number(cart.subtotal)
                : computedSubtotal;
            const hasDeliveryFee = cart.deliveryFee !== null && cart.deliveryFee !== undefined && Number.isFinite(Number(cart.deliveryFee));
            const deliveryFee = hasDeliveryFee
                ? Number(cart.deliveryFee)
                : (availableItems.length === 0 ? 0 : (subtotal >= threshold ? 0 : 99));
            const totalAmount = (cart.totalAmount !== null && cart.totalAmount !== undefined && Number.isFinite(Number(cart.totalAmount)))
                ? Number(cart.totalAmount)
                : (subtotal + deliveryFee);

            updateCartBadge(itemCount);

            if (subtotalEl) subtotalEl.textContent = formatInrCurrency(subtotal);
            if (deliveryFeeEl) {
                if (availableItems.length === 0) {
                    deliveryFeeEl.textContent = "—";
                    deliveryFeeEl.className = "";
                } else if (deliveryFee === 0) {
                    deliveryFeeEl.textContent = "FREE";
                    deliveryFeeEl.className = "is-free-delivery";
                } else {
                    deliveryFeeEl.textContent = formatInrCurrency(deliveryFee);
                    deliveryFeeEl.className = "";
                }
            }
            if (totalEl) totalEl.textContent = formatInrCurrency(totalAmount);

            if (freeDeliveryNoticeEl) {
                if (availableItems.length === 0) {
                    freeDeliveryNoticeEl.className = "free-delivery-notice";
                    freeDeliveryNoticeEl.textContent = `Free delivery on orders of ${formatInrCurrency(threshold)} or more (standard fee: ₹99).`;
                } else if (deliveryFee === 0 || subtotal >= threshold) {
                    freeDeliveryNoticeEl.className = "free-delivery-notice is-unlocked";
                    freeDeliveryNoticeEl.textContent = `You've unlocked free delivery! (Orders of ${formatInrCurrency(threshold)}+ qualify)`;
                } else {
                    const remaining = Math.max(0, threshold - subtotal);
                    freeDeliveryNoticeEl.className = "free-delivery-notice";
                    freeDeliveryNoticeEl.textContent = `Add ${formatInrCurrency(remaining)} more to enjoy free delivery (standard delivery: ${formatInrCurrency(deliveryFee)}).`;
                }
            }

            if (!summaryItemsEl) return;

            if (availableItems.length === 0) {
                summaryItemsEl.innerHTML = `
                    <div class="checkout-empty-summary">
                        <p>Your shopping cart is empty. Add jewellery items before placing an order.</p>
                        <div class="checkout-empty-actions">
                            <a href="cart.html" class="secondary-button">Return to Cart</a>
                            <a href="shop.html" class="secondary-button">Browse Jewellery</a>
                        </div>
                    </div>
                `;
                if (submitBtn) submitBtn.disabled = true;
                return;
            }

            let html = `
                <ul class="checkout-summary-items">
                    ${availableItems.map(item => {
                        const pname = item.productName || "Jewellery Piece";
                        const pcat = item.category || "Jewellery";
                        const qty = Math.max(1, Number(item.quantity) || 1);
                        const unitPrice = Number(item.unitPrice) || 0;
                        const lineTotal = (item.lineTotal !== null && item.lineTotal !== undefined && Number.isFinite(Number(item.lineTotal)))
                            ? Number(item.lineTotal)
                            : unitPrice * qty;
                        return `
                            <li class="checkout-summary-item">
                                <div class="checkout-summary-thumb ${resolveProductImageUrl(item.imageUrl) ? "" : "shop-svg-wrap"}">
                                    ${renderOrderItemMedia(item.imageUrl, pname, pcat)}
                                </div>
                                <div class="checkout-summary-meta">
                                    <strong>${escapeHtml(pname)}</strong>
                                    <span>Qty: ${escapeHtml(qty)} &times; ${escapeHtml(formatInrCurrency(unitPrice))}</span>
                                </div>
                                <span class="checkout-summary-line-total">${escapeHtml(formatInrCurrency(lineTotal))}</span>
                            </li>
                        `;
                    }).join("")}
                </ul>
            `;

            if (unavailableItems.length > 0) {
                html += `
                    <div class="form-error-banner checkout-unavailable-inline">
                        Your cart contains ${unavailableItems.length} unavailable item${unavailableItems.length === 1 ? "" : "s"}. Please <a href="cart.html">return to your Cart</a> and remove ${unavailableItems.length === 1 ? "it" : "them"} before checking out.
                    </div>
                `;
                if (submitBtn) submitBtn.disabled = true;
            } else if (submitBtn) {
                submitBtn.disabled = false;
            }

            summaryItemsEl.innerHTML = html;
        }

        function validateCheckoutFields() {
            clearInvalidInputs();
            const checkedMethod = form.querySelector('input[name="paymentMethod"]:checked');
            const values = {
                customerName: customerNameInput ? customerNameInput.value.trim() : "",
                phone: mobileInput ? mobileInput.value.trim() : "",
                email: emailInput ? emailInput.value.trim() : "",
                deliveryAddress: addressInput ? addressInput.value.trim() : "",
                city: cityInput ? cityInput.value.trim() : "",
                state: stateInput ? stateInput.value.trim() : "",
                pincode: pincodeInput ? pincodeInput.value.trim() : "",
                paymentMethod: checkedMethod ? checkedMethod.value : ""
            };

            const fail = (inputEl, msg) => {
                if (inputEl) {
                    inputEl.classList.add("is-invalid");
                    if (typeof inputEl.focus === "function") inputEl.focus();
                }
                setFormError(msg);
                return null;
            };

            if (!values.customerName || values.customerName.length < 2 || values.customerName.length > 120) {
                return fail(customerNameInput, "Please enter a valid full name (between 2 and 120 characters).");
            }
            if (!/^[0-9]{10}$/.test(values.phone)) {
                return fail(mobileInput, "Please enter a valid 10-digit mobile number.");
            }
            if (!values.email || !/^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(values.email) || values.email.length > 160) {
                return fail(emailInput, "Please enter a valid email address.");
            }
            if (!values.deliveryAddress || values.deliveryAddress.length < 5 || values.deliveryAddress.length > 500) {
                return fail(addressInput, "Please enter a complete delivery address (at least 5 characters).");
            }
            if (!values.city || values.city.length < 2 || values.city.length > 80) {
                return fail(cityInput, "Please enter a valid city name.");
            }
            if (!values.state || values.state.length < 2 || values.state.length > 80) {
                return fail(stateInput, "Please enter a valid state.");
            }
            if (!/^[0-9]{6}$/.test(values.pincode)) {
                return fail(pincodeInput, "Please enter a valid 6-digit PIN code.");
            }
            const allowedMethods = new Set(["SIMULATED_UPI", "SIMULATED_CARD", "SIMULATED_NETBANKING", "SIMULATED_COD"]);
            if (!allowedMethods.has(values.paymentMethod)) {
                setFormError("Please select one of the simulated payment methods.");
                return null;
            }

            return values;
        }

        function renderSimulatedMethodBody(method, order) {
            if (!simPayMethodBodyEl) return;
            const amountText = escapeHtml(formatInrCurrency(order.totalAmount));
            const customerText = escapeHtml(order.customerName);

            switch (method) {
                case "SIMULATED_UPI":
                    simPayMethodBodyEl.innerHTML = `
                        <div class="sim-method-box">
                            <div class="sim-method-badge-row">
                                <span class="sim-gateway-chip">UPI Academic Simulator</span>
                                <span>No real UPI PIN required</span>
                            </div>
                            <div class="sim-upi-preview">
                                <div class="sim-qr-mock" aria-hidden="true">QR DEMO</div>
                                <div>
                                    <p><strong>Merchant UPI ID:</strong> jewelwise.demo@upi</p>
                                    <p><strong>Payable Amount:</strong> ${amountText}</p>
                                    <p>Confirm this simulated UPI request using the outcome buttons below.</p>
                                </div>
                            </div>
                        </div>
                    `;
                    break;
                case "SIMULATED_CARD":
                    simPayMethodBodyEl.innerHTML = `
                        <div class="sim-method-box">
                            <div class="sim-method-badge-row">
                                <span class="sim-gateway-chip">Card Gateway Simulator</span>
                                <span>Zero real card numbers or CVVs collected</span>
                            </div>
                            <div class="sim-card-preview">
                                <p class="sim-card-number">•••• &nbsp;•••• &nbsp;•••• &nbsp;4242</p>
                                <p><strong>Tokenized Test Profile:</strong> ${customerText} &bull; Demo Network Visa</p>
                                <p><strong>Payable Amount:</strong> ${amountText}</p>
                            </div>
                        </div>
                    `;
                    break;
                case "SIMULATED_NETBANKING":
                    simPayMethodBodyEl.innerHTML = `
                        <div class="sim-method-box">
                            <div class="sim-method-badge-row">
                                <span class="sim-gateway-chip">Net Banking Sandbox</span>
                                <span>No real bank login or password required</span>
                            </div>
                            <div class="sim-bank-select-wrap">
                                <label for="simDemoBankSelect">Select Demonstration Bank</label>
                                <select id="simDemoBankSelect" class="sim-demo-bank-select">
                                    <option value="State Bank Academic Demo">State Bank Academic Demo</option>
                                    <option value="HDFC Sandbox Portal">HDFC Sandbox Portal</option>
                                    <option value="ICICI Demonstration NetBanking">ICICI Demonstration NetBanking</option>
                                </select>
                                <p>Amount authorized in sandbox mode: <strong>${amountText}</strong>.</p>
                            </div>
                        </div>
                    `;
                    break;
                case "SIMULATED_COD":
                    simPayMethodBodyEl.innerHTML = `
                        <div class="sim-method-box">
                            <div class="sim-method-badge-row">
                                <span class="sim-gateway-chip">Cash on Delivery Demo</span>
                                <span>Academic Demonstration Only</span>
                            </div>
                            <p>
                                This is a college demonstration of the Cash on Delivery workflow. Submitting a simulated outcome sends
                                <code>SIMULATED_COD</code> to the JewelWise backend—no real courier dispatch or cash collection occurs.
                            </p>
                            <p><strong>Payable on Delivery (Simulated):</strong> ${amountText}</p>
                        </div>
                    `;
                    break;
                default:
                    simPayMethodBodyEl.innerHTML = "";
            }
        }

        function setSimButtonsDisabled(disabled) {
            [simPaySuccessBtn, simPayFailBtn, simPayCancelBtn, simRetryBtn, simBackToCheckoutBtn].forEach(btn => {
                if (btn) btn.disabled = disabled;
            });
            simSection.querySelectorAll("[data-sim-method]").forEach(btn => {
                btn.disabled = disabled;
            });
        }

        function setSimOutcomeBanner(type, message) {
            if (!simPayOutcomeBannerEl) return;
            if (!message) {
                simPayOutcomeBannerEl.hidden = true;
                simPayOutcomeBannerEl.textContent = "";
                simPayOutcomeBannerEl.className = "jw-status-banner";
                return;
            }
            simPayOutcomeBannerEl.hidden = false;
            simPayOutcomeBannerEl.className = `jw-status-banner ${type === "error" ? "is-error" : type === "success" ? "is-success" : "is-info"}`;
            simPayOutcomeBannerEl.textContent = message;
        }

        function updateSimulatedMethodUI(method) {
            selectedSimMethod = method || "SIMULATED_UPI";
            if (simPayMethodLabelEl) simPayMethodLabelEl.textContent = formatPaymentMethodLabel(selectedSimMethod);
            simSection.querySelectorAll("[data-sim-method]").forEach(btn => {
                btn.classList.toggle("active", btn.getAttribute("data-sim-method") === selectedSimMethod);
            });
            if (currentOrder) {
                renderSimulatedMethodBody(selectedSimMethod, currentOrder);
            }
        }

        function enterSimulatedPaymentStage(order) {
            currentOrder = order;
            selectedSimMethod = order.paymentMethod || "SIMULATED_UPI";

            if (formWrapper) formWrapper.hidden = true;
            simSection.hidden = false;

            if (simOrderIdEl) simOrderIdEl.textContent = order.orderId || "—";
            if (simOrderStatusEl) simOrderStatusEl.textContent = order.orderStatus || "PENDING_PAYMENT";
            if (simPayTotalEl) simPayTotalEl.textContent = formatInrCurrency(order.totalAmount);

            updateSimulatedMethodUI(selectedSimMethod);

            if (order.orderStatus === "PAYMENT_FAILED") {
                setSimOutcomeBanner("error", order.paymentNote || "Your previous simulated payment attempt failed. Your cart items are still preserved—you may retry below.");
                if (simPostCancelActionsEl) simPostCancelActionsEl.hidden = false;
            } else if (order.orderStatus === "CANCELLED") {
                setSimOutcomeBanner("info", order.paymentNote || "Simulated payment was cancelled. No charge was made and your cart remains preserved.");
                if (simPostCancelActionsEl) simPostCancelActionsEl.hidden = false;
            } else {
                setSimOutcomeBanner(null, "");
                if (simPostCancelActionsEl) simPostCancelActionsEl.hidden = true;
            }

            if (typeof simSection.scrollIntoView === "function") {
                simSection.scrollIntoView({ behavior: "smooth", block: "start" });
            }
        }

        async function handleSimulatedPaymentOutcome(outcome) {
            if (!currentOrder || isProcessingPayment) return;
            isProcessingPayment = true;
            let paymentCompleted = false;
            setSimButtonsDisabled(true);
            setSimOutcomeBanner("info", `Submitting simulated ${outcome.toLowerCase()} outcome to JewelWise backend...`);

            let demoNote = "";
            if (selectedSimMethod === "SIMULATED_NETBANKING") {
                const bankSelect = document.getElementById("simDemoBankSelect");
                if (bankSelect && bankSelect.value) {
                    demoNote = `${bankSelect.value} — outcome: ${outcome}`;
                }
            } else if (selectedSimMethod === "SIMULATED_COD" && outcome === "SUCCESS") {
                demoNote = "Simulated Cash on Delivery confirmation approved (academic demo).";
            }

            try {
                const updatedOrder = await processSimulatedPaymentApi(currentOrder.orderId, {
                    outcome: outcome,
                    paymentMethod: selectedSimMethod,
                    note: demoNote || undefined
                });
                currentOrder = updatedOrder;
                if (simOrderStatusEl) simOrderStatusEl.textContent = updatedOrder.orderStatus || "—";

                if (updatedOrder.orderStatus === "CONFIRMED" && updatedOrder.paymentStatus === "SUCCESS") {
                    paymentCompleted = true;
                    setSimOutcomeBanner("success", `Payment confirmed (Ref: ${updatedOrder.paymentReference || "Verified"}). Redirecting to your order confirmation...`);
                    clearCheckoutSession();
                    await syncCartCount();
                    window.location.href = `success.html?orderId=${encodeURIComponent(updatedOrder.orderId)}`;
                    return;
                }

                if (outcome === "FAILED" || updatedOrder.paymentStatus === "FAILED") {
                    setSimOutcomeBanner(
                        "error",
                        updatedOrder.paymentNote || "Simulated payment failed. Your order was not confirmed and your cart items remain preserved. You can retry payment now."
                    );
                    if (simPostCancelActionsEl) simPostCancelActionsEl.hidden = false;
                    await syncCartCount();
                } else {
                    setSimOutcomeBanner(
                        "info",
                        updatedOrder.paymentNote || "Simulated payment was cancelled. No confirmation occurred and your cart remains preserved."
                    );
                    if (simPostCancelActionsEl) simPostCancelActionsEl.hidden = false;
                    await syncCartCount();
                }
            } catch (error) {
                const msg = toFriendlyApiError(
                    error,
                    "Payment service unavailable. Please check the backend connection and try again."
                );
                setSimOutcomeBanner("error", msg);
            } finally {
                isProcessingPayment = false;
                if (!paymentCompleted) {
                    setSimButtonsDisabled(false);
                }
            }
        }

        async function prefillCheckoutFromAccount() {
            if (!document.getElementById("navAccountLink")) return;
            try {
                const res = await fetch(`${getApiBase()}/auth/me`, { credentials: "include" });
                if (!res.ok) return;
                const authData = await res.json();
                if (!authData || !authData.authenticated) return;

                const profRes = await fetch(`${getApiBase()}/account/profile`, { credentials: "include" });
                const user = (profRes.ok ? await profRes.json() : authData.user) || authData.user;
                if (!user) return;

                if (customerNameInput && !customerNameInput.value) customerNameInput.value = user.fullName || "";
                if (mobileInput && !mobileInput.value) mobileInput.value = user.phone || "";
                if (emailInput && !emailInput.value) emailInput.value = user.email || "";
                if (addressInput && !addressInput.value) addressInput.value = user.defaultAddress || "";
                if (cityInput && !cityInput.value) cityInput.value = user.city || "";
                if (stateInput && !stateInput.value) stateInput.value = user.state || "";
                if (pincodeInput && !pincodeInput.value) pincodeInput.value = user.pincode || "";
            } catch (_err) {
                // Guest checkout continues smoothly when unauthenticated or offline
            }
        }

        async function loadCheckoutInitialState() {
            setStatusBanner(null, "");
            prefillCheckoutFromAccount();

            let loadedCart = null;
            try {
                loadedCart = await fetchCartApi();
                renderCheckoutSummary(loadedCart);
            } catch (error) {
                const msg = toFriendlyApiError(
                    error,
                    /localhost|127\.0\.0\.1/i.test(String(getApiBase() || ""))
                        ? "Unable to load your cart from the backend. Please start MySQL and Spring Boot (http://localhost:8080) and retry."
                        : "Unable to load your cart from the JewelWise service right now. Please retry."
                );
                setStatusBanner("error", msg);
                resetSummaryForUnavailableState(msg);
            }

            const savedSession = readCheckoutSession();
            if (savedSession && savedSession.orderId) {
                try {
                    const existingOrder = await fetchOrderApi(savedSession.orderId);
                    if (existingOrder && existingOrder.orderStatus === "CONFIRMED" && existingOrder.paymentStatus === "SUCCESS") {
                        clearCheckoutSession();
                        await syncCartCount();
                        window.location.href = `success.html?orderId=${encodeURIComponent(existingOrder.orderId)}`;
                        return;
                    }
                    const currentCartSig = loadedCart ? computeCartItemsSignature(loadedCart) : null;
                    const cartStillMatches = !currentCartSig || !savedSession.cartItemsSignature || savedSession.cartItemsSignature === currentCartSig;
                    if (existingOrder && cartStillMatches && ["PENDING_PAYMENT", "PAYMENT_FAILED", "CANCELLED"].includes(existingOrder.orderStatus)) {
                        enterSimulatedPaymentStage(existingOrder);
                        return;
                    }
                    if (!cartStillMatches) {
                        clearCheckoutSession();
                    }
                } catch (_err) {
                    // Saved order no longer valid or backend unreachable; stay on checkout form
                }
            }
        }

        [customerNameInput, mobileInput, emailInput, addressInput, cityInput, stateInput, pincodeInput].forEach(el => {
            if (!el) return;
            el.addEventListener("input", function () {
                el.classList.remove("is-invalid");
                if (formErrorEl && !formErrorEl.hidden) {
                    setFormError("");
                }
            });
        });

        form.addEventListener("submit", async function (event) {
            event.preventDefault();
            if (isSubmittingOrder) return;

            setFormError("");
            setStatusBanner(null, "");

            const values = validateCheckoutFields();
            if (!values) return;

            isSubmittingOrder = true;
            const originalLabel = submitBtn ? submitBtn.textContent : "Continue to Payment";
            if (submitBtn) {
                submitBtn.disabled = true;
                submitBtn.textContent = "Creating Order...";
            }

            try {
                const latestCart = await fetchCartApi();
                renderCheckoutSummary(latestCart);

                const availableLatest = Array.isArray(latestCart.items) ? latestCart.items.filter(i => i && i.available !== false) : [];
                const unavailableLatest = (Array.isArray(latestCart.unavailableItems) ? latestCart.unavailableItems : [])
                    .concat(Array.isArray(latestCart.items) ? latestCart.items.filter(i => i && i.available === false) : []);

                if (availableLatest.length === 0) {
                    setFormError("Your cart is empty. Please add jewellery pieces before creating an order.");
                    return;
                }
                if (unavailableLatest.length > 0) {
                    setFormError("Your cart contains unavailable items. Please remove them in your Cart before checking out.");
                    return;
                }

                const cartItemsSignature = computeCartItemsSignature(latestCart);
                const attemptSignature = computeCheckoutSignature(latestCart, values);
                const idempotencyKey = getOrCreateAttemptKey(attemptSignature, cartItemsSignature);

                const order = await createOrderApi({
                    idempotencyKey: idempotencyKey,
                    cartToken: getCartToken(),
                    customerName: values.customerName,
                    email: values.email,
                    phone: values.phone,
                    deliveryAddress: values.deliveryAddress,
                    city: values.city,
                    state: values.state,
                    pincode: values.pincode,
                    paymentMethod: values.paymentMethod
                });

                writeCheckoutSession({
                    idempotencyKey: order.idempotencyKey || idempotencyKey,
                    attemptSignature: attemptSignature,
                    cartItemsSignature: cartItemsSignature,
                    orderId: order.orderId
                });

                enterSimulatedPaymentStage(order);
            } catch (error) {
                if (error && error.fields) {
                    const fieldMap = {
                        customerName: customerNameInput,
                        phone: mobileInput,
                        email: emailInput,
                        deliveryAddress: addressInput,
                        city: cityInput,
                        state: stateInput,
                        pincode: pincodeInput
                    };
                    const firstField = Object.keys(error.fields)[0];
                    if (firstField && fieldMap[firstField]) {
                        fieldMap[firstField].classList.add("is-invalid");
                        if (typeof fieldMap[firstField].focus === "function") fieldMap[firstField].focus();
                    }
                }
                const msg = toFriendlyApiError(
                    error,
                    "Unable to create your order because the backend service is unavailable. Please ensure Spring Boot is running."
                );
                setFormError(msg);
            } finally {
                isSubmittingOrder = false;
                if (submitBtn) {
                    submitBtn.textContent = originalLabel;
                    const canSubmit = activeCart && Array.isArray(activeCart.items) && activeCart.items.length > 0
                        && (!activeCart.unavailableItems || activeCart.unavailableItems.length === 0);
                    submitBtn.disabled = !canSubmit;
                }
            }
        });

        simSection.querySelectorAll("[data-sim-method]").forEach(btn => {
            btn.addEventListener("click", function () {
                if (isProcessingPayment) return;
                updateSimulatedMethodUI(this.getAttribute("data-sim-method"));
            });
        });

        if (simPaySuccessBtn) {
            simPaySuccessBtn.addEventListener("click", () => handleSimulatedPaymentOutcome("SUCCESS"));
        }
        if (simPayFailBtn) {
            simPayFailBtn.addEventListener("click", () => handleSimulatedPaymentOutcome("FAILED"));
        }
        if (simPayCancelBtn) {
            simPayCancelBtn.addEventListener("click", () => handleSimulatedPaymentOutcome("CANCELLED"));
        }
        if (simRetryBtn) {
            simRetryBtn.addEventListener("click", function () {
                setSimOutcomeBanner("info", "Ready to retry payment. Choose your preferred simulated method above and click Confirm Payment (Success).");
                if (simPaySuccessBtn && typeof simPaySuccessBtn.focus === "function") {
                    simPaySuccessBtn.focus();
                }
            });
        }
        if (simBackToCheckoutBtn) {
            simBackToCheckoutBtn.addEventListener("click", async function () {
                currentOrder = null;
                simSection.hidden = true;
                if (formWrapper) formWrapper.hidden = false;
                try {
                    const cart = await fetchCartApi();
                    renderCheckoutSummary(cart);
                } catch (_err) {
                    // Ignore refresh error when returning to form
                }
            });
        }

        loadCheckoutInitialState();
    }

    // ======================================
    // ORDER CONFIRMATION PAGE (success.html)
    // ======================================

    function initSuccessPage() {
        const orderIdEl = document.getElementById("orderId");
        const paymentStatusEl = document.getElementById("paymentStatus");
        const itemsEl = document.getElementById("confirmedOrderItems");
        const totalEl = document.getElementById("successTotal");
        const deliveryEl = document.getElementById("deliveryDetails");
        if (!orderIdEl || !paymentStatusEl || !itemsEl || !totalEl || !deliveryEl) return;

        const eyebrowEl = document.getElementById("successEyebrow");
        const heroTitleEl = document.getElementById("successHeroTitle");
        const heroSubtitleEl = document.getElementById("successHeroSubtitle");
        const statusIconEl = document.getElementById("successStatusIcon");
        const detailsCardEl = document.getElementById("successDetailsCard");
        const errorCardEl = document.getElementById("successErrorCard");
        const errorTitleEl = document.getElementById("successErrorTitle");
        const errorMsgEl = document.getElementById("successErrorMessage");
        const retryCheckoutLink = document.getElementById("successRetryCheckoutLink");

        const orderStatusEl = document.getElementById("orderStatusDisplay");
        const paymentMethodEl = document.getElementById("paymentMethodDisplay");
        const paymentRefEl = document.getElementById("paymentReferenceDisplay");
        const orderDateEl = document.getElementById("orderDateDisplay");
        const paymentDemoNoteEl = document.getElementById("paymentDemoNote");
        const subtotalEl = document.getElementById("successSubtotal");
        const deliveryFeeEl = document.getElementById("successDeliveryFee");

        function showConfirmationError(title, message, allowRetryCheckout) {
            if (eyebrowEl) eyebrowEl.textContent = "ORDER STATUS";
            if (heroTitleEl) heroTitleEl.textContent = title;
            if (heroSubtitleEl) heroSubtitleEl.textContent = message;
            if (statusIconEl) statusIconEl.hidden = true;
            if (detailsCardEl) detailsCardEl.hidden = true;
            if (errorCardEl) errorCardEl.hidden = false;
            if (errorTitleEl) errorTitleEl.textContent = title;
            if (errorMsgEl) errorMsgEl.textContent = message;
            if (retryCheckoutLink) retryCheckoutLink.hidden = !allowRetryCheckout;
        }

        async function verifyAndRenderOrder() {
            const params = new URLSearchParams(window.location.search);
            const rawOrderId = (params.get("orderId") || "").trim();

            if (!rawOrderId) {
                showConfirmationError(
                    "Order Reference Missing",
                    "No confirmed order ID was found in the page URL. Please complete checkout first.",
                    true
                );
                return;
            }

            try {
                const order = await fetchOrderApi(rawOrderId);
                const isConfirmed = order && order.orderStatus === "CONFIRMED" && order.paymentStatus === "SUCCESS";

                if (!isConfirmed) {
                    const statusText = order && order.orderStatus ? order.orderStatus : "UNCONFIRMED";
                    const payText = order && order.paymentStatus ? order.paymentStatus : "PENDING";
                    showConfirmationError(
                        "Order Not Confirmed",
                        `Order ${rawOrderId} currently has status ${statusText} (payment: ${payText}). Please return to checkout to complete your simulated payment.`,
                        true
                    );
                    return;
                }

                try {
                    window.sessionStorage.removeItem(CHECKOUT_SESSION_KEY);
                } catch (_err) { /* ignore */ }

                if (eyebrowEl) eyebrowEl.textContent = "THANK YOU FOR SHOPPING WITH US";
                if (heroTitleEl) heroTitleEl.textContent = "Your Order is Confirmed!";
                if (heroSubtitleEl) {
                    heroSubtitleEl.textContent = order.simulatedDemo
                        ? "Academic demonstration order verified by the JewelWise backend."
                        : "Your JewelWise order has been confirmed.";
                }
                if (statusIconEl) statusIconEl.hidden = false;
                if (errorCardEl) errorCardEl.hidden = true;
                if (detailsCardEl) detailsCardEl.hidden = false;

                orderIdEl.textContent = order.orderId;
                if (orderStatusEl) orderStatusEl.textContent = order.orderStatus;
                paymentStatusEl.textContent = order.paymentStatus;
                if (paymentMethodEl) paymentMethodEl.textContent = formatPaymentMethodLabel(order.paymentMethod);
                if (paymentRefEl) paymentRefEl.textContent = order.paymentReference || "Simulated Reference";
                if (orderDateEl) orderDateEl.textContent = formatOrderTimestamp(order.createdAt);

                if (paymentDemoNoteEl) {
                    if (order.paymentNote || order.simulatedDemo) {
                        paymentDemoNoteEl.hidden = false;
                        paymentDemoNoteEl.textContent = order.paymentNote || "Simulated academic demonstration transaction.";
                    } else {
                        paymentDemoNoteEl.hidden = true;
                    }
                }

                const items = Array.isArray(order.items) ? order.items : [];
                itemsEl.innerHTML = items.map(item => `
                    <div class="success-order-item">
                        <div class="success-item-media ${resolveProductImageUrl(item.imageUrl) ? "" : "shop-svg-wrap"}">
                            ${renderOrderItemMedia(item.imageUrl, item.productName, item.productName)}
                        </div>
                        <div class="success-item-info">
                            <strong>${escapeHtml(item.productName)}</strong>
                            <span>Quantity: ${escapeHtml(item.quantity)} &times; ${escapeHtml(formatInrCurrency(item.unitPrice))}</span>
                        </div>
                        <strong class="success-item-total">${escapeHtml(formatInrCurrency(item.lineTotal))}</strong>
                    </div>
                `).join("");

                if (subtotalEl) subtotalEl.textContent = formatInrCurrency(order.subtotal);
                if (deliveryFeeEl) {
                    deliveryFeeEl.textContent = Number(order.deliveryFee) === 0 ? "FREE" : formatInrCurrency(order.deliveryFee);
                }
                totalEl.textContent = formatInrCurrency(order.totalAmount);

                deliveryEl.innerHTML = `
                    <p><strong>${escapeHtml(order.customerName)}</strong></p>
                    <p>${escapeHtml(order.deliveryAddress)}</p>
                    <p>${escapeHtml(order.city)}, ${escapeHtml(order.state)} &ndash; ${escapeHtml(order.pincode)}</p>
                    <p>Mobile: ${escapeHtml(order.phone)} &bull; Email: ${escapeHtml(order.email)}</p>
                `;

                await syncCartCount();
            } catch (error) {
                const msg = error.message && !error.message.includes("Failed to fetch")
                    ? error.message
                    : "Unable to verify your order because the JewelWise backend service is unavailable.";
                showConfirmationError("Unable to Verify Order", msg, false);
            }
        }

        verifyAndRenderOrder();
    }

    // ======================================
    // JEWELWISE AI CHATBOT WIDGET (GLOBAL)
    // ======================================

    const CHAT_STORAGE_KEY = "jewelwise_ai_chat_history_v1";
    const MAX_CHAT_HISTORY_TURNS = 10;
    const CHAT_WELCOME_MESSAGE =
        "Welcome to JewelWise AI! Ask about precious metals, diamonds & 4Cs, jewellery care, how JewelWise scoring & filters work, or our 70-piece catalogue.";
    const CHAT_STARTER_PROMPTS = [
        "Gold rings under ₹15,000",
        "Solid gold vs gold-plated?",
        "Why is platinum costlier than silver?",
        "What are the 4Cs of diamonds?",
        "How do recommendations work?"
    ];

    function sanitizeChatNavUrl(rawUrl) {
        if (!rawUrl || typeof rawUrl !== "string") return "shop.html";
        const trimmed = rawUrl.trim();
        if (/^(index|shop|recommend|about|cart|checkout|success|account|admin)\.html(\?[A-Za-z0-9_=&%.\-+]*)?$/.test(trimmed)) {
            return trimmed;
        }
        return "shop.html";
    }

    function sanitizeChatImageUrl(rawUrl) {
        const resolved = resolveProductImageUrl(rawUrl);
        if (!resolved) return "";
        if (/^(?:assets\/products\/[A-Za-z0-9._-]+|(?:https?:\/\/[^\s/]+)?\/api\/products\/images\/[A-Za-z0-9._-]+(?:\?[^\s]*)?|https?:\/\/\S+)$/i.test(resolved)) {
            return resolved;
        }
        return "";
    }

    function normalizeChatPunctuation(rawText) {
        if (!rawText) return "";
        return String(rawText)
            .replace(/\u00e2\u20ac\u201d/g, "—")
            .replace(/\u00e2\u20ac\u201c/g, "–")
            .replace(/\u00e2\u20ac\u2122/g, "’")
            .replace(/\u00e2\u20ac\u0153/g, "“")
            .replace(/\u00e2\u20ac\u009d/g, "”")
            .replace(/\u00e2\u20ac\u00a2/g, "•")
            .replace(/\u00c2\u00a0/g, " ");
    }

    function formatChatReplyHtml(rawText) {
        const escaped = escapeHtml(normalizeChatPunctuation(rawText || ""));
        return escaped
            .replace(/\*\*([^*]{1,120})\*\*/g, "<strong>$1</strong>")
            .replace(/\r?\n/g, "<br>");
    }

    function isLoadedCatalogueProduct(productId) {
        if (!productId || typeof SAMPLE_PRODUCTS === "undefined" || !Array.isArray(SAMPLE_PRODUCTS)) {
            return false;
        }
        return SAMPLE_PRODUCTS.some(p => p && p.id === productId);
    }

    function registerChatProductsInCatalogue(resp) {
        if (!resp || typeof SAMPLE_PRODUCTS === "undefined" || !Array.isArray(SAMPLE_PRODUCTS)) {
            return;
        }
        const items = [];
        if (Array.isArray(resp.recommendedItems)) {
            resp.recommendedItems.forEach(item => {
                if (item && item.product) items.push(item.product);
            });
        }
        if (Array.isArray(resp.suggestions)) {
            resp.suggestions.forEach(p => {
                if (p && p.id) items.push(p);
            });
        }
        items.forEach(raw => {
            if (!raw || !raw.id) return;
            const pid = String(raw.id).trim();
            if (!pid || SAMPLE_PRODUCTS.some(existing => existing && existing.id === pid)) return;
            if (window.JewelWiseCatalogue && typeof window.JewelWiseCatalogue.toProduct === "function") {
                SAMPLE_PRODUCTS.push(window.JewelWiseCatalogue.toProduct(raw));
            }
        });
    }

    function formatAssistantHistoryTurn(resp) {
        const replyText = resp && typeof resp.reply === "string" ? resp.reply.trim() : "";
        const items = [];
        const seen = new Set();
        const collect = (p) => {
            if (!p || !p.id) return;
            const pid = String(p.id).trim().toUpperCase();
            if (!pid || seen.has(pid)) return;
            seen.add(pid);
            items.push({ id: pid, name: p.name ? String(p.name).trim() : "" });
        };
        if (resp && Array.isArray(resp.recommendedItems)) {
            resp.recommendedItems.forEach(item => collect(item && item.product ? item.product : item));
        }
        if (resp && Array.isArray(resp.suggestions)) {
            resp.suggestions.forEach(collect);
        }
        const missing = items.filter(it => !replyText.toUpperCase().includes(it.id));
        if (missing.length === 0) {
            return replyText.slice(0, 800);
        }
        const tag = `[Products shown: ${missing.map(it => it.name ? `${it.id} (${it.name})` : it.id).join(", ")}]`;
        const maxReplyLen = Math.max(0, 800 - tag.length - 1);
        const trimmedReply = replyText.length > maxReplyLen
            ? replyText.slice(0, maxReplyLen).trimEnd()
            : replyText;
        return trimmedReply ? `${trimmedReply} ${tag}` : tag.slice(0, 800);
    }

    async function sendChatApi(messageText, historyTurns, contextProductId) {
        const payload = {
            message: String(messageText || "").trim().slice(0, 800),
            history: Array.isArray(historyTurns)
                ? historyTurns
                    .filter(t => t && (t.role === "user" || t.role === "assistant") && t.content)
                    .slice(-MAX_CHAT_HISTORY_TURNS)
                    .map(t => ({ role: t.role, content: String(t.content).trim().slice(0, 800) }))
                : []
        };
        if (contextProductId && typeof contextProductId === "string" && contextProductId.trim()) {
            payload.contextProductId = contextProductId.trim().toUpperCase().slice(0, 32);
        }

        let timeoutId = null;
        const fetchOptions = {
            method: "POST",
            credentials: "include",
            headers: {
                "Content-Type": "application/json",
                "X-Requested-With": "XMLHttpRequest"
            },
            body: JSON.stringify(payload)
        };

        if (typeof AbortController === "function") {
            const controller = new AbortController();
            fetchOptions.signal = controller.signal;
            timeoutId = setTimeout(() => controller.abort(), 35000);
        }

        try {
            const response = await fetch(`${getApiBase()}/chat`, fetchOptions);
            if (!response.ok) {
                throw await extractApiErrorMessage(
                    response,
                    response.status === 429
                        ? "JewelWise AI is handling many requests right now. Please try again shortly."
                        : `Unable to reach JewelWise AI (HTTP ${response.status}).`
                );
            }
            const data = await response.json();
            if (!data || typeof data.reply !== "string" || !data.reply.trim()) {
                throw new Error("Received an incomplete response from JewelWise AI.");
            }
            return data;
        } catch (err) {
            if (err && err.name === "AbortError") {
                throw new Error("JewelWise AI took too long to respond. Please retry.");
            }
            throw err;
        } finally {
            if (timeoutId !== null) clearTimeout(timeoutId);
        }
    }

    function initChatbotWidget() {
        if (
            typeof document === "undefined"
            || !document.body
            || typeof document.createElement !== "function"
            || typeof document.body.appendChild !== "function"
        ) {
            return;
        }
        if (document.getElementById("jwChatbotRoot")) return;

        const root = document.createElement("aside");
        root.id = "jwChatbotRoot";
        root.className = "jw-chatbot-root";
        root.setAttribute("aria-label", "JewelWise AI Assistant");
        root.innerHTML = `
            <button
                type="button"
                id="jwChatLauncher"
                class="jw-chat-launcher"
                aria-expanded="false"
                aria-controls="jwChatPanel"
                aria-label="Open JewelWise AI Jewellery Assistant">
                <span class="jw-chat-launcher-icon" aria-hidden="true">&#10024;</span>
                <span class="jw-chat-launcher-text">JewelWise AI</span>
            </button>
            <section
                id="jwChatPanel"
                class="jw-chat-panel"
                role="dialog"
                aria-modal="false"
                aria-labelledby="jwChatTitle"
                hidden>
                <header class="jw-chat-header">
                    <div class="jw-chat-brand">
                        <span class="jw-chat-avatar" aria-hidden="true">JW</span>
                        <div>
                            <h2 id="jwChatTitle" class="jw-chat-title">JewelWise AI</h2>
                            <span id="jwChatModeBadge" class="jw-chat-mode-badge">Jewellery Consultant</span>
                        </div>
                    </div>
                    <div class="jw-chat-header-actions">
                        <button type="button" id="jwChatClearBtn" class="jw-chat-icon-btn" title="Clear conversation" aria-label="Clear conversation">Clear</button>
                        <button type="button" id="jwChatCloseBtn" class="jw-chat-icon-btn" title="Close assistant" aria-label="Close assistant">&times;</button>
                    </div>
                </header>

                <div id="jwChatMessages" class="jw-chat-messages" aria-live="polite"></div>

                <div id="jwChatTyping" class="jw-chat-typing" hidden>
                    <span class="jw-typing-dots" aria-hidden="true"><span></span><span></span><span></span></span>
                    <span>Consulting JewelWise catalogue...</span>
                </div>

                <div id="jwChatErrorBar" class="jw-chat-error-bar" hidden>
                    <span id="jwChatErrorText">Unable to reach JewelWise AI.</span>
                    <button type="button" id="jwChatRetryBtn" class="jw-chat-retry-btn">Retry</button>
                </div>

                <form id="jwChatForm" class="jw-chat-form" novalidate>
                    <label for="jwChatInput" class="sr-only">Ask JewelWise AI about jewellery, prices, materials, or trade-offs</label>
                    <textarea
                        id="jwChatInput"
                        class="jw-chat-input"
                        rows="1"
                        maxlength="800"
                        placeholder="Ask about rings, gold purity, budgets..."
                        autocomplete="off"></textarea>
                    <button type="submit" id="jwChatSendBtn" class="jw-chat-send-btn">Send</button>
                </form>
            </section>
        `;

        document.body.appendChild(root);

        const launcherBtn = document.getElementById("jwChatLauncher");
        const panel = document.getElementById("jwChatPanel");
        const closeBtn = document.getElementById("jwChatCloseBtn");
        const clearBtn = document.getElementById("jwChatClearBtn");
        const modeBadge = document.getElementById("jwChatModeBadge");
        const messagesEl = document.getElementById("jwChatMessages");
        const typingEl = document.getElementById("jwChatTyping");
        const errorBar = document.getElementById("jwChatErrorBar");
        const errorTextEl = document.getElementById("jwChatErrorText");
        const retryBtn = document.getElementById("jwChatRetryBtn");
        const form = document.getElementById("jwChatForm");
        const inputEl = document.getElementById("jwChatInput");
        const sendBtn = document.getElementById("jwChatSendBtn");

        let isSending = false;
        let lastFailedMessage = "";
        let historyTurns = [];
        let messageRecords = [];

        function persistSessionState() {
            try {
                const payload = {
                    history: historyTurns.slice(-MAX_CHAT_HISTORY_TURNS),
                    records: messageRecords.slice(-12)
                };
                window.sessionStorage.setItem(CHAT_STORAGE_KEY, JSON.stringify(payload));
            } catch (_err) {
                // Ignore sessionStorage quota or private mode restrictions
            }
        }

        function restoreSessionState() {
            try {
                const raw = window.sessionStorage.getItem(CHAT_STORAGE_KEY);
                if (!raw) return;
                const parsed = JSON.parse(raw);
                if (parsed && Array.isArray(parsed.history)) {
                    historyTurns = parsed.history
                        .filter(t => t && (t.role === "user" || t.role === "assistant") && t.content)
                        .slice(-MAX_CHAT_HISTORY_TURNS);
                }
                if (parsed && Array.isArray(parsed.records)) {
                    messageRecords = parsed.records.slice(-12);
                }
            } catch (_err) {
                historyTurns = [];
                messageRecords = [];
            }
        }

        function scrollToBottom() {
            if (messagesEl) {
                messagesEl.scrollTop = messagesEl.scrollHeight;
            }
        }

        function setChatError(msg) {
            if (!errorBar || !errorTextEl) return;
            if (!msg) {
                errorBar.hidden = true;
                errorTextEl.textContent = "";
                return;
            }
            errorTextEl.textContent = msg;
            errorBar.hidden = false;
        }

        function setLoadingState(loading) {
            isSending = Boolean(loading);
            if (typingEl) typingEl.hidden = !isSending;
            if (sendBtn) sendBtn.disabled = isSending;
            if (inputEl) inputEl.disabled = isSending;
            if (clearBtn) clearBtn.disabled = isSending;
            if (isSending) scrollToBottom();
        }

        function updateModeIndicator(response) {
            if (!modeBadge || !response) return;
            const isGemini = response.aiPowered === true || response.mode === "gemini";
            modeBadge.textContent = isGemini ? "Gemini AI" : "Catalogue Mode";
            modeBadge.className = `jw-chat-mode-badge ${isGemini ? "is-gemini" : "is-fallback"}`;
        }

        function renderProductCardHtml(item) {
            const product = item && item.product ? item.product : item;
            if (!product || !product.id) return "";

            const pid = String(product.id);
            const name = product.name || "JewelWise Piece";
            const category = product.category || "Jewellery";
            const priceText = formatInrCurrency(product.price);
            const imgUrl = sanitizeChatImageUrl(product.imageUrl);
            const svgType = inferSvgTypeFromCategory(category);
            const purityNote = normalizeChatPunctuation(
                (item && item.materialIntegrityNote)
                || product.purityKaratage
                || (Array.isArray(product.materials) ? product.materials.join(" + ") : "")
            );
            const reasonText = normalizeChatPunctuation((item && item.reason) || "");
            const isSimilarTier = Boolean(
                item && (item.matchTier === "similar" || (item.tierLabel && /similar/i.test(String(item.tierLabel))))
            );
            const isComparisonTier = Boolean(item && item.matchTier === "comparison");
            let scoreLabel = "";
            let scoreChipClass = "jw-chat-score-chip";
            if (isSimilarTier) {
                scoreLabel = String((item && item.tierLabel) || "Similar Alternative");
                scoreChipClass += " is-similar";
            } else if (isComparisonTier) {
                scoreLabel = String((item && item.tierLabel) || "Comparison Example");
                scoreChipClass += " is-comparison";
            } else if (item && typeof item.matchScore === "number") {
                scoreLabel = `${Math.round(item.matchScore)}% ${item.tierLabel || "Match"}`;
            }
            const shopUrl = `shop.html?q=${encodeURIComponent(pid)}`;
            const canPreviewModal = Boolean(document.getElementById("productDetailsModal")) && isLoadedCatalogueProduct(pid);

            return `
                <article class="jw-chat-product-card">
                    <div class="jw-chat-product-thumb ${imgUrl ? "" : "shop-svg-wrap"}">
                        ${imgUrl
                            ? `<img src="${escapeHtml(imgUrl)}" alt="${escapeHtml(name)}" loading="lazy" data-jw-img="true" data-svg-fallback="${escapeHtml(svgType)}">`
                            : getJewellerySVG(svgType)}
                    </div>
                    <div class="jw-chat-product-info">
                        <div class="jw-chat-product-top">
                            <span class="jw-chat-product-id">${escapeHtml(pid)} &bull; ${escapeHtml(category)}</span>
                            ${scoreLabel ? `<span class="${scoreChipClass}">${escapeHtml(scoreLabel)}</span>` : ""}
                        </div>
                        <h4 class="jw-chat-product-name">${escapeHtml(name)}</h4>
                        <p class="jw-chat-product-price">${escapeHtml(priceText)}</p>
                        ${purityNote ? `<p class="jw-chat-product-material">${escapeHtml(purityNote)}</p>` : ""}
                        ${reasonText ? `<p class="jw-chat-product-reason">${escapeHtml(reasonText)}</p>` : ""}
                        <div class="jw-chat-product-actions">
                            <a href="${escapeHtml(shopUrl)}" class="jw-chat-product-link">View in Shop</a>
                            ${canPreviewModal
                                ? `<button type="button" class="jw-chat-product-modal-btn" data-chat-preview-id="${escapeHtml(pid)}">Quick View</button>`
                                : ""}
                        </div>
                    </div>
                </article>
            `;
        }

        function renderWelcomeAndStarterChips() {
            const welcomeDiv = document.createElement("div");
            welcomeDiv.className = "jw-chat-bubble is-assistant is-welcome";
            welcomeDiv.innerHTML = `
                <p>${escapeHtml(CHAT_WELCOME_MESSAGE)}</p>
                <div id="jwChatStarterChips" class="jw-chat-chips" role="group" aria-label="Suggested questions">
                    ${CHAT_STARTER_PROMPTS.map(prompt => `
                        <button type="button" class="jw-chat-chip" data-chat-prompt="${escapeHtml(prompt)}">${escapeHtml(prompt)}</button>
                    `).join("")}
                </div>
            `;
            messagesEl.appendChild(welcomeDiv);
        }

        function appendBubbleToDom(record) {
            if (!record || !messagesEl) return;
            const bubble = document.createElement("div");
            bubble.className = `jw-chat-bubble ${record.role === "user" ? "is-user" : "is-assistant"}`;

            if (record.role === "user") {
                const p = document.createElement("p");
                p.textContent = record.content || "";
                bubble.appendChild(p);
                messagesEl.appendChild(bubble);
                return;
            }

            const resp = record.response || { reply: record.content || "" };
            registerChatProductsInCatalogue(resp);
            let html = `<div class="jw-chat-reply-text">${formatChatReplyHtml(resp.reply || record.content || "")}</div>`;

            if (resp.notice) {
                html += `<p class="jw-chat-notice">${escapeHtml(normalizeChatPunctuation(resp.notice))}</p>`;
            }
            if (resp.tradeoffSummary) {
                html += `<div class="jw-chat-tradeoff-box"><strong>Trade-off Summary:</strong> ${escapeHtml(normalizeChatPunctuation(resp.tradeoffSummary))}</div>`;
            }

            const rawCardsSource = Array.isArray(resp.recommendedItems) && resp.recommendedItems.length > 0
                ? resp.recommendedItems
                : (Array.isArray(resp.suggestions) ? resp.suggestions : []);

            const isSimilarResp = resp.intent === "SIMILAR_PRODUCTS"
                || rawCardsSource.some(item => item && item.matchTier === "similar");
            const excludedRefId = (isSimilarResp && resp.referenceProductId)
                ? String(resp.referenceProductId).trim().toUpperCase()
                : "";
            const seenCardIds = new Set();
            const cardsSource = [];
            rawCardsSource.forEach(item => {
                const prod = item && item.product ? item.product : item;
                if (!prod || !prod.id) return;
                const pidUpper = String(prod.id).trim().toUpperCase();
                if (!pidUpper || (excludedRefId && pidUpper === excludedRefId) || seenCardIds.has(pidUpper)) {
                    return;
                }
                seenCardIds.add(pidUpper);
                cardsSource.push(item);
            });

            if (cardsSource.length > 0) {
                html += `<div class="jw-chat-product-list">${cardsSource.map(renderProductCardHtml).join("")}</div>`;
            }

            const links = Array.isArray(resp.quickLinks) ? resp.quickLinks : [];
            if (links.length > 0) {
                html += `<div class="jw-chat-quick-links">${links.slice(0, 3).map(link => `
                    <a href="${escapeHtml(sanitizeChatNavUrl(link.url))}" class="jw-chat-quick-link">${escapeHtml(link.label || "Browse")}</a>
                `).join("")}</div>`;
            }

            const followUps = Array.isArray(resp.followUpPrompts) ? resp.followUpPrompts : [];
            if (followUps.length > 0) {
                html += `<div class="jw-chat-chips jw-chat-followups">${followUps.slice(0, 3).map(fp => `
                    <button type="button" class="jw-chat-chip" data-chat-prompt="${escapeHtml(fp)}">${escapeHtml(fp)}</button>
                `).join("")}</div>`;
            }

            bubble.innerHTML = html;
            messagesEl.appendChild(bubble);
        }

        function renderAllMessages() {
            if (!messagesEl) return;
            messagesEl.innerHTML = "";
            renderWelcomeAndStarterChips();
            messageRecords.forEach(appendBubbleToDom);
            const lastAssistant = [...messageRecords].reverse().find(r => r.role === "assistant" && r.response);
            if (lastAssistant && lastAssistant.response) {
                updateModeIndicator(lastAssistant.response);
            } else if (modeBadge) {
                modeBadge.textContent = "Jewellery Consultant";
                modeBadge.className = "jw-chat-mode-badge";
            }
            scrollToBottom();
        }

        function openPanel() {
            if (!panel || !launcherBtn) return;
            panel.hidden = false;
            launcherBtn.setAttribute("aria-expanded", "true");
            scrollToBottom();
            if (inputEl && !inputEl.disabled && typeof inputEl.focus === "function") {
                inputEl.focus();
            }
        }

        function closePanel() {
            if (!panel || !launcherBtn) return;
            panel.hidden = true;
            launcherBtn.setAttribute("aria-expanded", "false");
        }

        function togglePanel() {
            if (!panel) return;
            if (panel.hidden) {
                openPanel();
            } else {
                closePanel();
            }
        }

        async function handleSendMessage(rawMessage, options) {
            const text = String(rawMessage || "").trim();
            if (!text || isSending) return;

            const isRetry = Boolean(options && options.isRetry);
            setChatError("");
            lastFailedMessage = "";

            const historyBeforeSend = historyTurns.slice(-MAX_CHAT_HISTORY_TURNS);

            if (!isRetry) {
                const userRecord = { role: "user", content: text };
                messageRecords.push(userRecord);
                historyTurns.push({ role: "user", content: text });
                if (historyTurns.length > MAX_CHAT_HISTORY_TURNS) {
                    historyTurns = historyTurns.slice(-MAX_CHAT_HISTORY_TURNS);
                }
                appendBubbleToDom(userRecord);
                persistSessionState();
                if (inputEl) inputEl.value = "";
            }

            setLoadingState(true);
            const activeContextId = lastViewedModalProductId || null;
            lastViewedModalProductId = null;

            try {
                const response = await sendChatApi(text, historyBeforeSend, activeContextId);
                updateModeIndicator(response);
                registerChatProductsInCatalogue(response);

                const assistantRecord = {
                    role: "assistant",
                    content: response.reply,
                    response: response
                };
                messageRecords.push(assistantRecord);
                historyTurns.push({ role: "assistant", content: formatAssistantHistoryTurn(response) });
                if (historyTurns.length > MAX_CHAT_HISTORY_TURNS) {
                    historyTurns = historyTurns.slice(-MAX_CHAT_HISTORY_TURNS);
                }
                appendBubbleToDom(assistantRecord);
                persistSessionState();
            } catch (error) {
                lastFailedMessage = text;
                const msg = toFriendlyApiError(
                    error,
                    /localhost|127\.0\.0\.1/i.test(String(getApiBase() || ""))
                        ? "Unable to reach JewelWise AI. Please ensure Spring Boot (http://localhost:8080) is running and retry."
                        : "Unable to reach JewelWise AI right now. Please try again in a moment."
                );
                setChatError(msg);
            } finally {
                setLoadingState(false);
                scrollToBottom();
            }
        }

        function clearConversation() {
            if (isSending) return;
            historyTurns = [];
            messageRecords = [];
            lastFailedMessage = "";
            setChatError("");
            try {
                window.sessionStorage.removeItem(CHAT_STORAGE_KEY);
            } catch (_err) {
                // Ignore storage errors
            }
            renderAllMessages();
            if (inputEl && typeof inputEl.focus === "function") {
                inputEl.focus();
            }
        }

        restoreSessionState();
        renderAllMessages();

        if (launcherBtn) launcherBtn.addEventListener("click", togglePanel);
        if (closeBtn) closeBtn.addEventListener("click", closePanel);
        if (clearBtn) clearBtn.addEventListener("click", clearConversation);
        if (retryBtn) {
            retryBtn.addEventListener("click", function () {
                if (lastFailedMessage) {
                    handleSendMessage(lastFailedMessage, { isRetry: true });
                }
            });
        }

        if (messagesEl) {
            messagesEl.addEventListener("click", function (event) {
                const promptBtn = event.target.closest("[data-chat-prompt]");
                if (promptBtn) {
                    const prompt = promptBtn.getAttribute("data-chat-prompt");
                    if (prompt) handleSendMessage(prompt);
                    return;
                }
                const previewBtn = event.target.closest("[data-chat-preview-id]");
                if (previewBtn) {
                    const pid = previewBtn.getAttribute("data-chat-preview-id");
                    if (pid) openProductDetailsModal(pid);
                }
            });
        }

        if (form) {
            form.addEventListener("submit", function (event) {
                event.preventDefault();
                if (!inputEl) return;
                handleSendMessage(inputEl.value);
            });
        }

        if (inputEl) {
            inputEl.addEventListener("keydown", function (event) {
                if (event.key === "Enter" && !event.shiftKey) {
                    event.preventDefault();
                    handleSendMessage(inputEl.value);
                }
            });
        }

        document.addEventListener("keydown", function (event) {
            if (event.key === "Escape" && panel && !panel.hidden) {
                closePanel();
                if (launcherBtn && typeof launcherBtn.focus === "function") {
                    launcherBtn.focus();
                }
            }
        });
    }

    async function initAccountNavStatus() {
        const accountLink = document.getElementById("navAccountLink");
        if (!accountLink) return;
        try {
            const res = await fetch(`${getApiBase()}/auth/me`, { credentials: "include" });
            if (!res.ok) return;
            const auth = await res.json();
            if (!auth || !auth.authenticated || !auth.user) {
                accountLink.textContent = "Sign In";
                const existingAdminLink = document.getElementById("navAdminLink");
                if (existingAdminLink && existingAdminLink.parentNode) {
                    existingAdminLink.parentNode.removeChild(existingAdminLink);
                }
                return;
            }
            const firstName = String(auth.user.fullName || "Account").trim().split(/\s+/)[0];
            accountLink.innerHTML = `${escapeHtml(firstName)} <span id="navNotifBadge" class="nav-notif-badge" hidden>0</span>`;

            if (String(auth.user.role || "").toUpperCase() === "ADMIN" && !document.getElementById("navAdminLink")) {
                const navEl = document.querySelector(".navbar nav");
                if (navEl && typeof document.createElement === "function") {
                    const adminAnchor = document.createElement("a");
                    adminAnchor.id = "navAdminLink";
                    adminAnchor.href = "admin.html";
                    adminAnchor.textContent = "Admin";
                    navEl.appendChild(adminAnchor);
                }
            } else if (String(auth.user.role || "").toUpperCase() !== "ADMIN") {
                const existingAdminLink = document.getElementById("navAdminLink");
                if (existingAdminLink && existingAdminLink.parentNode) {
                    existingAdminLink.parentNode.removeChild(existingAdminLink);
                }
            }

            try {
                const notifRes = await fetch(`${getApiBase()}/notifications/unread-count`, { credentials: "include" });
                if (notifRes.ok) {
                    const notifData = await notifRes.json();
                    const unread = Number(notifData && notifData.unreadCount) || 0;
                    const badge = document.getElementById("navNotifBadge");
                    if (badge && unread > 0) {
                        badge.textContent = unread > 99 ? "99+" : String(unread);
                        badge.hidden = false;
                    }
                }
            } catch (_err) {
                // Ignore unread count failure silently
            }
        } catch (_err) {
            // Keep default Account link when backend is offline
        }
    }

    window.JewelWiseUtils = {
        getApiBase,
        escapeHtml,
        formatInrCurrency,
        formatOrderTimestamp,
        formatPaymentMethodLabel,
        resolveProductImageUrl,
        renderOrderItemMedia,
        extractApiErrorMessage,
        toFriendlyApiError,
        syncCartCount,
        initAccountNavStatus
    };

    // ======================================
    // BOOTSTRAP
    // ======================================

    document.addEventListener("DOMContentLoaded", async function () {
        document.querySelectorAll('[data-action="go-back"]').forEach(button => {
            button.addEventListener("click", function () {
                if (window.history.length > 1 && document.referrer && new URL(document.referrer).origin === window.location.origin) {
                    window.history.back();
                } else {
                    window.location.href = "index.html";
                }
            });
        });

        document.querySelectorAll("[data-search-toggle]").forEach(button => {
            button.addEventListener("click", () => {
                const form = button.parentElement.querySelector("[data-header-search-form]");
                if (!form) return;
                form.hidden = !form.hidden;
                button.setAttribute("aria-expanded", String(!form.hidden));
                if (!form.hidden) form.querySelector("input")?.focus();
            });
        });

        const isCart = Boolean(document.getElementById("cartItems") && document.getElementById("cartSummary"));
        const isCheckout = Boolean(document.getElementById("checkoutForm") && document.getElementById("simulatedPaymentSection"));
        if (!isCart && !isCheckout) {
            syncCartCount();
        }
        initAccountNavStatus();

        initChatbotWidget();

        const isHome = Boolean(document.getElementById("homeCollectionGrid"));
        const isShop = Boolean(document.getElementById("shopProductGrid"));
        const isRecommend = Boolean(document.getElementById("recommendationForm"));
        let usedFallbackSamples = false;

        if (window.JewelWiseCatalogue && (isHome || isShop || isRecommend)) {
            try {
                await window.JewelWiseCatalogue.load();
            } catch (error) {
                console.error("JewelWise database catalogue could not be loaded:", error);
                usedFallbackSamples = true;

                if (isShop) {
                    const message = document.getElementById("shopCountText");
                    if (message) message.textContent = "Database connection unavailable. Start MySQL and the JewelWise backend, then refresh this page.";
                    const grid = document.getElementById("shopProductGrid");
                    if (grid) grid.innerHTML = '<div class="empty-search-state"><h3>Catalogue temporarily unavailable</h3><p>JewelWise could not connect to its database API. Please start MySQL and the Spring Boot backend, then refresh.</p></div>';
                    initProductDetailsModal();
                    return;
                }

                if (isRecommend) {
                    const noticeEl = document.getElementById("recSourceNotice");
                    if (noticeEl) {
                        noticeEl.hidden = false;
                        noticeEl.innerHTML = "<strong>Offline Notice:</strong> Live database API could not be reached. Evaluating the built-in 15-item academic sample dataset instead.";
                    }
                }
            }
        }

        initProductDetailsModal();
        initHomepageCollections(usedFallbackSamples);
        initShopPage();
        initRecommendationPage();
        initOutfitPreview();
        initCartPage();
        initCheckoutPage();
        initSuccessPage();
    });
})();
