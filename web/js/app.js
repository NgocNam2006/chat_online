import * as fb from "./firebase-service.js?v=7.3.10";
import { buildAdminPanelHtml, buildOrdersOverlayHtml, buildSecurityOverlayHtml } from "./admin-views.js?v=7.3.10";
import { buildFullPagesOverlayHtml, createDefaultAdDraft } from "./page-views.js?v=7.3.10";

const GUEST_MSG = "Vui lòng đăng ký tài khoản mới được sử dụng tính năng này!";
const QUICK_EMOJIS = ["😀", "😎", "🥳", "🦊", "🐱", "🐼", "🚀"];
const TAB_TITLES = {
  feed: "Bảng tin",
  chat: "Chat",
  notifications: "Thông báo",
  donate: "Donate",
  settings: "Cài đặt",
  admin: "Admin",
  profile: "Cá nhân"
};

const state = {
  user: null,
  authTab: "login",
  tab: "feed",
  showHeaderMenu: false,
  showOrdersOverlay: false,
  showSecurityOverlay: false,
  showPagesOverlay: false,
  showReelsOverlay: false,
  showGroupsOverlay: false,
  onlyBookmarked: false,
  dismissedAnnouncement: "",
  viewingProfileId: null,
  viewingPageId: null,
  viewingGroupId: null,
  communityGroupPosts: [],
  commGroupPostsUnsub: null,
  pageSubScreen: "DETAIL", // DETAIL | OPTIONS | AD_CREATOR | AD_MANAGER
  pageHubTab: 0,
  pageSearch: "",
  pageDetailTab: 0,
  pageAds: [],
  adDraft: null,
  pageAdsUnsub: null,
  feedMode: 0,
  searchExpanded: false,
  searchQuery: "",
  chatSubTab: "global", // global | private | group
  activePartnerId: null,
  activeGroupChatId: null,
  darkMode: localStorage.getItem("chat_online_dark") !== "0",
  // Admin UI state
  adminTab: 0,
  adminUserSearch: "",
  adminBadDebtOnly: false,
  admBuffScope: "USER",
  admBuffMetric: "FOLLOW",
  admBuffExact: false,
  admBuffAmount: 100,
  admBuffSearch: "",
  admBuffTargetId: "",
  adminReportFilter: "PENDING",
  adminVerifySub: 0,
  admVoucherType: "CREDIT_WALLET",
  admVoucherCode: "",
  // Orders & Payments UI state
  ordersTab: 0,
  ordersHistSub: 0,
  woTickType: "USER",
  woBuffScope: "USER",
  woBuffMetric: "FOLLOW",
  woBuffSearch: "",
  woBuffTargetId: "",
  woBuffTargetLabel: "",
  woBuffQty: 100,
  // Live Cloud data
  sysConfig: { announcement: "", maintenanceEnabled: false, maintenanceMessage: "", guestLoginEnabled: true, adminZaloPhone: "" },
  users: [],
  userMeta: {},
  userSecurity: {},
  loginSessions: [],
  emailLogs: [],
  allWallets: {},
  wallet: { balanceVnd: 0, debtVnd: 0, isOverdueBadDebt: false },
  walletTx: [],
  walletOrders: [],
  vouchers: [],
  contentReports: [],
  verificationRequests: [],
  posts: [],
  postExtras: {},
  stories: [],
  reels: [],
  communityGroups: [],
  groupChats: [],
  groupMessages: [],
  bookmarkedIds: new Set(),
  globalMessages: [],
  privateMessages: [],
  notifications: [],
  friendRequests: [],
  fanpages: [],
  fanpagePosts: [],
  unsubs: [],
  privateUnsub: null,
  groupMsgUnsub: null,
  pagePostsUnsub: null,
  heartbeatTimer: null
};

const $app = () => document.getElementById("app");
const $modal = () => document.getElementById("modal-root");
const $toasts = () => document.getElementById("toast-root");

function esc(str) {
  return String(str ?? "").replace(/&/g, "&amp;").replace(/</g, "&lt;").replace(/>/g, "&gt;").replace(/"/g, "&quot;");
}

function toast(msg) {
  const el = document.createElement("div");
  el.className = "toast";
  el.textContent = msg;
  $toasts().appendChild(el);
  setTimeout(() => el.remove(), 3000);
}

function isGuest() { return state.user && state.user.role === "GUEST"; }
function guardGuest() { if (isGuest()) { toast(GUEST_MSG); return true; } return false; }

function formatTime(ts) {
  if (!ts) return "";
  const diff = Math.max(0, Date.now() - ts);
  const m = Math.floor(diff / 60000);
  if (m < 1) return "Vừa xong";
  if (m < 60) return `${m} phút`;
  const h = Math.floor(m / 60);
  if (h < 24) return `${h} giờ`;
  const d = Math.floor(h / 24);
  if (d < 7) return `${d} ngày`;
  return new Date(ts).toLocaleDateString("vi-VN");
}

function liveSelf() {
  if (!state.user) return null;
  return state.users.find((u) => u.id === state.user.id) || state.user;
}

function avatarHtml(avatarUrl, size = 40) {
  const val = avatarUrl || "😀";
  const isImg = val.startsWith("data:image") || val.startsWith("http://") || val.startsWith("https://");
  if (isImg) return `<div class="avatar" style="width:${size}px;height:${size}px;"><img src="${esc(val)}" alt="avatar" loading="lazy" /></div>`;
  return `<div class="avatar" style="width:${size}px;height:${size}px;font-size:${Math.round(size * 0.48)}px;">${esc(val)}</div>`;
}

function verifiedHtml(userId) {
  return state.userMeta[userId]?.isVerified ? `<span class="material-symbols-rounded verified-icon">verified</span>` : "";
}

function applyTheme() {
  document.body.classList.toggle("dark", state.darkMode);
  localStorage.setItem("chat_online_dark", state.darkMode ? "1" : "0");
}

function closeModal() { $modal().classList.add("hidden"); $modal().innerHTML = ""; }
function openModal(title, bodyHtml, onMount) {
  $modal().innerHTML = `
    <div class="modal" role="dialog" aria-modal="true">
      <div class="modal-header">
        <strong style="font-size:16px;">${esc(title)}</strong>
        <button class="hdr-btn" id="modal-close-btn"><span class="material-symbols-rounded">close</span></button>
      </div>
      <div class="modal-body">${bodyHtml}</div>
    </div>`;
  $modal().classList.remove("hidden");
  document.getElementById("modal-close-btn").onclick = closeModal;
  $modal().onclick = (e) => { if (e.target === $modal()) closeModal(); };
  if (onMount) onMount($modal());
}

const helpers = { esc, avatarHtml, verifiedHtml, formatTime, liveSelf, isGuest };

// ============================================================================
// SUBSCRIPTIONS
// ============================================================================

function stopSubscriptions() {
  state.unsubs.forEach((u) => { try { u(); } catch {} });
  state.unsubs = [];
  if (state.privateUnsub) { try { state.privateUnsub(); } catch {} state.privateUnsub = null; }
  if (state.groupMsgUnsub) { try { state.groupMsgUnsub(); } catch {} state.groupMsgUnsub = null; }
  if (state.pagePostsUnsub) { try { state.pagePostsUnsub(); } catch {} state.pagePostsUnsub = null; }
  if (state.pageAdsUnsub) { try { state.pageAdsUnsub(); } catch {} state.pageAdsUnsub = null; }
  if (state.commGroupPostsUnsub) { try { state.commGroupPostsUnsub(); } catch {} state.commGroupPostsUnsub = null; }
  if (state.heartbeatTimer) { clearInterval(state.heartbeatTimer); state.heartbeatTimer = null; }
}

function startSubscriptions() {
  stopSubscriptions();
  const me = state.user;
  if (!me) return;

  state.unsubs.push(
    fb.subscribeSystemConfig((cfg) => {
      state.sysConfig = cfg;
      if (cfg.maintenanceEnabled && me.role !== "ADMIN") {
        toast(cfg.maintenanceMessage);
        performLogout();
        return;
      }
      render();
    }),
    fb.subscribeAllUsers((users) => {
      state.users = users;
      const fresh = users.find((u) => u.id === me.id);
      if (fresh) {
        if (fresh.isBanned) { toast("Tài khoản của bạn đã bị Quản trị viên khóa!"); performLogout(); return; }
        state.user = fresh;
        fb.setSavedSession(fresh);
      }
      render();
    }),
    fb.subscribeUserMeta((m) => { state.userMeta = m; render(); }),
    fb.subscribeUserSecurity(me.id, (s) => { state.userSecurity = s; if (state.tab === "settings" || state.showSecurityOverlay) render(); }),
    fb.subscribeLoginSessions(me.id, (ls) => { state.loginSessions = ls; if (state.showSecurityOverlay) render(); }),
    fb.subscribeEmailLogs(me.id, (el) => { state.emailLogs = el; if (state.showSecurityOverlay) render(); }),
    fb.subscribeAllWallets((w) => { state.allWallets = w; if (state.tab === "admin") render(); }),
    fb.subscribeWallet(me.id, (w) => { state.wallet = w; if (state.showOrdersOverlay) render(); }),
    fb.subscribeWalletTransactions(me.id, (t) => { state.walletTx = t; if (state.showOrdersOverlay) render(); }),
    fb.subscribeWalletOrders(me.id, (o) => { state.walletOrders = o; if (state.showOrdersOverlay) render(); }),
    fb.subscribeVouchers((v) => { state.vouchers = v; if (state.tab === "admin") render(); }),
    fb.subscribeContentReports((r) => { state.contentReports = r; if (state.tab === "admin") render(); }),
    fb.subscribeVerificationRequests((r) => { state.verificationRequests = r; if (state.tab === "admin") render(); }),
    fb.subscribeSocialPosts((p) => { state.posts = p; render(); }),
    fb.subscribePostExtras((e) => { state.postExtras = e; render(); }),
    fb.subscribeStories((s) => { state.stories = s; if (state.tab === "feed") render(); }),
    fb.subscribeReels((r) => { state.reels = r; if (state.showReelsOverlay) render(); }),
    fb.subscribeCommunityGroups((g) => { state.communityGroups = g; if (state.showGroupsOverlay) render(); }),
    fb.subscribeGroupChats(me.id, (gc) => { state.groupChats = gc; if (state.tab === "chat") render(); }),
    fb.subscribeBookmarkedIds(me.id, (s) => { state.bookmarkedIds = s; if (state.tab === "feed") render(); }),
    fb.subscribeGlobalChat((m) => { state.globalMessages = m; if (state.tab === "chat" && state.chatSubTab === "global") render(); }),
    fb.subscribeNotifications(me.id, (n) => { state.notifications = n; render(); }),
    fb.subscribeFriendRequests((r) => { state.friendRequests = r; render(); }),
    fb.subscribeFanpages((p) => { state.fanpages = p; if (state.showPagesOverlay || state.tab === "admin" || state.showOrdersOverlay) render(); })
  );

  fb.updateHeartbeat(me.id);
  state.heartbeatTimer = setInterval(() => fb.updateHeartbeat(me.id), 45000);
}

async function performLogout() {
  const dying = liveSelf();
  stopSubscriptions();
  state.user = null;
  fb.setSavedSession(null);
  state.tab = "feed";
  state.showHeaderMenu = false;
  state.showOrdersOverlay = false;
  state.showSecurityOverlay = false;
  state.showPagesOverlay = false;
  state.showReelsOverlay = false;
  state.showGroupsOverlay = false;
  state.viewingGroupId = null;
  state.communityGroupPosts = [];
  state.onlyBookmarked = false;
  state.viewingProfileId = null;
  render();
  if (dying && dying.role === "GUEST") await fb.deleteGuestAccountComplete(dying.id);
}

// ============================================================================
// MAIN RENDERER (EXACT 2-ROW FACEBOOK HEADER MATCHING ALL 11 SCREENSHOTS)
// ============================================================================

function render() {
  if (!fb.getResolvedFirebaseConfig().apiKey) return renderApiKeySetup();
  if (!state.user) return renderAuthScreen();

  const me = liveSelf();
  const guestCls = isGuest() ? "guest-locked" : "";
  const isAdmin = me.role === "ADMIN" || me.role === "COLLABORATOR";
  const unreadNotif = state.notifications.filter((n) => !n.isRead).length +
    state.friendRequests.filter((r) => r.toUserId === me.id && r.status === "PENDING").length;
  const tabTitle = state.viewingProfileId ? "Cá nhân" : (state.tab === "admin" && me.role === "COLLABORATOR" ? "CTV" : (TAB_TITLES[state.tab] || "Bảng tin"));

  let pageHtml = "";
  if (state.viewingProfileId) pageHtml = buildProfileHtml(state.viewingProfileId);
  else if (state.tab === "feed") pageHtml = buildFeedHtml();
  else if (state.tab === "chat") pageHtml = buildChatHtml();
  else if (state.tab === "notifications") pageHtml = buildNotificationsHtml();
  else if (state.tab === "donate") pageHtml = buildDonateHtml();
  else if (state.tab === "settings") pageHtml = buildSettingsHtml();
  else if (state.tab === "admin" && isAdmin) pageHtml = buildAdminPanelHtml(state, helpers);
  else if (state.tab === "profile") pageHtml = buildProfileHtml(me.id);

  const showBanner = state.sysConfig.announcement && state.sysConfig.announcement !== state.dismissedAnnouncement;

  $app().innerHTML = `
    <div class="app-wrap">
      <header class="fb-header">
        <div class="fb-header-row1">
          <button class="hdr-btn" id="btn-header-menu"><span class="material-symbols-rounded" style="font-size:26px;">menu</span></button>
          <div class="fb-title">${esc(tabTitle)}</div>
          <button class="hdr-btn ${guestCls}" id="btn-top-create" title="Tạo bài viết"><span class="material-symbols-rounded" style="font-size:25px;">add_box</span></button>
          <button class="hdr-btn" id="btn-top-search" title="Tìm kiếm"><span class="material-symbols-rounded" style="font-size:25px;">search</span></button>
          <button class="hdr-btn" id="btn-top-chat" title="Chat"><span class="material-symbols-rounded" style="font-size:24px;">mark_chat_unread</span></button>
        </div>
        <nav class="fb-header-row2">
          <button class="fb-nav-tab ${state.tab === "feed" && !state.viewingProfileId ? "active" : ""}" data-nav="feed"><span class="material-symbols-rounded">home</span></button>
          <button class="fb-nav-tab ${state.tab === "chat" && !state.viewingProfileId ? "active" : ""}" data-nav="chat"><span class="material-symbols-rounded">forum</span></button>
          <button class="fb-nav-tab ${state.tab === "notifications" && !state.viewingProfileId ? "active" : ""}" data-nav="notifications">
            <span class="material-symbols-rounded">notifications</span>
            ${unreadNotif > 0 ? `<span class="badge">${unreadNotif > 99 ? "99+" : unreadNotif}</span>` : ""}
          </button>
          <button class="fb-nav-tab ${state.tab === "donate" && !state.viewingProfileId ? "active" : ""}" data-nav="donate"><span class="material-symbols-rounded">favorite</span></button>
          <button class="fb-nav-tab ${state.tab === "settings" && !state.viewingProfileId ? "active" : ""}" data-nav="settings"><span class="material-symbols-rounded">settings</span></button>
          ${isAdmin ? `<button class="fb-nav-tab ${state.tab === "admin" && !state.viewingProfileId ? "active" : ""}" data-nav="admin"><span class="material-symbols-rounded">admin_panel_settings</span></button>` : ""}
          <button class="fb-nav-tab ${state.tab === "profile" && !state.viewingProfileId ? "active" : ""}" data-nav="profile">${avatarHtml(me.avatarUrl, 28)}</button>
        </nav>
      </header>

      ${showBanner ? `
        <div class="banner">
          <span>📢 ${esc(state.sysConfig.announcement)}</span>
          <button class="banner-close" id="btn-dismiss-banner">×</button>
        </div>` : ""}

      <main class="page-body">${pageHtml}</main>
    </div>

    ${state.showHeaderMenu ? `
      <div id="dd-backdrop" style="position:fixed;inset:0;z-index:85;"></div>
      <div class="dropdown-menu">
        <div class="dd-item" id="dd-theme"><span class="material-symbols-rounded" style="color:${state.darkMode ? "#fbbf24" : "#1877f2"};">${state.darkMode ? "light_mode" : "dark_mode"}</span> ${state.darkMode ? "Chuyển chế độ Sáng" : "Chuyển chế độ Tối"}</div>
        <div class="dd-item" id="dd-reels"><span class="material-symbols-rounded" style="color:#ec4899;">movie</span> Reels • Video ngắn</div>
        <div class="dd-item" id="dd-pages"><span class="material-symbols-rounded" style="color:#f97316;">flag</span> Trang</div>
        <div class="dd-item ${guestCls}" id="dd-orders"><span class="material-symbols-rounded" style="color:#10b981;">account_balance_wallet</span> Đơn hàng và thanh toán</div>
        <div class="dd-item ${guestCls}" id="dd-voucher"><span class="material-symbols-rounded" style="color:#9333ea;">confirmation_number</span> Nhập Voucher</div>
        <div class="dd-item ${guestCls}" id="dd-groups"><span class="material-symbols-rounded" style="color:#1877f2;">groups</span> Hội nhóm cộng đồng</div>
        <div class="dd-item" id="dd-saved"><span class="material-symbols-rounded" style="color:#f59e0b;">bookmark</span> Bài viết đã lưu</div>
        <div class="dd-item" id="dd-settings"><span class="material-symbols-rounded">settings</span> Cài đặt & Bảo mật</div>
        <div class="dd-divider"></div>
        <div class="dd-item" id="dd-logout" style="color:var(--danger);"><span class="material-symbols-rounded">logout</span> Đăng xuất (${esc(me.displayName)})</div>
      </div>` : ""}

    ${state.showOrdersOverlay ? buildOrdersOverlayHtml(state, helpers) : ""}
    ${state.showSecurityOverlay ? buildSecurityOverlayHtml(state, helpers) : ""}
    ${state.showPagesOverlay ? buildFullPagesOverlayHtml(state, helpers) : ""}
    ${state.showReelsOverlay ? buildReelsOverlayHtml() : ""}
    ${state.showGroupsOverlay ? buildGroupsOverlayHtml() : ""}
  `;

  wireAllEvents();
}

function renderApiKeySetup() {
  $app().innerHTML = `
    <div class="auth-page"><div class="auth-card">
      <div class="auth-brand"><div style="font-size:44px;">🔥</div><h1>Chat Online Web</h1><p>hongocnam.id.vn • Project <strong>calendar-b3db0</strong></p></div>
      <p style="font-size:13px;color:var(--text-muted);margin-bottom:14px;">Dán <strong>Firebase Web API Key</strong> (AIzaSy...) vào bên dưới hoặc sửa trong <code>config.js</code>.</p>
      <div class="form-group"><input id="setup-apikey" class="input" placeholder="AIzaSy..." /></div>
      <button id="setup-save-btn" class="btn btn-primary btn-full">Lưu & Kết nối Firebase</button>
    </div></div>`;
  document.getElementById("setup-save-btn").onclick = () => {
    const val = document.getElementById("setup-apikey").value.trim();
    if (!val) return toast("Vui lòng nhập Firebase Web API Key");
    fb.saveLocalApiKey(val);
    fb.initFirebase();
    bootAfterFirebase();
  };
}

let regDraft = null; // { username, displayName, email, password, sentAt }

function renderAuthScreen() {
  const isLogin = state.authTab === "login";
  const isRegOtpStep = !isLogin && regDraft != null;

  $app().innerHTML = `
    <div class="auth-page"><div class="auth-card">
      <div class="auth-brand"><h1>Chat Online</h1><p>hongocnam.id.vn • Đồng bộ Cloud với Android</p></div>
      <div class="auth-tabs">
        <button class="auth-tab ${isLogin ? "active" : ""}" id="tab-login">Đăng nhập</button>
        <button class="auth-tab ${!isLogin ? "active" : ""}" id="tab-register">Đăng ký</button>
      </div>

      ${isRegOtpStep ? `
        <div class="card-inner" style="margin-bottom:14px;">
          <div style="font-weight:700;color:#38bdf8;margin-bottom:4px;">📧 Xác minh Email đăng ký</div>
          <div style="font-size:12.5px;color:var(--text-muted);">
            Mã xác nhận 6 số đã được gửi tới <strong>${esc(regDraft.email)}</strong> (kiểm tra cả hộp thư Rác/Spam).
          </div>
        </div>
        <form id="reg-otp-form">
          <div class="form-group">
            <label class="form-label">Mã xác nhận 6 số</label>
            <input id="reg-otp-code" class="input" maxlength="6" inputmode="numeric" placeholder="Nhập 6 chữ số..." required style="letter-spacing:4px;font-weight:800;text-align:center;font-size:18px;" />
          </div>
          <button type="submit" class="btn btn-primary btn-full" id="reg-otp-verify-btn">Xác nhận & Tạo tài khoản</button>
        </form>
        <div style="display:flex;gap:8px;margin-top:10px;">
          <button class="btn btn-outline btn-sm" style="flex:1;" id="reg-otp-resend">Gửi lại mã</button>
          <button class="btn btn-soft btn-sm" style="flex:1;" id="reg-otp-back">Sửa thông tin</button>
        </div>
      ` : `
        <form id="auth-form">
          <div class="form-group"><label class="form-label">${isLogin ? "Tên đăng nhập hoặc Email" : "Tên đăng nhập"}</label><input id="auth-user" class="input" required placeholder="vd: ngocnam" /></div>
          ${!isLogin ? `
            <div class="form-group"><label class="form-label">Tên hiển thị</label><input id="auth-name" class="input" required placeholder="vd: Hồ Ngọc Nam" /></div>
            <div class="form-group"><label class="form-label">Email nhận mã xác nhận (bắt buộc)</label><input id="auth-email" type="email" class="input" required placeholder="email@gmail.com" /></div>` : ""}
          <div class="form-group"><label class="form-label">Mật khẩu</label><input id="auth-pass" type="password" class="input" required placeholder="Tối thiểu 6 ký tự" /></div>
          <button type="submit" class="btn btn-primary btn-full" id="auth-submit-btn">${isLogin ? "Đăng nhập" : "Gửi mã xác nhận về Email"}</button>
        </form>
        ${isLogin ? `
          <div style="text-align:center;margin-top:10px;">
            <button type="button" id="btn-forgot-pass" style="border:none;background:transparent;color:#38bdf8;font-weight:700;font-size:13px;cursor:pointer;">Quên mật khẩu? Gửi mã qua Email</button>
          </div>` : ""}
      `}

      <div style="margin:14px 0;text-align:center;color:var(--text-muted);font-size:12px;">— hoặc —</div>
      <button id="guest-login-btn" class="btn btn-outline btn-full" style="color:var(--emerald);border-color:var(--emerald);">
        <span class="material-symbols-rounded" style="font-size:18px;">explore</span> Vào nhanh bằng chế độ Khách (Guest)
      </button>
    </div></div>`;

  document.getElementById("tab-login").onclick = () => { regDraft = null; state.authTab = "login"; render(); };
  document.getElementById("tab-register").onclick = () => { state.authTab = "register"; render(); };

  if (isRegOtpStep) {
    document.getElementById("reg-otp-form").onsubmit = async (e) => {
      e.preventDefault();
      const btn = document.getElementById("reg-otp-verify-btn");
      btn.disabled = true;
      try {
        await fb.verifyEmailOtp(regDraft.email, "REGISTER", document.getElementById("reg-otp-code").value);
        const created = await fb.registerOnline(regDraft.username, regDraft.displayName, regDraft.email, regDraft.password);
        await fb.markEmailVerifiedForUser(created.id, regDraft.email);
        regDraft = null;
        state.user = created;
        toast(`Đăng ký thành công! Chào mừng ${created.displayName}!`);
        startSubscriptions();
        render();
      } catch (err) {
        toast(err.message || "Lỗi xác minh OTP");
        btn.disabled = false;
      }
    };
    document.getElementById("reg-otp-resend").onclick = async () => {
      const elapsed = Math.floor((Date.now() - (regDraft.sentAt || 0)) / 1000);
      if (elapsed < 45) return toast(`Vui lòng đợi ${45 - elapsed} giây để gửi lại mã!`);
      try {
        await fb.requestEmailOtp(regDraft.email, "REGISTER", regDraft.displayName);
        regDraft.sentAt = Date.now();
        toast("Đã gửi lại mã xác nhận 6 số về Email!");
      } catch (err) { toast(err.message); }
    };
    document.getElementById("reg-otp-back").onclick = () => { regDraft = null; render(); };
  } else {
    document.getElementById("auth-form").onsubmit = async (e) => {
      e.preventDefault();
      const btn = document.getElementById("auth-submit-btn");
      btn.disabled = true;
      try {
        const u = document.getElementById("auth-user").value;
        const p = document.getElementById("auth-pass").value;
        if (isLogin) {
          state.user = await fb.loginOnline(u, p);
          toast(`Chào mừng ${state.user.displayName}!`);
          startSubscriptions();
          render();
        } else {
          const name = document.getElementById("auth-name").value.trim();
          const email = document.getElementById("auth-email").value.trim().toLowerCase();
          if (name.length < 2) throw new Error("Tên hiển thị tối thiểu 2 ký tự");
          if (p.length < 6) throw new Error("Mật khẩu tối thiểu 6 ký tự");
          const { cleanUser, cleanEmail } = await fb.checkRegisterAvailability(u, email);
          await fb.requestEmailOtp(cleanEmail, "REGISTER", name);
          regDraft = { username: cleanUser, displayName: name, email: cleanEmail, password: p, sentAt: Date.now() };
          toast(`Đã gửi mã xác nhận 6 số tới ${cleanEmail}!`);
          render();
        }
      } catch (err) {
        toast(err.message || "Lỗi xác thực");
        btn.disabled = false;
      }
    };

    const fpBtn = document.getElementById("btn-forgot-pass");
    if (fpBtn) fpBtn.onclick = showForgotPasswordModal;
  }

  document.getElementById("guest-login-btn").onclick = async () => {
    try {
      state.user = await fb.loginAsGuestOnline();
      toast("Đã vào bằng chế độ Khách");
      startSubscriptions();
      render();
    } catch (err) { toast(err.message); }
  };
}

function showForgotPasswordModal() {
  let found = null;
  let lastSentAt = 0;

  const drawStep1 = () => {
    openModal("Quên mật khẩu • Gửi mã qua Email", `
      <p style="font-size:13px;color:var(--text-muted);margin-bottom:12px;">
        Nhập tên đăng nhập hoặc Email đã liên kết để nhận mã khôi phục 6 số qua Email.
      </p>
      <div class="form-group">
        <label class="form-label">Tên đăng nhập hoặc Email</label>
        <input id="fp-id" class="input" placeholder="vd: admin hoặc email@gmail.com" />
      </div>
      <button id="fp-send-btn" class="btn btn-primary btn-full">Gửi mã khôi phục về Email</button>
    `, () => {
      document.getElementById("fp-send-btn").onclick = async () => {
        const btn = document.getElementById("fp-send-btn");
        btn.disabled = true;
        try {
          found = await fb.findAccountForPasswordReset(document.getElementById("fp-id").value);
          await fb.requestEmailOtp(found.email, "RESET_PASSWORD", found.displayName);
          lastSentAt = Date.now();
          toast(`Đã gửi mã 6 số tới ${found.maskedEmail}!`);
          drawStep2();
        } catch (err) {
          toast(err.message);
          btn.disabled = false;
        }
      };
    });
  };

  const drawStep2 = () => {
    openModal("Đặt lại mật khẩu mới", `
      <div class="card-inner" style="margin-bottom:12px;">
        <div style="font-weight:700;color:#38bdf8;">Tài khoản: ${esc(found.displayName)} (@${esc(found.username)})</div>
        <div style="font-size:12px;color:var(--text-muted);margin-top:3px;">Mã khôi phục 6 số đã gửi tới <strong>${esc(found.maskedEmail)}</strong></div>
      </div>
      <div class="form-group">
        <label class="form-label">Mã xác nhận 6 số</label>
        <input id="fp-otp" class="input" maxlength="6" inputmode="numeric" placeholder="Nhập 6 chữ số..." style="letter-spacing:4px;font-weight:800;text-align:center;font-size:18px;" />
      </div>
      <div class="form-group">
        <label class="form-label">Mật khẩu mới (tối thiểu 6 ký tự)</label>
        <input id="fp-new-pass" type="password" class="input" placeholder="Nhập mật khẩu mới..." />
      </div>
      <div class="form-group">
        <label class="form-label">Xác nhận mật khẩu mới</label>
        <input id="fp-confirm-pass" type="password" class="input" placeholder="Nhập lại mật khẩu mới..." />
      </div>
      <button id="fp-confirm-btn" class="btn btn-emerald btn-full">Xác nhận đổi mật khẩu</button>
      <button id="fp-resend-btn" class="btn btn-outline btn-sm btn-full" style="margin-top:8px;">Gửi lại mã về Email</button>
    `, () => {
      document.getElementById("fp-confirm-btn").onclick = async () => {
        const btn = document.getElementById("fp-confirm-btn");
        btn.disabled = true;
        try {
          const p1 = document.getElementById("fp-new-pass").value;
          const p2 = document.getElementById("fp-confirm-pass").value;
          if (p1.length < 6) throw new Error("Mật khẩu mới tối thiểu 6 ký tự!");
          if (p1 !== p2) throw new Error("Xác nhận mật khẩu không khớp!");
          await fb.verifyEmailOtp(found.email, "RESET_PASSWORD", document.getElementById("fp-otp").value);
          await fb.resetPasswordWithVerifiedEmail(found.userId, p1);
          closeModal();
          toast("🎉 Đổi mật khẩu thành công! Bạn có thể đăng nhập ngay.");
        } catch (err) {
          toast(err.message);
          btn.disabled = false;
        }
      };
      document.getElementById("fp-resend-btn").onclick = async () => {
        const elapsed = Math.floor((Date.now() - lastSentAt) / 1000);
        if (elapsed < 45) return toast(`Vui lòng đợi ${45 - elapsed} giây để gửi lại mã!`);
        try {
          await fb.requestEmailOtp(found.email, "RESET_PASSWORD", found.displayName);
          lastSentAt = Date.now();
          toast(`Đã gửi lại mã tới ${found.maskedEmail}!`);
        } catch (err) { toast(err.message); }
      };
    });
  };

  drawStep1();
}

// ============================================================================
// SCREEN BUILDERS
// ============================================================================

function buildFeedHtml() {
  const me = liveSelf();
  const guestCls = isGuest() ? "guest-locked" : "";
  const followingIds = new Set(state.users.filter((u) => (u.followerIds || []).includes(me.id)).map((u) => u.id));
  const q = state.searchQuery.trim().toLowerCase();

  let list = state.posts.filter((p) => {
    if ((me.blockedIds || []).includes(p.authorId)) return false;
    if (state.onlyBookmarked && !state.bookmarkedIds.has(p.id)) return false;
    if (state.feedMode === 1 && p.authorId !== me.id && !(me.friendIds || []).includes(p.authorId)) return false;
    if (state.feedMode === 2 && p.authorId !== me.id && !followingIds.has(p.authorId)) return false;
    if (q && !(p.content || "").toLowerCase().includes(q) && !(p.authorName || "").toLowerCase().includes(q)) return false;
    return true;
  });
  if (state.feedMode === 3) {
    list = [...list].sort((a, b) =>
      ((b.likedBy?.length || 0) + (b.boostedLikes || 0)) * 2 + (b.commentCount || 0) * 3 -
      (((a.likedBy?.length || 0) + (a.boostedLikes || 0)) * 2 + (a.commentCount || 0) * 3)
    );
  }

  const suggestions = state.users
    .filter((u) => u.id !== me.id && !u.isBanned && !(me.friendIds || []).includes(u.id) && !(me.blockedIds || []).includes(u.id))
    .slice(0, 8);

  return `
    ${state.searchExpanded ? `<input id="feed-search" class="input" placeholder="🔍 Tìm bài viết, tác giả..." value="${esc(state.searchQuery)}" />` : ""}
    <div class="card card-pad" style="display:flex;align-items:center;gap:10px;">
      <div data-open-profile="${esc(me.id)}" style="cursor:pointer;">${avatarHtml(me.avatarUrl, 40)}</div>
      <div class="${guestCls}" id="btn-open-create-post" style="flex:1;border:1px solid var(--border);border-radius:99px;padding:9px 15px;color:var(--text-muted);cursor:pointer;">Bạn đang nghĩ gì?</div>
      <button class="hdr-btn ${guestCls}" id="btn-open-create-post-img"><span class="material-symbols-rounded" style="color:var(--text-muted);">image</span></button>
    </div>

    <div class="card">
      <div class="stories-row">
        <div class="story-card ${guestCls}" id="btn-create-story" style="align-items:center;justify-content:center;gap:6px;">
          <div style="width:40px;height:40px;border-radius:50%;background:var(--primary);color:#fff;display:flex;align-items:center;justify-content:center;"><span class="material-symbols-rounded">add</span></div>
          <div style="font-weight:700;font-size:12px;">Tạo tin</div>
        </div>
        ${state.stories.map((s) => `
          <div class="story-card" data-view-story="${esc(s.id)}" style="background:#${(s.bgColorHex ? (s.bgColorHex & 0xFFFFFF).toString(16).padStart(6, "0") : "1877f2")};">
            ${s.imageUrl ? `<img class="story-bg" src="${esc(s.imageUrl)}" loading="lazy" />` : ""}
            <div class="story-overlay">
              <div>${avatarHtml(s.authorAvatar, 30)}</div>
              <div style="font-size:11px;overflow:hidden;">${esc((s.textContent || "").slice(0, 60))}</div>
              <div style="font-size:11px;font-weight:700;">${esc(s.authorName)}</div>
            </div>
          </div>`).join("")}
      </div>
    </div>

    <div class="chips-row">
      ${[["0", "Tất cả"], ["1", "Bạn bè"], ["2", "Đang theo dõi"], ["3", "🔥 Nổi bật"]].map(([m, l]) => `<button class="chip ${String(state.feedMode) === m && !state.onlyBookmarked ? "active" : ""}" data-feed-mode="${m}">${l}</button>`).join("")}
      <button class="chip ${state.onlyBookmarked ? "active" : ""}" id="chip-saved-posts">🔖 Đã lưu (${state.bookmarkedIds.size})</button>
      <button class="chip" id="chip-open-reels" style="color:#ec4899;">🎬 Reels</button>
      <button class="chip" id="chip-open-pages" style="color:#f97316;">🚩 Trang</button>
    </div>

    ${suggestions.length > 0 && !state.onlyBookmarked && !q ? `
      <div class="card card-pad">
        <div style="font-weight:800;font-size:14.5px;margin-bottom:10px;">Những người bạn có thể biết</div>
        <div class="stories-row" style="padding:0;">
          ${suggestions.map((u) => `
            <div class="card-inner" style="width:136px;flex-shrink:0;text-align:center;display:flex;flex-direction:column;align-items:center;gap:6px;">
              <div style="cursor:pointer;" data-open-profile="${esc(u.id)}">${avatarHtml(u.avatarUrl, 54)}</div>
              <div style="font-weight:700;font-size:12.5px;white-space:nowrap;overflow:hidden;text-overflow:ellipsis;max-width:100%;" data-open-profile="${esc(u.id)}">${esc(u.displayName)}</div>
              <button class="btn btn-primary btn-xs btn-full" data-add-friend="${esc(u.id)}">+ Kết bạn</button>
            </div>`).join("")}
        </div>
      </div>` : ""}

    ${list.map(buildPostCardHtml).join("") || `<div class="card card-pad" style="text-align:center;color:var(--text-muted);">${state.onlyBookmarked ? "Bạn chưa lưu bài viết nào." : "Chưa có bài viết nào."}</div>`}`;
}

function buildPostCardHtml(p) {
  const me = liveSelf();
  const guestCls = isGuest() ? "guest-locked" : "";
  const extra = state.postExtras[p.id];
  const text = extra?.isEdited && extra?.editedContent ? extra.editedContent : (p.content || "");
  const liked = (p.likedBy || []).includes(me.id);
  const bookmarked = state.bookmarkedIds.has(p.id);
  const totalLikes = (p.likedBy?.length || 0) + (p.boostedLikes || 0);
  const canDelete = p.authorId === me.id || me.role === "ADMIN";
  return `
    <article class="card">
      <div class="post-header">
        <div data-open-profile="${esc(p.authorId)}" style="cursor:pointer;">${avatarHtml(p.authorAvatar, 40)}</div>
        <div style="flex:1;min-width:0;">
          <div style="font-weight:700;cursor:pointer;" data-open-profile="${esc(p.authorId)}">${esc(p.authorName)}${verifiedHtml(p.authorId)}</div>
          <div style="font-size:11.5px;color:var(--text-muted);">${formatTime(p.timestamp)} • 🌐</div>
        </div>
        <button class="hdr-btn" data-bookmark-post="${esc(p.id)}" title="${bookmarked ? "Bỏ lưu" : "Lưu bài viết"}">
          <span class="material-symbols-rounded" style="font-size:20px;color:${bookmarked ? "var(--amber)" : "var(--text-muted)"};">${bookmarked ? "bookmark" : "bookmark_border"}</span>
        </button>
        ${canDelete ? `<button class="hdr-btn" data-delete-post="${esc(p.id)}"><span class="material-symbols-rounded" style="font-size:19px;color:var(--danger);">delete</span></button>` : ""}
      </div>
      ${text ? `<div class="post-content">${esc(text)}</div>` : ""}
      ${p.imageUrl ? `<img class="post-image" src="${esc(p.imageUrl)}" loading="lazy" data-zoom-img="${esc(p.imageUrl)}" />` : ""}
      <div class="post-stats">
        <span>${totalLikes > 0 ? `👍 ${totalLikes.toLocaleString("vi-VN")}` : ""}</span>
        <span>${p.commentCount > 0 ? `${p.commentCount} bình luận` : ""} ${p.shareCount > 0 ? `  ${p.shareCount.toLocaleString("vi-VN")} chia sẻ` : ""}</span>
      </div>
      <div class="post-actions">
        <button class="post-action-btn ${liked ? "liked" : ""} ${guestCls}" data-like-post="${esc(p.id)}">👍 ${liked ? "Đã thích" : "Thích"}</button>
        <button class="post-action-btn ${guestCls}" data-comment-post="${esc(p.id)}">💬 Bình luận</button>
        <button class="post-action-btn ${guestCls}" data-share-post="${esc(p.id)}">↗ Chia sẻ</button>
      </div>
    </article>`;
}

function buildChatHtml() {
  const me = liveSelf();
  const friends = state.users.filter((u) => (me.friendIds || []).includes(u.id));
  const partner = friends.find((f) => f.id === state.activePartnerId) || null;
  const activeGroup = state.groupChats.find((g) => g.id === state.activeGroupChatId) || null;
  const msgs = state.chatSubTab === "global"
    ? state.globalMessages
    : state.chatSubTab === "private"
      ? state.privateMessages
      : state.groupMessages;
  const canSend = state.chatSubTab === "global" || (state.chatSubTab === "private" && partner) || (state.chatSubTab === "group" && activeGroup);

  return `
    <div class="chips-row">
      <button class="chip ${state.chatSubTab === "global" ? "active" : ""}" id="chat-tab-global">🌐 Chat Chung</button>
      <button class="chip ${state.chatSubTab === "private" ? "active" : ""}" id="chat-tab-private">💬 Chat Riêng (${friends.length})</button>
      <button class="chip ${state.chatSubTab === "group" ? "active" : ""}" id="chat-tab-group">👥 Nhóm (${state.groupChats.length})</button>
    </div>
    ${state.chatSubTab === "private" ? `
      <div class="chips-row">
        ${friends.map((f) => `<button class="chip ${state.activePartnerId === f.id ? "active" : ""}" data-select-partner="${esc(f.id)}">${esc(f.displayName)}</button>`).join("") || `<span style="font-size:12px;color:var(--text-muted);">Hãy kết bạn để nhắn tin riêng!</span>`}
      </div>` : ""}
    ${state.chatSubTab === "group" ? `
      <div class="chips-row">
        <button class="chip" id="btn-create-groupchat" style="color:var(--primary);">+ Tạo nhóm</button>
        ${state.groupChats.map((g) => `<button class="chip ${state.activeGroupChatId === g.id ? "active" : ""}" data-select-groupchat="${esc(g.id)}">${esc(g.avatarEmoji || "👥")} ${esc(g.name)}</button>`).join("")}
      </div>` : ""}
    <div class="card chat-box">
      <div class="chat-messages" id="chat-scroll-box">
        ${!canSend
          ? `<div style="margin:auto;color:var(--text-muted);">${state.chatSubTab === "private" ? "Chọn bạn bè phía trên để nhắn tin." : "Chọn hoặc tạo nhóm chat phía trên."}</div>`
          : msgs.map((m) => {
              const mine = m.senderId === me.id;
              return `<div class="msg-row ${mine ? "mine" : ""}">
                ${!mine ? `<div data-open-profile="${esc(m.senderId)}" style="cursor:pointer;">${avatarHtml(m.senderAvatar || "😀", 30)}</div>` : ""}
                <div class="msg-bubble">
                  ${!mine ? `<div class="msg-sender">${esc(m.senderName)}</div>` : ""}
                  ${m.content ? `<div>${esc(m.content)}</div>` : ""}
                  ${m.imageUrl ? `<img src="${esc(m.imageUrl)}" style="max-width:210px;border-radius:10px;margin-top:5px;display:block;cursor:zoom-in;" data-zoom-img="${esc(m.imageUrl)}" />` : ""}
                  <div class="msg-time">${formatTime(m.timestamp)}</div>
                </div>
              </div>`;
            }).join("")}
      </div>
      ${canSend ? `
        <form class="chat-input-bar" id="chat-send-form">
          <label class="hdr-btn"><span class="material-symbols-rounded" style="color:var(--emerald);">image</span><input type="file" id="chat-img-file" accept="image/*" hidden /></label>
          <input id="chat-text-input" class="input" placeholder="Nhập tin nhắn..." autocomplete="off" />
          <button type="submit" class="btn btn-primary btn-sm">Gửi</button>
        </form>` : ""}
    </div>`;
}

function buildNotificationsHtml() {
  const me = liveSelf();
  const reqs = state.friendRequests.filter((r) => r.toUserId === me.id && r.status === "PENDING");
  return `
    ${reqs.length ? `<div class="card card-pad"><div style="font-weight:800;margin-bottom:8px;">Lời mời kết bạn (${reqs.length})</div>
      ${reqs.map((r) => `<div style="display:flex;align-items:center;gap:10px;padding:8px 0;border-bottom:1px solid var(--border);">
        ${avatarHtml(r.fromUserAvatar, 40)}<div style="flex:1;"><strong>${esc(r.fromUserName)}</strong></div>
        <button class="btn btn-primary btn-xs" data-accept-req="${esc(r.id)}">Chấp nhận</button>
        <button class="btn btn-soft btn-xs" data-decline-req="${esc(r.id)}">Xóa</button>
      </div>`).join("")}</div>` : ""}
    <div class="card card-pad"><div style="font-weight:800;margin-bottom:8px;">Thông báo hoạt động</div>
      ${state.notifications.map((n) => `<div class="sec-row" style="border-radius:10px;background:${n.isRead ? "transparent" : "rgba(24,119,242,0.1)"};" data-read-notif="${esc(n.id)}" data-open-profile="${esc(n.actorId)}">
        <div style="display:flex;gap:10px;align-items:center;">${avatarHtml(n.actorAvatar, 36)}<div><strong>${esc(n.actorName)}</strong> ${esc(n.previewText)}<div style="font-size:11px;color:var(--text-muted);">${formatTime(n.timestamp)}</div></div></div>
      </div>`).join("") || `<div style="text-align:center;color:var(--text-muted);padding:20px;">Chưa có thông báo nào.</div>`}
    </div>`;
}

function buildDonateHtml() {
  const qrUrl = "https://img.vietqr.io/image/VCB-1070305973-qr_only.png?accountName=HO%20NGOC%20NAM";
  return `
    <div style="background:#ffffff;color:#0f172a;border-radius:26px;padding:22px 20px;box-shadow:0 10px 28px rgba(0,0,0,0.28);max-width:460px;width:100%;margin:6px auto;">
      <div style="display:flex;align-items:center;gap:14px;margin-bottom:20px;">
        <img src="assets/ic_vcb.png" alt="Vietcombank" style="width:56px;height:56px;object-fit:contain;border-radius:12px;flex-shrink:0;" />
        <div style="flex:1;min-width:0;">
          <div style="font-size:21px;font-weight:800;color:#006838;line-height:1.2;">Vietcombank</div>
          <div style="display:flex;align-items:center;gap:6px;margin-top:4px;">
            <strong style="font-size:15px;color:#0f172a;">STK: 1070305973</strong>
            <button id="donate-copy-stk" title="Sao chép STK" style="border:none;background:transparent;color:#4f46e5;cursor:pointer;padding:2px;display:inline-flex;align-items:center;">
              <span class="material-symbols-rounded" style="font-size:18px;">content_copy</span>
            </button>
          </div>
          <div style="font-size:13.5px;font-weight:700;color:#64748b;margin-top:2px;">CTK: HO NGOC NAM</div>
        </div>
      </div>

      <div style="background:#f1f5f9;border-radius:22px;padding:18px;width:252px;height:252px;margin:0 auto 18px;display:flex;align-items:center;justify-content:center;">
        <img src="${qrUrl}" alt="VietQR Vietcombank 1070305973" style="width:216px;height:216px;object-fit:contain;border-radius:14px;background:#fff;padding:6px;" />
      </div>

      <div style="text-align:center;font-size:12.5px;font-weight:600;color:#64748b;margin-bottom:18px;">
        Quét mã VietQR để tự động điền Ngân hàng &amp; STK
      </div>

      <button id="donate-transfer-btn" style="width:100%;border:none;border-radius:99px;padding:14px 18px;background:linear-gradient(90deg,#6366f1,#14b8a6);color:#ffffff;font-size:16px;font-weight:800;font-family:inherit;cursor:pointer;display:flex;align-items:center;justify-content:center;gap:8px;box-shadow:0 6px 16px rgba(99,102,241,0.32);">
        <span class="material-symbols-rounded" style="font-size:21px;">account_balance</span>
        Chuyển khoản
      </button>
    </div>`;
}

// EXACT SCREENSHOT 4 MATCH
function buildSettingsHtml() {
  const me = liveSelf();
  const guest = isGuest();
  const isVer = Boolean(state.userMeta[me.id]?.isVerified);
  const roleLabel = me.role === "ADMIN" ? "Quản trị viên" : me.role === "COLLABORATOR" ? "Cộng tác viên" : me.role === "GUEST" ? "Khách" : "Thành viên";

  return `
    <div class="card card-pad" style="display:flex;gap:14px;align-items:center;">
      ${avatarHtml(me.avatarUrl, 64)}
      <div style="flex:1;min-width:0;">
        <div style="font-size:19px;font-weight:800;">${esc(me.displayName)}</div>
        <div style="font-size:13px;color:var(--text-muted);">@${esc(me.username)}</div>
        ${(state.userSecurity.email || me.email) ? `<div style="font-size:12.5px;color:#38bdf8;">${esc(state.userSecurity.email || me.email)}</div>` : ""}
        ${me.bio ? `<div style="font-size:12.5px;margin-top:4px;">${esc(me.bio)}</div>` : ""}
        <span style="display:inline-block;margin-top:6px;padding:3px 9px;border-radius:8px;font-size:11px;font-weight:700;background:${me.role === "ADMIN" ? "rgba(239,68,68,0.18)" : "rgba(79,70,229,0.18)"};color:${me.role === "ADMIN" ? "#f87171" : "#818cf8"};">${roleLabel}</span>
      </div>
    </div>

    ${!guest ? `
      <div class="card card-pad" id="btn-open-security" style="display:flex;align-items:center;gap:12px;cursor:pointer;">
        <div style="width:42px;height:42px;border-radius:50%;background:rgba(16,185,129,0.15);color:var(--emerald);display:flex;align-items:center;justify-content:center;"><span class="material-symbols-rounded">verified_user</span></div>
        <div style="flex:1;">
          <div style="font-weight:700;font-size:15px;">Đăng nhập và bảo mật</div>
          <div style="font-size:12px;color:var(--text-muted);">Thông tin liên hệ, đổi mật khẩu, 2FA, Nơi bạn đăng nhập</div>
        </div>
        <span class="material-symbols-rounded" style="color:var(--text-muted);">chevron_right</span>
      </div>

      <div class="card card-pad" id="btn-settings-verify" style="display:flex;align-items:center;gap:12px;cursor:pointer;">
        <div style="width:42px;height:42px;border-radius:50%;background:rgba(24,119,242,0.15);color:var(--primary);display:flex;align-items:center;justify-content:center;"><span class="material-symbols-rounded">verified</span></div>
        <div style="flex:1;">
          <div style="font-weight:700;font-size:15px;">Xác minh tài khoản (Tick xanh) ${isVer ? `<span class="material-symbols-rounded verified-icon">verified</span>` : ""}</div>
          <div style="font-size:12px;color:${isVer ? "#38bdf8" : "var(--text-muted)"};">${isVer ? "Tài khoản của bạn đã được cấp tick xanh chính chủ" : "Mua & kích hoạt Tick xanh ngay trong mục Đơn hàng và thanh toán"}</div>
        </div>
      </div>` : ""}

    <div class="card card-pad" style="position:relative;">
      <div class="${guest ? "guest-locked" : ""}">
        <div style="font-weight:800;font-size:15.5px;margin-bottom:12px;">👤 Chỉnh sửa Profile cá nhân</div>
        <label class="btn btn-outline btn-full" style="color:#38bdf8;margin-bottom:10px;">
          📷 Tải ảnh đại diện lên (JPG, PNG...)
          <input type="file" id="settings-avatar-file" accept="image/*" hidden ${guest ? "disabled" : ""} />
        </label>
        <div style="font-size:12px;color:var(--text-muted);margin-bottom:6px;">Hoặc chọn nhanh biểu tượng:</div>
        <div style="display:flex;justify-content:space-between;margin-bottom:12px;">
          ${QUICK_EMOJIS.map((em) => `<button type="button" class="hdr-btn" style="background:var(--surface-2);font-size:19px;" data-pick-emoji="${em}">${em}</button>`).join("")}
        </div>
        <form id="settings-profile-form">
          <div class="form-group"><label class="form-label">Tên hiển thị</label><input id="set-name" class="input" value="${esc(me.displayName)}" ${guest ? "readonly" : ""} /></div>
          <div class="form-group"><label class="form-label">Tiểu sử</label><textarea id="set-bio" class="textarea" ${guest ? "readonly" : ""}>${esc(me.bio)}</textarea></div>
          <div class="form-group"><label class="form-label">Giới tính</label><select id="set-gender" class="select" ${guest ? "disabled" : ""}>${["Nam", "Nữ", "Khác", "Chưa cập nhật"].map((g) => `<option value="${g}" ${me.gender === g ? "selected" : ""}>${g}</option>`).join("")}</select></div>
          <div class="form-group"><label class="form-label">Ngày sinh nhật</label><input id="set-birthday" class="input" value="${esc(me.birthday)}" ${guest ? "readonly" : ""} /></div>
          <div class="form-group"><label class="form-label">Liên kết mạng xã hội (mỗi dòng 1 link)</label><textarea id="set-links" class="textarea" ${guest ? "readonly" : ""}>${esc((me.socialLinks || []).join("\n"))}</textarea></div>
          <button type="submit" class="btn btn-indigo btn-full">Lưu thay đổi Profile</button>
        </form>
      </div>
      ${guest ? `<div id="settings-guest-overlay" style="position:absolute;inset:0;cursor:pointer;z-index:5;"></div>` : ""}
    </div>

    ${!guest ? `
      <div class="card card-pad">
        <div style="font-weight:800;margin-bottom:10px;">🔑 Đổi mật khẩu nhanh</div>
        <form id="settings-pass-form">
          <div class="form-group"><input id="old-pass" type="password" class="input" placeholder="Mật khẩu hiện tại" required /></div>
          <div class="form-group"><input id="new-pass" type="password" class="input" placeholder="Mật khẩu mới (tối thiểu 6 ký tự)" required /></div>
          <button type="submit" class="btn btn-emerald btn-full">Cập nhật mật khẩu</button>
        </form>
      </div>` : ""}

    <button id="btn-settings-logout" class="btn btn-danger btn-full">🚪 Đăng xuất tài khoản</button>`;
}

function buildProfileHtml(targetId) {
  const me = liveSelf();
  const u = state.users.find((x) => x.id === targetId) || (targetId === me.id ? me : null);
  if (!u) return `<div class="card card-pad">Không tìm thấy người dùng này.</div>`;
  const isSelf = u.id === me.id, guestCls = isGuest() ? "guest-locked" : "";
  const meta = state.userMeta[u.id] || {};
  const isFriend = (me.friendIds || []).includes(u.id);
  const isFollowing = (u.followerIds || []).includes(me.id);
  const lockedViewer = meta.isProfileLocked && !isSelf && !isFriend && me.role !== "ADMIN";
  const userPosts = state.posts.filter((p) => p.authorId === u.id);

  return `
    ${state.viewingProfileId ? `<button class="btn btn-soft btn-sm" id="btn-profile-back" style="align-self:flex-start;">← Quay lại</button>` : ""}
    <div class="card">
      <div style="height:160px;background:linear-gradient(120deg,#334155,#475569);overflow:hidden;">${u.coverUrl ? `<img src="${esc(u.coverUrl)}" style="width:100%;height:100%;object-fit:cover;" />` : ""}</div>
      <div style="display:flex;flex-direction:column;align-items:center;margin-top:-56px;padding:0 16px 16px;">
        ${isSelf ? `<div class="chip ${guestCls}" id="btn-edit-intro-pill" style="background:var(--surface);margin-bottom:8px;">${esc(u.thoughtNote || "Chia sẻ suy nghĩ...")}</div>` : (u.thoughtNote ? `<div class="chip" style="background:var(--surface);margin-bottom:8px;">${esc(u.thoughtNote)}</div>` : "")}
        <div style="border:4px solid var(--surface);border-radius:50%;">${avatarHtml(u.avatarUrl, 104)}</div>
        <h2 style="margin-top:8px;font-size:21px;font-weight:800;">${esc(u.displayName)}${verifiedHtml(u.id)}</h2>
        <div style="font-size:12.5px;color:var(--text-muted);">@${esc(u.username)} • ${u.friendIds.length} bạn bè • ${(u.followerIds.length + u.boostedFollowers).toLocaleString("vi-VN")} người theo dõi</div>
        ${meta.isProfessionalMode ? `<div style="margin-top:4px;font-size:12px;color:#818cf8;font-weight:700;">💼 ${esc(meta.professionalCategory || "Người sáng tạo nội dung số")}</div>` : ""}
        ${u.bio ? `<p style="margin-top:6px;text-align:center;">${esc(u.bio)}</p>` : ""}
        <div style="display:flex;gap:8px;margin-top:12px;flex-wrap:wrap;justify-content:center;">
          ${isSelf ? `
            <button class="btn btn-primary btn-sm ${guestCls}" id="btn-edit-intro">Sửa giới thiệu</button>
            <button class="btn btn-soft btn-sm ${guestCls}" id="btn-profile-goto-settings">Chỉnh sửa</button>
            <button class="btn btn-soft btn-sm ${guestCls}" id="btn-profile-modes">⋯</button>
          ` : `
            <button class="btn ${isFollowing ? "btn-soft" : "btn-indigo"} btn-sm ${guestCls}" data-follow-user="${esc(u.id)}">${isFollowing ? "✓ Đang theo dõi" : "+ Theo dõi"}</button>
            ${isFriend ? `<button class="btn btn-emerald btn-sm" data-msg-user="${esc(u.id)}">💬 Nhắn tin</button>` : `<button class="btn btn-primary btn-sm" data-add-friend="${esc(u.id)}">+ Kết bạn</button>`}`}
        </div>
      </div>
    </div>
    ${lockedViewer ? `<div class="card card-pad" style="text-align:center;padding:28px;">🛡️ <strong>${esc(u.displayName)} đã khóa bảo vệ trang cá nhân</strong></div>`
      : userPosts.map(buildPostCardHtml).join("")}`;
}

function buildPagesOverlayHtml() {
  const me = liveSelf(), guestCls = isGuest() ? "guest-locked" : "";
  const page = state.viewingPageId ? state.fanpages.find((p) => p.id === state.viewingPageId) : null;
  const isOwner = page && (page.creatorId === me.id || me.role === "ADMIN");
  return `
    <div class="overlay-page"><div class="overlay-inner">
      <div class="overlay-header">
        <button class="hdr-btn" id="pg-ov-close"><span class="material-symbols-rounded">arrow_back</span></button>
        <strong style="flex:1;font-size:18px;">${page ? esc(page.name) : "Trang"}</strong>
        ${!page ? `<button class="btn btn-primary btn-sm ${guestCls}" id="btn-create-page">+ Tạo Trang</button>` : ""}
      </div>
      <div class="page-body">
        ${page ? `
          <div class="card card-pad">
            <div style="display:flex;align-items:center;gap:12px;">
              ${avatarHtml(page.avatarUrl || "🚩", 56)}
              <div style="flex:1;"><strong>${esc(page.name)}</strong> ${page.isVerified ? `<span class="material-symbols-rounded verified-icon">verified</span>` : ""}
                <div style="font-size:12px;color:var(--text-muted);">${esc(page.category)} • ${(page.followerIds?.length || 0) + (page.boostedFollowers || 0)} người theo dõi</div>
              </div>
              <button class="btn ${(page.followerIds || []).includes(me.id) ? "btn-soft" : "btn-primary"} btn-sm ${guestCls}" data-follow-page="${esc(page.id)}">${(page.followerIds || []).includes(me.id) ? "Đang theo dõi" : "Theo dõi"}</button>
            </div>
            ${isOwner ? `
              <div style="display:flex;gap:8px;margin-top:12px;">
                <button class="btn btn-primary btn-sm" style="flex:1;" id="btn-page-run-ad">📢 Chạy quảng cáo Trang</button>
              </div>
              <form id="page-new-post-form" style="display:flex;gap:8px;margin-top:10px;">
                <input id="page-new-post-txt" class="input" placeholder="Đăng bài viết mới lên Trang..." required />
                <button class="btn btn-indigo btn-sm" type="submit">Đăng</button>
              </form>` : ""}
          </div>
          ${state.fanpagePosts.map((fp) => `<div class="card card-pad"><div style="font-weight:700;">${esc(page.name)}</div><div style="margin:6px 0;">${esc(fp.content || "")}</div>${fp.imageUrl ? `<img class="post-image" src="${esc(fp.imageUrl)}" />` : ""}</div>`).join("") || `<div class="card card-pad" style="text-align:center;color:var(--text-muted);">Chưa có bài viết nào.</div>`}
        ` : state.fanpages.map((p) => `
          <div class="card card-pad" style="display:flex;align-items:center;gap:12px;">
            <div style="cursor:pointer;" data-open-page="${esc(p.id)}">${avatarHtml(p.avatarUrl || "🚩", 48)}</div>
            <div style="flex:1;cursor:pointer;" data-open-page="${esc(p.id)}">
              <strong>${esc(p.name)}</strong> ${p.isVerified ? `<span class="material-symbols-rounded verified-icon">verified</span>` : ""}
              <div style="font-size:12px;color:var(--text-muted);">${esc(p.category)} • ${(p.followerIds?.length || 0) + (p.boostedFollowers || 0)} theo dõi</div>
            </div>
            <button class="btn ${(p.followerIds || []).includes(me.id) ? "btn-soft" : "btn-primary"} btn-xs ${guestCls}" data-follow-page="${esc(p.id)}">${(p.followerIds || []).includes(me.id) ? "Đang theo dõi" : "Theo dõi"}</button>
          </div>`).join("")}
      </div>
    </div></div>`;
}

function buildReelsOverlayHtml() {
  const me = liveSelf(), guestCls = isGuest() ? "guest-locked" : "";
  return `
    <div class="overlay-page"><div class="overlay-inner">
      <div class="overlay-header">
        <button class="hdr-btn" id="reels-ov-close"><span class="material-symbols-rounded">arrow_back</span></button>
        <strong style="flex:1;font-size:18px;">🎬 Reels • Video ngắn</strong>
        <button class="btn btn-primary btn-sm ${guestCls}" id="btn-create-reel">+ Đăng Reel</button>
      </div>
      <div class="page-body">
        ${state.reels.length === 0
          ? `<div class="card card-pad" style="text-align:center;padding:34px;color:var(--text-muted);">Chưa có video Reels nào. Hãy bấm "+ Đăng Reel" để chia sẻ!</div>`
          : state.reels.map((r) => {
              const liked = (r.likedBy || []).includes(me.id);
              const canDel = r.authorId === me.id || me.role === "ADMIN";
              return `
                <div class="card">
                  <div class="post-header">
                    ${avatarHtml(r.authorAvatar, 36)}
                    <div style="flex:1;"><strong>${esc(r.authorName)}</strong>${verifiedHtml(r.authorId)}<div style="font-size:11px;color:var(--text-muted);">${formatTime(r.createdAt || r.timestamp)}</div></div>
                    ${canDel ? `<button class="hdr-btn" data-del-reel="${esc(r.id)}"><span class="material-symbols-rounded" style="color:var(--danger);font-size:19px;">delete</span></button>` : ""}
                  </div>
                  <video src="${esc(r.videoUrl)}" controls playsinline style="width:100%;max-height:420px;background:#000;display:block;"></video>
                  ${r.caption ? `<div class="post-content" style="padding-top:8px;">${esc(r.caption)}</div>` : ""}
                  <div class="post-actions" style="grid-template-columns:1fr 1fr;">
                    <button class="post-action-btn ${liked ? "liked" : ""} ${guestCls}" data-like-reel="${esc(r.id)}">❤️ ${liked ? "Đã thích" : "Thích"} (${(r.likedBy || []).length})</button>
                    <button class="post-action-btn ${guestCls}" data-share-reel="${esc(r.id)}">↗ Chia sẻ ra Bảng tin</button>
                  </div>
                </div>`;
            }).join("")}
      </div>
    </div></div>`;
}

function buildGroupsOverlayHtml() {
  const me = liveSelf(), guestCls = isGuest() ? "guest-locked" : "";
  const grp = state.viewingGroupId ? state.communityGroups.find((x) => x.id === state.viewingGroupId) : null;

  if (grp) {
    const joined = (grp.memberIds || []).includes(me.id);
    const isAdminOrCreator = grp.creatorId === me.id || me.role === "ADMIN";
    return `
      <div class="overlay-page"><div class="overlay-inner">
        <div class="overlay-header">
          <button class="hdr-btn" id="groups-ov-close"><span class="material-symbols-rounded">arrow_back</span></button>
          <div style="flex:1;min-width:0;">
            <div style="font-weight:800;font-size:16px;white-space:nowrap;overflow:hidden;text-overflow:ellipsis;">${esc(grp.name)}</div>
            <div style="font-size:11.5px;color:var(--text-muted);">${(grp.memberIds || []).length} thành viên • ${grp.privacy === "PRIVATE" ? "Nhóm riêng tư" : "Nhóm công khai"}</div>
          </div>
          <button class="btn ${joined ? "btn-soft" : "btn-primary"} btn-xs ${guestCls}" data-join-group="${esc(grp.id)}">${joined ? "Đã tham gia" : "Tham gia"}</button>
        </div>
        <div class="page-body">
          <div class="card">
            ${grp.coverUrl ? `<div style="height:140px;overflow:hidden;"><img src="${esc(grp.coverUrl)}" style="width:100%;height:100%;object-fit:cover;" /></div>` : ""}
            <div class="card-pad" style="display:flex;gap:12px;align-items:center;">
              ${avatarHtml(grp.iconEmoji || grp.coverEmoji || "👥", 52)}
              <div style="flex:1;">
                <strong style="font-size:17px;">${esc(grp.name)}</strong>
                <div style="font-size:12.5px;color:var(--text-muted);margin-top:3px;">${esc(grp.description || "Nhóm cộng đồng Chat Online")}</div>
              </div>
            </div>
          </div>

          ${joined ? `
            <div class="card card-pad" style="display:flex;align-items:center;gap:10px;">
              ${avatarHtml(me.avatarUrl, 38)}
              <div class="${guestCls}" id="cg-new-post-btn" style="flex:1;border:1px solid var(--border);border-radius:99px;padding:9px 14px;color:var(--text-muted);cursor:pointer;">Viết bài chia sẻ vào nhóm...</div>
            </div>` : `
            <div class="card card-pad" style="text-align:center;color:var(--text-muted);font-size:13px;">
              Bấm <strong>Tham gia</strong> ở góc trên để đăng bài và tương tác trong nhóm này.
            </div>`}

          ${state.communityGroupPosts.map((gp) => {
            const liked = (gp.likedBy || []).includes(me.id);
            const canDel = gp.authorId === me.id || isAdminOrCreator;
            return `
              <div class="card">
                <div class="post-header">
                  <div data-open-profile="${esc(gp.authorId)}" style="cursor:pointer;">${avatarHtml(gp.authorAvatar, 38)}</div>
                  <div style="flex:1;">
                    <div style="font-weight:700;cursor:pointer;" data-open-profile="${esc(gp.authorId)}">${esc(gp.authorName)}${verifiedHtml(gp.authorId)}</div>
                    <div style="font-size:11px;color:var(--text-muted);">${formatTime(gp.timestamp || gp.createdAt)}</div>
                  </div>
                  ${canDel ? `<button class="hdr-btn" data-del-gpost="${esc(gp.id)}"><span class="material-symbols-rounded" style="font-size:19px;color:var(--danger);">delete</span></button>` : ""}
                </div>
                ${gp.content ? `<div class="post-content">${esc(gp.content)}</div>` : ""}
                ${gp.imageUrl ? `<img class="post-image" src="${esc(gp.imageUrl)}" data-zoom-img="${esc(gp.imageUrl)}" />` : ""}
                <div class="post-actions" style="grid-template-columns:1fr 1fr;">
                  <button class="post-action-btn ${liked ? "liked" : ""} ${guestCls}" data-like-gpost="${esc(gp.id)}">👍 ${liked ? "Đã thích" : "Thích"} (${(gp.likedBy || []).length})</button>
                  <button class="post-action-btn ${guestCls}" data-share-gpost="${esc(gp.id)}">↗ Chia sẻ ra Bảng tin</button>
                </div>
              </div>`;
          }).join("") || `<div class="card card-pad" style="text-align:center;padding:28px;color:var(--text-muted);">Chưa có bài viết nào trong nhóm này.</div>`}
        </div>
      </div></div>`;
  }

  return `
    <div class="overlay-page"><div class="overlay-inner">
      <div class="overlay-header">
        <button class="hdr-btn" id="groups-ov-close"><span class="material-symbols-rounded">arrow_back</span></button>
        <strong style="flex:1;font-size:18px;">👥 Hội nhóm cộng đồng</strong>
        <button class="btn btn-primary btn-sm ${guestCls}" id="btn-create-comm-group">+ Tạo nhóm</button>
      </div>
      <div class="page-body">
        ${state.communityGroups.length === 0
          ? `<div class="card card-pad" style="text-align:center;padding:34px;color:var(--text-muted);">Chưa có hội nhóm cộng đồng nào.</div>`
          : state.communityGroups.map((g) => {
              const joined = (g.memberIds || []).includes(me.id);
              return `
                <div class="card card-pad" style="display:flex;align-items:center;gap:12px;">
                  <div style="cursor:pointer;" data-open-group="${esc(g.id)}">${avatarHtml(g.iconEmoji || g.coverEmoji || "👥", 48)}</div>
                  <div style="flex:1;cursor:pointer;min-width:0;" data-open-group="${esc(g.id)}">
                    <strong>${esc(g.name)}</strong>
                    <div style="font-size:12px;color:var(--text-muted);">${(g.memberIds || []).length} thành viên • ${esc(g.description || "Nhóm cộng đồng")}</div>
                  </div>
                  <button class="btn ${joined ? "btn-soft" : "btn-primary"} btn-xs ${guestCls}" data-join-group="${esc(g.id)}">${joined ? "Đã tham gia" : "Tham gia"}</button>
                </div>`;
            }).join("")}
      </div>
    </div></div>`;
}

// ============================================================================
// MODALS
// ============================================================================

function showVoucherModal() {
  if (guardGuest()) return;
  openModal("Nhập mã Voucher cộng tiền", `
    <div class="form-group"><label class="form-label">Mã Voucher (VD: FREEBALANCE)</label><input id="v-code-inp" class="input" style="text-transform:uppercase;" placeholder="Nhập mã..." /></div>
    <button id="v-submit" class="btn btn-indigo btn-full">Áp dụng Voucher</button>
  `, () => {
    document.getElementById("v-submit").onclick = async () => {
      try {
        const amt = await fb.redeemCreditVoucher(liveSelf(), document.getElementById("v-code-inp").value);
        toast(`🎉 Cộng thành công +${amt.toLocaleString("vi-VN")}đ vào ví!`);
        closeModal();
      } catch (err) { toast(err.message); }
    };
  });
}

function showCreatePostModal() {
  if (guardGuest()) return;
  let img = "";
  openModal("Tạo bài viết", `
    <textarea id="cp-text" class="textarea" rows="4" placeholder="Bạn đang nghĩ gì?"></textarea>
    <div style="margin:10px 0;"><label class="btn btn-soft btn-sm">📷 Thêm ảnh <input type="file" id="cp-file" accept="image/*" hidden /></label> <span id="cp-st" style="font-size:12px;color:var(--text-muted);"></span></div>
    <button id="cp-go" class="btn btn-primary btn-full">Đăng bài</button>
  `, () => {
    document.getElementById("cp-file").onchange = async (e) => {
      if (!e.target.files[0]) return;
      img = await fb.compressImageFile(e.target.files[0], 900, 0.78);
      document.getElementById("cp-st").textContent = "✅ Đã chọn ảnh";
    };
    document.getElementById("cp-go").onclick = async () => {
      const txt = document.getElementById("cp-text").value.trim();
      if (!txt && !img) return toast("Nhập nội dung hoặc chọn ảnh!");
      await fb.createPost(liveSelf(), txt, img);
      closeModal(); toast("Đã đăng bài viết!");
    };
  });
}

function showCommentsModal(post) {
  if (guardGuest()) return;
  openModal(`Bình luận • ${post.authorName}`, `<div id="cmt-list" style="margin-bottom:12px;">Đang tải...</div>
    <form id="cmt-form" style="display:flex;gap:8px;"><input id="cmt-inp" class="input" placeholder="Viết bình luận..." required /><button class="btn btn-primary btn-sm" type="submit">Gửi</button></form>`, async () => {
    const load = async () => {
      const list = await fb.fetchPostComments(post.id);
      document.getElementById("cmt-list").innerHTML = list.map((c) => `<div style="display:flex;gap:8px;margin-bottom:8px;">${avatarHtml(c.authorAvatar, 28)}<div class="card-inner" style="flex:1;padding:7px 10px;"><strong style="font-size:12px;">${esc(c.authorName)}</strong><div style="font-size:13px;">${esc(c.content)}</div></div></div>`).join("") || `<div style="color:var(--text-muted);">Chưa có bình luận.</div>`;
    };
    await load();
    document.getElementById("cmt-form").onsubmit = async (e) => {
      e.preventDefault();
      const inp = document.getElementById("cmt-inp");
      await fb.addPostComment(post, liveSelf(), inp.value);
      inp.value = ""; await load();
    };
  });
}

// ============================================================================
// EVENT WIRING
// ============================================================================

function wireAllEvents() {
  const me = liveSelf();
  const byId = (id, fn) => { const el = document.getElementById(id); if (el) el.onclick = fn; };

  // Header & Nav
  byId("btn-header-menu", () => { state.showHeaderMenu = !state.showHeaderMenu; render(); });
  byId("dd-backdrop", () => { state.showHeaderMenu = false; render(); });
  byId("btn-top-create", showCreatePostModal);
  byId("btn-top-search", () => { state.viewingProfileId = null; state.tab = "feed"; state.searchExpanded = !state.searchExpanded; render(); });
  byId("btn-top-chat", () => { state.viewingProfileId = null; state.tab = "chat"; render(); });
  byId("btn-dismiss-banner", () => { state.dismissedAnnouncement = state.sysConfig.announcement; render(); });
  byId("donate-copy-stk", () => {
    navigator.clipboard?.writeText("1070305973").catch(() => {});
    toast("Đã sao chép STK: 1070305973");
  });
  byId("donate-transfer-btn", () => {
    navigator.clipboard?.writeText("1070305973").catch(() => {});
    toast("Đã sao chép STK 1070305973! Đang mở ứng dụng Vietcombank...");
    const fallbackUrl = "https://dl.vietqr.io/pay?app=vcb&ba=1070305973@vcb";
    const isAndroid = /Android/i.test(navigator.userAgent || "");
    if (isAndroid) {
      window.location.href =
        "intent:#Intent;package=com.VCB;S.browser_fallback_url=" +
        encodeURIComponent(fallbackUrl) +
        ";end";
    } else {
      window.location.href = fallbackUrl;
    }
  });

  document.querySelectorAll("[data-nav]").forEach((el) => {
    el.onclick = () => { state.viewingProfileId = null; state.showHeaderMenu = false; state.tab = el.dataset.nav; render(); };
  });

  // Dropdown Menu
  byId("dd-theme", () => { state.showHeaderMenu = false; state.darkMode = !state.darkMode; applyTheme(); render(); });
  byId("dd-reels", () => { state.showHeaderMenu = false; state.showReelsOverlay = true; render(); });
  byId("dd-pages", () => { state.showHeaderMenu = false; state.showPagesOverlay = true; state.viewingPageId = null; render(); });
  byId("dd-orders", () => { state.showHeaderMenu = false; if (!guardGuest()) { state.showOrdersOverlay = true; render(); } });
  byId("dd-voucher", () => { state.showHeaderMenu = false; showVoucherModal(); });
  byId("dd-groups", () => { state.showHeaderMenu = false; if (!guardGuest()) { state.showGroupsOverlay = true; state.viewingGroupId = null; render(); } });
  byId("dd-saved", () => { state.showHeaderMenu = false; state.viewingProfileId = null; state.tab = "feed"; state.onlyBookmarked = !state.onlyBookmarked; render(); });
  byId("dd-settings", () => { state.showHeaderMenu = false; state.viewingProfileId = null; state.tab = "settings"; render(); });
  byId("dd-logout", performLogout);

  // Feed
  byId("btn-open-create-post", showCreatePostModal);
  byId("btn-open-create-post-img", showCreatePostModal);
  byId("chip-saved-posts", () => { state.onlyBookmarked = !state.onlyBookmarked; render(); });
  byId("chip-open-reels", () => { state.showReelsOverlay = true; render(); });
  byId("chip-open-pages", () => { state.showPagesOverlay = true; state.viewingPageId = null; render(); });
  byId("btn-create-story", () => {
    if (guardGuest()) return;
    openModal("Tạo Tin 24h", `<textarea id="st-t" class="textarea" placeholder="Nội dung tin 24h..."></textarea><button id="st-go" class="btn btn-primary btn-full" style="margin-top:10px;">Đăng tin</button>`, () => {
      document.getElementById("st-go").onclick = async () => {
        const t = document.getElementById("st-t").value.trim();
        if (!t) return toast("Nhập nội dung tin!");
        await fb.createStory(me, t); closeModal(); toast("Đã đăng Tin 24h!");
      };
    });
  });
  const fs = document.getElementById("feed-search");
  if (fs) fs.oninput = (e) => { state.searchQuery = e.target.value; render(); document.getElementById("feed-search")?.focus(); };
  document.querySelectorAll("[data-feed-mode]").forEach((el) => { el.onclick = () => { state.onlyBookmarked = false; state.feedMode = Number(el.dataset.feedMode); render(); }; });
  document.querySelectorAll("[data-view-story]").forEach((el) => {
    el.onclick = () => {
      const s = state.stories.find((x) => x.id === el.dataset.viewStory);
      if (s) openModal(`Tin 24h • ${s.authorName}`, `${s.imageUrl ? `<img src="${esc(s.imageUrl)}" style="width:100%;border-radius:12px;margin-bottom:8px;" />` : ""}<div>${esc(s.textContent || "")}</div>`);
    };
  });

  // Posts
  document.querySelectorAll("[data-bookmark-post]").forEach((el) => {
    el.onclick = async () => {
      const pid = el.dataset.bookmarkPost;
      const cur = state.bookmarkedIds.has(pid);
      await fb.toggleBookmarkPost(me.id, pid, cur);
      toast(cur ? "Đã bỏ lưu bài viết" : "Đã lưu bài viết!");
    };
  });
  document.querySelectorAll("[data-like-post]").forEach((el) => {
    el.onclick = async () => { if (!guardGuest()) { const p = state.posts.find((x) => x.id === el.dataset.likePost); if (p) await fb.toggleLikePost(p, me); } };
  });
  document.querySelectorAll("[data-comment-post]").forEach((el) => {
    el.onclick = () => { const p = state.posts.find((x) => x.id === el.dataset.commentPost); if (p) showCommentsModal(p); };
  });
  document.querySelectorAll("[data-share-post]").forEach((el) => {
    el.onclick = async () => { if (!guardGuest()) { const p = state.posts.find((x) => x.id === el.dataset.sharePost); if (p) { await fb.sharePost(p, me); toast("Đã chia sẻ!"); } } };
  });
  document.querySelectorAll("[data-delete-post]").forEach((el) => {
    el.onclick = async () => { if (confirm("Xóa bài viết?")) { await fb.deletePost(el.dataset.deletePost); toast("Đã xóa bài viết"); } };
  });
  document.querySelectorAll("[data-zoom-img]").forEach((el) => {
    el.onclick = () => openModal("Hình ảnh", `<img src="${esc(el.dataset.zoomImg)}" style="width:100%;border-radius:10px;" />`);
  });

  // Profile & Friends
  document.querySelectorAll("[data-open-profile]").forEach((el) => { el.onclick = () => { state.showGroupsOverlay = false; state.showPagesOverlay = false; state.viewingProfileId = el.dataset.openProfile; render(); }; });
  byId("btn-profile-back", () => { state.viewingProfileId = null; render(); });
  byId("btn-profile-goto-settings", () => { if (!guardGuest()) { state.viewingProfileId = null; state.tab = "settings"; render(); } });
  const openIntro = () => {
    if (guardGuest()) return;
    openModal("Sửa giới thiệu & suy nghĩ", `
      <div class="form-group"><label class="form-label">Suy nghĩ ngắn</label><input id="in-th" class="input" value="${esc(me.thoughtNote)}" /></div>
      <div class="form-group"><label class="form-label">Sống tại</label><input id="in-ct" class="input" value="${esc(me.currentCity)}" /></div>
      <button id="in-sv" class="btn btn-primary btn-full">Lưu</button>
    `, () => {
      document.getElementById("in-sv").onclick = async () => {
        await fb.updateProfile(me, { thoughtNote: document.getElementById("in-th").value.trim(), currentCity: document.getElementById("in-ct").value.trim() });
        closeModal(); toast("Đã lưu giới thiệu!");
      };
    });
  };
  byId("btn-edit-intro", openIntro);
  byId("btn-edit-intro-pill", openIntro);
  byId("btn-profile-modes", () => {
    if (guardGuest()) return;
    const meta = state.userMeta[me.id] || {};
    let locked = Boolean(meta.isProfileLocked), pro = Boolean(meta.isProfessionalMode);
    openModal("Cài đặt trang cá nhân", `
      <div class="card-inner" style="display:flex;justify-content:space-between;align-items:center;margin-bottom:10px;">
        <div><strong>🛡️ Khóa bảo vệ trang cá nhân</strong></div>
        <button id="pm-l" class="btn ${locked ? "btn-primary" : "btn-soft"} btn-xs">${locked ? "BẬT" : "TẮT"}</button>
      </div>
      <div class="card-inner" style="display:flex;justify-content:space-between;align-items:center;">
        <div><strong>💼 Chế độ chuyên nghiệp</strong></div>
        <button id="pm-p" class="btn ${pro ? "btn-indigo" : "btn-soft"} btn-xs">${pro ? "BẬT" : "TẮT"}</button>
      </div>
    `, () => {
      document.getElementById("pm-l").onclick = async () => {
        if (!locked && pro) return toast("Hãy tắt Chế độ chuyên nghiệp trước!");
        await fb.updateProfileModes(me.id, { isProfileLocked: !locked, isProfessionalMode: pro });
        closeModal(); toast("Đã cập nhật Khóa bảo vệ!");
      };
      document.getElementById("pm-p").onclick = async () => {
        if (!pro && locked) return toast("Hãy tắt Khóa bảo vệ trước!");
        await fb.updateProfileModes(me.id, { isProfileLocked: locked, isProfessionalMode: !pro });
        closeModal(); toast("Đã cập nhật Chế độ chuyên nghiệp!");
      };
    });
  });
  document.querySelectorAll("[data-follow-user]").forEach((el) => {
    el.onclick = async () => { if (!guardGuest()) { const t = state.users.find((x) => x.id === el.dataset.followUser); if (t) { const f = await fb.toggleFollowUser(me, t); toast(f ? `Đã theo dõi ${t.displayName}` : `Đã bỏ theo dõi`); } } };
  });
  document.querySelectorAll("[data-add-friend]").forEach((el) => { el.onclick = async () => { await fb.sendFriendRequest(me, el.dataset.addFriend); toast("Đã gửi lời mời kết bạn!"); }; });
  document.querySelectorAll("[data-msg-user]").forEach((el) => {
    el.onclick = () => { state.viewingProfileId = null; state.tab = "chat"; state.chatSubTab = "private"; selectPartner(el.dataset.msgUser); };
  });
  document.querySelectorAll("[data-accept-req]").forEach((el) => { el.onclick = async () => { const r = state.friendRequests.find((x) => x.id === el.dataset.acceptReq); if (r) { await fb.acceptFriendRequest(r, me); toast("Đã kết bạn!"); } }; });
  document.querySelectorAll("[data-decline-req]").forEach((el) => { el.onclick = async () => { await fb.declineFriendRequest(el.dataset.declineReq); }; });
  document.querySelectorAll("[data-read-notif]").forEach((el) => { el.addEventListener("click", () => fb.markNotificationRead(me.id, el.dataset.readNotif)); });

  // Chat
  byId("chat-tab-global", () => { state.chatSubTab = "global"; render(); });
  byId("chat-tab-private", () => { state.chatSubTab = "private"; render(); });
  byId("chat-tab-group", () => { state.chatSubTab = "group"; render(); });
  byId("btn-create-groupchat", () => {
    const friends = state.users.filter((u) => (me.friendIds || []).includes(u.id));
    openModal("Tạo nhóm chat mới", `
      <div class="form-group"><label class="form-label">Tên nhóm</label><input id="gc-name" class="input" placeholder="vd: Nhóm bạn thân" /></div>
      <div class="form-group"><label class="form-label">Chọn thành viên</label>
        <div style="display:flex;flex-direction:column;gap:6px;max-height:180px;overflow-y:auto;">
          ${friends.map((f) => `<label style="display:flex;align-items:center;gap:8px;"><input type="checkbox" class="gc-mem" value="${esc(f.id)}" /> ${esc(f.displayName)}</label>`).join("") || `<span style="color:var(--text-muted);font-size:12px;">Chưa có bạn bè để thêm</span>`}
        </div>
      </div>
      <button id="gc-go" class="btn btn-primary btn-full">Tạo nhóm</button>
    `, () => {
      document.getElementById("gc-go").onclick = async () => {
        const name = document.getElementById("gc-name").value.trim();
        if (name.length < 2) return toast("Tên nhóm tối thiểu 2 ký tự");
        const ids = Array.from(document.querySelectorAll(".gc-mem:checked")).map((x) => x.value);
        const gid = await fb.createGroupChat(me, name, ids);
        closeModal(); toast("Đã tạo nhóm chat!");
        selectGroupChat(gid);
      };
    });
  });
  document.querySelectorAll("[data-select-partner]").forEach((el) => { el.onclick = () => selectPartner(el.dataset.selectPartner); });
  document.querySelectorAll("[data-select-groupchat]").forEach((el) => { el.onclick = () => selectGroupChat(el.dataset.selectGroupchat); });
  const cs = document.getElementById("chat-scroll-box"); if (cs) cs.scrollTop = cs.scrollHeight;
  const cf = document.getElementById("chat-send-form");
  if (cf) {
    cf.onsubmit = async (e) => {
      e.preventDefault();
      const inp = document.getElementById("chat-text-input"), txt = inp.value.trim();
      if (!txt) return; inp.value = "";
      if (state.chatSubTab === "global") await fb.sendGlobalMessage(me, txt);
      else if (state.chatSubTab === "private") { const pt = state.users.find((u) => u.id === state.activePartnerId); if (pt) await fb.sendPrivateMessage(me, pt, txt); }
      else if (state.activeGroupChatId) await fb.sendGroupMessage(state.activeGroupChatId, me, txt);
    };
    const ci = document.getElementById("chat-img-file");
    if (ci) ci.onchange = async (e) => {
      if (!e.target.files[0]) return;
      const b64 = await fb.compressImageFile(e.target.files[0], 800, 0.76);
      if (state.chatSubTab === "global") await fb.sendGlobalMessage(me, "", b64);
      else if (state.chatSubTab === "private") { const pt = state.users.find((u) => u.id === state.activePartnerId); if (pt) await fb.sendPrivateMessage(me, pt, "", b64); }
      else if (state.activeGroupChatId) await fb.sendGroupMessage(state.activeGroupChatId, me, "", b64);
    };
  }

  // Settings & Security
  byId("btn-open-security", () => { state.showSecurityOverlay = true; render(); });
  byId("sec-close", () => { state.showSecurityOverlay = false; render(); });
  byId("sec-check-row", () => {
    const sec = state.userSecurity || {};
    const has2fa = Boolean(sec.twoFactorEnabled || sec.authenticatorEnabled);
    openModal("Kiểm tra bảo mật tài khoản", `
      <div style="display:flex;flex-direction:column;gap:10px;">
        <div class="card-inner">
          <strong style="color:${sec.emailVerified ? "var(--emerald)" : "var(--amber)"};">${sec.emailVerified ? "✅ Email đã xác minh" : "⚠️ Chưa xác minh Email"}</strong>
          <div style="font-size:12px;color:var(--text-muted);margin-top:3px;">${esc(sec.email || me.email || "Chưa liên kết Email")}</div>
        </div>
        <div class="card-inner">
          <strong style="color:${has2fa ? "var(--emerald)" : "var(--amber)"};">${has2fa ? "✅ Xác thực 2 yếu tố đang bật" : "⚠️ Chưa bật xác thực 2 yếu tố (2FA)"}</strong>
          <div style="font-size:12px;color:var(--text-muted);margin-top:3px;">Bảo vệ tài khoản khi đăng nhập trên thiết bị lạ.</div>
        </div>
        <div class="card-inner">
          <strong style="color:var(--emerald);">✅ Mật khẩu được mã hóa SHA-256</strong>
          <div style="font-size:12px;color:var(--text-muted);margin-top:3px;">Đồng bộ an toàn giữa ứng dụng Android và Web.</div>
        </div>
      </div>
    `);
  });
  byId("sec-contact-row", () => {
    const sec = state.userSecurity || {};
    let pendingEmail = "";
    const drawEmailModal = (otpStep = false) => {
      openModal("Thông tin liên hệ (Email)", otpStep ? `
        <p style="font-size:13px;color:var(--text-muted);margin-bottom:10px;">Nhập mã 6 số đã gửi tới <strong>${esc(pendingEmail)}</strong>:</p>
        <div class="form-group"><input id="sc-otp" class="input" maxlength="6" inputmode="numeric" placeholder="Nhập 6 chữ số..." style="text-align:center;font-weight:800;letter-spacing:4px;font-size:18px;" /></div>
        <button id="sc-verify-btn" class="btn btn-emerald btn-full">Xác minh & Lưu Email</button>
      ` : `
        <div class="form-group"><label class="form-label">Địa chỉ Email hiện tại / mới</label><input id="sc-email" type="email" class="input" value="${esc(sec.email || me.email || "")}" placeholder="email@gmail.com" /></div>
        <button id="sc-send-btn" class="btn btn-primary btn-full">Gửi mã xác minh qua Email</button>
      `, () => {
        if (!otpStep) {
          document.getElementById("sc-send-btn").onclick = async () => {
            const em = document.getElementById("sc-email").value.trim().toLowerCase();
            try {
              await fb.requestEmailOtp(em, "REGISTER", me.displayName);
              pendingEmail = em;
              toast(`Đã gửi mã 6 số tới ${em}!`);
              drawEmailModal(true);
            } catch (err) { toast(err.message); }
          };
        } else {
          document.getElementById("sc-verify-btn").onclick = async () => {
            try {
              await fb.verifyEmailOtp(pendingEmail, "REGISTER", document.getElementById("sc-otp").value);
              await fb.updateVerifiedEmail(me.id, pendingEmail);
              closeModal();
              toast("✅ Đã xác minh và cập nhật Email liên hệ!");
            } catch (err) { toast(err.message); }
          };
        }
      });
    };
    drawEmailModal(false);
  });
  byId("sec-change-pass-row", () => {
    openModal("Đổi mật khẩu", `
      <div class="form-group"><label class="form-label">Mật khẩu hiện tại</label><input id="mp-old" type="password" class="input" /></div>
      <div class="form-group"><label class="form-label">Mật khẩu mới (tối thiểu 6 ký tự)</label><input id="mp-new" type="password" class="input" /></div>
      <div class="form-group"><label class="form-label">Nhập lại mật khẩu mới</label><input id="mp-cfm" type="password" class="input" /></div>
      <button id="mp-go" class="btn btn-emerald btn-full">Cập nhật mật khẩu</button>
    `, () => {
      document.getElementById("mp-go").onclick = async () => {
        const o = document.getElementById("mp-old").value, n = document.getElementById("mp-new").value, c = document.getElementById("mp-cfm").value;
        if (n !== c) return toast("Xác nhận mật khẩu không khớp!");
        try { await fb.changePassword(me.id, o, n); closeModal(); toast("Đổi mật khẩu thành công!"); }
        catch (err) { toast(err.message); }
      };
    });
  });
  byId("sec-2fa-row", () => {
    const sec = state.userSecurity || {};
    const email2fa = Boolean(sec.twoFactorEnabled);
    const auth2fa = Boolean(sec.authenticatorEnabled);
    openModal("Xác thực 2 yếu tố (2FA)", `
      <div class="card-inner" style="display:flex;justify-content:space-between;align-items:center;margin-bottom:10px;">
        <div style="padding-right:10px;">
          <strong>📧 Gửi mã qua Gmail</strong>
          <div style="font-size:12px;color:var(--text-muted);">${esc(sec.email || me.email || "Cần liên kết Email trước")}</div>
        </div>
        <button id="s2fa-email-btn" class="btn ${email2fa ? "btn-emerald" : "btn-soft"} btn-xs">${email2fa ? "ĐANG BẬT" : "TẮT"}</button>
      </div>
      <div class="card-inner" style="display:flex;justify-content:space-between;align-items:center;">
        <div style="padding-right:10px;">
          <strong>🔐 Ứng dụng Google Authenticator</strong>
          <div style="font-size:12px;color:var(--text-muted);">${auth2fa ? "Đang kích hoạt (thiết lập trên app Android)" : "Chưa bật (có thể quét QR trên app Android)"}</div>
        </div>
        <button id="s2fa-auth-btn" class="btn ${auth2fa ? "btn-danger" : "btn-soft"} btn-xs" ${!auth2fa ? "disabled" : ""}>${auth2fa ? "Tắt" : "TẮT"}</button>
      </div>
    `, () => {
      document.getElementById("s2fa-email-btn").onclick = async () => {
        if (!email2fa && !(sec.email || me.email)) return toast("Hãy liên kết Email ở mục Thông tin liên hệ trước!");
        await fb.updateSecurityMeta(me.id, { twoFactorEnabled: !email2fa });
        closeModal();
        toast(!email2fa ? "Đã BẬT xác thực 2 yếu tố qua Gmail!" : "Đã TẮT xác thực 2 yếu tố qua Gmail");
      };
      const ab = document.getElementById("s2fa-auth-btn");
      if (ab && auth2fa) ab.onclick = async () => {
        await fb.updateSecurityMeta(me.id, { authenticatorEnabled: false });
        closeModal();
        toast("Đã tắt xác thực qua Google Authenticator");
      };
    });
  });
  byId("sec-saved-login-row", () => {
    const sec = state.userSecurity || {};
    const cur = sec.savedLoginEnabled !== false;
    openModal("Thông tin đăng nhập đã lưu", `
      <div class="card-inner" style="display:flex;justify-content:space-between;align-items:center;">
        <div style="padding-right:10px;">
          <strong>Lưu phiên đăng nhập tự động</strong>
          <div style="font-size:12px;color:var(--text-muted);">Ghi nhớ tài khoản trên trình duyệt & thiết bị của bạn.</div>
        </div>
        <button id="ssl-toggle" class="btn ${cur ? "btn-primary" : "btn-soft"} btn-xs">${cur ? "ĐANG BẬT" : "TẮT"}</button>
      </div>
    `, () => {
      document.getElementById("ssl-toggle").onclick = async () => {
        await fb.updateSecurityMeta(me.id, { savedLoginEnabled: !cur });
        closeModal();
        toast(!cur ? "Đã BẬT lưu thông tin đăng nhập" : "Đã TẮT lưu thông tin đăng nhập");
      };
    });
  });
  byId("sec-sessions-row", () => {
    const sessions = (state.loginSessions || []).filter((s) => s.isActive !== false);
    openModal("Nơi bạn đăng nhập", `
      <div class="card-inner" style="margin-bottom:10px;">
        <strong>🌐 Trình duyệt Web hiện tại</strong>
        <div style="font-size:12px;color:var(--emerald);">Đang hoạt động • hongocnam.id.vn</div>
      </div>
      ${sessions.map((s) => `
        <div class="card-inner" style="display:flex;justify-content:space-between;align-items:center;margin-bottom:8px;">
          <div>
            <strong>📱 ${esc(s.deviceName || "Thiết bị")}</strong>
            <div style="font-size:11.5px;color:var(--text-muted);">${esc(s.androidVersion || "")} • ${formatTime(s.loginAt)}</div>
          </div>
          <button class="btn btn-outline btn-xs" style="color:var(--danger);" data-revoke-sess="${esc(s.id)}">Đăng xuất</button>
        </div>`).join("") || `<div style="font-size:12.5px;color:var(--text-muted);">Không có phiên thiết bị Android nào khác.</div>`}
    `, () => {
      document.querySelectorAll("[data-revoke-sess]").forEach((el) => {
        el.onclick = async () => {
          await fb.revokeLoginSession(el.dataset.revokeSess);
          toast("Đã gửi lệnh đăng xuất thiết bị!");
          closeModal();
        };
      });
    });
  });
  byId("sec-emails-row", () => {
    const logs = state.emailLogs || [];
    openModal("Email từ hệ thống", logs.length === 0
      ? `<div style="text-align:center;color:var(--text-muted);padding:18px;">Chưa có email bảo mật nào được ghi nhận.</div>`
      : logs.slice(0, 20).map((l) => `
          <div class="card-inner" style="margin-bottom:8px;">
            <strong style="font-size:13.5px;">📧 ${esc(l.subject || l.purpose || "Email bảo mật")}</strong>
            <div style="font-size:12px;color:var(--text-muted);">Tới: ${esc(l.toEmail)} • ${formatTime(l.sentAt)}</div>
          </div>`).join(""));
  });
  byId("btn-settings-verify", () => { if (!guardGuest()) { state.showOrdersOverlay = true; state.ordersTab = 1; render(); } });
  byId("settings-guest-overlay", () => toast(GUEST_MSG));
  byId("btn-settings-logout", performLogout);
  document.querySelectorAll("[data-pick-emoji]").forEach((el) => { el.onclick = async () => { if (!guardGuest()) { await fb.updateProfile(me, { avatarUrl: el.dataset.pickEmoji }); toast("Đã đổi avatar!"); } }; });
  const af = document.getElementById("settings-avatar-file");
  if (af) af.onchange = async (e) => { if (!guardGuest() && e.target.files[0]) { const b64 = await fb.compressImageFile(e.target.files[0], 320, 0.8); await fb.updateProfile(me, { avatarUrl: b64 }); toast("Đã cập nhật ảnh đại diện!"); } };
  const spf = document.getElementById("settings-profile-form");
  if (spf) spf.onsubmit = async (e) => {
    e.preventDefault(); if (guardGuest()) return;
    await fb.updateProfile(me, {
      displayName: document.getElementById("set-name").value.trim(),
      bio: document.getElementById("set-bio").value.trim(),
      gender: document.getElementById("set-gender").value,
      birthday: document.getElementById("set-birthday").value.trim(),
      socialLinks: document.getElementById("set-links").value.split("\n").map((s) => s.trim()).filter(Boolean)
    });
    toast("Đã lưu Profile lên Cloud!");
  };
  const pf = document.getElementById("settings-pass-form");
  if (pf) pf.onsubmit = async (e) => {
    e.preventDefault();
    try { await fb.changePassword(me.id, document.getElementById("old-pass").value, document.getElementById("new-pass").value); toast("Đổi mật khẩu thành công!"); pf.reset(); }
    catch (err) { toast(err.message); }
  };

  // Pages Overlay (Hub + Detail + Options + Ad Creator + Ad Manager)
  const curPage = state.viewingPageId ? state.fanpages.find((p) => p.id === state.viewingPageId) : null;
  const openAdCreator = (boostPost = null) => {
    if (!curPage) return;
    state.adDraft = createDefaultAdDraft(curPage, boostPost);
    state.pageSubScreen = "AD_CREATOR";
    render();
  };
  const openPagePostModal = () => {
    if (!curPage) return;
    let pImg = "";
    openModal(`Đăng bài lên Trang • ${curPage.name}`, `
      <textarea id="pgp-txt" class="textarea" rows="4" placeholder="Viết bài cho Trang ${esc(curPage.name)}..."></textarea>
      <div style="margin:10px 0;"><label class="btn btn-soft btn-sm">📷 Thêm ảnh <input type="file" id="pgp-file" accept="image/*" hidden /></label> <span id="pgp-st" style="font-size:12px;color:var(--text-muted);"></span></div>
      <button id="pgp-go" class="btn btn-primary btn-full">Đăng bài Trang</button>
    `, () => {
      document.getElementById("pgp-file").onchange = async (e) => {
        if (!e.target.files[0]) return;
        pImg = await fb.compressImageFile(e.target.files[0], 900, 0.78);
        document.getElementById("pgp-st").textContent = "✅ Đã chọn ảnh";
      };
      document.getElementById("pgp-go").onclick = async () => {
        const t = document.getElementById("pgp-txt").value.trim();
        if (!t && !pImg) return toast("Nhập nội dung hoặc chọn ảnh!");
        await fb.createFanpagePost(curPage, me, t, pImg);
        closeModal(); toast("Đã đăng bài lên Trang!");
      };
    });
  };

  byId("pg-ov-close", () => { if (state.viewingPageId) { state.viewingPageId = null; state.pageSubScreen = "DETAIL"; } else state.showPagesOverlay = false; render(); });
  byId("pg-sub-back", () => { state.pageSubScreen = "DETAIL"; render(); });
  document.querySelectorAll("[data-pgh-tab]").forEach((el) => { el.onclick = () => { state.pageHubTab = Number(el.dataset.pghTab); render(); }; });
  const pghs = document.getElementById("pg-hub-search");
  if (pghs) pghs.oninput = (e) => { state.pageSearch = e.target.value; render(); document.getElementById("pg-hub-search")?.focus(); };
  document.querySelectorAll("[data-pgd-tab]").forEach((el) => { el.onclick = () => { state.pageDetailTab = Number(el.dataset.pgdTab); render(); }; });

  byId("btn-create-page", () => {
    if (guardGuest()) return;
    openModal("Tạo Trang mới", `
      <div class="form-group"><label class="form-label">Tên Trang</label><input id="pg-n" class="input" placeholder="vd: Tsuka" /></div>
      <div class="form-group"><label class="form-label">Danh mục</label><input id="pg-c" class="input" value="Agency mạng xã hội" /></div>
      <div class="form-group"><label class="form-label">Giới thiệu Trang</label><textarea id="pg-b" class="textarea"></textarea></div>
      <button id="pg-go" class="btn btn-primary btn-full">Tạo Trang</button>
    `, () => {
      document.getElementById("pg-go").onclick = async () => {
        const n = document.getElementById("pg-n").value.trim(); if (n.length < 2) return toast("Tên tối thiểu 2 ký tự");
        await fb.createFanpage(me, n, document.getElementById("pg-c").value, document.getElementById("pg-b").value); closeModal(); toast("Đã tạo Trang!");
      };
    });
  });

  // Page Detail actions
  byId("pg-btn-options", () => { state.pageSubScreen = "OPTIONS"; render(); });
  byId("pg-btn-share", async () => {
    if (curPage && !guardGuest()) {
      await fb.createPost(me, `🚩 Giới thiệu Trang ${curPage.name} (${curPage.category})\n${curPage.bio || "Theo dõi Trang để cập nhật những bài viết mới nhất!"}`);
      toast("Đã chia sẻ Trang ra Bảng tin!");
    }
  });
  byId("pg-btn-message", () => {
    if (!curPage) return;
    const owner = state.users.find((u) => u.id === curPage.creatorId);
    if (owner && owner.id !== me.id) { state.showPagesOverlay = false; state.tab = "chat"; state.chatSubTab = "private"; selectPartner(owner.id); }
    else toast("Đây là Trang do bạn quản trị");
  });
  byId("pg-quick-ad", () => openAdCreator(null));
  byId("pg-quick-visit", () => openAdCreator(null));
  byId("pg-btn-new-post", openPagePostModal);
  byId("pg-inline-post", openPagePostModal);
  byId("pg-btn-ad-mgr", () => { state.pageSubScreen = "AD_MANAGER"; render(); });
  byId("pg-mgr-new-ad", () => openAdCreator(null));

  document.querySelectorAll("[data-boost-post]").forEach((el) => {
    el.onclick = () => { const fp = state.fanpagePosts.find((x) => x.id === el.dataset.boostPost); openAdCreator(fp || null); };
  });
  document.querySelectorAll("[data-like-pagepost]").forEach((el) => {
    el.onclick = async () => { if (!guardGuest()) { const fp = state.fanpagePosts.find((x) => x.id === el.dataset.likePagepost); if (fp) await fb.toggleLikeFanpagePost(fp, me); } };
  });
  document.querySelectorAll("[data-share-pagepost]").forEach((el) => {
    el.onclick = async () => {
      if (guardGuest() || !curPage) return;
      const fp = state.fanpagePosts.find((x) => x.id === el.dataset.sharePagepost);
      if (fp) { await fb.createPost(me, `🚩 Chia sẻ từ Trang ${curPage.name}:\n${fp.content || ""}`, fp.imageUrl || ""); toast("Đã chia sẻ bài viết Trang!"); }
    };
  });
  document.querySelectorAll("[data-guest-only-action]").forEach((el) => { el.onclick = () => { guardGuest(); }; });

  // Page Options (Screenshot 1)
  byId("pgo-copy-link", () => { navigator.clipboard?.writeText(`https://hongocnam.id.vn/?page=${curPage?.id || ""}`).catch(() => {}); toast("Đã sao chép liên kết đến Trang!"); });
  byId("pgo-share-feed", async () => {
    if (curPage && !guardGuest()) { await fb.createPost(me, `🚩 Ghé thăm Trang ${curPage.name} (${curPage.category})!`); toast("Đã chia sẻ lên trang cá nhân!"); }
  });
  byId("pgo-ad-mgr", () => { state.pageSubScreen = "AD_MANAGER"; render(); });
  byId("pgo-tick", () => {
    if (curPage?.isVerified) return toast("Trang này đã có Tick xanh chính chủ!");
    state.showPagesOverlay = false; state.showOrdersOverlay = true; state.ordersTab = 1; state.woTickType = "PAGE"; render();
  });
  byId("pgo-edit-info", () => {
    if (!curPage) return;
    openModal("Chỉnh sửa thông tin Trang", `
      <div class="form-group"><label class="form-label">Tên Trang</label><input id="epg-n" class="input" value="${esc(curPage.name)}" /></div>
      <div class="form-group"><label class="form-label">Danh mục</label><input id="epg-c" class="input" value="${esc(curPage.category)}" /></div>
      <div class="form-group"><label class="form-label">Giới thiệu</label><textarea id="epg-b" class="textarea">${esc(curPage.bio || "")}</textarea></div>
      <button id="epg-go" class="btn btn-primary btn-full">Lưu thay đổi</button>
    `, () => {
      document.getElementById("epg-go").onclick = async () => {
        await fb.updateFanpage(curPage.id, { name: document.getElementById("epg-n").value.trim(), category: document.getElementById("epg-c").value.trim(), bio: document.getElementById("epg-b").value.trim() });
        closeModal(); toast("Đã cập nhật thông tin Trang!");
      };
    });
  });
  const pgAvUp = document.getElementById("pg-avatar-upload");
  if (pgAvUp && curPage) pgAvUp.onchange = async (e) => {
    if (!e.target.files[0]) return;
    const b64 = await fb.compressImageFile(e.target.files[0], 360, 0.8);
    await fb.updateFanpage(curPage.id, { avatarUrl: b64 });
    toast("Đã đổi ảnh đại diện Trang!");
  };
  const pgCvUp = document.getElementById("pg-cover-upload");
  if (pgCvUp && curPage) pgCvUp.onchange = async (e) => {
    if (!e.target.files[0]) return;
    const b64 = await fb.compressImageFile(e.target.files[0], 900, 0.78);
    await fb.updateFanpage(curPage.id, { coverUrl: b64 });
    toast("Đã đổi ảnh bìa Trang!");
  };
  byId("pgo-delete", async () => {
    if (curPage && confirm(`Xóa vĩnh viễn Trang "${curPage.name}"?`)) {
      await fb.deleteFanpage(curPage.id);
      state.viewingPageId = null; state.pageSubScreen = "DETAIL";
      toast("Đã xóa Trang vĩnh viễn!");
      render();
    }
  });

  // Page Ad Creator (Screenshots 2 & 3)
  if (state.pageSubScreen === "AD_CREATOR" && state.adDraft && curPage) {
    const d = state.adDraft;
    document.querySelectorAll("[data-ad-obj]").forEach((el) => { el.onclick = () => { d.objective = el.dataset.adObj; render(); }; });
    document.querySelectorAll("[data-ad-cta]").forEach((el) => { el.onclick = () => { d.ctaLabel = el.dataset.adCta; render(); }; });
    document.querySelectorAll("[data-ad-gen]").forEach((el) => { el.onclick = () => { d.gender = el.dataset.adGen; render(); }; });
    document.querySelectorAll("[data-ad-pm]").forEach((el) => { el.onclick = () => { d.paymentMode = el.dataset.adPm; render(); }; });
    document.querySelectorAll("[data-ad-mo]").forEach((el) => { el.onclick = () => { d.installmentMonths = Number(el.dataset.adMo); render(); }; });

    const bindVal = (id, key) => { const el = document.getElementById(id); if (el) el.onchange = (e) => { d[key] = e.target.value; render(); }; };
    bindVal("ad-in-hl", "headline");
    bindVal("ad-in-bd", "bodyText");
    bindVal("ad-in-loc", "location");
    bindVal("ad-in-age", "ageRange");
    const vInp = document.getElementById("ad-in-voucher");
    if (vInp) vInp.oninput = (e) => { d.voucherCode = e.target.value.toUpperCase(); };
    const slB = document.getElementById("ad-sl-budget");
    if (slB) slB.oninput = (e) => { d.dailyBudget = Number(e.target.value); d.voucherPreview = null; render(); };
    const slD = document.getElementById("ad-sl-days");
    if (slD) slD.oninput = (e) => { d.durationDays = Number(e.target.value); d.voucherPreview = null; render(); };
    const adImg = document.getElementById("ad-in-img");
    if (adImg) adImg.onchange = async (e) => {
      if (!e.target.files[0]) return;
      d.imageUrl = await fb.compressImageFile(e.target.files[0], 900, 0.78);
      toast("Đã chọn ảnh quảng cáo!");
      render();
    };
    byId("ad-apply-voucher", async () => {
      try {
        const code = (document.getElementById("ad-in-voucher")?.value || "").trim().toUpperCase();
        d.voucherCode = code;
        d.voucherPreview = await fb.previewDiscountVoucher(me.id, code, d.dailyBudget * d.durationDays);
        toast(`✓ Áp dụng mã ${d.voucherPreview.code} thành công!`);
        render();
      } catch (err) { d.voucherPreview = null; toast(err.message); render(); }
    });
    byId("ad-submit-final", async () => {
      try {
        await fb.createPageAd(me, curPage, {
          headline: d.headline, bodyText: d.bodyText,
          budgetVnd: d.dailyBudget * d.durationDays,
          paymentMode: d.paymentMode, months: d.installmentMonths,
          voucherCode: d.voucherPreview ? d.voucherPreview.code : ""
        });
        state.pageSubScreen = "AD_MANAGER";
        state.adDraft = null;
        toast("📢 Đã tạo & khởi chạy quảng cáo Trang thành công!");
        render();
      } catch (err) { toast(err.message); }
    });
  }

  // Page Ad Manager actions
  document.querySelectorAll("[data-ad-toggle]").forEach((el) => {
    el.onclick = async () => { const a = state.pageAds.find((x) => x.id === el.dataset.adToggle); if (a) { await fb.togglePageAdStatus(a.id, a.status); toast("Đã cập nhật trạng thái QC!"); } };
  });
  document.querySelectorAll("[data-ad-del]").forEach((el) => {
    el.onclick = async () => { if (confirm("Xóa chiến dịch quảng cáo này?")) { await fb.deletePageAd(el.dataset.adDel); toast("Đã xóa quảng cáo!"); } };
  });

  // Reels Overlay
  byId("reels-ov-close", () => { state.showReelsOverlay = false; render(); });
  byId("btn-create-reel", () => {
    if (guardGuest()) return;
    openModal("Đăng Video ngắn (Reel)", `
      <div class="form-group"><label class="form-label">Link video (.mp4 / URL trực tiếp)</label><input id="rl-url" class="input" placeholder="https://.../video.mp4" /></div>
      <div class="form-group"><label class="form-label">Mô tả</label><textarea id="rl-cap" class="textarea" placeholder="Viết mô tả cho Reel..."></textarea></div>
      <button id="rl-go" class="btn btn-primary btn-full">Đăng Reel</button>
    `, () => {
      document.getElementById("rl-go").onclick = async () => {
        try { await fb.createReel(me, document.getElementById("rl-cap").value, document.getElementById("rl-url").value); closeModal(); toast("🎬 Đã đăng Reel!"); }
        catch (err) { toast(err.message); }
      };
    });
  });
  document.querySelectorAll("[data-like-reel]").forEach((el) => {
    el.onclick = async () => { if (!guardGuest()) { const r = state.reels.find((x) => x.id === el.dataset.likeReel); if (r) await fb.toggleLikeReel(r, me); } };
  });
  document.querySelectorAll("[data-share-reel]").forEach((el) => {
    el.onclick = async () => {
      if (guardGuest()) return;
      const r = state.reels.find((x) => x.id === el.dataset.shareReel);
      if (r) { await fb.createPost(me, `🎬 Chia sẻ Reel của ${r.authorName}: ${r.caption || ""}\n${r.videoUrl}`); toast("Đã chia sẻ Reel ra Bảng tin!"); }
    };
  });
  document.querySelectorAll("[data-del-reel]").forEach((el) => {
    el.onclick = async () => { if (confirm("Xóa Reel này?")) { await fb.deleteReel(el.dataset.delReel); toast("Đã xóa Reel"); } };
  });

  // Community Groups Overlay
  byId("groups-ov-close", () => {
    if (state.viewingGroupId) {
      state.viewingGroupId = null;
      state.communityGroupPosts = [];
      if (state.commGroupPostsUnsub) { try { state.commGroupPostsUnsub(); } catch {} state.commGroupPostsUnsub = null; }
    } else {
      state.showGroupsOverlay = false;
    }
    render();
  });
  byId("btn-create-comm-group", () => {
    if (guardGuest()) return;
    openModal("Tạo Hội nhóm cộng đồng", `
      <div class="form-group"><input id="cg-n" class="input" placeholder="Tên hội nhóm" /></div>
      <div class="form-group"><textarea id="cg-d" class="textarea" placeholder="Mô tả hội nhóm..."></textarea></div>
      <button id="cg-go" class="btn btn-primary btn-full">Tạo hội nhóm</button>
    `, () => {
      document.getElementById("cg-go").onclick = async () => {
        const n = document.getElementById("cg-n").value.trim(); if (n.length < 2) return toast("Tên nhóm tối thiểu 2 ký tự");
        await fb.createCommunityGroup(me, n, document.getElementById("cg-d").value); closeModal(); toast("Đã tạo hội nhóm!");
      };
    });
  });
  document.querySelectorAll("[data-open-group]").forEach((el) => {
    el.onclick = () => {
      state.viewingGroupId = el.dataset.openGroup;
      state.communityGroupPosts = [];
      if (state.commGroupPostsUnsub) { try { state.commGroupPostsUnsub(); } catch {} }
      state.commGroupPostsUnsub = fb.subscribeCommunityGroupPosts(state.viewingGroupId, (posts) => {
        state.communityGroupPosts = posts;
        if (state.showGroupsOverlay) render();
      });
      render();
    };
  });
  byId("cg-new-post-btn", () => {
    if (guardGuest()) return;
    const grp = state.communityGroups.find((g) => g.id === state.viewingGroupId);
    if (!grp) return;
    let img = "";
    openModal(`Đăng bài vào ${grp.name}`, `
      <textarea id="cgp-text" class="textarea" rows="4" placeholder="Chia sẻ điều gì đó với nhóm..."></textarea>
      <div style="margin:10px 0;"><label class="btn btn-soft btn-sm">📷 Thêm ảnh <input type="file" id="cgp-file" accept="image/*" hidden /></label> <span id="cgp-st" style="font-size:12px;color:var(--text-muted);"></span></div>
      <button id="cgp-go" class="btn btn-primary btn-full">Đăng bài vào nhóm</button>
    `, () => {
      document.getElementById("cgp-file").onchange = async (e) => {
        if (!e.target.files[0]) return;
        img = await fb.compressImageFile(e.target.files[0], 900, 0.78);
        document.getElementById("cgp-st").textContent = "✅ Đã chọn ảnh";
      };
      document.getElementById("cgp-go").onclick = async () => {
        const txt = document.getElementById("cgp-text").value.trim();
        if (!txt && !img) return toast("Nhập nội dung hoặc chọn ảnh!");
        await fb.createCommunityGroupPost(grp, liveSelf(), txt, img);
        closeModal();
        toast("Đã đăng bài vào hội nhóm!");
      };
    });
  });
  document.querySelectorAll("[data-like-gpost]").forEach((el) => {
    el.onclick = async () => {
      if (guardGuest()) return;
      const gp = state.communityGroupPosts.find((x) => x.id === el.dataset.likeGpost);
      if (gp) await fb.toggleLikeCommunityGroupPost(gp, me);
    };
  });
  document.querySelectorAll("[data-share-gpost]").forEach((el) => {
    el.onclick = async () => {
      if (guardGuest()) return;
      const gp = state.communityGroupPosts.find((x) => x.id === el.dataset.shareGpost);
      const grp = state.communityGroups.find((g) => g.id === state.viewingGroupId);
      if (gp) {
        await fb.createPost(me, `👥 Chia sẻ từ nhóm ${grp ? grp.name : ""}\n${gp.authorName}: ${gp.content || ""}`, gp.imageUrl || "");
        toast("Đã chia sẻ bài viết ra Bảng tin!");
      }
    };
  });
  document.querySelectorAll("[data-del-gpost]").forEach((el) => {
    el.onclick = async () => {
      if (confirm("Xóa bài viết này khỏi nhóm?")) {
        await fb.deleteCommunityGroupPost(el.dataset.delGpost);
        toast("Đã xóa bài viết!");
      }
    };
  });
  document.querySelectorAll("[data-join-group]").forEach((el) => {
    el.onclick = async () => {
      if (guardGuest()) return;
      const g = state.communityGroups.find((x) => x.id === el.dataset.joinGroup);
      if (g) { const j = await fb.toggleJoinCommunityGroup(g, me); toast(j ? `Đã tham gia ${g.name}` : `Đã rời khỏi ${g.name}`); }
    };
  });
  document.querySelectorAll("[data-open-page]").forEach((el) => {
    el.onclick = () => {
      state.viewingPageId = el.dataset.openPage;
      state.pageSubScreen = "DETAIL";
      state.pageDetailTab = 0;
      if (state.pagePostsUnsub) { try { state.pagePostsUnsub(); } catch {} }
      if (state.pageAdsUnsub) { try { state.pageAdsUnsub(); } catch {} }
      state.pagePostsUnsub = fb.subscribeFanpagePosts(state.viewingPageId, (posts) => { state.fanpagePosts = posts; if (state.showPagesOverlay) render(); });
      state.pageAdsUnsub = fb.subscribePageAds(state.viewingPageId, (ads) => { state.pageAds = ads; if (state.showPagesOverlay) render(); });
      render();
    };
  });
  document.querySelectorAll("[data-follow-page]").forEach((el) => {
    el.onclick = async () => { if (!guardGuest()) { const p = state.fanpages.find((x) => x.id === el.dataset.followPage); if (p) { await fb.toggleFollowPage(p, me); toast("Đã cập nhật theo dõi Trang!"); } } };
  });

  // Orders & Payments Overlay
  byId("wo-close", () => { state.showOrdersOverlay = false; render(); });
  byId("wo-hdr-voucher", showVoucherModal);
  byId("wo-open-voucher", showVoucherModal);
  byId("wo-scroll-topup", () => document.getElementById("wo-zalo-box")?.scrollIntoView({ behavior: "smooth" }));
  byId("wo-repay-debt", async () => {
    try { await fb.repayDebtFromBalance(me, state.wallet.debtMonthlyDueVnd || state.wallet.debtVnd); toast("Đã thanh toán nợ từ số dư ví!"); }
    catch (err) { toast(err.message); }
  });
  document.querySelectorAll("[data-wo-tab]").forEach((el) => { el.onclick = () => { state.ordersTab = Number(el.dataset.woTab); render(); }; });
  document.querySelectorAll("[data-woh-sub]").forEach((el) => { el.onclick = () => { state.ordersHistSub = Number(el.dataset.wohSub); render(); }; });
  document.querySelectorAll("[data-wot-type]").forEach((el) => { el.onclick = () => { state.woTickType = el.dataset.wotType; render(); }; });
  byId("wo-buy-tick-btn", async () => {
    try {
      const code = document.getElementById("wo-tick-voucher")?.value || "";
      if (state.woTickType === "PAGE") {
        const pid = document.getElementById("wo-tick-page")?.value;
        const p = state.fanpages.find((x) => x.id === pid);
        if (!p) return toast("Vui lòng chọn Trang!");
        await fb.purchaseTickXanhInstant(me, "PAGE", p.id, p.name, code);
      } else {
        await fb.purchaseTickXanhInstant(me, "USER", me.id, me.displayName, code);
      }
      toast("🎉 Đã kích hoạt Tick xanh thành công!");
    } catch (err) { toast(err.message); }
  });
  document.querySelectorAll("[data-wob-scope]").forEach((el) => { el.onclick = () => { state.woBuffScope = el.dataset.wobScope; state.woBuffTargetId = ""; render(); }; });
  document.querySelectorAll("[data-wob-metric]").forEach((el) => { el.onclick = () => { state.woBuffMetric = el.dataset.wobMetric; state.woBuffTargetId = ""; render(); }; });
  document.querySelectorAll("[data-wob-target]").forEach((el) => { el.onclick = () => { state.woBuffTargetId = el.dataset.wobTarget; state.woBuffTargetLabel = el.dataset.wobLabel; render(); }; });
  const wbs = document.getElementById("wo-buff-search");
  if (wbs) wbs.oninput = (e) => { state.woBuffSearch = e.target.value; render(); document.getElementById("wo-buff-search")?.focus(); };
  const wbq = document.getElementById("wo-buff-qty");
  if (wbq) wbq.onchange = (e) => { state.woBuffQty = Math.max(1, Number(e.target.value || 1)); render(); };
  byId("wo-buy-buff-btn", async () => {
    if (!state.woBuffTargetId) return toast("Vui lòng chọn mục tiêu cần buff!");
    try {
      const qty = Number(document.getElementById("wo-buff-qty")?.value || state.woBuffQty);
      const code = document.getElementById("wo-buff-voucher")?.value || "";
      await fb.purchaseBuffService(me, state.woBuffScope, state.woBuffMetric, state.woBuffTargetId, state.woBuffTargetLabel, qty, code);
      toast("🚀 Đã mua & cộng Buff thành công!");
    } catch (err) { toast(err.message); }
  });

  // Admin Control Panel (5 tabs)
  document.querySelectorAll("[data-adm-tab]").forEach((el) => { el.onclick = () => { state.adminTab = Number(el.dataset.admTab); render(); }; });
  byId("adm-sw-guest", async () => { await fb.adminUpdateSystemConfig({ guestLoginEnabled: !state.sysConfig.guestLoginEnabled }); toast("Đã cập nhật chế độ Khách!"); });
  byId("adm-sw-maint", async () => { await fb.adminUpdateSystemConfig({ maintenanceEnabled: !state.sysConfig.maintenanceEnabled }); toast("Đã cập nhật bảo trì!"); });
  byId("adm-save-maint", async () => { await fb.adminUpdateSystemConfig({ maintenanceMessage: document.getElementById("adm-maint-msg").value.trim() }); toast("Đã lưu nội dung bảo trì!"); });
  byId("adm-ann-save", async () => { await fb.adminUpdateSystemConfig({ announcement: document.getElementById("adm-ann-input").value.trim() }); toast("Đã phát thông báo!"); });
  byId("adm-ann-clear", async () => { await fb.adminUpdateSystemConfig({ announcement: "" }); toast("Đã gỡ thông báo!"); });
  byId("adm-zalo-save", async () => { await fb.adminUpdateSystemConfig({ adminZaloPhone: document.getElementById("adm-zalo-input").value.trim() }); toast("Đã lưu số Zalo!"); });
  byId("adm-clear-chat", async () => { if (confirm("Xóa toàn bộ lịch sử Chat Chung?")) { await fb.adminClearGlobalChat(); toast("Đã xóa toàn bộ Chat Chung!"); } });
  const aus = document.getElementById("adm-user-search");
  if (aus) aus.oninput = (e) => { state.adminUserSearch = e.target.value; render(); document.getElementById("adm-user-search")?.focus(); };
  byId("adm-filter-all", () => { state.adminBadDebtOnly = false; render(); });
  byId("adm-filter-bad", () => { state.adminBadDebtOnly = true; render(); });

  document.querySelectorAll("[data-adm-verify]").forEach((el) => { el.onclick = async () => { const id = el.dataset.admVerify; await fb.adminToggleVerified(id, !state.userMeta[id]?.isVerified); toast("Đã cập nhật Tick xanh!"); }; });
  document.querySelectorAll("[data-adm-verify-page]").forEach((el) => { el.onclick = async () => { const p = state.fanpages.find((x) => x.id === el.dataset.admVerifyPage); if (p) { await fb.adminTogglePageVerified(p.id, !p.isVerified); toast("Đã cập nhật Tick xanh Trang!"); } }; });
  document.querySelectorAll("[data-adm-wallet]").forEach((el) => {
    el.onclick = () => {
      const u = state.users.find((x) => x.id === el.dataset.admWallet);
      if (!u) return;
      openModal(`Điều chỉnh ví • ${u.displayName}`, `
        <div class="form-group"><label class="form-label">Số tiền VNĐ (nhập số âm để trừ)</label><input id="aw-amt" type="number" class="input" value="100000" /></div>
        <div class="form-group"><input id="aw-note" class="input" placeholder="Ghi chú (tùy chọn)" /></div>
        <button id="aw-go" class="btn btn-primary btn-full">Xác nhận cộng / trừ tiền</button>
      `, () => {
        document.getElementById("aw-go").onclick = async () => {
          await fb.adminAdjustWalletBalance(me, u.id, Number(document.getElementById("aw-amt").value || 0), document.getElementById("aw-note").value);
          closeModal(); toast("Đã cập nhật ví tiền!");
        };
      });
    };
  });
  document.querySelectorAll("[data-adm-ban]").forEach((el) => { el.onclick = async () => { const u = state.users.find((x) => x.id === el.dataset.admBan); if (u) { await fb.adminUpdateUser(u.id, { isBanned: !u.isBanned }); toast("Đã cập nhật trạng thái khóa!"); } }; });
  document.querySelectorAll("[data-adm-mute]").forEach((el) => { el.onclick = async () => { const u = state.users.find((x) => x.id === el.dataset.admMute); if (u) { await fb.adminUpdateUser(u.id, { isChatBanned: !u.isChatBanned }); toast("Đã cập nhật cấm chat!"); } }; });
  document.querySelectorAll("[data-adm-ctv]").forEach((el) => { el.onclick = async () => { const u = state.users.find((x) => x.id === el.dataset.admCtv); if (u) { await fb.adminUpdateUser(u.id, { role: u.role === "COLLABORATOR" ? "USER" : "COLLABORATOR" }); toast("Đã cập nhật vai trò CTV!"); } }; });
  document.querySelectorAll("[data-adm-mkadmin]").forEach((el) => { el.onclick = async () => { const u = state.users.find((x) => x.id === el.dataset.admMkadmin); if (u) { await fb.adminUpdateUser(u.id, { role: u.role === "ADMIN" ? "USER" : "ADMIN" }); toast("Đã cập nhật quyền Admin!"); } }; });
  document.querySelectorAll("[data-adm-pass]").forEach((el) => {
    el.onclick = () => {
      const u = state.users.find((x) => x.id === el.dataset.admPass);
      if (!u) return;
      const np = prompt(`Nhập mật khẩu mới cho ${u.displayName} (tối thiểu 6 ký tự):`);
      if (np) fb.adminResetUserPassword(u.id, np).then(() => toast("Đã đổi mật khẩu!")).catch((e) => toast(e.message));
    };
  });
  document.querySelectorAll("[data-adm-del]").forEach((el) => { el.onclick = async () => { if (confirm("Xóa vĩnh viễn tài khoản này?")) { await fb.adminDeleteUser(el.dataset.admDel); toast("Đã xóa tài khoản!"); } }; });

  // Admin Buff Tab
  document.querySelectorAll("[data-ab-scope]").forEach((el) => { el.onclick = () => { state.admBuffScope = el.dataset.abScope; state.admBuffTargetId = ""; render(); }; });
  document.querySelectorAll("[data-ab-metric]").forEach((el) => { el.onclick = () => { state.admBuffMetric = el.dataset.abMetric; state.admBuffTargetId = ""; render(); }; });
  document.querySelectorAll("[data-ab-exact]").forEach((el) => { el.onclick = () => { state.admBuffExact = el.dataset.abExact === "1"; render(); }; });
  document.querySelectorAll("[data-ab-preset]").forEach((el) => { el.onclick = () => { state.admBuffAmount = Number(el.dataset.abPreset); render(); }; });
  document.querySelectorAll("[data-ab-target]").forEach((el) => { el.onclick = () => { state.admBuffTargetId = el.dataset.abTarget; render(); }; });
  const abs = document.getElementById("ab-search");
  if (abs) abs.oninput = (e) => { state.admBuffSearch = e.target.value; render(); document.getElementById("ab-search")?.focus(); };
  byId("ab-exec-btn", async () => {
    if (!state.admBuffTargetId) return toast("Vui lòng chọn mục tiêu bên dưới!");
    const amt = Number(document.getElementById("ab-amount")?.value || state.admBuffAmount);
    await fb.adminBuffDirect(state.admBuffScope, state.admBuffMetric, state.admBuffTargetId, amt, state.admBuffExact);
    toast("🚀 Đã thực hiện Buff thành công!");
  });

  // Admin Reports, Verify & Voucher Tabs
  document.querySelectorAll("[data-ar-filter]").forEach((el) => { el.onclick = () => { state.adminReportFilter = el.dataset.arFilter; render(); }; });
  document.querySelectorAll("[data-ar-resolve]").forEach((el) => { el.onclick = async () => { await fb.adminResolveReport(el.dataset.arResolve, "RESOLVED"); toast("Đã xử lý báo cáo"); }; });
  document.querySelectorAll("[data-ar-dismiss]").forEach((el) => { el.onclick = async () => { await fb.adminResolveReport(el.dataset.arDismiss, "DISMISSED"); toast("Đã bỏ qua báo cáo"); }; });
  document.querySelectorAll("[data-av-sub]").forEach((el) => { el.onclick = () => { state.adminVerifySub = Number(el.dataset.avSub); render(); }; });
  document.querySelectorAll("[data-av-approve]").forEach((el) => { el.onclick = async () => { const r = state.verificationRequests.find((x) => x.id === el.dataset.avApprove); if (r) { await fb.adminHandleVerificationReq(r, true); toast("Đã duyệt cấp Tick xanh!"); } }; });
  document.querySelectorAll("[data-av-reject]").forEach((el) => { el.onclick = async () => { const r = state.verificationRequests.find((x) => x.id === el.dataset.avReject); if (r) { await fb.adminHandleVerificationReq(r, false); toast("Đã từ chối yêu cầu"); } }; });
  document.querySelectorAll("[data-av-type]").forEach((el) => { el.onclick = () => { state.admVoucherType = el.dataset.avType; render(); }; });
  byId("av-random-btn", () => {
    const chars = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";
    state.admVoucherCode = Array.from({ length: 10 }, () => chars[Math.floor(Math.random() * chars.length)]).join("");
    render();
  });
  byId("av-create-btn", async () => {
    try {
      await fb.adminCreateVoucher({
        code: document.getElementById("av-code").value,
        type: state.admVoucherType,
        value: document.getElementById("av-val").value,
        maxUses: document.getElementById("av-max").value,
        description: document.getElementById("av-desc").value,
        createdBy: me.displayName
      });
      state.admVoucherCode = "";
      toast("🎟️ Đã tạo Voucher mới!");
    } catch (err) { toast(err.message); }
  });
  document.querySelectorAll("[data-av-toggle]").forEach((el) => { el.onclick = async () => { const v = state.vouchers.find((x) => x.code === el.dataset.avToggle); if (v) await fb.adminToggleVoucher(v.code, v.isActive === false); }; });
  document.querySelectorAll("[data-av-del]").forEach((el) => { el.onclick = async () => { if (confirm("Xóa Voucher này?")) await fb.adminDeleteVoucher(el.dataset.avDel); }; });
}

function selectPartner(partnerId) {
  state.activePartnerId = partnerId;
  if (state.privateUnsub) { try { state.privateUnsub(); } catch {} }
  state.privateUnsub = fb.subscribePrivateChat(fb.buildPrivateRoomId(liveSelf().id, partnerId), (msgs) => {
    state.privateMessages = msgs;
    if (state.tab === "chat" && state.chatSubTab === "private") render();
  });
  render();
}

function selectGroupChat(groupId) {
  state.activeGroupChatId = groupId;
  if (state.groupMsgUnsub) { try { state.groupMsgUnsub(); } catch {} }
  state.groupMsgUnsub = fb.subscribeGroupMessages(groupId, (msgs) => {
    state.groupMessages = msgs;
    if (state.tab === "chat" && state.chatSubTab === "group") render();
  });
  render();
}

function bootAfterFirebase() {
  const saved = fb.getSavedSession();
  if (saved && saved.id) { state.user = saved; startSubscriptions(); }
  render();
}

applyTheme();
if (fb.initFirebase()) bootAfterFirebase();
else render();
