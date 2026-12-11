import * as fb from "./firebase-service.js?v=7.3.14";
import { buildAdminPanelHtml, buildOrdersOverlayHtml, buildSecurityOverlayHtml } from "./admin-views.js?v=7.3.14";
import { buildFullPagesOverlayHtml, createDefaultAdDraft } from "./page-views.js?v=7.3.14";
import { buildGamesOverlayHtml, renderDiceCubeHtml } from "./game-views.js?v=7.3.14";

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
  showGamesOverlay: false,
  doden: {
    roundId: Math.floor(Date.now() / fb.DODEN_CONFIG.ROUND_DURATION_MS),
    phase: "BETTING",
    countdownSec: fb.DODEN_CONFIG.BETTING_SECONDS,
    displayDice: [3, 4, 5],
    settledRoundId: -1,
    liveRound: { totalTaiVnd: 0, totalXiuVnd: 0, taiBetsCount: 0, xiuBetsCount: 0, settled: false },
    sharedHistory: [],
    announcements: [],
    chatMessages: [],
    selectedSide: "TAI",
    betInput: "10000",
    betOnTai: 0,
    betOnXiu: 0,
    isPlacingBet: false,
    lastSettlement: null,
    chatDraft: "",
    timer: null,
    roundUnsub: null,
    recentUnsub: null,
    annUnsub: null,
    chatUnsub: null
  },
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
  woTransferSearch: "",
  woTransferTargetId: "",
  woTransferAmount: "",
  woTransferNote: "",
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
  communityGroupJoinRequests: [],
  groupShowMenu: false,
  groupFilterPill: "ALL",
  groupSort: "RELEVANT",
  groupSearchOpen: false,
  groupSearchQuery: "",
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
  commGroupReqUnsub: null,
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
  if (state.commGroupReqUnsub) { try { state.commGroupReqUnsub(); } catch {} state.commGroupReqUnsub = null; }
  stopDoDenLoop();
  if (state.heartbeatTimer) { clearInterval(state.heartbeatTimer); state.heartbeatTimer = null; }
}

function stopDoDenLoop() {
  const g = state.doden;
  if (g.timer) { clearInterval(g.timer); g.timer = null; }
  if (g.roundUnsub) { try { g.roundUnsub(); } catch {} g.roundUnsub = null; }
  if (g.recentUnsub) { try { g.recentUnsub(); } catch {} g.recentUnsub = null; }
  if (g.annUnsub) { try { g.annUnsub(); } catch {} g.annUnsub = null; }
  if (g.chatUnsub) { try { g.chatUnsub(); } catch {} g.chatUnsub = null; }
}

function startDoDenLoop() {
  stopDoDenLoop();
  const g = state.doden;
  const subscribeCurRound = (rid) => {
    if (g.roundUnsub) { try { g.roundUnsub(); } catch {} }
    g.roundUnsub = fb.subscribeDoDenRound(rid, (r) => {
      g.liveRound = r;
      if (state.showGamesOverlay) {
        const tEl = document.getElementById("dd-tai-total");
        const xEl = document.getElementById("dd-xiu-total");
        if (tEl) tEl.textContent = `Tổng bàn: ${Number(r.totalTaiVnd || 0).toLocaleString("vi-VN")}đ (${r.taiBetsCount || 0})`;
        if (xEl) xEl.textContent = `Tổng bàn: ${Number(r.totalXiuVnd || 0).toLocaleString("vi-VN")}đ (${r.xiuBetsCount || 0})`;
      }
    });
  };

  g.roundId = Math.floor(Date.now() / fb.DODEN_CONFIG.ROUND_DURATION_MS);
  subscribeCurRound(g.roundId);
  g.recentUnsub = fb.subscribeDoDenRecentRounds((list) => { g.sharedHistory = list; if (state.showGamesOverlay) render(); });
  g.annUnsub = fb.subscribeDoDenAnnouncements((list) => { g.announcements = list; if (state.showGamesOverlay) render(); });
  g.chatUnsub = fb.subscribeDoDenChat((list) => {
    g.chatMessages = list;
    if (state.showGamesOverlay) {
      render();
      const box = document.getElementById("dd-chat-list");
      if (box) box.scrollTop = box.scrollHeight;
    }
  });

  const bettingMs = fb.DODEN_CONFIG.BETTING_SECONDS * 1000;
  const rollingEndMs = bettingMs + fb.DODEN_CONFIG.ROLLING_MS;

  g.timer = setInterval(async () => {
    if (!state.showGamesOverlay) return;
    const now = Date.now();
    const rid = Math.floor(now / fb.DODEN_CONFIG.ROUND_DURATION_MS);
    const elapsed = now % fb.DODEN_CONFIG.ROUND_DURATION_MS;

    if (rid !== g.roundId) {
      g.roundId = rid;
      g.betOnTai = 0;
      g.betOnXiu = 0;
      g.liveRound = { roundId: rid, totalTaiVnd: 0, totalXiuVnd: 0, taiBetsCount: 0, xiuBetsCount: 0, settled: false };
      subscribeCurRound(rid);
      g.phase = "BETTING";
      g.countdownSec = fb.DODEN_CONFIG.BETTING_SECONDS;
      render();
      return;
    }

    if (elapsed < bettingMs) {
      const remSec = Math.max(1, Math.min(fb.DODEN_CONFIG.BETTING_SECONDS, Math.ceil((bettingMs - elapsed) / 1000)));
      const phaseChanged = g.phase !== "BETTING";
      g.phase = "BETTING";
      g.countdownSec = remSec;
      if (phaseChanged) {
        render();
      } else {
        const pill = document.getElementById("dd-status-pill");
        const bar = document.getElementById("dd-timer-bar");
        const txt = document.getElementById("dd-timer-text");
        const col = remSec <= 3 ? "#ef4444" : "#10b981";
        if (pill) { pill.textContent = `ĐANG ĐẶT CƯỢC • ${remSec}s`; pill.style.borderColor = col; pill.style.background = `${col}33`; }
        if (bar) { bar.style.width = `${Math.round((remSec / fb.DODEN_CONFIG.BETTING_SECONDS) * 100)}%`; bar.style.background = remSec <= 3 ? "#ef4444" : "#f59e0b"; }
        if (txt) txt.textContent = `Còn ${remSec} giây để đặt cược chung bàn...`;
      }
    } else if (elapsed < rollingEndMs) {
      const phaseChanged = g.phase !== "ROLLING";
      g.phase = "ROLLING";
      g.countdownSec = 0;
      g.displayDice = [Math.floor(Math.random() * 6) + 1, Math.floor(Math.random() * 6) + 1, Math.floor(Math.random() * 6) + 1];
      if (phaseChanged) {
        render();
      } else {
        const diceRow = document.getElementById("dd-dice-row");
        if (diceRow) diceRow.innerHTML = g.displayDice.map((f) => renderDiceCubeHtml(f, true)).join("");
      }
    } else {
      const phaseChanged = g.phase !== "RESULT";
      g.phase = "RESULT";
      g.countdownSec = 0;
      if (g.settledRoundId !== rid) {
        g.settledRoundId = rid;
        let res = null;
        try { res = await fb.ensureDoDenRoundResult(rid); } catch {}
        const finalDice = res && res.d1 ? [res.d1, res.d2, res.d3] : [Math.floor(Math.random() * 6) + 1, Math.floor(Math.random() * 6) + 1, Math.floor(Math.random() * 6) + 1];
        const total = finalDice.reduce((a, b) => a + b, 0);
        const isTai = total >= 11;
        g.displayDice = finalDice;

        const stakedTai = g.betOnTai;
        const stakedXiu = g.betOnXiu;
        const totalStaked = stakedTai + stakedXiu;
        const shortNo = rid % 100000;
        const sideTxt = isTai ? "TÀI" : "XỈU";
        if (totalStaked > 0) {
          const winStake = isTai ? stakedTai : stakedXiu;
          const payout = winStake * 2;
          if (payout > 0) {
            await fb.payoutDoDenWin(liveSelf(), payout, rid, finalDice);
            const net = payout - totalStaked;
            g.lastSettlement = {
              won: true,
              msg: `Phiên #${shortNo} ra ${sideTxt} (${total} điểm) • Nhận +${payout.toLocaleString("vi-VN")}đ (Lãi ${net >= 0 ? "+" : ""}${net.toLocaleString("vi-VN")}đ)`
            };
          } else {
            g.lastSettlement = {
              won: false,
              msg: `Phiên #${shortNo} ra ${sideTxt} (${total} điểm) • Thua -${totalStaked.toLocaleString("vi-VN")}đ`
            };
          }
        }
        render();
      } else if (phaseChanged) {
        render();
      }
    }
  }, 120);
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
    fb.subscribeWallet(me.id, (w) => { state.wallet = w; if (state.showOrdersOverlay || state.showGamesOverlay) render(); }),
    fb.subscribeWalletTransactions(me.id, (t) => { state.walletTx = t; if (state.showOrdersOverlay || state.showGamesOverlay) render(); }),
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
        <div class="dd-item ${guestCls}" id="dd-games"><span class="material-symbols-rounded" style="color:#ef4444;">sports_esports</span> Trò chơi</div>
        <div class="dd-item ${guestCls}" id="dd-groups"><span class="material-symbols-rounded" style="color:#1877f2;">groups</span> Hội nhóm cộng đồng</div>
        <div class="dd-item" id="dd-saved"><span class="material-symbols-rounded" style="color:#f59e0b;">bookmark</span> Bài viết đã lưu</div>
        <div class="dd-item" id="dd-settings"><span class="material-symbols-rounded">settings</span> Cài đặt & Bảo mật</div>
        <a class="dd-item" id="dd-download-app" href="https://github.com/NgocNam2006/chat_online/releases/latest" target="_blank" rel="noopener noreferrer" style="text-decoration:none;color:inherit;"><span class="material-symbols-rounded" style="color:#22c55e;">android</span> Tải App</a>
        <div class="dd-divider"></div>
        <div class="dd-item" id="dd-logout" style="color:var(--danger);"><span class="material-symbols-rounded">logout</span> Đăng xuất (${esc(me.displayName)})</div>
      </div>` : ""}

    ${state.showOrdersOverlay ? buildOrdersOverlayHtml(state, helpers) : ""}
    ${state.showSecurityOverlay ? buildSecurityOverlayHtml(state, helpers) : ""}
    ${state.showPagesOverlay ? buildFullPagesOverlayHtml(state, helpers) : ""}
    ${state.showReelsOverlay ? buildReelsOverlayHtml() : ""}
    ${state.showGroupsOverlay ? buildGroupsOverlayHtml() : ""}
    ${state.showGamesOverlay ? buildGamesOverlayHtml(state, helpers) : ""}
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
    const emoji = grp.iconEmoji || grp.coverEmoji || "🌐";
    const creatorObj = state.users.find((u) => u.id === grp.creatorId);
    const creatorLabel = grp.creatorName || (creatorObj ? creatorObj.displayName : "Quản trị viên");
    const isPrivate = grp.privacy === "PRIVATE";
    const pendingReqs = state.communityGroupJoinRequests || [];
    const myPending = pendingReqs.some((r) => r.userId === me.id);

    // Filter & sort posts
    let posts = [...state.communityGroupPosts];
    if (state.groupSearchQuery.trim()) {
      const q = state.groupSearchQuery.trim().toLowerCase();
      posts = posts.filter((p) => (p.content || "").toLowerCase().includes(q) || (p.authorName || "").toLowerCase().includes(q));
    }
    if (state.groupFilterPill === "YOU") posts = posts.filter((p) => p.authorId === me.id);
    else if (state.groupFilterPill === "PHOTOS" || state.groupFilterPill === "ALBUMS") posts = posts.filter((p) => !!p.imageUrl);
    else if (state.groupFilterPill === "EVENTS" || state.groupFilterPill === "FILES") posts = [];

    if (state.groupSort === "RELEVANT") {
      posts.sort((a, b) => ((b.likedBy || []).length - (a.likedBy || []).length) || ((b.timestamp || 0) - (a.timestamp || 0)));
    } else {
      posts.sort((a, b) => (b.timestamp || b.createdAt || 0) - (a.timestamp || a.createdAt || 0));
    }

    const emptyText =
      state.groupFilterPill === "YOU" ? "Bạn chưa đăng bài viết nào trong nhóm này" :
      state.groupFilterPill === "PHOTOS" || state.groupFilterPill === "ALBUMS" ? "Chưa có ảnh nào trong nhóm này" :
      state.groupFilterPill === "EVENTS" ? "Chưa có sự kiện nào trong nhóm này" :
      state.groupFilterPill === "FILES" ? "Chưa có file nào được chia sẻ trong nhóm này" :
      "Chưa có bài viết nào trong nhóm này";

    return `
      <div class="overlay-page"><div class="overlay-inner" style="background:var(--surface);">
        <div class="cg-topbar">
          <button class="cg-icon-btn" id="groups-ov-close" title="Quay lại"><span class="material-symbols-rounded" style="font-size:24px;">chevron_left</span></button>
          <div style="display:flex;align-items:center;gap:10px;">
            <button class="cg-icon-btn" id="cg-search-toggle" title="Tìm kiếm trong nhóm"><span class="material-symbols-rounded" style="font-size:24px;">search</span></button>
            <button class="cg-icon-btn cg-more-btn" id="cg-more-toggle" title="Tùy chọn nhóm"><span class="material-symbols-rounded" style="font-size:20px;">more_horiz</span></button>
          </div>
        </div>

        ${state.groupSearchOpen ? `
          <div style="padding:8px 14px;background:var(--surface);border-bottom:1px solid var(--border);display:flex;gap:8px;">
            <input id="cg-search-inp" class="input" placeholder="Tìm bài viết trong nhóm..." value="${esc(state.groupSearchQuery)}" />
            <button class="btn btn-soft btn-sm" id="cg-search-clear">Đóng</button>
          </div>` : ""}

        <div class="cg-hero">
          ${grp.coverUrl
            ? `<img src="${esc(grp.coverUrl)}" alt="${esc(grp.name)}" />`
            : `<div class="cg-hero-emoji">${esc(emoji)}</div><div class="cg-hero-title">${esc(grp.name)}</div>`}
          ${isAdminOrCreator ? `<button class="cg-cam-btn" id="cg-cover-btn" title="Đổi ảnh bìa nhóm"><span class="material-symbols-rounded" style="font-size:19px;">photo_camera</span></button><input type="file" id="cg-cover-file" accept="image/*" hidden />` : ""}
        </div>

        <div class="cg-owner-bar">Nhóm của <strong>${esc(creatorLabel)}</strong></div>

        <div class="cg-info-block">
          <div class="cg-name-row" id="cg-open-about">
            <span>${esc(grp.name)}</span>
            <span style="font-size:22px;">${esc(emoji)}</span>
            <span class="material-symbols-rounded" style="font-size:22px;color:var(--text-muted);">chevron_right</span>
          </div>
          <div class="cg-meta-row">
            <span class="material-symbols-rounded" style="font-size:16px;">${isPrivate ? "lock" : "public"}</span>
            <span>${isPrivate ? "Nhóm Riêng tư" : "Nhóm Công khai"} • <strong style="color:var(--text);">${(grp.memberIds || []).length}</strong> thành viên</span>
          </div>

          <div class="cg-action-row">
            <button class="${joined ? "cg-btn-joined" : "cg-btn-invite"} ${guestCls}" data-join-group="${esc(grp.id)}">
              <span class="material-symbols-rounded" style="font-size:19px;">${joined ? "groups" : (myPending ? "hourglass_top" : "group_add")}</span>
              <span>${joined ? "Đã tham gia" : (myPending ? "Đã gửi yêu cầu" : "Tham gia")}</span>
              ${joined ? `<span class="material-symbols-rounded" style="font-size:18px;margin-left:-2px;">arrow_drop_down</span>` : ""}
            </button>
            <button class="cg-btn-invite ${guestCls}" id="cg-invite-btn">
              <span class="material-symbols-rounded" style="font-size:19px;">person_add</span>
              <span>Mời</span>
            </button>
          </div>

          <div class="cg-pills">
            <button class="cg-pill ${state.groupFilterPill === "YOU" ? "active" : ""}" data-cg-pill="YOU" style="padding-left:6px;">
              ${avatarHtml(me.avatarUrl, 24)}
              <span>Bạn</span>
            </button>
            <button class="cg-pill ${state.groupFilterPill === "PHOTOS" ? "active" : ""}" data-cg-pill="PHOTOS">Ảnh</button>
            <button class="cg-pill ${state.groupFilterPill === "EVENTS" ? "active" : ""}" data-cg-pill="EVENTS">Sự kiện</button>
            <button class="cg-pill ${state.groupFilterPill === "FILES" ? "active" : ""}" data-cg-pill="FILES">File</button>
            <button class="cg-pill ${state.groupFilterPill === "ALBUMS" ? "active" : ""}" data-cg-pill="ALBUMS">Album</button>
          </div>

          ${joined ? `
            <div class="cg-composer-row">
              ${avatarHtml(me.avatarUrl, 38)}
              <div class="cg-composer-input ${guestCls}" id="cg-new-post-btn">Bạn viết gì đi...</div>
              <button class="cg-icon-btn ${guestCls}" id="cg-new-post-img-btn" title="Đăng ảnh"><span class="material-symbols-rounded" style="font-size:26px;color:#45bd62;">image</span></button>
            </div>` : `
            <div style="margin-top:12px;padding:10px 12px;border-radius:10px;background:var(--surface-2);color:var(--text-muted);font-size:13px;text-align:center;">
              Bấm <strong>Tham gia</strong> để đăng bài và tương tác trong nhóm này.
            </div>`}
        </div>

        <div class="cg-divider"></div>

        <div class="cg-feed-header">
          <strong style="font-size:16px;">${state.groupSort === "RELEVANT" ? "Phù hợp nhất" : "Mới nhất"}</strong>
          <button class="cg-icon-btn" id="cg-sort-toggle" title="Sắp xếp bài viết"><span class="material-symbols-rounded" style="font-size:22px;">tune</span></button>
        </div>

        ${posts.length === 0 ? `
          <div class="cg-empty">
            <span class="material-symbols-rounded" style="font-size:44px;opacity:0.55;">article</span>
            <div>${emptyText}</div>
          </div>` : `
          <div style="display:flex;flex-direction:column;gap:8px;padding:0 0 24px;background:var(--bg);">
            ${posts.map((gp) => {
              const liked = (gp.likedBy || []).includes(me.id);
              const canDel = gp.authorId === me.id || isAdminOrCreator;
              return `
                <div class="card" style="border-radius:0;border-left:none;border-right:none;">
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
            }).join("")}
          </div>`}

        ${state.groupShowMenu ? `
          <div class="cg-menu-backdrop" id="cg-menu-backdrop"></div>
          <div class="cg-overflow-menu">
            <div class="cg-menu-item" id="cg-m-about">
              <span class="material-symbols-rounded" style="font-size:22px;color:#b0b3b8;">info</span>
              <span>Giới thiệu nhóm</span>
            </div>
            <div class="cg-menu-item" id="cg-m-members">
              <span class="material-symbols-rounded" style="font-size:22px;color:#b0b3b8;">groups</span>
              <span>Danh sách thành viên (${(grp.memberIds || []).length})</span>
            </div>
            ${isAdminOrCreator ? `
              <div class="cg-menu-item" id="cg-m-requests">
                <span class="material-symbols-rounded" style="font-size:22px;color:#2d88ff;">how_to_reg</span>
                <span>Duyệt yêu cầu tham gia (${pendingReqs.length})</span>
              </div>
              <div class="cg-menu-item" id="cg-m-edit">
                <span class="material-symbols-rounded" style="font-size:22px;color:#2d88ff;">edit</span>
                <span>Chỉnh sửa thông tin nhóm</span>
              </div>
              <div class="cg-menu-item" id="cg-m-cover">
                <span class="material-symbols-rounded" style="font-size:22px;color:#2d88ff;">photo_camera</span>
                <span>Đổi ảnh bìa nhóm</span>
              </div>
              <div class="cg-menu-item danger" id="cg-m-delete">
                <span class="material-symbols-rounded" style="font-size:22px;color:#f02849;">delete</span>
                <span>Xóa nhóm</span>
              </div>` : ""}
            ${joined ? `
              <div class="cg-menu-item danger" id="cg-m-leave">
                <span class="material-symbols-rounded" style="font-size:22px;color:#f02849;">logout</span>
                <span>Rời khỏi nhóm</span>
              </div>` : ""}
          </div>` : ""}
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
  byId("dd-games", () => {
    state.showHeaderMenu = false;
    if (!guardGuest()) {
      state.showGamesOverlay = true;
      startDoDenLoop();
      render();
    }
  });
  byId("games-ov-close", () => {
    state.showGamesOverlay = false;
    stopDoDenLoop();
    render();
  });
  if (state.showGamesOverlay) {
    const g = state.doden;
    byId("dd-pick-tai", () => { g.selectedSide = "TAI"; render(); });
    byId("dd-pick-xiu", () => { g.selectedSide = "XIU"; render(); });
    byId("dd-allin-btn", () => { g.betInput = String(Math.floor(Number(state.wallet.balanceVnd || 0))); render(); });
    const ddBetInp = document.getElementById("dd-bet-input");
    if (ddBetInp) ddBetInp.oninput = (e) => { g.betInput = e.target.value; };
    document.querySelectorAll("[data-dd-chip]").forEach((el) => {
      el.onclick = () => { g.betInput = el.dataset.ddChip; render(); };
    });
    byId("dd-place-bet-btn", async () => {
      if (guardGuest() || g.isPlacingBet) return;
      const amt = Math.floor(Number(String(document.getElementById("dd-bet-input")?.value ?? g.betInput).replace(/[^0-9]/g, "") || 0));
      if (g.phase !== "BETTING") return toast("Đang khóa cược, vui lòng chờ phiên mới!");
      if (amt < 1000) return toast("Mức cược tối thiểu là 1.000đ!");
      g.isPlacingBet = true;
      render();
      try {
        const side = g.selectedSide;
        const prevTotal = side === "TAI" ? g.betOnTai : g.betOnXiu;
        await fb.placeDoDenBet(me, side, amt, g.roundId, prevTotal);
        if (side === "TAI") g.betOnTai += amt; else g.betOnXiu += amt;
        toast(`🎲 Đã cược ${amt.toLocaleString("vi-VN")}đ vào cửa ${side === "TAI" ? "TÀI" : "XỈU"}!`);
      } catch (err) {
        toast(err.message);
      } finally {
        g.isPlacingBet = false;
        render();
      }
    });
    const ddChatInp = document.getElementById("dd-chat-input");
    if (ddChatInp) ddChatInp.oninput = (e) => { g.chatDraft = e.target.value; };
    const ddChatForm = document.getElementById("dd-chat-form");
    if (ddChatForm) {
      ddChatForm.onsubmit = async (e) => {
        e.preventDefault();
        const inp = document.getElementById("dd-chat-input");
        const txt = (inp ? inp.value : g.chatDraft || "").trim();
        if (!txt) return;
        try {
          g.chatDraft = "";
          if (inp) inp.value = "";
          await fb.sendDoDenChat(me, txt);
        } catch (err) {
          toast(err.message);
        }
      };
    }
  }
  byId("dd-groups", () => { state.showHeaderMenu = false; if (!guardGuest()) { state.showGroupsOverlay = true; state.viewingGroupId = null; render(); } });
  byId("dd-saved", () => { state.showHeaderMenu = false; state.viewingProfileId = null; state.tab = "feed"; state.onlyBookmarked = !state.onlyBookmarked; render(); });
  byId("dd-settings", () => { state.showHeaderMenu = false; state.viewingProfileId = null; state.tab = "settings"; render(); });
  byId("dd-download-app", () => { state.showHeaderMenu = false; render(); });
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
      state.communityGroupJoinRequests = [];
      state.groupShowMenu = false;
      state.groupFilterPill = "ALL";
      state.groupSearchOpen = false;
      state.groupSearchQuery = "";
      if (state.commGroupPostsUnsub) { try { state.commGroupPostsUnsub(); } catch {} state.commGroupPostsUnsub = null; }
      if (state.commGroupReqUnsub) { try { state.commGroupReqUnsub(); } catch {} state.commGroupReqUnsub = null; }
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
      state.communityGroupJoinRequests = [];
      state.groupShowMenu = false;
      state.groupFilterPill = "ALL";
      state.groupSearchOpen = false;
      state.groupSearchQuery = "";
      if (state.commGroupPostsUnsub) { try { state.commGroupPostsUnsub(); } catch {} }
      if (state.commGroupReqUnsub) { try { state.commGroupReqUnsub(); } catch {} }
      state.commGroupPostsUnsub = fb.subscribeCommunityGroupPosts(state.viewingGroupId, (posts) => {
        state.communityGroupPosts = posts;
        if (state.showGroupsOverlay) render();
      });
      state.commGroupReqUnsub = fb.subscribeCommunityGroupJoinRequests(state.viewingGroupId, (reqs) => {
        state.communityGroupJoinRequests = reqs;
        if (state.showGroupsOverlay) render();
      });
      render();
    };
  });

  const curGroup = state.viewingGroupId ? state.communityGroups.find((g) => g.id === state.viewingGroupId) : null;
  const openGroupPostModal = (autoPickImg = false) => {
    if (guardGuest() || !curGroup) return;
    let img = "";
    openModal(`Đăng bài vào ${curGroup.name}`, `
      <textarea id="cgp-text" class="textarea" rows="4" placeholder="Bạn viết gì đi..."></textarea>
      <div style="margin:10px 0;"><label class="btn btn-soft btn-sm">📷 Thêm ảnh <input type="file" id="cgp-file" accept="image/*" hidden /></label> <span id="cgp-st" style="font-size:12px;color:var(--text-muted);"></span></div>
      <button id="cgp-go" class="btn btn-primary btn-full">Đăng bài vào nhóm</button>
    `, () => {
      const fInp = document.getElementById("cgp-file");
      fInp.onchange = async (e) => {
        if (!e.target.files[0]) return;
        img = await fb.compressImageFile(e.target.files[0], 900, 0.78);
        document.getElementById("cgp-st").textContent = "✅ Đã chọn ảnh";
      };
      if (autoPickImg) setTimeout(() => fInp.click(), 80);
      document.getElementById("cgp-go").onclick = async () => {
        const txt = document.getElementById("cgp-text").value.trim();
        if (!txt && !img) return toast("Nhập nội dung hoặc chọn ảnh!");
        await fb.createCommunityGroupPost(curGroup, liveSelf(), txt, img);
        closeModal();
        toast("Đã đăng bài vào hội nhóm!");
      };
    });
  };

  const openGroupAboutModal = () => {
    if (!curGroup) return;
    state.groupShowMenu = false;
    render();
    const creator = state.users.find((u) => u.id === curGroup.creatorId);
    openModal("Giới thiệu nhóm", `
      <div style="display:flex;align-items:center;gap:12px;margin-bottom:14px;">
        <div style="font-size:38px;">${esc(curGroup.iconEmoji || curGroup.coverEmoji || "🌐")}</div>
        <div>
          <strong style="font-size:17px;">${esc(curGroup.name)}</strong>
          <div style="font-size:12.5px;color:var(--text-muted);">${curGroup.privacy === "PRIVATE" ? "🔒 Nhóm Riêng tư" : "🌐 Nhóm Công khai"} • ${(curGroup.memberIds || []).length} thành viên</div>
        </div>
      </div>
      <div class="card-inner" style="padding:12px;margin-bottom:12px;font-size:13.5px;">
        ${esc(curGroup.description || "Chưa có mô tả cho nhóm này.")}
      </div>
      <div style="font-size:12.5px;color:var(--text-muted);">
        Người tạo: <strong>${esc(curGroup.creatorName || (creator ? creator.displayName : "Quản trị viên"))}</strong><br/>
        Ngày tạo: ${curGroup.createdAt ? new Date(curGroup.createdAt).toLocaleDateString("vi-VN") : "—"}
      </div>
    `);
  };

  const triggerCoverUpload = () => {
    state.groupShowMenu = false;
    render();
    setTimeout(() => document.getElementById("cg-cover-file")?.click(), 40);
  };

  byId("cg-new-post-btn", () => openGroupPostModal(false));
  byId("cg-new-post-img-btn", () => openGroupPostModal(true));
  byId("cg-open-about", openGroupAboutModal);
  byId("cg-search-toggle", () => { state.groupSearchOpen = !state.groupSearchOpen; if (!state.groupSearchOpen) state.groupSearchQuery = ""; render(); });
  byId("cg-search-clear", () => { state.groupSearchOpen = false; state.groupSearchQuery = ""; render(); });
  const cgSearchInp = document.getElementById("cg-search-inp");
  if (cgSearchInp) cgSearchInp.oninput = (e) => { state.groupSearchQuery = e.target.value; render(); document.getElementById("cg-search-inp")?.focus(); };
  byId("cg-more-toggle", () => { state.groupShowMenu = !state.groupShowMenu; render(); });
  byId("cg-menu-backdrop", () => { state.groupShowMenu = false; render(); });
  byId("cg-sort-toggle", () => { state.groupSort = state.groupSort === "RELEVANT" ? "RECENT" : "RELEVANT"; render(); });
  document.querySelectorAll("[data-cg-pill]").forEach((el) => {
    el.onclick = () => {
      const p = el.dataset.cgPill;
      state.groupFilterPill = state.groupFilterPill === p ? "ALL" : p;
      render();
    };
  });
  byId("cg-cover-btn", triggerCoverUpload);
  const cgCoverFile = document.getElementById("cg-cover-file");
  if (cgCoverFile && curGroup) {
    cgCoverFile.onchange = async (e) => {
      if (!e.target.files[0]) return;
      const dataUrl = await fb.compressImageFile(e.target.files[0], 1000, 0.8);
      await fb.updateCommunityGroup(curGroup.id, { coverUrl: dataUrl });
      toast("Đã cập nhật ảnh bìa nhóm!");
    };
  }
  byId("cg-invite-btn", () => {
    if (guardGuest() || !curGroup) return;
    const memberSet = new Set(curGroup.memberIds || []);
    const candidates = state.users.filter((u) => !memberSet.has(u.id) && u.role !== "GUEST");
    openModal(`Mời thành viên vào ${curGroup.name}`, `
      <div style="margin-bottom:12px;">
        <button id="cg-copy-link" class="btn btn-soft btn-full">🔗 Sao chép liên kết mời nhóm</button>
      </div>
      <div style="display:flex;flex-direction:column;gap:8px;max-height:320px;overflow-y:auto;">
        ${candidates.length === 0 ? `<div style="text-align:center;color:var(--text-muted);padding:16px;">Tất cả người dùng đều đã ở trong nhóm!</div>` :
          candidates.map((u) => `
            <div style="display:flex;align-items:center;gap:10px;padding:6px 0;">
              ${avatarHtml(u.avatarUrl, 36)}
              <div style="flex:1;min-width:0;"><strong>${esc(u.displayName)}</strong>${verifiedHtml(u.id)}</div>
              <button class="btn btn-primary btn-xs" data-cg-inv-uid="${esc(u.id)}">+ Mời</button>
            </div>`).join("")}
      </div>
    `, () => {
      document.getElementById("cg-copy-link").onclick = () => {
        navigator.clipboard?.writeText(window.location.href).catch(() => {});
        toast("Đã sao chép liên kết nhóm!");
      };
      document.querySelectorAll("[data-cg-inv-uid]").forEach((btn) => {
        btn.onclick = async () => {
          await fb.inviteMemberToCommunityGroup(curGroup.id, btn.dataset.cgInvUid);
          btn.textContent = "Đã mời";
          btn.disabled = true;
          toast("Đã thêm thành viên vào nhóm!");
        };
      });
    });
  });

  // Overflow Menu (⋯) Actions
  byId("cg-m-about", openGroupAboutModal);
  byId("cg-m-members", () => {
    if (!curGroup) return;
    state.groupShowMenu = false;
    render();
    const members = (curGroup.memberIds || []).map((id) => state.users.find((u) => u.id === id) || { id, displayName: "Thành viên", avatarUrl: "😀" });
    openModal(`Danh sách thành viên (${members.length})`, `
      <div style="display:flex;flex-direction:column;gap:10px;">
        ${members.map((u) => `
          <div style="display:flex;align-items:center;gap:10px;cursor:pointer;" data-cg-mem-prof="${esc(u.id)}">
            ${avatarHtml(u.avatarUrl, 38)}
            <div style="flex:1;">
              <strong>${esc(u.displayName)}</strong>${verifiedHtml(u.id)}
              <div style="font-size:11.5px;color:var(--text-muted);">${u.id === curGroup.creatorId ? "👑 Quản trị viên nhóm" : "Thành viên"}</div>
            </div>
          </div>`).join("")}
      </div>
    `, () => {
      document.querySelectorAll("[data-cg-mem-prof]").forEach((row) => {
        row.onclick = () => { closeModal(); state.showGroupsOverlay = false; state.viewingProfileId = row.dataset.cgMemProf; render(); };
      });
    });
  });
  byId("cg-m-requests", () => {
    if (!curGroup) return;
    state.groupShowMenu = false;
    render();
    const reqs = state.communityGroupJoinRequests || [];
    openModal(`Duyệt yêu cầu tham gia (${reqs.length})`, `
      <div style="display:flex;flex-direction:column;gap:10px;">
        ${reqs.length === 0 ? `<div style="text-align:center;color:var(--text-muted);padding:20px;">Không có yêu cầu tham gia nào đang chờ duyệt.</div>` :
          reqs.map((r) => `
            <div class="card-inner" style="padding:10px;display:flex;align-items:center;gap:10px;">
              ${avatarHtml(r.userAvatar, 36)}
              <div style="flex:1;"><strong>${esc(r.userName)}</strong><div style="font-size:11px;color:var(--text-muted);">${formatTime(r.timestamp)}</div></div>
              <button class="btn btn-primary btn-xs" data-cg-app="${esc(r.id)}">Duyệt</button>
              <button class="btn btn-soft btn-xs" data-cg-rej="${esc(r.id)}">Từ chối</button>
            </div>`).join("")}
      </div>
    `, () => {
      document.querySelectorAll("[data-cg-app]").forEach((b) => {
        b.onclick = async () => {
          const req = reqs.find((x) => x.id === b.dataset.cgApp);
          if (req) { await fb.approveGroupJoinRequest(req); closeModal(); toast(`Đã duyệt ${req.userName} vào nhóm!`); }
        };
      });
      document.querySelectorAll("[data-cg-rej]").forEach((b) => {
        b.onclick = async () => {
          await fb.rejectGroupJoinRequest(b.dataset.cgRej);
          closeModal();
          toast("Đã từ chối yêu cầu!");
        };
      });
    });
  });
  byId("cg-m-edit", () => {
    if (!curGroup) return;
    state.groupShowMenu = false;
    render();
    openModal("Chỉnh sửa thông tin nhóm", `
      <div class="form-group"><label class="form-label">Tên nhóm</label><input id="cge-name" class="input" value="${esc(curGroup.name)}" /></div>
      <div class="form-group"><label class="form-label">Biểu tượng (Emoji)</label><input id="cge-emoji" class="input" value="${esc(curGroup.iconEmoji || curGroup.coverEmoji || "🌐")}" /></div>
      <div class="form-group"><label class="form-label">Quyền riêng tư</label>
        <select id="cge-priv" class="input">
          <option value="PUBLIC" ${curGroup.privacy !== "PRIVATE" ? "selected" : ""}>🌐 Nhóm Công khai</option>
          <option value="PRIVATE" ${curGroup.privacy === "PRIVATE" ? "selected" : ""}>🔒 Nhóm Riêng tư (Cần duyệt)</option>
        </select>
      </div>
      <div class="form-group"><label class="form-label">Mô tả nhóm</label><textarea id="cge-desc" class="textarea" rows="3">${esc(curGroup.description || "")}</textarea></div>
      <button id="cge-save" class="btn btn-primary btn-full">Lưu thay đổi</button>
    `, () => {
      document.getElementById("cge-save").onclick = async () => {
        const name = document.getElementById("cge-name").value.trim();
        if (name.length < 2) return toast("Tên nhóm tối thiểu 2 ký tự!");
        const emoji = document.getElementById("cge-emoji").value.trim() || "🌐";
        const privacy = document.getElementById("cge-priv").value;
        const description = document.getElementById("cge-desc").value.trim();
        await fb.updateCommunityGroup(curGroup.id, { name, iconEmoji: emoji, coverEmoji: emoji, privacy, description });
        closeModal();
        toast("Đã cập nhật thông tin nhóm!");
      };
    });
  });
  byId("cg-m-cover", triggerCoverUpload);
  byId("cg-m-delete", async () => {
    if (!curGroup) return;
    state.groupShowMenu = false;
    render();
    if (confirm(`Xóa vĩnh viễn nhóm "${curGroup.name}"?`)) {
      await fb.deleteCommunityGroup(curGroup.id);
      state.viewingGroupId = null;
      state.communityGroupPosts = [];
      toast("Đã xóa nhóm!");
      render();
    }
  });
  byId("cg-m-leave", async () => {
    if (!curGroup) return;
    state.groupShowMenu = false;
    render();
    if (confirm(`Bạn muốn rời khỏi nhóm "${curGroup.name}"?`)) {
      await fb.toggleJoinCommunityGroup(curGroup, me);
      toast(`Đã rời khỏi ${curGroup.name}`);
    }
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
      if (!g) return;
      const joined = (g.memberIds || []).includes(me.id);
      if (!joined && g.privacy === "PRIVATE") {
        await fb.requestJoinCommunityGroup(g, me);
        toast(`Đã gửi yêu cầu tham gia ${g.name}!`);
      } else {
        const j = await fb.toggleJoinCommunityGroup(g, me);
        toast(j ? `Đã tham gia ${g.name}` : `Đã rời khỏi ${g.name}`);
      }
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
  const wts = document.getElementById("wo-tr-search");
  if (wts) wts.oninput = (e) => { state.woTransferSearch = e.target.value; render(); document.getElementById("wo-tr-search")?.focus(); };
  document.querySelectorAll("[data-wo-tr-pick]").forEach((el) => {
    el.onclick = () => { state.woTransferTargetId = el.dataset.woTrPick; render(); };
  });
  byId("wo-tr-clear-target", () => { state.woTransferTargetId = ""; render(); });
  const wta = document.getElementById("wo-tr-amount");
  if (wta) wta.oninput = (e) => { state.woTransferAmount = e.target.value; render(); const el = document.getElementById("wo-tr-amount"); if (el) { el.focus(); el.setSelectionRange?.(el.value.length, el.value.length); } };
  const wtn = document.getElementById("wo-tr-note");
  if (wtn) wtn.oninput = (e) => { state.woTransferNote = e.target.value; };
  document.querySelectorAll("[data-wo-tr-preset]").forEach((el) => {
    el.onclick = () => { state.woTransferAmount = el.dataset.woTrPreset; render(); };
  });
  byId("wo-tr-submit", () => {
    if (guardGuest()) return;
    const recipient = state.users.find((u) => u.id === state.woTransferTargetId);
    const amount = Math.floor(Number(String(state.woTransferAmount || "").replace(/[^0-9]/g, "") || 0));
    const note = (document.getElementById("wo-tr-note")?.value ?? state.woTransferNote ?? "").trim();
    if (!recipient) return toast("Vui lòng chọn người nhận!");
    if (amount < 1000) return toast("Số tiền chuyển tối thiểu là 1.000đ!");
    if (Number(state.wallet.balanceVnd || 0) < amount) return toast("Số dư ví không đủ!");
    openModal("Xác nhận chuyển tiền", `
      <div style="display:flex;flex-direction:column;gap:8px;margin-bottom:14px;">
        <div style="font-size:13px;color:var(--text-muted);">Bạn sắp chuyển tiền cho:</div>
        <div style="font-weight:800;font-size:15px;">${esc(recipient.displayName)} (@${esc(recipient.username)})</div>
        <div style="font-weight:800;font-size:18px;color:var(--emerald);">Số tiền: ${amount.toLocaleString("vi-VN")}đ</div>
        ${note ? `<div style="font-size:13px;color:var(--text-muted);">Lời nhắn: "${esc(note)}"</div>` : ""}
        <div style="font-size:12px;color:var(--text-muted);">Số dư sau giao dịch: ${Math.max(0, Number(state.wallet.balanceVnd || 0) - amount).toLocaleString("vi-VN")}đ</div>
      </div>
      <div style="display:flex;gap:8px;">
        <button id="wo-tr-cancel" class="btn btn-soft" style="flex:1;">Hủy</button>
        <button id="wo-tr-confirm" class="btn btn-primary" style="flex:1;background:#059669;">Xác nhận chuyển</button>
      </div>
    `, () => {
      document.getElementById("wo-tr-cancel").onclick = closeModal;
      document.getElementById("wo-tr-confirm").onclick = async () => {
        const btn = document.getElementById("wo-tr-confirm");
        btn.disabled = true;
        btn.textContent = "Đang chuyển...";
        try {
          await fb.transferMoney(me, recipient, amount, note);
          state.woTransferAmount = "";
          state.woTransferNote = "";
          closeModal();
          toast(`💸 Đã chuyển thành công ${amount.toLocaleString("vi-VN")}đ cho ${recipient.displayName}!`);
          state.ordersTab = 3;
          state.ordersHistSub = 0;
          render();
        } catch (err) {
          closeModal();
          toast(err.message);
        }
      };
    });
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
