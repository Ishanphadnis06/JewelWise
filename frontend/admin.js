// ======================================
// JEWELWISE ADMIN DASHBOARD CONTROLLER
// ======================================

(function () {
    "use strict";

    function getUtils() {
        return window.JewelWiseUtils || {
            getApiBase: () => window.JEWELWISE_API_BASE || "http://localhost:8080/api",
            escapeHtml: (v) => String(v == null ? "" : v)
                .replace(/&/g, "&amp;")
                .replace(/</g, "&lt;")
                .replace(/>/g, "&gt;")
                .replace(/"/g, "&quot;")
                .replace(/'/g, "&#39;"),
            formatInrCurrency: (n) => `₹${Number(n || 0).toLocaleString("en-IN")}`,
            formatOrderTimestamp: (s) => String(s || "Just now"),
            formatPaymentMethodLabel: (m) => String(m || "Simulated Payment"),
            resolveProductImageUrl: (u) => String(u || ""),
            renderOrderItemMedia: () => "",
            toFriendlyApiError: (e, fb) => (e && e.message) || fb || "Request failed.",
            extractApiErrorMessage: async (res, fb) => new Error(fb || `HTTP ${res.status}`),
            initAccountNavStatus: async () => {}
        };
    }

    async function apiRequest(path, options) {
        const u = getUtils();
        const opts = options || {};
        const method = (opts.method || "GET").toUpperCase();
        const headers = Object.assign({}, opts.headers || {});
        if (method !== "GET" && method !== "HEAD") {
            headers["X-Requested-With"] = "XMLHttpRequest";
        }
        if (opts.body && !(opts.body instanceof FormData) && !headers["Content-Type"]) {
            headers["Content-Type"] = "application/json";
        }
        const res = await fetch(`${u.getApiBase()}${path}`, {
            method,
            credentials: "include",
            headers,
            body: opts.body
        });
        if (!res.ok) {
            throw await u.extractApiErrorMessage(res, `Request failed (HTTP ${res.status}).`);
        }
        return res.json();
    }

    const ALLOWED_ORDER_STATUSES = [
        "PENDING_PAYMENT", "PAYMENT_FAILED", "CONFIRMED",
        "PROCESSING", "PACKED", "SHIPPED", "OUT_FOR_DELIVERY",
        "DELIVERED", "CANCELLED"
    ];

    function initAdminPage() {
        const workspace = document.getElementById("adminWorkspace");
        const bootstrapSection = document.getElementById("adminBootstrapSection");
        const loginSection = document.getElementById("adminLoginSection");
        if (!workspace || !bootstrapSection || !loginSection) return;

        const u = getUtils();
        const globalBanner = document.getElementById("adminGlobalBanner");
        const bootstrapForm = document.getElementById("adminBootstrapForm");
        const bootstrapError = document.getElementById("bootstrapErrorBanner");
        const adminLoginForm = document.getElementById("adminLoginForm");
        const adminLoginError = document.getElementById("adminLoginErrorBanner");
        const forbiddenNotice = document.getElementById("adminForbiddenNotice");

        const identityHeading = document.getElementById("adminIdentityHeading");
        const identityEmail = document.getElementById("adminIdentityEmail");
        const logoutBtn = document.getElementById("adminLogoutBtn");
        const refreshAllBtn = document.getElementById("adminRefreshAllBtn");

        const kpiTotalProducts = document.getElementById("kpiTotalProducts");
        const kpiActiveProductsMeta = document.getElementById("kpiActiveProductsMeta");
        const kpiStockAlerts = document.getElementById("kpiStockAlerts");
        const kpiStockAlertsMeta = document.getElementById("kpiStockAlertsMeta");
        const kpiTotalOrders = document.getElementById("kpiTotalOrders");
        const kpiPaidOrdersMeta = document.getElementById("kpiPaidOrdersMeta");
        const kpiConfirmedRevenue = document.getElementById("kpiConfirmedRevenue");
        const kpiCustomersMeta = document.getElementById("kpiCustomersMeta");
        const lowStockBanner = document.getElementById("adminLowStockBanner");

        const productSearchEl = document.getElementById("adminProductSearch");
        const productCatEl = document.getElementById("adminProductCatFilter");
        const productAvailEl = document.getElementById("adminProductAvailFilter");
        const productsTableWrap = document.getElementById("adminProductsTableWrap");
        const openNewProductBtn = document.getElementById("openNewProductBtn");

        const orderSearchEl = document.getElementById("adminOrderSearch");
        const orderStatusEl = document.getElementById("adminOrderStatusFilter");
        const ordersTableWrap = document.getElementById("adminOrdersTableWrap");
        const orderDrawer = document.getElementById("adminOrderDetailDrawer");
        const orderDrawerTitle = document.getElementById("adminOrderDrawerTitle");
        const orderDrawerBody = document.getElementById("adminOrderDrawerBody");
        const closeOrderDrawerBtn = document.getElementById("closeAdminOrderDrawerBtn");

        const customerSearchEl = document.getElementById("adminCustomerSearch");
        const customersTableWrap = document.getElementById("adminCustomersTableWrap");

        const productModal = document.getElementById("adminProductModal");
        const closeProductModalBtn = document.getElementById("closeAdminProductModalBtn");
        const cancelProductBtn = document.getElementById("cancelAdminProductBtn");
        const productForm = document.getElementById("adminProductForm");
        const productModalTitle = document.getElementById("adminProductModalTitle");
        const productFormError = document.getElementById("adminProductFormError");
        const prodImageUrlInput = document.getElementById("prodImageUrlInput");
        const prodImageFileInput = document.getElementById("prodImageFileInput");
        const prodUploadStatus = document.getElementById("prodUploadStatus");
        const prodImagePreviewWrap = document.getElementById("prodImagePreviewWrap");

        let cachedProducts = [];
        let editingProductId = null;

        function setBanner(el, type, msg) {
            if (!el) return;
            if (!msg) {
                el.hidden = true;
                el.textContent = "";
                el.className = el.classList.contains("form-error-banner") ? "form-error-banner" : "jw-status-banner";
                return;
            }
            el.hidden = false;
            if (!el.classList.contains("form-error-banner")) {
                el.className = `jw-status-banner ${type === "error" ? "is-error" : type === "success" ? "is-success" : "is-info"}`;
            }
            el.textContent = msg;
        }

        function switchAdminTab(tabName) {
            document.querySelectorAll("[data-admin-tab]").forEach(btn => {
                const active = btn.getAttribute("data-admin-tab") === tabName;
                btn.classList.toggle("active", active);
                btn.setAttribute("aria-selected", String(active));
            });
            const panels = {
                products: document.getElementById("adminProductsPanel"),
                orders: document.getElementById("adminOrdersPanel"),
                customers: document.getElementById("adminCustomersPanel")
            };
            Object.keys(panels).forEach(k => {
                if (panels[k]) panels[k].hidden = (k !== tabName);
            });
        }

        function showGate(mode, message) {
            bootstrapSection.hidden = (mode !== "bootstrap");
            loginSection.hidden = (mode !== "login");
            workspace.hidden = (mode !== "workspace");
            if (forbiddenNotice) {
                if (mode === "login" && message) {
                    forbiddenNotice.hidden = false;
                    forbiddenNotice.textContent = message;
                } else {
                    forbiddenNotice.hidden = true;
                    forbiddenNotice.textContent = "";
                }
            }
        }

        async function loadDashboardStats() {
            const stats = await apiRequest("/admin/stats");
            if (kpiTotalProducts) kpiTotalProducts.textContent = String(stats.totalProducts || 0);
            if (kpiActiveProductsMeta) {
                kpiActiveProductsMeta.textContent = `${stats.activeProducts || 0} active • ${stats.inactiveProducts || 0} inactive`;
            }
            if (kpiStockAlerts) kpiStockAlerts.textContent = `${stats.outOfStockProducts || 0} / ${stats.lowStockCount || 0}`;
            if (kpiStockAlertsMeta) {
                kpiStockAlertsMeta.textContent = `${stats.outOfStockProducts || 0} out of stock, ${stats.lowStockCount || 0} <= 5 units`;
            }
            if (kpiTotalOrders) kpiTotalOrders.textContent = String(stats.totalOrders || 0);
            if (kpiPaidOrdersMeta) kpiPaidOrdersMeta.textContent = `${stats.paidOrdersCount || 0} confirmed & paid`;
            if (kpiConfirmedRevenue) kpiConfirmedRevenue.textContent = u.formatInrCurrency(stats.confirmedRevenue || 0);
            if (kpiCustomersMeta) {
                kpiCustomersMeta.textContent = `${stats.totalCustomers || 0} registered customers (${stats.activeCustomers || 0} active)`;
            }

            if (lowStockBanner) {
                const items = Array.isArray(stats.lowStockItems) ? stats.lowStockItems : [];
                if (items.length > 0) {
                    lowStockBanner.hidden = false;
                    lowStockBanner.innerHTML = `<strong>Low-Stock Alert:</strong> ${items.map(it => `${u.escapeHtml(it.id)} (${u.escapeHtml(it.name)}: ${u.escapeHtml(it.stockQuantity)} left)`).join(" • ")}`;
                } else {
                    lowStockBanner.hidden = true;
                }
            }
        }

        async function loadAdminProducts() {
            if (!productsTableWrap) return;
            const params = new URLSearchParams();
            const q = (productSearchEl?.value || "").trim();
            const cat = productCatEl?.value || "";
            const avail = productAvailEl?.value || "";
            if (q) params.set("q", q);
            if (cat) params.set("category", cat);
            if (avail !== "") params.set("available", avail);

            const rows = await apiRequest(`/admin/products${params.toString() ? `?${params.toString()}` : ""}`);
            cachedProducts = Array.isArray(rows) ? rows : [];
            if (cachedProducts.length === 0) {
                productsTableWrap.innerHTML = `<div class="cart-empty-state"><p>No products match your current filter.</p></div>`;
                return;
            }

            productsTableWrap.innerHTML = `
                <table class="admin-table">
                    <thead>
                        <tr>
                            <th>Piece</th>
                            <th>Category</th>
                            <th>Price</th>
                            <th>Stock</th>
                            <th>Status</th>
                            <th>Actions</th>
                        </tr>
                    </thead>
                    <tbody>
                        ${cachedProducts.map(p => {
                            const img = u.resolveProductImageUrl(p.imageUrl);
                            return `
                                <tr>
                                    <td>
                                        <div class="admin-prod-cell">
                                            <div class="admin-prod-thumb ${img ? "" : "shop-svg-wrap"}">
                                                ${u.renderOrderItemMedia(p.imageUrl, p.name, p.category)}
                                            </div>
                                            <div>
                                                <strong>${u.escapeHtml(p.name)}</strong>
                                                <span class="admin-subline">${u.escapeHtml(p.id)} &bull; ${u.escapeHtml(p.audience)}</span>
                                            </div>
                                        </div>
                                    </td>
                                    <td>${u.escapeHtml(p.category)}</td>
                                    <td><strong>${u.escapeHtml(u.formatInrCurrency(p.price))}</strong></td>
                                    <td>
                                        <div class="admin-stock-inline">
                                            <input type="number" min="0" value="${u.escapeHtml(p.stockQuantity)}" data-stock-input="${u.escapeHtml(p.id)}" aria-label="Stock for ${u.escapeHtml(p.id)}">
                                            <button type="button" class="secondary-button" data-save-stock="${u.escapeHtml(p.id)}">Save</button>
                                        </div>
                                    </td>
                                    <td>
                                        <span class="status-pill ${p.available ? "is-success" : "is-danger"}">${p.available ? "Active" : "Inactive"}</span>
                                    </td>
                                    <td>
                                        <div class="admin-row-actions">
                                            <button type="button" class="secondary-button" data-edit-product="${u.escapeHtml(p.id)}">Edit</button>
                                            <button type="button" class="secondary-button" data-toggle-avail="${u.escapeHtml(p.id)}" data-next-avail="${p.available ? "false" : "true"}">${p.available ? "Deactivate" : "Activate"}</button>
                                            <button type="button" class="text-danger-btn" data-delete-product="${u.escapeHtml(p.id)}">Delete</button>
                                        </div>
                                    </td>
                                </tr>
                            `;
                        }).join("")}
                    </tbody>
                </table>
            `;
        }

        async function loadAdminOrders() {
            if (!ordersTableWrap) return;
            const params = new URLSearchParams();
            const q = (orderSearchEl?.value || "").trim();
            const status = orderStatusEl?.value || "";
            if (q) params.set("q", q);
            if (status) params.set("status", status);

            const orders = await apiRequest(`/admin/orders${params.toString() ? `?${params.toString()}` : ""}`);
            if (!Array.isArray(orders) || orders.length === 0) {
                ordersTableWrap.innerHTML = `<div class="cart-empty-state"><p>No matching orders found.</p></div>`;
                return;
            }

            ordersTableWrap.innerHTML = `
                <table class="admin-table">
                    <thead>
                        <tr>
                            <th>Order ID</th>
                            <th>Customer</th>
                            <th>Total</th>
                            <th>Payment</th>
                            <th>Order Status</th>
                            <th>Manage</th>
                        </tr>
                    </thead>
                    <tbody>
                        ${orders.map(o => `
                            <tr>
                                <td>
                                    <strong>${u.escapeHtml(o.orderId)}</strong>
                                    <span class="admin-subline">${u.escapeHtml(u.formatOrderTimestamp(o.createdAt))}</span>
                                </td>
                                <td>
                                    <strong>${u.escapeHtml(o.customerName)}</strong>
                                    <span class="admin-subline">${u.escapeHtml(o.email)} &bull; ${u.escapeHtml(o.phone)}</span>
                                </td>
                                <td><strong>${u.escapeHtml(u.formatInrCurrency(o.totalAmount))}</strong></td>
                                <td>
                                    <span class="status-pill is-neutral">${u.escapeHtml(o.paymentStatus)}</span>
                                    <span class="admin-subline">${u.escapeHtml(u.formatPaymentMethodLabel(o.paymentMethod))}</span>
                                </td>
                                <td><span class="status-pill ${o.orderStatus === "CANCELLED" || o.orderStatus === "PAYMENT_FAILED" ? "is-danger" : o.orderStatus === "DELIVERED" || o.orderStatus === "CONFIRMED" ? "is-success" : "is-pending"}">${u.escapeHtml(o.orderStatus)}</span></td>
                                <td><button type="button" class="primary-button" data-admin-order="${u.escapeHtml(o.orderId)}">Manage</button></td>
                            </tr>
                        `).join("")}
                    </tbody>
                </table>
            `;
        }

        async function openAdminOrderDrawer(orderId) {
            if (!orderDrawer || !orderDrawerBody) return;
            orderDrawer.hidden = false;
            if (orderDrawerTitle) orderDrawerTitle.textContent = `Manage Order ${orderId}`;
            orderDrawerBody.innerHTML = `<div class="jw-loading-card"><p>Loading order details...</p></div>`;
            try {
                const o = await apiRequest(`/admin/orders/${encodeURIComponent(orderId)}`);
                const items = Array.isArray(o.items) ? o.items : [];
                const history = Array.isArray(o.statusHistory) ? o.statusHistory : [];
                orderDrawerBody.innerHTML = `
                    <form id="adminOrderStatusForm" class="admin-status-form" data-order-id="${u.escapeHtml(o.orderId)}">
                        <div class="checkout-field-row">
                            <div class="form-field">
                                <label for="adminNextStatusSelect">Update Order Status</label>
                                <select id="adminNextStatusSelect">
                                    ${ALLOWED_ORDER_STATUSES.map(st => `<option value="${st}" ${o.orderStatus === st ? "selected" : ""}>${st}</option>`).join("")}
                                </select>
                            </div>
                            <div class="form-field">
                                <label for="adminTrackingNoteInput">Tracking / Delivery Note</label>
                                <input type="text" id="adminTrackingNoteInput" maxlength="500" value="${u.escapeHtml(o.trackingNote || "")}" placeholder="e.g. Dispatched via insured courier AWB #12345">
                            </div>
                        </div>
                        <button type="submit" class="primary-button">Update Status &amp; Notify Customer</button>
                    </form>
                    <div class="success-delivery-box">
                        <p><strong>${u.escapeHtml(o.customerName)}</strong> (${u.escapeHtml(o.email)} &bull; ${u.escapeHtml(o.phone)})</p>
                        <p>${u.escapeHtml(o.deliveryAddress)}, ${u.escapeHtml(o.city)}, ${u.escapeHtml(o.state)} &ndash; ${u.escapeHtml(o.pincode)}</p>
                    </div>
                    <h4>Line Items (${items.length})</h4>
                    <div class="success-items-list">
                        ${items.map(it => `
                            <div class="success-order-item">
                                <div class="success-item-media ${u.resolveProductImageUrl(it.imageUrl) ? "" : "shop-svg-wrap"}">
                                    ${u.renderOrderItemMedia(it.imageUrl, it.productName, it.productName)}
                                </div>
                                <div class="success-item-info">
                                    <strong>${u.escapeHtml(it.productName)} (${u.escapeHtml(it.productId)})</strong>
                                    <span>Qty: ${u.escapeHtml(it.quantity)} &times; ${u.escapeHtml(u.formatInrCurrency(it.unitPrice))}</span>
                                </div>
                                <strong class="success-item-total">${u.escapeHtml(u.formatInrCurrency(it.lineTotal))}</strong>
                            </div>
                        `).join("")}
                    </div>
                    <h4>Timeline</h4>
                    <ol class="timeline-list">
                        ${history.map(h => `
                            <li class="timeline-item">
                                <div class="timeline-dot" aria-hidden="true"></div>
                                <div class="timeline-content">
                                    <strong>${u.escapeHtml(h.status)}</strong>
                                    <span>${u.escapeHtml(u.formatOrderTimestamp(h.createdAt))}${h.updatedBy ? ` &bull; ${u.escapeHtml(h.updatedBy)}` : ""}</span>
                                    ${h.note ? `<p>${u.escapeHtml(h.note)}</p>` : ""}
                                </div>
                            </li>
                        `).join("")}
                    </ol>
                `;
                const statusForm = document.getElementById("adminOrderStatusForm");
                if (statusForm) {
                    statusForm.addEventListener("submit", async event => {
                        event.preventDefault();
                        const status = document.getElementById("adminNextStatusSelect")?.value || "";
                        const note = (document.getElementById("adminTrackingNoteInput")?.value || "").trim();
                        try {
                            await apiRequest(`/admin/orders/${encodeURIComponent(o.orderId)}/status`, {
                                method: "PATCH",
                                body: JSON.stringify({ status, trackingNote: note })
                            });
                            setBanner(globalBanner, "success", `Order ${o.orderId} updated to ${status}.`);
                            await Promise.all([openAdminOrderDrawer(o.orderId), loadAdminOrders(), loadDashboardStats(), loadAdminProducts()]);
                        } catch (error) {
                            setBanner(globalBanner, "error", u.toFriendlyApiError(error, "Unable to update order status."));
                        }
                    });
                }
            } catch (error) {
                orderDrawerBody.innerHTML = `<p class="form-error-banner">${u.escapeHtml(u.toFriendlyApiError(error, "Unable to inspect order."))}</p>`;
            }
        }

        async function loadAdminCustomers() {
            if (!customersTableWrap) return;
            const q = (customerSearchEl?.value || "").trim();
            const customers = await apiRequest(`/admin/customers${q ? `?q=${encodeURIComponent(q)}` : ""}`);
            if (!Array.isArray(customers) || customers.length === 0) {
                customersTableWrap.innerHTML = `<div class="cart-empty-state"><p>No registered accounts match your search.</p></div>`;
                return;
            }
            customersTableWrap.innerHTML = `
                <table class="admin-table">
                    <thead>
                        <tr>
                            <th>Customer</th>
                            <th>Role</th>
                            <th>Location &amp; Preferences</th>
                            <th>Orders / Spend</th>
                            <th>Status</th>
                            <th>Action</th>
                        </tr>
                    </thead>
                    <tbody>
                        ${customers.map(c => `
                            <tr>
                                <td>
                                    <strong>${u.escapeHtml(c.fullName)}</strong>
                                    <span class="admin-subline">${u.escapeHtml(c.email)}${c.phone ? ` &bull; ${u.escapeHtml(c.phone)}` : ""}</span>
                                </td>
                                <td><span class="status-pill is-neutral">${u.escapeHtml(c.role)}</span></td>
                                <td>
                                    <span class="admin-subline">${c.city || c.state ? u.escapeHtml([c.city, c.state].filter(Boolean).join(", ")) : "No address saved"}</span>
                                    <span class="admin-subline">${c.preferredMaterial || c.preferredCategory ? u.escapeHtml([c.preferredMaterial, c.preferredCategory].filter(Boolean).join(" • ")) : "No saved style preferences"}</span>
                                </td>
                                <td>
                                    <strong>${u.escapeHtml(c.orderCount)} orders</strong>
                                    <span class="admin-subline">${u.escapeHtml(u.formatInrCurrency(c.totalSpent))}</span>
                                </td>
                                <td><span class="status-pill ${c.active ? "is-success" : "is-danger"}">${c.active ? "Active" : "Disabled"}</span></td>
                                <td>
                                    ${c.role === "CUSTOMER"
                                        ? `<button type="button" class="secondary-button" data-toggle-customer="${u.escapeHtml(c.userId)}" data-next-customer-active="${c.active ? "false" : "true"}">${c.active ? "Deactivate" : "Activate"}</button>`
                                        : `<span class="admin-subline">Protected Admin</span>`}
                                </td>
                            </tr>
                        `).join("")}
                    </tbody>
                </table>
            `;
        }

        function updateImagePreview(url) {
            if (!prodImagePreviewWrap) return;
            const resolved = u.resolveProductImageUrl(url);
            if (!resolved) {
                prodImagePreviewWrap.hidden = true;
                prodImagePreviewWrap.innerHTML = "";
                return;
            }
            prodImagePreviewWrap.hidden = false;
            prodImagePreviewWrap.innerHTML = `<img src="${u.escapeHtml(resolved)}" alt="Product preview">`;
        }

        function openProductModal(product) {
            if (!productModal || !productForm) return;
            editingProductId = product ? product.id : null;
            if (productModalTitle) {
                productModalTitle.textContent = product ? `Edit Product ${product.id}` : "Add New Product";
            }
            setBanner(productFormError, null, "");
            if (prodUploadStatus) prodUploadStatus.textContent = "";

            const idInput = document.getElementById("prodIdInput");
            if (idInput) {
                idInput.value = product ? product.id : "";
                idInput.readOnly = Boolean(product);
            }
            const setVal = (id, val) => {
                const el = document.getElementById(id);
                if (el) el.value = val == null ? "" : String(val);
            };
            setVal("prodNameInput", product ? product.name : "");
            setVal("prodCategoryInput", product ? product.category : "Rings");
            setVal("prodAudienceInput", product ? product.audience : "Women");
            setVal("prodCollectionInput", product ? product.collectionTag || "CORE_COLLECTION" : "CORE_COLLECTION");
            setVal("prodPriceInput", product ? product.price : "");
            setVal("prodStockInput", product && product.stockQuantity != null ? product.stockQuantity : 15);
            setVal("prodColourInput", product ? product.colour : "");
            setVal("prodFinishInput", product ? product.finish : "");
            setVal("prodPurityInput", product ? product.purityKaratage : "");
            setVal("prodImageUrlInput", product ? product.imageUrl : "");
            setVal("prodDescriptionInput", product ? product.description : "");
            setVal("prodDesignDetailsInput", product ? product.designDetails : "");
            setVal("prodStyleInput", product ? product.styleCharacteristics : "");
            setVal("prodDimensionsInput", product ? product.dimensions : "");
            setVal("prodWeightInput", product ? product.weight : "");
            setVal("prodCareInput", product ? product.careInstructions : "");

            const isGoldEl = document.getElementById("prodIsGoldCheck");
            if (isGoldEl) isGoldEl.checked = Boolean(product && product.isGold);
            const availEl = document.getElementById("prodAvailableCheck");
            if (availEl) availEl.checked = product ? product.available !== false : true;

            const setChecks = (name, vals) => {
                const set = new Set((vals || []).map(v => String(v).toLowerCase()));
                productForm.querySelectorAll(`input[name="${name}"]`).forEach(cb => {
                    cb.checked = set.has(cb.value.toLowerCase());
                });
            };
            setChecks("prodMaterials", product ? product.materials : []);
            setChecks("prodOutfits", product ? product.outfits : []);
            setChecks("prodTypes", product ? product.types : []);

            updateImagePreview(product ? product.imageUrl : "");
            productModal.hidden = false;
        }

        function closeProductModal() {
            if (productModal) productModal.hidden = true;
            editingProductId = null;
        }

        async function loadAllWorkspaceData() {
            await Promise.all([
                loadDashboardStats(),
                loadAdminProducts(),
                loadAdminOrders(),
                loadAdminCustomers()
            ]);
        }

        function enterAdminWorkspace(user) {
            showGate("workspace");
            if (identityHeading) identityHeading.textContent = user.fullName || "Store Administrator";
            if (identityEmail) identityEmail.textContent = user.email || "";
            loadAllWorkspaceData().catch(err => {
                setBanner(globalBanner, "error", u.toFriendlyApiError(err, "Unable to load admin workspace data."));
            });
            u.initAccountNavStatus();
        }

        async function evaluateAdminAccess() {
            try {
                const [boot, me] = await Promise.all([
                    apiRequest("/auth/bootstrap-status"),
                    apiRequest("/auth/me")
                ]);
                if (boot && boot.bootstrapAllowed) {
                    showGate("bootstrap");
                    return;
                }
                if (me && me.authenticated && me.user) {
                    if (String(me.user.role || "").toUpperCase() === "ADMIN") {
                        enterAdminWorkspace(me.user);
                    } else {
                        showGate("login", `Signed in as ${me.user.email} (${me.user.role}). Administrator privileges are required.`);
                    }
                    return;
                }
                showGate("login");
            } catch (err) {
                showGate("login");
                setBanner(globalBanner, "error", u.toFriendlyApiError(err, "Unable to reach the JewelWise backend."));
            }
        }

        if (bootstrapForm) {
            bootstrapForm.addEventListener("submit", async event => {
                event.preventDefault();
                setBanner(bootstrapError, null, "");
                const fullName = (document.getElementById("bootFullName")?.value || "").trim();
                const email = (document.getElementById("bootEmail")?.value || "").trim();
                const password = document.getElementById("bootPassword")?.value || "";
                if (fullName.length < 2 || !/^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(email) || password.length < 8) {
                    setBanner(bootstrapError, "error", "Provide a valid name, email address, and password (minimum 8 characters).");
                    return;
                }
                try {
                    const res = await apiRequest("/auth/bootstrap-admin", {
                        method: "POST",
                        body: JSON.stringify({ fullName, email, password })
                    });
                    setBanner(globalBanner, "success", `Administrator account ${res.user.email} created.`);
                    enterAdminWorkspace(res.user);
                } catch (err) {
                    setBanner(bootstrapError, "error", u.toFriendlyApiError(err, "Admin setup failed."));
                }
            });
        }

        if (adminLoginForm) {
            adminLoginForm.addEventListener("submit", async event => {
                event.preventDefault();
                setBanner(adminLoginError, null, "");
                const email = (document.getElementById("adminEmailInput")?.value || "").trim();
                const password = document.getElementById("adminPasswordInput")?.value || "";
                try {
                    const res = await apiRequest("/auth/login", {
                        method: "POST",
                        body: JSON.stringify({ email, password })
                    });
                    if (!res.user || String(res.user.role || "").toUpperCase() !== "ADMIN") {
                        setBanner(adminLoginError, "error", "This account does not have ADMIN privileges.");
                        return;
                    }
                    setBanner(globalBanner, "success", `Signed in as Administrator (${res.user.email}).`);
                    enterAdminWorkspace(res.user);
                } catch (err) {
                    setBanner(adminLoginError, "error", u.toFriendlyApiError(err, "Administrator sign in failed."));
                }
            });
        }

        if (logoutBtn) {
            logoutBtn.addEventListener("click", async () => {
                await apiRequest("/auth/logout", { method: "POST" }).catch(() => {});
                setBanner(globalBanner, "info", "Signed out of Admin Portal.");
                evaluateAdminAccess();
            });
        }

        if (refreshAllBtn) {
            refreshAllBtn.addEventListener("click", () => {
                loadAllWorkspaceData().catch(err => setBanner(globalBanner, "error", u.toFriendlyApiError(err, "Refresh failed.")));
            });
        }

        document.querySelectorAll("[data-admin-tab]").forEach(btn => {
            btn.addEventListener("click", () => switchAdminTab(btn.getAttribute("data-admin-tab")));
        });

        [productSearchEl, productCatEl, productAvailEl].forEach(el => {
            if (!el) return;
            el.addEventListener(el.tagName === "INPUT" ? "input" : "change", () => loadAdminProducts().catch(() => {}));
        });
        [orderSearchEl, orderStatusEl].forEach(el => {
            if (!el) return;
            el.addEventListener(el.tagName === "INPUT" ? "input" : "change", () => loadAdminOrders().catch(() => {}));
        });
        if (customerSearchEl) {
            customerSearchEl.addEventListener("input", () => loadAdminCustomers().catch(() => {}));
        }

        if (openNewProductBtn) openNewProductBtn.addEventListener("click", () => openProductModal(null));
        if (closeProductModalBtn) closeProductModalBtn.addEventListener("click", closeProductModal);
        if (cancelProductBtn) cancelProductBtn.addEventListener("click", closeProductModal);
        if (closeOrderDrawerBtn) closeOrderDrawerBtn.addEventListener("click", () => { if (orderDrawer) orderDrawer.hidden = true; });

        if (prodImageUrlInput) {
            prodImageUrlInput.addEventListener("input", () => updateImagePreview(prodImageUrlInput.value));
        }

        if (prodImageFileInput) {
            prodImageFileInput.addEventListener("change", async () => {
                const file = prodImageFileInput.files && prodImageFileInput.files[0];
                if (!file) return;
                if (prodUploadStatus) prodUploadStatus.textContent = "Uploading image...";
                try {
                    const formData = new FormData();
                    formData.append("file", file);
                    const data = await apiRequest("/admin/products/upload-image", {
                        method: "POST",
                        body: formData
                    });
                    if (prodImageUrlInput) prodImageUrlInput.value = data.imageUrl;
                    updateImagePreview(data.imageUrl);
                    if (prodUploadStatus) prodUploadStatus.textContent = "Image uploaded successfully.";
                } catch (err) {
                    if (prodUploadStatus) prodUploadStatus.textContent = u.toFriendlyApiError(err, "Upload failed.");
                }
            });
        }

        if (productForm) {
            productForm.addEventListener("submit", async event => {
                event.preventDefault();
                setBanner(productFormError, null, "");
                const collectChecks = (name) => Array.from(productForm.querySelectorAll(`input[name="${name}"]:checked`)).map(cb => cb.value);

                const payload = {
                    id: editingProductId || (document.getElementById("prodIdInput")?.value || "").trim() || null,
                    name: (document.getElementById("prodNameInput")?.value || "").trim(),
                    category: document.getElementById("prodCategoryInput")?.value || "Rings",
                    audience: document.getElementById("prodAudienceInput")?.value || "Women",
                    collectionTag: document.getElementById("prodCollectionInput")?.value || "CORE_COLLECTION",
                    price: Number(document.getElementById("prodPriceInput")?.value || 0),
                    stockQuantity: parseInt(document.getElementById("prodStockInput")?.value || "0", 10),
                    colour: (document.getElementById("prodColourInput")?.value || "").trim(),
                    finish: (document.getElementById("prodFinishInput")?.value || "").trim(),
                    purityKaratage: (document.getElementById("prodPurityInput")?.value || "").trim(),
                    isGold: Boolean(document.getElementById("prodIsGoldCheck")?.checked),
                    available: Boolean(document.getElementById("prodAvailableCheck")?.checked),
                    imageUrl: (document.getElementById("prodImageUrlInput")?.value || "").trim(),
                    description: (document.getElementById("prodDescriptionInput")?.value || "").trim(),
                    designDetails: (document.getElementById("prodDesignDetailsInput")?.value || "").trim(),
                    styleCharacteristics: (document.getElementById("prodStyleInput")?.value || "").trim(),
                    dimensions: (document.getElementById("prodDimensionsInput")?.value || "").trim(),
                    weight: (document.getElementById("prodWeightInput")?.value || "").trim(),
                    careInstructions: (document.getElementById("prodCareInput")?.value || "").trim(),
                    materials: collectChecks("prodMaterials"),
                    outfits: collectChecks("prodOutfits"),
                    types: collectChecks("prodTypes")
                };

                if (!payload.name || payload.name.length < 2) {
                    setBanner(productFormError, "error", "Product name must be at least 2 characters.");
                    return;
                }
                if (!Number.isFinite(payload.price) || payload.price < 1) {
                    setBanner(productFormError, "error", "Price must be at least ₹1.");
                    return;
                }
                if (!payload.description || payload.description.length < 10) {
                    setBanner(productFormError, "error", "Description must be at least 10 characters.");
                    return;
                }

                try {
                    if (editingProductId) {
                        await apiRequest(`/admin/products/${encodeURIComponent(editingProductId)}`, {
                            method: "PUT",
                            body: JSON.stringify(payload)
                        });
                        setBanner(globalBanner, "success", `Updated product ${editingProductId}.`);
                    } else {
                        const created = await apiRequest("/admin/products", {
                            method: "POST",
                            body: JSON.stringify(payload)
                        });
                        setBanner(globalBanner, "success", `Created product ${created.id} (${created.name}). Now live in the public catalogue.`);
                    }
                    closeProductModal();
                    await Promise.all([loadAdminProducts(), loadDashboardStats()]);
                } catch (err) {
                    setBanner(productFormError, "error", u.toFriendlyApiError(err, "Unable to save product."));
                }
            });
        }

        if (productsTableWrap) {
            productsTableWrap.addEventListener("click", async event => {
                const editBtn = event.target.closest("[data-edit-product]");
                if (editBtn) {
                    const pid = editBtn.getAttribute("data-edit-product");
                    const found = cachedProducts.find(p => p.id === pid);
                    if (found) openProductModal(found);
                    return;
                }

                const stockBtn = event.target.closest("[data-save-stock]");
                if (stockBtn) {
                    const pid = stockBtn.getAttribute("data-save-stock");
                    const input = productsTableWrap.querySelector(`[data-stock-input="${pid}"]`);
                    const stockQuantity = parseInt(input?.value || "0", 10);
                    try {
                        await apiRequest(`/admin/products/${encodeURIComponent(pid)}/stock`, {
                            method: "PATCH",
                            body: JSON.stringify({ stockQuantity: Math.max(0, stockQuantity) })
                        });
                        setBanner(globalBanner, "success", `Stock updated for ${pid} to ${stockQuantity}.`);
                        await Promise.all([loadAdminProducts(), loadDashboardStats()]);
                    } catch (err) {
                        setBanner(globalBanner, "error", u.toFriendlyApiError(err, "Could not update stock."));
                    }
                    return;
                }

                const availBtn = event.target.closest("[data-toggle-avail]");
                if (availBtn) {
                    const pid = availBtn.getAttribute("data-toggle-avail");
                    const available = availBtn.getAttribute("data-next-avail") === "true";
                    try {
                        await apiRequest(`/admin/products/${encodeURIComponent(pid)}/availability`, {
                            method: "PATCH",
                            body: JSON.stringify({ available })
                        });
                        setBanner(globalBanner, "success", `Product ${pid} marked ${available ? "Active" : "Inactive"}.`);
                        await Promise.all([loadAdminProducts(), loadDashboardStats()]);
                    } catch (err) {
                        setBanner(globalBanner, "error", u.toFriendlyApiError(err, "Could not update product status."));
                    }
                    return;
                }

                const deleteBtn = event.target.closest("[data-delete-product]");
                if (deleteBtn) {
                    const pid = deleteBtn.getAttribute("data-delete-product");
                    try {
                        await apiRequest(`/admin/products/${encodeURIComponent(pid)}`, { method: "DELETE" });
                        setBanner(globalBanner, "success", `Product ${pid} deleted from catalogue.`);
                        await Promise.all([loadAdminProducts(), loadDashboardStats()]);
                    } catch (err) {
                        setBanner(globalBanner, "error", u.toFriendlyApiError(err, "Could not delete product (deactivate instead if ordered)."));
                    }
                }
            });
        }

        if (ordersTableWrap) {
            ordersTableWrap.addEventListener("click", event => {
                const btn = event.target.closest("[data-admin-order]");
                if (!btn) return;
                openAdminOrderDrawer(btn.getAttribute("data-admin-order"));
            });
        }

        if (customersTableWrap) {
            customersTableWrap.addEventListener("click", async event => {
                const btn = event.target.closest("[data-toggle-customer]");
                if (!btn) return;
                const uid = btn.getAttribute("data-toggle-customer");
                const active = btn.getAttribute("data-next-customer-active") === "true";
                try {
                    await apiRequest(`/admin/customers/${encodeURIComponent(uid)}/status`, {
                        method: "PATCH",
                        body: JSON.stringify({ active })
                    });
                    setBanner(globalBanner, "success", `Customer account #${uid} ${active ? "activated" : "deactivated"}.`);
                    await Promise.all([loadAdminCustomers(), loadDashboardStats()]);
                } catch (err) {
                    setBanner(globalBanner, "error", u.toFriendlyApiError(err, "Could not update customer status."));
                }
            });
        }

        evaluateAdminAccess();
    }

    document.addEventListener("DOMContentLoaded", initAdminPage);
})();
