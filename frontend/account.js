// ======================================
// JEWELWISE CUSTOMER ACCOUNT CONTROLLER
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
            syncCartCount: async () => {},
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

    function initAccountPage() {
        const authSection = document.getElementById("accountAuthSection");
        const workspace = document.getElementById("accountWorkspace");
        if (!authSection || !workspace) return;

        const u = getUtils();
        const globalBanner = document.getElementById("accountGlobalBanner");
        const tabSignInBtn = document.getElementById("authTabSignIn");
        const tabRegisterBtn = document.getElementById("authTabRegister");
        const loginForm = document.getElementById("accountLoginForm");
        const registerForm = document.getElementById("accountRegisterForm");
        const loginErrorEl = document.getElementById("loginErrorBanner");
        const registerErrorEl = document.getElementById("registerErrorBanner");

        const welcomeHeading = document.getElementById("accountWelcomeHeading");
        const emailLabel = document.getElementById("accountUserEmail");
        const roleBadge = document.getElementById("accountRoleBadge");
        const adminPortalBtn = document.getElementById("accountAdminPortalBtn");
        const logoutBtn = document.getElementById("accountLogoutBtn");

        const ordersListEl = document.getElementById("myOrdersList");
        const detailCardEl = document.getElementById("myOrderDetailCard");
        const detailTitleEl = document.getElementById("detailOrderTitle");
        const detailBodyEl = document.getElementById("myOrderDetailBody");
        const closeDetailBtn = document.getElementById("closeOrderDetailBtn");
        const refreshOrdersBtn = document.getElementById("refreshMyOrdersBtn");

        const notifsListEl = document.getElementById("myNotificationsList");
        const notifTabCountEl = document.getElementById("accNotifTabCount");
        const notifFilterUnreadBtn = document.getElementById("notifFilterUnreadBtn");
        const markAllReadBtn = document.getElementById("markAllNotifsReadBtn");

        const profileForm = document.getElementById("accountProfileForm");
        const profileBanner = document.getElementById("profileStatusBanner");
        const passwordForm = document.getElementById("accountPasswordForm");
        const passwordBanner = document.getElementById("passwordStatusBanner");

        let currentUser = null;
        let activeTab = "orders";
        let cachedOrders = [];
        let cachedNotifications = [];
        let showUnreadOnly = false;
        let selectedOrderId = null;
        let orderDetailRequestSeq = 0;

        function setBanner(el, type, message) {
            if (!el) return;
            if (!message) {
                el.hidden = true;
                el.textContent = "";
                el.className = el.classList.contains("form-error-banner") ? "form-error-banner" : "jw-status-banner";
                return;
            }
            el.hidden = false;
            if (!el.classList.contains("form-error-banner")) {
                el.className = `jw-status-banner ${type === "error" ? "is-error" : type === "success" ? "is-success" : "is-info"}`;
            }
            el.textContent = message;
        }

        function switchAuthMode(mode) {
            const isLogin = mode !== "register";
            if (tabSignInBtn) {
                tabSignInBtn.classList.toggle("active", isLogin);
                tabSignInBtn.setAttribute("aria-selected", String(isLogin));
            }
            if (tabRegisterBtn) {
                tabRegisterBtn.classList.toggle("active", !isLogin);
                tabRegisterBtn.setAttribute("aria-selected", String(!isLogin));
            }
            if (loginForm) loginForm.hidden = !isLogin;
            if (registerForm) registerForm.hidden = isLogin;
            setBanner(loginErrorEl, null, "");
            setBanner(registerErrorEl, null, "");
        }

        function switchWorkspaceTab(tabName) {
            activeTab = tabName || "orders";
            document.querySelectorAll("[data-acc-tab]").forEach(btn => {
                const match = btn.getAttribute("data-acc-tab") === activeTab;
                btn.classList.toggle("active", match);
                btn.setAttribute("aria-selected", String(match));
            });
            const panels = {
                orders: document.getElementById("accOrdersPanel"),
                notifications: document.getElementById("accNotificationsPanel"),
                profile: document.getElementById("accProfilePanel")
            };
            Object.keys(panels).forEach(k => {
                if (panels[k]) panels[k].hidden = (k !== activeTab);
            });
        }

        function syncSelectedOrderCardHighlight() {
            if (!ordersListEl || typeof ordersListEl.querySelectorAll !== "function") return;
            ordersListEl.querySelectorAll(".account-order-card").forEach(card => {
                const cardId = card.getAttribute("data-order-id");
                const isSelected = Boolean(selectedOrderId && cardId === selectedOrderId);
                card.classList.toggle("is-selected", isSelected);
            });
        }

        function closeOrderDetail() {
            orderDetailRequestSeq += 1;
            selectedOrderId = null;
            if (detailCardEl) detailCardEl.hidden = true;
            if (detailTitleEl) detailTitleEl.textContent = "Order Details";
            if (detailBodyEl) detailBodyEl.innerHTML = "";
            syncSelectedOrderCardHighlight();
        }

        function populateProfileForm(user) {
            if (!user) return;
            const setVal = (id, v) => {
                const el = document.getElementById(id);
                if (el) el.value = v == null ? "" : String(v);
            };
            setVal("profFullName", user.fullName || "");
            setVal("profPhone", user.phone || "");
            setVal("profAddress", user.defaultAddress || "");
            setVal("profCity", user.city || "");
            setVal("profState", user.state || "");
            setVal("profPincode", user.pincode || "");
            setVal("profMaterial", user.preferredMaterial || "");
            setVal("profCategory", user.preferredCategory || "");
            setVal("profOutfit", user.preferredOutfit || "");
            setVal("profType", user.preferredType || "");
            setVal("profBudget", user.preferredBudget != null && Number(user.preferredBudget) > 0 ? user.preferredBudget : "");
        }

        function renderOrders(orders) {
            if (!ordersListEl) return;
            cachedOrders = Array.isArray(orders) ? orders : [];
            if (cachedOrders.length === 0) {
                closeOrderDetail();
                ordersListEl.innerHTML = `
                    <div class="cart-empty-state">
                        <h3>No Orders Placed Yet</h3>
                        <p>When you place an order while signed in, it will appear here with full delivery status tracking.</p>
                        <a href="shop.html" class="primary-button">Explore Catalogue</a>
                    </div>
                `;
                return;
            }
            if (selectedOrderId && !cachedOrders.some(o => o && o.orderId === selectedOrderId)) {
                closeOrderDetail();
            }
            ordersListEl.innerHTML = cachedOrders.map(order => {
                const items = Array.isArray(order.items) ? order.items : [];
                const previewNames = items.slice(0, 3).map(it => `${it.productName} ×${it.quantity}`).join(", ");
                const statusClass = order.orderStatus === "CANCELLED" || order.orderStatus === "PAYMENT_FAILED"
                    ? "is-danger"
                    : order.orderStatus === "DELIVERED" || order.orderStatus === "CONFIRMED"
                        ? "is-success"
                        : "is-pending";
                const isSelected = selectedOrderId === order.orderId;
                return `
                    <article class="account-order-card${isSelected ? " is-selected" : ""}" data-order-id="${u.escapeHtml(order.orderId)}">
                        <div class="account-order-top">
                            <div>
                                <p class="account-order-id">${u.escapeHtml(order.orderId)}</p>
                                <p class="account-order-date">${u.escapeHtml(u.formatOrderTimestamp(order.createdAt))}</p>
                            </div>
                            <div class="account-order-badges">
                                <span class="status-pill ${statusClass}">${u.escapeHtml(order.orderStatus)}</span>
                                <span class="status-pill is-neutral">Payment: ${u.escapeHtml(order.paymentStatus)}</span>
                            </div>
                        </div>
                        <p class="account-order-items-line">${u.escapeHtml(previewNames || `${items.length} item(s)`)}${items.length > 3 ? ` +${items.length - 3} more` : ""}</p>
                        ${order.trackingNote ? `<p class="account-tracking-note">Update: ${u.escapeHtml(order.trackingNote)}</p>` : ""}
                        <div class="account-order-bottom">
                            <strong class="account-order-total">${u.escapeHtml(u.formatInrCurrency(order.totalAmount))}</strong>
                            <div class="account-order-actions">
                                ${order.orderStatus === "CONFIRMED" && order.paymentStatus === "SUCCESS"
                                    ? `<a href="success.html?orderId=${encodeURIComponent(order.orderId)}" class="secondary-button">Receipt</a>`
                                    : ""}
                                <button type="button" class="primary-button" data-view-order="${u.escapeHtml(order.orderId)}">View Details &amp; Timeline</button>
                            </div>
                        </div>
                    </article>
                `;
            }).join("");
        }

        async function openOrderDetail(orderId) {
            const cleanId = String(orderId || "").trim();
            if (!cleanId || !detailCardEl || !detailBodyEl) return;

            const requestSeq = ++orderDetailRequestSeq;
            selectedOrderId = cleanId;
            syncSelectedOrderCardHighlight();

            detailCardEl.hidden = false;
            if (detailTitleEl) detailTitleEl.textContent = `Order ${cleanId}`;
            detailBodyEl.innerHTML = `<div class="jw-loading-card"><p>Loading order timeline...</p></div>`;

            try {
                const order = await apiRequest(`/orders/my/${encodeURIComponent(cleanId)}`);
                if (requestSeq !== orderDetailRequestSeq || detailCardEl.hidden) {
                    return;
                }

                const items = Array.isArray(order.items) ? order.items : [];
                const timeline = Array.isArray(order.statusHistory) ? order.statusHistory : [];

                if (detailTitleEl) detailTitleEl.textContent = `Order ${order.orderId || cleanId}`;
                detailBodyEl.innerHTML = `
                    <div class="success-meta-grid">
                        <div class="success-meta-item"><span>Order Status</span><strong>${u.escapeHtml(order.orderStatus)}</strong></div>
                        <div class="success-meta-item"><span>Payment</span><strong>${u.escapeHtml(u.formatPaymentMethodLabel(order.paymentMethod))} (${u.escapeHtml(order.paymentStatus)})</strong></div>
                        <div class="success-meta-item"><span>Total Amount</span><strong>${u.escapeHtml(u.formatInrCurrency(order.totalAmount))}</strong></div>
                    </div>
                    ${order.trackingNote ? `<p class="jw-status-banner is-info">Latest Tracking Note: ${u.escapeHtml(order.trackingNote)}</p>` : ""}
                    <h4>Items Ordered</h4>
                    <div class="success-items-list">
                        ${items.map(item => `
                            <div class="success-order-item">
                                <div class="success-item-media ${u.resolveProductImageUrl(item.imageUrl) ? "" : "shop-svg-wrap"}">
                                    ${u.renderOrderItemMedia(item.imageUrl, item.productName, item.category || item.productName, item.productId)}
                                </div>
                                <div class="success-item-info">
                                    <strong>${u.escapeHtml(item.productName)}</strong>
                                    <span>Qty: ${u.escapeHtml(item.quantity)} &times; ${u.escapeHtml(u.formatInrCurrency(item.unitPrice))}</span>
                                </div>
                                <strong class="success-item-total">${u.escapeHtml(u.formatInrCurrency(item.lineTotal))}</strong>
                            </div>
                        `).join("")}
                    </div>
                    <h4>Delivery Address</h4>
                    <div class="success-delivery-box">
                        <p><strong>${u.escapeHtml(order.customerName)}</strong></p>
                        <p>${u.escapeHtml(order.deliveryAddress)}</p>
                        <p>${u.escapeHtml(order.city)}, ${u.escapeHtml(order.state)} &ndash; ${u.escapeHtml(order.pincode)}</p>
                        <p>Mobile: ${u.escapeHtml(order.phone)} &bull; Email: ${u.escapeHtml(order.email)}</p>
                    </div>
                    <h4>Status History</h4>
                    <ol class="timeline-list">
                        ${timeline.length > 0
                            ? timeline.map(step => `
                                <li class="timeline-item">
                                    <div class="timeline-dot" aria-hidden="true"></div>
                                    <div class="timeline-content">
                                        <strong>${u.escapeHtml(step.status)}</strong>
                                        <span>${u.escapeHtml(u.formatOrderTimestamp(step.createdAt))}${step.updatedBy ? ` &bull; by ${u.escapeHtml(step.updatedBy)}` : ""}</span>
                                        ${step.note ? `<p>${u.escapeHtml(step.note)}</p>` : ""}
                                    </div>
                                </li>
                            `).join("")
                            : `<li class="timeline-item"><div class="timeline-dot" aria-hidden="true"></div><div class="timeline-content"><strong>${u.escapeHtml(order.orderStatus)}</strong><span>${u.escapeHtml(u.formatOrderTimestamp(order.createdAt))}</span></div></li>`}
                    </ol>
                `;
                if (typeof detailCardEl.scrollIntoView === "function") {
                    detailCardEl.scrollIntoView({ behavior: "smooth", block: "nearest" });
                }
            } catch (error) {
                if (requestSeq !== orderDetailRequestSeq || detailCardEl.hidden) {
                    return;
                }
                detailBodyEl.innerHTML = `<p class="form-error-banner">${u.escapeHtml(u.toFriendlyApiError(error, "Unable to load order details."))}</p>`;
            }
        }

        function renderNotifications() {
            if (!notifsListEl) return;
            const list = showUnreadOnly
                ? cachedNotifications.filter(n => !n.read)
                : cachedNotifications;

            const unreadCount = cachedNotifications.filter(n => !n.read).length;
            if (notifTabCountEl) {
                notifTabCountEl.textContent = String(unreadCount);
                notifTabCountEl.hidden = unreadCount === 0;
            }
            if (notifFilterUnreadBtn) {
                notifFilterUnreadBtn.textContent = showUnreadOnly ? "Show All" : "Unread Only";
            }

            if (list.length === 0) {
                notifsListEl.innerHTML = `
                    <div class="cart-empty-state">
                        <h3>${showUnreadOnly ? "No Unread Notifications" : "No Notifications Yet"}</h3>
                        <p>Order confirmations, payment updates, and shipping progress appear here.</p>
                    </div>
                `;
                return;
            }

            notifsListEl.innerHTML = list.map(n => `
                <article class="notif-card ${n.read ? "is-read" : "is-unread"}">
                    <div class="notif-card-top">
                        <span class="notif-type-pill">${u.escapeHtml(n.type || "ORDER_UPDATE")}</span>
                        <span class="notif-time">${u.escapeHtml(u.formatOrderTimestamp(n.createdAt))}</span>
                    </div>
                    <h4>${u.escapeHtml(n.title)}</h4>
                    <p>${u.escapeHtml(n.message)}</p>
                    <div class="notif-card-actions">
                        ${n.referenceOrderId
                            ? `<button type="button" class="secondary-button" data-notif-order="${u.escapeHtml(n.referenceOrderId)}">Track ${u.escapeHtml(n.referenceOrderId)}</button>`
                            : ""}
                        ${!n.read
                            ? `<button type="button" class="primary-button" data-mark-read="${u.escapeHtml(n.id)}">Mark Read</button>`
                            : `<span class="notif-read-tag">Read</span>`}
                    </div>
                </article>
            `).join("");
        }

        async function loadMyOrders() {
            if (!ordersListEl) return;
            try {
                const orders = await apiRequest("/orders/my");
                renderOrders(orders);
            } catch (error) {
                if (error && (error.status === 401 || error.status === 403)) {
                    enterSignedOutState();
                    return;
                }
                ordersListEl.innerHTML = `<p class="form-error-banner">${u.escapeHtml(u.toFriendlyApiError(error, "Unable to load your orders."))}</p>`;
            }
        }

        async function loadMyNotifications() {
            if (!notifsListEl) return;
            try {
                const data = await apiRequest("/notifications");
                cachedNotifications = Array.isArray(data.notifications) ? data.notifications : [];
                renderNotifications();
                await u.initAccountNavStatus();
            } catch (error) {
                if (error && (error.status === 401 || error.status === 403)) {
                    enterSignedOutState();
                    return;
                }
                notifsListEl.innerHTML = `<p class="form-error-banner">${u.escapeHtml(u.toFriendlyApiError(error, "Unable to load notifications."))}</p>`;
            }
        }

        function enterSignedInState(user) {
            currentUser = user;
            authSection.hidden = true;
            workspace.hidden = false;

            if (loginForm) loginForm.reset();
            if (registerForm) registerForm.reset();
            setBanner(loginErrorEl, null, "");
            setBanner(registerErrorEl, null, "");
            setBanner(profileBanner, null, "");
            setBanner(passwordBanner, null, "");

            closeOrderDetail();

            if (welcomeHeading) welcomeHeading.textContent = `Welcome back, ${user.fullName}`;
            if (emailLabel) emailLabel.textContent = `${user.email}${user.phone ? ` • ${user.phone}` : ""}`;
            if (roleBadge) roleBadge.textContent = user.role === "ADMIN" ? "ADMINISTRATOR ACCOUNT" : "CUSTOMER ACCOUNT";
            if (adminPortalBtn) adminPortalBtn.hidden = user.role !== "ADMIN";

            populateProfileForm(user);
            loadMyOrders();
            loadMyNotifications();
            u.initAccountNavStatus();
        }

        function enterSignedOutState() {
            currentUser = null;
            cachedOrders = [];
            cachedNotifications = [];
            showUnreadOnly = false;
            workspace.hidden = true;
            authSection.hidden = false;
            switchAuthMode("login");
            switchWorkspaceTab("orders");
            closeOrderDetail();

            if (loginForm) loginForm.reset();
            if (registerForm) registerForm.reset();
            if (profileForm) profileForm.reset();
            if (passwordForm) passwordForm.reset();
            setBanner(loginErrorEl, null, "");
            setBanner(registerErrorEl, null, "");
            setBanner(profileBanner, null, "");
            setBanner(passwordBanner, null, "");

            if (welcomeHeading) welcomeHeading.textContent = "Welcome";
            if (emailLabel) emailLabel.textContent = "—";
            if (adminPortalBtn) adminPortalBtn.hidden = true;
            if (notifTabCountEl) {
                notifTabCountEl.textContent = "0";
                notifTabCountEl.hidden = true;
            }
            if (ordersListEl) ordersListEl.innerHTML = "";
            if (notifsListEl) notifsListEl.innerHTML = "";

            u.initAccountNavStatus();
        }

        async function bootstrapAccountSession() {
            setBanner(globalBanner, null, "");
            try {
                const me = await apiRequest("/auth/me");
                if (me && me.authenticated && me.user) {
                    let profileUser = me.user;
                    try {
                        profileUser = await apiRequest("/account/profile");
                    } catch (profileErr) {
                        if (profileErr && (profileErr.status === 401 || profileErr.status === 403)) {
                            enterSignedOutState();
                            return;
                        }
                    }
                    enterSignedInState(profileUser || me.user);
                } else {
                    enterSignedOutState();
                }
            } catch (error) {
                enterSignedOutState();
                setBanner(globalBanner, "error", u.toFriendlyApiError(error, "Unable to reach the JewelWise backend."));
            }
        }

        if (tabSignInBtn) tabSignInBtn.addEventListener("click", () => switchAuthMode("login"));
        if (tabRegisterBtn) tabRegisterBtn.addEventListener("click", () => switchAuthMode("register"));

        document.querySelectorAll("[data-acc-tab]").forEach(btn => {
            btn.addEventListener("click", () => switchWorkspaceTab(btn.getAttribute("data-acc-tab")));
        });

        if (loginForm) {
            loginForm.addEventListener("submit", async event => {
                event.preventDefault();
                setBanner(loginErrorEl, null, "");
                setBanner(globalBanner, null, "");
                const email = (document.getElementById("loginEmail")?.value || "").trim();
                const password = document.getElementById("loginPassword")?.value || "";
                if (!email || !password) {
                    setBanner(loginErrorEl, "error", "Please enter both your email address and password.");
                    return;
                }
                const submitBtn = document.getElementById("loginSubmitBtn");
                if (submitBtn) submitBtn.disabled = true;
                try {
                    const data = await apiRequest("/auth/login", {
                        method: "POST",
                        body: JSON.stringify({ email, password })
                    });
                    setBanner(globalBanner, "success", `Signed in as ${data.user.fullName}.`);
                    enterSignedInState(data.user);
                } catch (error) {
                    setBanner(loginErrorEl, "error", u.toFriendlyApiError(error, "Sign in failed."));
                } finally {
                    if (submitBtn) submitBtn.disabled = false;
                }
            });
        }

        if (registerForm) {
            registerForm.addEventListener("submit", async event => {
                event.preventDefault();
                setBanner(registerErrorEl, null, "");
                setBanner(globalBanner, null, "");
                const fullName = (document.getElementById("regFullName")?.value || "").trim();
                const email = (document.getElementById("regEmail")?.value || "").trim();
                const phone = (document.getElementById("regPhone")?.value || "").trim();
                const password = document.getElementById("regPassword")?.value || "";

                if (fullName.length < 2) {
                    setBanner(registerErrorEl, "error", "Full name must be at least 2 characters.");
                    return;
                }
                if (!/^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(email)) {
                    setBanner(registerErrorEl, "error", "Please enter a valid email address.");
                    return;
                }
                if (phone && !/^[0-9]{10}$/.test(phone)) {
                    setBanner(registerErrorEl, "error", "Phone number must be 10 digits or left blank.");
                    return;
                }
                if (password.length < 8) {
                    setBanner(registerErrorEl, "error", "Password must be at least 8 characters long.");
                    return;
                }

                const submitBtn = document.getElementById("registerSubmitBtn");
                if (submitBtn) submitBtn.disabled = true;
                try {
                    const data = await apiRequest("/auth/register", {
                        method: "POST",
                        body: JSON.stringify({ fullName, email, phone, password })
                    });
                    setBanner(globalBanner, "success", `Welcome to JewelWise, ${data.user.fullName}! Your customer account is ready.`);
                    enterSignedInState(data.user);
                } catch (error) {
                    setBanner(registerErrorEl, "error", u.toFriendlyApiError(error, "Registration failed."));
                } finally {
                    if (submitBtn) submitBtn.disabled = false;
                }
            });
        }

        if (logoutBtn) {
            logoutBtn.addEventListener("click", async () => {
                try {
                    await apiRequest("/auth/logout", { method: "POST" });
                } catch (_err) {
                    // Proceed with client state reset cleanly
                }
                setBanner(globalBanner, "info", "You have signed out cleanly.");
                enterSignedOutState();
            });
        }

        if (refreshOrdersBtn) refreshOrdersBtn.addEventListener("click", loadMyOrders);
        if (closeDetailBtn) closeDetailBtn.addEventListener("click", closeOrderDetail);

        if (ordersListEl) {
            ordersListEl.addEventListener("click", event => {
                const btn = event.target.closest("[data-view-order]");
                if (!btn) return;
                openOrderDetail(btn.getAttribute("data-view-order"));
            });
        }

        if (notifsListEl) {
            notifsListEl.addEventListener("click", async event => {
                const readBtn = event.target.closest("[data-mark-read]");
                if (readBtn) {
                    const nid = readBtn.getAttribute("data-mark-read");
                    try {
                        await apiRequest(`/notifications/${encodeURIComponent(nid)}/read`, { method: "POST" });
                        cachedNotifications = cachedNotifications.map(n => String(n.id) === String(nid) ? { ...n, read: true } : n);
                        renderNotifications();
                        await u.initAccountNavStatus();
                    } catch (error) {
                        setBanner(globalBanner, "error", u.toFriendlyApiError(error, "Could not update notification."));
                    }
                    return;
                }
                const orderBtn = event.target.closest("[data-notif-order]");
                if (orderBtn) {
                    const oid = orderBtn.getAttribute("data-notif-order");
                    switchWorkspaceTab("orders");
                    openOrderDetail(oid);
                }
            });
        }

        if (notifFilterUnreadBtn) {
            notifFilterUnreadBtn.addEventListener("click", () => {
                showUnreadOnly = !showUnreadOnly;
                renderNotifications();
            });
        }

        if (markAllReadBtn) {
            markAllReadBtn.addEventListener("click", async () => {
                try {
                    await apiRequest("/notifications/read-all", { method: "POST" });
                    cachedNotifications = cachedNotifications.map(n => ({ ...n, read: true }));
                    renderNotifications();
                    await u.initAccountNavStatus();
                } catch (error) {
                    setBanner(globalBanner, "error", u.toFriendlyApiError(error, "Could not mark all notifications as read."));
                }
            });
        }

        if (profileForm) {
            profileForm.addEventListener("submit", async event => {
                event.preventDefault();
                setBanner(profileBanner, null, "");
                const budgetRaw = (document.getElementById("profBudget")?.value || "").trim();
                const payload = {
                    fullName: (document.getElementById("profFullName")?.value || "").trim(),
                    phone: (document.getElementById("profPhone")?.value || "").trim(),
                    defaultAddress: (document.getElementById("profAddress")?.value || "").trim(),
                    city: (document.getElementById("profCity")?.value || "").trim(),
                    state: (document.getElementById("profState")?.value || "").trim(),
                    pincode: (document.getElementById("profPincode")?.value || "").trim(),
                    preferredMaterial: document.getElementById("profMaterial")?.value || "",
                    preferredCategory: document.getElementById("profCategory")?.value || "",
                    preferredOutfit: document.getElementById("profOutfit")?.value || "",
                    preferredType: document.getElementById("profType")?.value || "",
                    preferredBudget: budgetRaw !== "" ? Number(budgetRaw) : null
                };
                try {
                    const updated = await apiRequest("/account/profile", {
                        method: "PUT",
                        body: JSON.stringify(payload)
                    });
                    currentUser = updated;
                    if (welcomeHeading) welcomeHeading.textContent = `Welcome back, ${updated.fullName}`;
                    if (emailLabel) emailLabel.textContent = `${updated.email}${updated.phone ? ` • ${updated.phone}` : ""}`;
                    setBanner(profileBanner, "success", "Profile and jewellery preferences saved. JewelWise AI will now personalize suggestions for you.");
                    await u.initAccountNavStatus();
                } catch (error) {
                    setBanner(profileBanner, "error", u.toFriendlyApiError(error, "Unable to update profile."));
                }
            });
        }

        if (passwordForm) {
            passwordForm.addEventListener("submit", async event => {
                event.preventDefault();
                setBanner(passwordBanner, null, "");
                const currentPassword = document.getElementById("currentPasswordInput")?.value || "";
                const newPassword = document.getElementById("newPasswordInput")?.value || "";
                if (newPassword.length < 8) {
                    setBanner(passwordBanner, "error", "New password must be at least 8 characters long.");
                    return;
                }
                try {
                    const res = await apiRequest("/account/password", {
                        method: "PUT",
                        body: JSON.stringify({ currentPassword, newPassword })
                    });
                    passwordForm.reset();
                    setBanner(passwordBanner, "success", res.message || "Password updated successfully.");
                } catch (error) {
                    setBanner(passwordBanner, "error", u.toFriendlyApiError(error, "Unable to update password."));
                }
            });
        }

        switchAuthMode("login");
        closeOrderDetail();

        const urlTab = new URLSearchParams(window.location.search).get("tab");
        if (urlTab === "notifications" || urlTab === "profile" || urlTab === "orders") {
            switchWorkspaceTab(urlTab);
        }

        bootstrapAccountSession();
    }

    document.addEventListener("DOMContentLoaded", initAccountPage);
})();
