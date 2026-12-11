import * as fb from "./firebase-service.js";

const GUEST_MSG = "Vui lòng đăng ký tài khoản mới được sử dụng tính năng này!";
const QUICK_EMOJIS = ["😀", "😎", "🥳", "🦊", "🐱", "🐼", "🚀"];

const state = {
  user: null,
  authTab: "login",
  tab: "feed", // feed | chat | pages | notifications | profile | settings | admin
  viewingProfileId: null,
  viewingPageId: null,
  feedMode: 0, // 0: Tất cả, 1: Bạn bè, 2: Đang theo dõi, 3: Nổi bật
  searchQuery: "",
  chatSubTab: "global", // global | private
  activePartnerId: null,
  darkMode: localStorage.getItem("chat_online_dark") === "1",
  sysConfig: { announcement: "", maintenanceEnabled: false, maintenanceMessage: "", guestLoginEnabled: true, adminZaloPhone: "" },
  users: [],
  userMeta: {},
  posts: [],
  postExtras: {},
  stories: [],
  globalMessages: [],
  privateMessages: [],
  notifications: [],
  friendRequests: [],
  fanpages: [],
  fanpagePosts: [],
  wallet: { balance: 0, debtAmount: 0, isBadDebt: false },
  walletTx: [],
  unsubs: [],
  privateUnsub: null,
  pagePostsUnsub: null,
  heartbeatTimer: null
};

const $app = () => document.getElementById("app");
const $modal = () => document.getElementById("modal-root");
const $toasts = () => document.getElementById("toast-root");

function esc(str) {
  return String(str ?? "")
    .replace(/&/g, "&amp;")
    .replace(/</g, "&lt;")
    .replace(/>/g, "&gt;")
    .replace(/"/g, "&quot;");
}

function toast(msg) {
  const el = document.createElement("div");
  el.className = "toast";
  el.textContent = msg;
  $toasts().appendChild(el);
  setTimeout(() => el.remove(), 3000);
}

function isGuest() {
  return state.user && state.user.role === "GUEST";
}

function guardGuest() {
  if (isGuest()) {
    toast(GUEST_MSG);
    return true;
  }
  return false;
}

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

function isOnline(u) {
  return u && u.lastActive && Date.now() - u.lastActive < 120000;
}

function liveSelf() {
  if (!state.user) return null;
  return state.users.find((u) => u.id === state.user.id) || state.user;
}

function avatarHtml(avatarUrl, size = 40) {
  const val = avatarUrl || "😀";
  const isImg = val.startsWith("data:image") || val.startsWith("http://") || val.startsWith("https://");
  if (isImg) {
    return `<div class="avatar" style="width:${size}px;height:${size}px;"><img src="${esc(val)}" alt="avatar" loading="lazy" /></div>`;
  }
  return `<div class="avatar" style="width:${size}px;height:${size}px;font-size:${Math.round(size * 0.48)}px;">${esc(val)}</div>`;
}

function verifiedHtml(userId) {
  return state.userMeta[userId]?.isVerified
    ? `<span class="material-symbols-rounded verified-icon" title="Đã xác minh">verified</span>`
    : "";
}

function applyTheme() {
  document.body.classList.toggle("dark", state.darkMode);
  localStorage.setItem("chat_online_dark", state.darkMode ? "1" : "0");
}

function closeModal() {
  $modal().classList.add("hidden");
  $modal().innerHTML = "";
}

function openModal(title, bodyHtml, onMount) {
  $modal().innerHTML = `
    <div class="modal" role="dialog" aria-modal="true">
      <div class="modal-header">
        <strong style="font-size:16px;">${esc(title)}</strong>
        <button class="icon-btn" id="modal-close-btn"><span class="material-symbols-rounded">close</span></button>
      </div>
      <div class="modal-body">${bodyHtml}</div>
    </div>`;
  $modal().classList.remove("hidden");
  document.getElementById("modal-close-btn").onclick = closeModal;
  $modal().onclick = (e) => { if (e.target === $modal()) closeModal(); };
  if (onMount) onMount($modal());
}

// ============================================================================
// LIFECYCLE & SUBSCRIPTIONS
// ============================================================================

function stopSubscriptions() {
  state.unsubs.forEach((u) => { try { u(); } catch {} });
  state.unsubs = [];
  if (state.privateUnsub) { try { state.privateUnsub(); } catch {} state.privateUnsub = null; }
  if (state.pagePostsUnsub) { try { state.pagePostsUnsub(); } catch {} state.pagePostsUnsub = null; }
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
        if (fresh.isBanned) {
          toast("Tài khoản của bạn đã bị Quản trị viên khóa!");
          performLogout();
          return;
        }
        state.user = fresh;
        fb.setSavedSession(fresh);
      }
      render();
    }),
    fb.subscribeUserMeta((meta) => { state.userMeta = meta; render(); }),
    fb.subscribeSocialPosts((posts) => { state.posts = posts; render(); }),
    fb.subscribePostExtras((extras) => { state.postExtras = extras; render(); }),
    fb.subscribeStories((stories) => { state.stories = stories; render(); }),
    fb.subscribeGlobalChat((msgs) => { state.globalMessages = msgs; if (state.tab === "chat" && state.chatSubTab === "global") render(); }),
    fb.subscribeNotifications(me.id, (n) => { state.notifications = n; render(); }),
    fb.subscribeFriendRequests((r) => { state.friendRequests = r; render(); }),
    fb.subscribeFanpages((p) => { state.fanpages = p; if (state.tab === "pages") render(); }),
    fb.subscribeWallet(me.id, (w) => { state.wallet = w; }),
    fb.subscribeWalletTransactions(me.id, (tx) => { state.walletTx = tx; })
  );

  fb.updateHeartbeat(me.id);
  state.heartbeatTimer = setInterval(() => fb.updateHeartbeat(me.id), 45000);
}

async function performLogout() {
  const dyingUser = liveSelf();
  stopSubscriptions();
  state.user = null;
  fb.setSavedSession(null);
  state.tab = "feed";
  state.viewingProfileId = null;
  render();
  if (dyingUser && dyingUser.role === "GUEST") {
    await fb.deleteGuestAccountComplete(dyingUser.id);
  }
}

// ============================================================================
// RENDER ROUTER
// ============================================================================

function render() {
  const cfg = fb.getResolvedFirebaseConfig();
  if (!cfg.apiKey) {
    renderApiKeySetup();
    return;
  }
  if (!state.user) {
    renderAuthScreen();
    return;
  }
  renderMainApp();
}

function renderApiKeySetup() {
  $app().innerHTML = `
    <div class="auth-page">
      <div class="auth-card">
        <div class="auth-brand">
          <div style="font-size:44px;">🔥</div>
          <h1>Chat Online Web</h1>
          <p>Kết nối Firebase Database (<strong>calendar-b3db0</strong>) cho <strong>hongocnam.id.vn</strong></p>
        </div>
        <p style="font-size:13px;color:var(--text-muted);margin-bottom:14px;">
          Chưa phát hiện <code>apiKey</code> trong <code>config.js</code>. Bạn có thể dán <strong>Web API Key</strong> của Firebase tại đây để chạy ngay, hoặc sửa trực tiếp file <code>config.js</code> trên DirectAdmin.
        </p>
        <div class="form-group">
          <label class="form-label">Firebase Web API Key (AIzaSy...)</label>
          <input id="setup-apikey" class="input" placeholder="AIzaSy..." />
        </div>
        <button id="setup-save-btn" class="btn btn-primary btn-full">Lưu & Kết nối Firebase</button>
      </div>
    </div>`;
  document.getElementById("setup-save-btn").onclick = () => {
    const val = document.getElementById("setup-apikey").value.trim();
    if (!val) return toast("Vui lòng nhập Firebase Web API Key");
    fb.saveLocalApiKey(val);
    fb.initFirebase();
    bootAfterFirebase();
  };
}

function renderAuthScreen() {
  const isLogin = state.authTab === "login";
  $app().innerHTML = `
    <div class="auth-page">
      <div class="auth-card">
        <div class="auth-brand">
          <h1>Chat Online</h1>
          <p>hongocnam.id.vn • Đồng bộ Cloud với ứng dụng Android</p>
        </div>
        <div class="auth-tabs">
          <button class="auth-tab ${isLogin ? "active" : ""}" id="tab-login">Đăng nhập</button>
          <button class="auth-tab ${!isLogin ? "active" : ""}" id="tab-register">Đăng ký</button>
        </div>
        <form id="auth-form">
          <div class="form-group">
            <label class="form-label">${isLogin ? "Tên đăng nhập hoặc Email" : "Tên đăng nhập (viết liền không dấu)"}</label>
            <input id="auth-user" class="input" required placeholder="vd: ngocnam" />
          </div>
          ${!isLogin ? `
            <div class="form-group">
              <label class="form-label">Tên hiển thị</label>
              <input id="auth-name" class="input" required placeholder="vd: Hồ Ngọc Nam" />
            </div>
            <div class="form-group">
              <label class="form-label">Email (tùy chọn)</label>
              <input id="auth-email" type="email" class="input" placeholder="email@example.com" />
            </div>` : ""}
          <div class="form-group">
            <label class="form-label">Mật khẩu</label>
            <input id="auth-pass" type="password" class="input" required placeholder="Tối thiểu 6 ký tự" />
          </div>
          <button type="submit" class="btn btn-primary btn-full" id="auth-submit-btn">
            ${isLogin ? "Đăng nhập" : "Tạo tài khoản mới"}
          </button>
        </form>
        <div style="margin:14px 0;text-align:center;color:var(--text-muted);font-size:12px;">— hoặc —</div>
        <button id="guest-login-btn" class="btn btn-outline btn-full" style="color:var(--emerald);border-color:var(--emerald);">
          <span class="material-symbols-rounded" style="font-size:19px;">explore</span>
          Vào nhanh bằng chế độ Khách (Guest)
        </button>
      </div>
    </div>`;

  document.getElementById("tab-login").onclick = () => { state.authTab = "login"; render(); };
  document.getElementById("tab-register").onclick = () => { state.authTab = "register"; render(); };

  document.getElementById("auth-form").onsubmit = async (e) => {
    e.preventDefault();
    const btn = document.getElementById("auth-submit-btn");
    btn.disabled = true;
    try {
      const u = document.getElementById("auth-user").value;
      const p = document.getElementById("auth-pass").value;
      if (isLogin) {
        state.user = await fb.loginOnline(u, p);
        toast(`Chào mừng trở lại, ${state.user.displayName}!`);
      } else {
        const name = document.getElementById("auth-name").value;
        const email = document.getElementById("auth-email").value;
        state.user = await fb.registerOnline(u, name, email, p);
        toast("Đăng ký tài khoản thành công!");
      }
      startSubscriptions();
      render();
    } catch (err) {
      toast(err.message || "Lỗi xác thực");
      btn.disabled = false;
    }
  };

  document.getElementById("guest-login-btn").onclick = async () => {
    try {
      state.user = await fb.loginAsGuestOnline();
      toast("Đã vào bằng chế độ Khách (một số tính năng sẽ bị hạn chế)");
      startSubscriptions();
      render();
    } catch (err) {
      toast(err.message || "Không thể đăng nhập Khách");
    }
  };
}

// ============================================================================
// MAIN SHELL
// ============================================================================

function renderMainApp() {
  const me = liveSelf();
  const guestCls = isGuest() ? "guest-locked" : "";
  const unreadNotif =
    state.notifications.filter((n) => !n.isRead).length +
    state.friendRequests.filter((r) => r.toUserId === me.id && r.status === "PENDING").length;
  const isAdmin = me.role === "ADMIN" || me.role === "COLLABORATOR";

  let centerHtml = "";
  if (state.viewingProfileId) {
    centerHtml = buildProfileHtml(state.viewingProfileId);
  } else {
    switch (state.tab) {
      case "feed": centerHtml = buildFeedHtml(); break;
      case "chat": centerHtml = buildChatHtml(); break;
      case "pages": centerHtml = buildPagesHtml(); break;
      case "notifications": centerHtml = buildNotificationsHtml(); break;
      case "profile": centerHtml = buildProfileHtml(me.id); break;
      case "settings": centerHtml = buildSettingsHtml(); break;
      case "admin": centerHtml = isAdmin ? buildAdminHtml() : buildFeedHtml(); break;
      default: centerHtml = buildFeedHtml();
    }
  }

  const onlineUsers = state.users.filter((u) => u.id !== me.id && !u.isBanned).slice(0, 20);

  $app().innerHTML = `
    <header class="topbar">
      <div class="topbar-left">
        <button class="icon-btn mobile-menu-btn" id="btn-mobile-menu" title="Menu">
          <span class="material-symbols-rounded">menu</span>
        </button>
        <div class="brand-text" id="brand-home">Chat Online</div>
      </div>
      <nav class="topbar-nav">
        <button class="nav-tab ${state.tab === "feed" && !state.viewingProfileId ? "active" : ""}" data-nav="feed" title="Bảng tin">
          <span class="material-symbols-rounded">home</span>
        </button>
        <button class="nav-tab ${state.tab === "chat" && !state.viewingProfileId ? "active" : ""}" data-nav="chat" title="Chat">
          <span class="material-symbols-rounded">forum</span>
        </button>
        <button class="nav-tab ${state.tab === "pages" && !state.viewingProfileId ? "active" : ""}" data-nav="pages" title="Trang">
          <span class="material-symbols-rounded">flag</span>
        </button>
        <button class="nav-tab ${state.tab === "notifications" && !state.viewingProfileId ? "active" : ""}" data-nav="notifications" title="Thông báo">
          <span class="material-symbols-rounded">notifications</span>
          ${unreadNotif > 0 ? `<span class="badge">${unreadNotif > 99 ? "99+" : unreadNotif}</span>` : ""}
        </button>
        <button class="nav-tab ${state.tab === "profile" && !state.viewingProfileId ? "active" : ""}" data-nav="profile" title="Cá nhân">
          ${avatarHtml(me.avatarUrl, 28)}
        </button>
      </nav>
      <div class="topbar-right">
        <button class="icon-btn ${guestCls}" id="btn-top-create" title="Tạo bài viết">
          <span class="material-symbols-rounded">add_box</span>
        </button>
        <button class="icon-btn" id="btn-theme-toggle" title="Chế độ Sáng/Tối">
          <span class="material-symbols-rounded">${state.darkMode ? "light_mode" : "dark_mode"}</span>
        </button>
      </div>
    </header>

    ${state.sysConfig.announcement ? `<div class="banner"><span>📢 ${esc(state.sysConfig.announcement)}</span></div>` : ""}

    <main class="shell">
      <aside class="sidebar-left">
        <div class="menu-item" data-open-profile="${esc(me.id)}">
          ${avatarHtml(me.avatarUrl, 34)}
          <span style="overflow:hidden;text-overflow:ellipsis;white-space:nowrap;">${esc(me.displayName)}${verifiedHtml(me.id)}</span>
        </div>
        <div class="menu-item ${state.tab === "feed" ? "active" : ""}" data-nav="feed">
          <span class="material-symbols-rounded" style="color:var(--primary);">home</span> Bảng tin
        </div>
        <div class="menu-item ${state.tab === "chat" ? "active" : ""}" data-nav="chat">
          <span class="material-symbols-rounded" style="color:var(--emerald);">forum</span> Nhắn tin
        </div>
        <div class="menu-item ${state.tab === "pages" ? "active" : ""}" data-nav="pages">
          <span class="material-symbols-rounded" style="color:#f97316;">flag</span> Trang
        </div>
        <div class="menu-item ${guestCls}" id="menu-orders">
          <span class="material-symbols-rounded" style="color:var(--emerald);">account_balance_wallet</span> Đơn hàng & Thanh toán
        </div>
        <div class="menu-item ${guestCls}" id="menu-voucher">
          <span class="material-symbols-rounded" style="color:var(--purple);">confirmation_number</span> Nhập Voucher
        </div>
        <div class="menu-item ${guestCls}" id="menu-groups">
          <span class="material-symbols-rounded" style="color:var(--primary);">groups</span> Hội nhóm cộng đồng
        </div>
        <div class="menu-item ${state.tab === "settings" ? "active" : ""}" data-nav="settings">
          <span class="material-symbols-rounded">settings</span> Cài đặt & Hồ sơ
        </div>
        ${isAdmin ? `
          <div class="menu-item ${state.tab === "admin" ? "active" : ""}" data-nav="admin">
            <span class="material-symbols-rounded" style="color:var(--danger);">admin_panel_settings</span> Quản trị hệ thống
          </div>` : ""}
        <div class="menu-item" id="menu-logout" style="color:var(--danger);">
          <span class="material-symbols-rounded">logout</span> Đăng xuất
        </div>
      </aside>

      <section id="center-col">${centerHtml}</section>

      <aside class="sidebar-right">
        <div class="card card-pad">
          <div style="font-weight:800;font-size:13.5px;margin-bottom:10px;color:var(--text-muted);">
            THÀNH VIÊN (${state.users.length})
          </div>
          ${onlineUsers.map((u) => `
            <div class="menu-item" style="padding:7px 8px;" data-open-profile="${esc(u.id)}">
              <div style="position:relative;">
                ${avatarHtml(u.avatarUrl, 32)}
                ${isOnline(u) ? `<span class="online-dot" style="position:absolute;bottom:0;right:0;"></span>` : ""}
              </div>
              <div style="overflow:hidden;">
                <div style="font-size:13px;font-weight:600;white-space:nowrap;overflow:hidden;text-overflow:ellipsis;">
                  ${esc(u.displayName)}${verifiedHtml(u.id)}
                </div>
                <div style="font-size:11px;color:var(--text-muted);">${isOnline(u) ? "Đang hoạt động" : "@" + esc(u.username)}</div>
              </div>
            </div>`).join("")}
        </div>
      </aside>
    </main>`;

  wireGlobalEvents();
}

// ============================================================================
// FEED VIEW
// ============================================================================

function buildFeedHtml() {
  const me = liveSelf();
  const guestCls = isGuest() ? "guest-locked" : "";
  const followingIds = new Set(state.users.filter((u) => (u.followerIds || []).includes(me.id)).map((u) => u.id));
  const q = state.searchQuery.trim().toLowerCase();

  let list = state.posts.filter((p) => {
    if ((me.blockedIds || []).includes(p.authorId)) return false;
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

  return `
    <div class="card">
      <div class="composer-row">
        <div data-open-profile="${esc(me.id)}" style="cursor:pointer;">${avatarHtml(me.avatarUrl, 40)}</div>
        <div class="composer-pill ${guestCls}" id="btn-open-create-post">Bạn đang nghĩ gì, ${esc(me.displayName)}?</div>
        <button class="icon-btn ${guestCls}" id="btn-open-create-post-img" title="Đăng ảnh">
          <span class="material-symbols-rounded" style="color:var(--emerald);">image</span>
        </button>
      </div>
    </div>

    <div class="card">
      <div class="stories-row">
        <div class="story-card ${guestCls}" id="btn-create-story" style="align-items:center;justify-content:center;gap:6px;background:var(--surface);">
          <div style="width:42px;height:42px;border-radius:50%;background:var(--primary);color:#fff;display:flex;align-items:center;justify-content:center;">
            <span class="material-symbols-rounded">add</span>
          </div>
          <div style="font-weight:700;font-size:12.5px;">Tạo tin</div>
        </div>
        ${state.stories.map((s) => `
          <div class="story-card" data-view-story="${esc(s.id)}" style="background:#${(s.bgColorHex ? (s.bgColorHex & 0xFFFFFF).toString(16).padStart(6, "0") : "1877f2")};">
            ${s.imageUrl ? `<img class="story-bg" src="${esc(s.imageUrl)}" loading="lazy" />` : ""}
            <div class="story-overlay">
              <div>${avatarHtml(s.authorAvatar, 32)}</div>
              <div style="font-size:11px;overflow:hidden;display:-webkit-box;-webkit-line-clamp:3;-webkit-box-orient:vertical;">${esc(s.textContent || "")}</div>
              <div class="story-name">${esc(s.authorName)}</div>
            </div>
          </div>`).join("")}
      </div>
    </div>

    <div class="card">
      <div class="chips-row">
        ${[["0", "Tất cả"], ["1", "Bạn bè"], ["2", "Đang theo dõi"], ["3", "🔥 Nổi bật"]].map(([m, label]) => `
          <button class="chip ${String(state.feedMode) === m ? "active" : ""}" data-feed-mode="${m}">${label}</button>
        `).join("")}
        <input id="feed-search" class="input" style="max-width:200px;padding:6px 12px;border-radius:99px;font-size:12.5px;" placeholder="🔍 Tìm bài viết..." value="${esc(state.searchQuery)}" />
      </div>
    </div>

    ${list.length === 0
      ? `<div class="card card-pad" style="text-align:center;color:var(--text-muted);padding:34px;">Chưa có bài viết nào hiển thị.</div>`
      : list.map((p) => buildPostCardHtml(p)).join("")}`;
}

function buildPostCardHtml(p) {
  const me = liveSelf();
  const guestCls = isGuest() ? "guest-locked" : "";
  const extra = state.postExtras[p.id];
  const text = extra?.isEdited && extra?.editedContent ? extra.editedContent : (p.content || "");
  const liked = (p.likedBy || []).includes(me.id);
  const totalLikes = (p.likedBy?.length || 0) + (p.boostedLikes || 0);
  const canDelete = p.authorId === me.id || me.role === "ADMIN";

  return `
    <article class="card">
      <div class="post-header">
        <div data-open-profile="${esc(p.authorId)}" style="cursor:pointer;">${avatarHtml(p.authorAvatar, 40)}</div>
        <div style="flex:1;min-width:0;">
          <div class="post-author" data-open-profile="${esc(p.authorId)}">${esc(p.authorName)}${verifiedHtml(p.authorId)}</div>
          <div class="post-meta">${formatTime(p.timestamp)} • 🌐</div>
        </div>
        ${canDelete ? `<button class="icon-btn" data-delete-post="${esc(p.id)}" title="Xóa bài"><span class="material-symbols-rounded" style="font-size:19px;color:var(--danger);">delete</span></button>` : ""}
      </div>
      ${text ? `<div class="post-content">${esc(text)}</div>` : ""}
      ${p.imageUrl ? `<img class="post-image" src="${esc(p.imageUrl)}" loading="lazy" data-zoom-img="${esc(p.imageUrl)}" />` : ""}
      <div class="post-stats">
        <span>${totalLikes > 0 ? `👍 ${totalLikes}` : ""}</span>
        <span>${p.commentCount > 0 ? `${p.commentCount} bình luận` : ""} ${p.shareCount > 0 ? `• ${p.shareCount} chia sẻ` : ""}</span>
      </div>
      <div class="post-actions">
        <button class="post-action-btn ${liked ? "liked" : ""} ${guestCls}" data-like-post="${esc(p.id)}">
          <span class="material-symbols-rounded" style="font-size:18px;">thumb_up</span> ${liked ? "Đã thích" : "Thích"}
        </button>
        <button class="post-action-btn ${guestCls}" data-comment-post="${esc(p.id)}">
          <span class="material-symbols-rounded" style="font-size:18px;">chat_bubble</span> Bình luận
        </button>
        <button class="post-action-btn ${guestCls}" data-share-post="${esc(p.id)}">
          <span class="material-symbols-rounded" style="font-size:18px;">share</span> Chia sẻ
        </button>
      </div>
    </article>`;
}

// ============================================================================
// CHAT VIEW (GLOBAL + PRIVATE)
// ============================================================================

function buildChatHtml() {
  const me = liveSelf();
  const friends = state.users.filter((u) => (me.friendIds || []).includes(u.id));
  const partner = friends.find((f) => f.id === state.activePartnerId) || null;
  const msgs = state.chatSubTab === "global" ? state.globalMessages : state.privateMessages;

  return `
    <div class="card">
      <div class="chips-row" style="border-bottom:1px solid var(--border);">
        <button class="chip ${state.chatSubTab === "global" ? "active" : ""}" id="chat-tab-global">🌐 Chat Chung</button>
        <button class="chip ${state.chatSubTab === "private" ? "active" : ""}" id="chat-tab-private">💬 Chat Riêng (${friends.length})</button>
      </div>
      ${state.chatSubTab === "private" ? `
        <div class="chips-row" style="border-bottom:1px solid var(--border);background:var(--surface-alt);">
          ${friends.length === 0
            ? `<span style="font-size:12.5px;color:var(--text-muted);">Hãy kết bạn để bắt đầu nhắn tin riêng!</span>`
            : friends.map((f) => `
              <button class="chip ${state.activePartnerId === f.id ? "active" : ""}" data-select-partner="${esc(f.id)}">
                ${esc(f.displayName)}
              </button>`).join("")}
        </div>` : ""}
      <div class="chat-box">
        <div class="chat-messages" id="chat-scroll-box">
          ${state.chatSubTab === "private" && !partner
            ? `<div style="margin:auto;color:var(--text-muted);">Chọn một người bạn phía trên để nhắn tin riêng.</div>`
            : msgs.map((m) => {
                const mine = m.senderId === me.id;
                return `
                  <div class="msg-row ${mine ? "mine" : ""}">
                    ${!mine ? `<div data-open-profile="${esc(m.senderId)}" style="cursor:pointer;">${avatarHtml(m.senderAvatar || "😀", 30)}</div>` : ""}
                    <div class="msg-bubble">
                      ${!mine ? `<div class="msg-sender">${esc(m.senderName)}</div>` : ""}
                      ${m.content ? `<div>${esc(m.content)}</div>` : ""}
                      ${m.imageUrl ? `<img src="${esc(m.imageUrl)}" style="max-width:220px;border-radius:10px;margin-top:6px;display:block;cursor:zoom-in;" data-zoom-img="${esc(m.imageUrl)}" />` : ""}
                      <div class="msg-time">${formatTime(m.timestamp)}</div>
                    </div>
                  </div>`;
              }).join("")}
        </div>
        ${state.chatSubTab === "global" || partner ? `
          <form class="chat-input-bar" id="chat-send-form">
            <label class="icon-btn" title="Gửi ảnh">
              <span class="material-symbols-rounded" style="color:var(--emerald);">image</span>
              <input type="file" id="chat-img-file" accept="image/*" hidden />
            </label>
            <input id="chat-text-input" class="input" placeholder="Nhập tin nhắn..." autocomplete="off" />
            <button type="submit" class="btn btn-primary btn-sm">Gửi</button>
          </form>` : ""}
      </div>
    </div>`;
}

// ============================================================================
// PAGES (FANPAGES) VIEW
// ============================================================================

function buildPagesHtml() {
  const me = liveSelf();
  const guestCls = isGuest() ? "guest-locked" : "";
  if (state.viewingPageId) {
    const page = state.fanpages.find((p) => p.id === state.viewingPageId);
    if (!page) { state.viewingPageId = null; return buildPagesHtml(); }
    const following = (page.followerIds || []).includes(me.id);
    const isOwner = page.creatorId === me.id || me.role === "ADMIN";
    return `
      <div class="card card-pad">
        <button class="btn btn-soft btn-sm" id="btn-back-pages">← Quay lại danh sách Trang</button>
        <div style="display:flex;align-items:center;gap:14px;margin-top:14px;">
          ${avatarHtml(page.avatarUrl || "🚩", 62)}
          <div style="flex:1;">
            <div style="font-size:19px;font-weight:800;">
              ${esc(page.name)} ${page.isVerified ? `<span class="material-symbols-rounded verified-icon">verified</span>` : ""}
            </div>
            <div style="font-size:12.5px;color:var(--text-muted);">${esc(page.category)} • ${(page.followerIds?.length || 0) + (page.boostedFollowers || 0)} người theo dõi</div>
            ${page.bio ? `<div style="margin-top:6px;font-size:13px;">${esc(page.bio)}</div>` : ""}
          </div>
          <button class="btn ${following ? "btn-soft" : "btn-primary"} btn-sm ${guestCls}" data-follow-page="${esc(page.id)}">
            ${following ? "Đang theo dõi" : "Theo dõi"}
          </button>
        </div>
        ${isOwner ? `
          <form id="page-post-form" style="margin-top:14px;display:flex;gap:8px;">
            <input id="page-post-text" class="input" placeholder="Đăng bài viết mới lên Trang..." required />
            <button class="btn btn-primary btn-sm" type="submit">Đăng</button>
          </form>` : ""}
      </div>
      ${state.fanpagePosts.length === 0
        ? `<div class="card card-pad" style="text-align:center;color:var(--text-muted);">Trang chưa có bài viết nào.</div>`
        : state.fanpagePosts.map((fp) => {
            const liked = (fp.likedBy || []).includes(me.id);
            return `
              <div class="card">
                <div class="post-header">
                  ${avatarHtml(page.avatarUrl || "🚩", 38)}
                  <div>
                    <div class="post-author">${esc(page.name)}</div>
                    <div class="post-meta">${formatTime(fp.timestamp)}</div>
                  </div>
                </div>
                <div class="post-content">${esc(fp.content || "")}</div>
                ${fp.imageUrl ? `<img class="post-image" src="${esc(fp.imageUrl)}" />` : ""}
                <div class="post-actions">
                  <button class="post-action-btn ${liked ? "liked" : ""} ${guestCls}" data-like-pagepost="${esc(fp.id)}">
                    👍 ${liked ? "Đã thích" : "Thích"} (${(fp.likedBy?.length || 0) + (fp.boostedLikes || 0)})
                  </button>
                  <button class="post-action-btn ${guestCls}" data-guest-only-action="1">💬 Bình luận</button>
                  <button class="post-action-btn ${guestCls}" data-guest-only-action="1">↗ Chia sẻ</button>
                </div>
              </div>`;
          }).join("")}`;
  }

  return `
    <div class="card card-pad" style="display:flex;align-items:center;justify-content:space-between;">
      <div>
        <div style="font-size:18px;font-weight:800;">Trang</div>
        <div style="font-size:12px;color:var(--text-muted);">Khám phá và theo dõi các Trang cộng đồng</div>
      </div>
      <button class="btn btn-primary btn-sm ${guestCls}" id="btn-create-page">+ Tạo Trang</button>
    </div>
    ${state.fanpages.length === 0
      ? `<div class="card card-pad" style="text-align:center;color:var(--text-muted);">Chưa có Trang nào.</div>`
      : state.fanpages.map((p) => {
          const following = (p.followerIds || []).includes(me.id);
          return `
            <div class="card card-pad" style="display:flex;align-items:center;gap:12px;">
              <div style="cursor:pointer;" data-open-page="${esc(p.id)}">${avatarHtml(p.avatarUrl || "🚩", 50)}</div>
              <div style="flex:1;cursor:pointer;" data-open-page="${esc(p.id)}">
                <div style="font-weight:700;font-size:15px;">
                  ${esc(p.name)} ${p.isVerified ? `<span class="material-symbols-rounded verified-icon">verified</span>` : ""}
                </div>
                <div style="font-size:12px;color:var(--text-muted);">${esc(p.category)} • ${(p.followerIds?.length || 0) + (p.boostedFollowers || 0)} người theo dõi</div>
              </div>
              <button class="btn ${following ? "btn-soft" : "btn-primary"} btn-sm ${guestCls}" data-follow-page="${esc(p.id)}">
                ${following ? "Đang theo dõi" : "Theo dõi"}
              </button>
            </div>`;
        }).join("")}`;
}

// ============================================================================
// NOTIFICATIONS VIEW
// ============================================================================

function buildNotificationsHtml() {
  const me = liveSelf();
  const pendingReqs = state.friendRequests.filter((r) => r.toUserId === me.id && r.status === "PENDING");
  return `
    ${pendingReqs.length > 0 ? `
      <div class="card card-pad">
        <div style="font-weight:800;margin-bottom:10px;">Lời mời kết bạn (${pendingReqs.length})</div>
        ${pendingReqs.map((r) => `
          <div style="display:flex;align-items:center;gap:10px;padding:8px 0;border-bottom:1px solid var(--border);">
            ${avatarHtml(r.fromUserAvatar, 42)}
            <div style="flex:1;">
              <div style="font-weight:700;">${esc(r.fromUserName)}</div>
              <div style="font-size:11.5px;color:var(--text-muted);">${formatTime(r.timestamp)}</div>
            </div>
            <button class="btn btn-primary btn-sm" data-accept-req="${esc(r.id)}">Chấp nhận</button>
            <button class="btn btn-soft btn-sm" data-decline-req="${esc(r.id)}">Xóa</button>
          </div>`).join("")}
      </div>` : ""}

    <div class="card card-pad">
      <div style="font-weight:800;margin-bottom:10px;">Thông báo hoạt động</div>
      ${state.notifications.length === 0
        ? `<div style="color:var(--text-muted);text-align:center;padding:24px;">Chưa có thông báo nào.</div>`
        : state.notifications.map((n) => `
          <div class="menu-item" style="background:${n.isRead ? "transparent" : "rgba(24,119,242,0.08)"};margin-bottom:4px;" data-read-notif="${esc(n.id)}" data-open-profile="${esc(n.actorId)}">
            ${avatarHtml(n.actorAvatar, 38)}
            <div style="flex:1;">
              <div><strong>${esc(n.actorName)}</strong> ${esc(n.previewText)}</div>
              <div style="font-size:11px;color:var(--text-muted);">${formatTime(n.timestamp)}</div>
            </div>
          </div>`).join("")}
    </div>`;
}

// ============================================================================
// PROFILE VIEW
// ============================================================================

function buildProfileHtml(targetId) {
  const me = liveSelf();
  const u = state.users.find((x) => x.id === targetId) || (targetId === me.id ? me : null);
  if (!u) return `<div class="card card-pad">Không tìm thấy người dùng này.</div>`;

  const isSelf = u.id === me.id;
  const guestCls = isGuest() ? "guest-locked" : "";
  const meta = state.userMeta[u.id] || {};
  const isFriend = (me.friendIds || []).includes(u.id);
  const isFollowing = (u.followerIds || []).includes(me.id);
  const isLockedForViewer = meta.isProfileLocked && !isSelf && !isFriend && me.role !== "ADMIN";
  const userPosts = state.posts.filter((p) => p.authorId === u.id);

  return `
    ${state.viewingProfileId ? `<div style="margin-bottom:8px;"><button class="btn btn-soft btn-sm" id="btn-profile-back">← Quay lại</button></div>` : ""}
    <div class="card">
      <div class="profile-cover">
        ${u.coverUrl ? `<img src="${esc(u.coverUrl)}" />` : ""}
      </div>
      <div class="profile-avatar-wrap">
        ${isSelf ? `<div class="thought-pill ${guestCls}" id="btn-edit-intro-pill">${esc(u.thoughtNote || "Chia sẻ suy nghĩ...")}</div>` : (u.thoughtNote ? `<div class="thought-pill">${esc(u.thoughtNote)}</div>` : "")}
        <div style="border:4px solid var(--surface);border-radius:50%;">${avatarHtml(u.avatarUrl, 106)}</div>
        <h2 style="margin-top:8px;font-size:21px;font-weight:800;">${esc(u.displayName)}${verifiedHtml(u.id)}</h2>
        <div style="font-size:12.5px;color:var(--text-muted);">@${esc(u.username)} • ${u.friendIds.length} bạn bè • ${u.followerIds.length + u.boostedFollowers} người theo dõi</div>
        ${meta.isProfessionalMode ? `<div style="margin-top:5px;font-size:12px;font-weight:700;color:var(--indigo);">💼 Trang cá nhân · ${esc(meta.professionalCategory || "Người sáng tạo nội dung số")}</div>` : ""}
        ${u.bio ? `<p style="margin-top:8px;text-align:center;max-width:420px;">${esc(u.bio)}</p>` : ""}

        <div style="display:flex;gap:8px;margin-top:14px;width:100%;max-width:440px;flex-wrap:wrap;justify-content:center;">
          ${isSelf ? `
            <button class="btn btn-primary btn-sm ${guestCls}" id="btn-edit-intro">Sửa giới thiệu</button>
            <button class="btn btn-soft btn-sm ${guestCls}" id="btn-profile-goto-settings">Chỉnh sửa hồ sơ</button>
            <button class="btn btn-soft btn-sm ${guestCls}" id="btn-profile-modes">⋯ Bảo vệ & Chuyên nghiệp</button>
          ` : `
            <button class="btn ${isFollowing ? "btn-soft" : "btn-indigo"} btn-sm ${guestCls}" data-follow-user="${esc(u.id)}">
              ${isFollowing ? "✓ Đang theo dõi" : "+ Theo dõi"}
            </button>
            ${isFriend
              ? `<button class="btn btn-emerald btn-sm" data-msg-user="${esc(u.id)}">💬 Nhắn tin</button>`
              : `<button class="btn btn-primary btn-sm" data-add-friend="${esc(u.id)}">+ Kết bạn</button>`}
          `}
        </div>
      </div>
    </div>

    ${isLockedForViewer ? `
      <div class="card card-pad" style="text-align:center;padding:32px;">
        <div style="font-size:36px;">🛡️</div>
        <div style="font-weight:800;margin-top:6px;">${esc(u.displayName)} đã khóa bảo vệ trang cá nhân</div>
        <div style="font-size:12.5px;color:var(--text-muted);margin-top:4px;">Chỉ bạn bè mới có thể xem bài viết và thông tin chi tiết.</div>
      </div>` : `
      <div class="card card-pad">
        <div style="font-weight:800;margin-bottom:8px;">Giới thiệu</div>
        <div style="display:flex;flex-direction:column;gap:6px;font-size:13.5px;">
          ${u.currentCity ? `<div>📍 Sống tại <strong>${esc(u.currentCity)}</strong></div>` : ""}
          ${u.hometown ? `<div>🏠 Đến từ <strong>${esc(u.hometown)}</strong></div>` : ""}
          ${u.education ? `<div>🎓 Học tại <strong>${esc(u.education)}</strong></div>` : ""}
          ${u.relationshipStatus ? `<div>❤️ ${esc(u.relationshipStatus)}</div>` : ""}
          ${u.birthday ? `<div>🎂 Sinh nhật: ${esc(u.birthday)}</div>` : ""}
          <div>👤 Giới tính: ${esc(u.gender)}</div>
          ${(u.socialLinks || []).map((l) => `<div>🔗 <a href="${esc(l.startsWith("http") ? l : "https://" + l)}" target="_blank" rel="noopener" style="color:var(--primary);">${esc(l)}</a></div>`).join("")}
        </div>
      </div>
      ${userPosts.map((p) => buildPostCardHtml(p)).join("")}`}
  `;
}

// ============================================================================
// SETTINGS VIEW
// ============================================================================

function buildSettingsHtml() {
  const me = liveSelf();
  const guest = isGuest();
  return `
    <div class="card card-pad" style="position:relative;">
      <div class="${guest ? "guest-locked" : ""}">
        <div style="display:flex;align-items:center;justify-content:space-between;margin-bottom:12px;">
          <strong style="font-size:16px;">Chỉnh sửa Profile cá nhân</strong>
          ${guest ? `<span class="material-symbols-rounded" style="color:var(--text-muted);">lock</span>` : ""}
        </div>
        <form id="settings-profile-form">
          <div style="display:flex;align-items:center;gap:12px;margin-bottom:12px;">
            ${avatarHtml(me.avatarUrl, 56)}
            <label class="btn btn-soft btn-sm">
              📷 Tải ảnh đại diện
              <input type="file" id="settings-avatar-file" accept="image/*" hidden ${guest ? "disabled" : ""} />
            </label>
          </div>
          <div style="display:flex;gap:8px;margin-bottom:12px;flex-wrap:wrap;">
            ${QUICK_EMOJIS.map((em) => `<button type="button" class="icon-btn" data-pick-emoji="${em}">${em}</button>`).join("")}
          </div>
          <div class="form-group">
            <label class="form-label">Tên hiển thị</label>
            <input id="set-name" class="input" value="${esc(me.displayName)}" ${guest ? "readonly" : ""} />
          </div>
          <div class="form-group">
            <label class="form-label">Tiểu sử</label>
            <textarea id="set-bio" class="textarea" ${guest ? "readonly" : ""}>${esc(me.bio)}</textarea>
          </div>
          <div class="form-group">
            <label class="form-label">Giới tính</label>
            <select id="set-gender" class="select" ${guest ? "disabled" : ""}>
              ${["Nam", "Nữ", "Khác", "Chưa cập nhật"].map((g) => `<option value="${g}" ${me.gender === g ? "selected" : ""}>${g}</option>`).join("")}
            </select>
          </div>
          <div class="form-group">
            <label class="form-label">Ngày sinh nhật</label>
            <input id="set-birthday" class="input" value="${esc(me.birthday)}" placeholder="vd: 15/08/2004" ${guest ? "readonly" : ""} />
          </div>
          <div class="form-group">
            <label class="form-label">Liên kết mạng xã hội (mỗi dòng 1 link)</label>
            <textarea id="set-links" class="textarea" ${guest ? "readonly" : ""}>${esc((me.socialLinks || []).join("\n"))}</textarea>
          </div>
          <button type="submit" class="btn btn-indigo btn-full">Lưu thay đổi Profile</button>
        </form>
      </div>
      ${guest ? `<div id="settings-guest-overlay" style="position:absolute;inset:0;cursor:pointer;z-index:5;"></div>` : ""}
    </div>

    ${!guest ? `
      <div class="card card-pad">
        <strong style="font-size:16px;display:block;margin-bottom:12px;">Đổi mật khẩu</strong>
        <form id="settings-pass-form">
          <div class="form-group"><input id="old-pass" type="password" class="input" placeholder="Mật khẩu hiện tại" required /></div>
          <div class="form-group"><input id="new-pass" type="password" class="input" placeholder="Mật khẩu mới (tối thiểu 6 ký tự)" required /></div>
          <button type="submit" class="btn btn-emerald btn-full">Cập nhật mật khẩu</button>
        </form>
      </div>` : ""}

    <div class="card card-pad">
      <button id="btn-settings-logout" class="btn btn-danger btn-full">Đăng xuất tài khoản</button>
    </div>`;
}

// ============================================================================
// ADMIN VIEW
// ============================================================================

function buildAdminHtml() {
  const me = liveSelf();
  const isFullAdmin = me.role === "ADMIN";
  return `
    <div class="card card-pad">
      <div style="font-size:18px;font-weight:800;margin-bottom:10px;">🛡️ Bảng điều khiển Quản trị</div>
      <div style="display:grid;grid-template-columns:repeat(3,1fr);gap:8px;margin-bottom:14px;">
        <div style="background:var(--surface-alt);padding:10px;border-radius:10px;text-align:center;">
          <div style="font-size:20px;font-weight:800;color:var(--primary);">${state.users.length}</div>
          <div style="font-size:11.5px;color:var(--text-muted);">Thành viên</div>
        </div>
        <div style="background:var(--surface-alt);padding:10px;border-radius:10px;text-align:center;">
          <div style="font-size:20px;font-weight:800;color:var(--emerald);">${state.posts.length}</div>
          <div style="font-size:11.5px;color:var(--text-muted);">Bài viết</div>
        </div>
        <div style="background:var(--surface-alt);padding:10px;border-radius:10px;text-align:center;">
          <div style="font-size:20px;font-weight:800;color:var(--amber);">${state.users.filter((u) => u.role === "GUEST").length}</div>
          <div style="font-size:11.5px;color:var(--text-muted);">Guest</div>
        </div>
      </div>

      ${isFullAdmin ? `
        <div style="display:flex;align-items:center;justify-content:space-between;padding:10px 0;border-top:1px solid var(--border);">
          <span>Cho phép đăng nhập Khách (Guest)</span>
          <button class="btn ${state.sysConfig.guestLoginEnabled ? "btn-emerald" : "btn-danger"} btn-sm" id="adm-toggle-guest">
            ${state.sysConfig.guestLoginEnabled ? "ĐANG BẬT" : "ĐANG TẮT"}
          </button>
        </div>
        <form id="adm-announce-form" style="display:flex;gap:8px;margin-top:8px;">
          <input id="adm-announce-input" class="input" placeholder="Thông báo toàn hệ thống..." value="${esc(state.sysConfig.announcement)}" />
          <button class="btn btn-primary btn-sm" type="submit">Lưu</button>
        </form>
        <form id="adm-voucher-form" style="margin-top:14px;padding-top:12px;border-top:1px solid var(--border);display:grid;grid-template-columns:1fr 1fr;gap:8px;">
          <input id="adm-v-code" class="input" placeholder="Mã Voucher (vd: NAM50K)" required />
          <input id="adm-v-val" type="number" class="input" placeholder="Số tiền cộng (đ)" required />
          <button class="btn btn-indigo btn-sm" style="grid-column:span 2;" type="submit">+ Tạo Voucher cộng tiền</button>
        </form>` : ""}
    </div>

    <div class="card card-pad">
      <div style="font-weight:800;margin-bottom:10px;">Danh sách người dùng</div>
      ${state.users.map((u) => `
        <div style="display:flex;align-items:center;gap:10px;padding:8px 0;border-bottom:1px solid var(--border);">
          ${avatarHtml(u.avatarUrl, 36)}
          <div style="flex:1;min-width:0;">
            <div style="font-weight:700;font-size:13.5px;">${esc(u.displayName)}${verifiedHtml(u.id)} <span style="font-size:11px;color:var(--text-muted);">(${u.role})</span></div>
            <div style="font-size:11.5px;color:var(--text-muted);">@${esc(u.username)} ${u.isBanned ? "• 🚫 Đã khóa" : ""}</div>
          </div>
          ${isFullAdmin && u.id !== me.id ? `
            <button class="btn btn-soft btn-sm" data-adm-verify="${esc(u.id)}">${state.userMeta[u.id]?.isVerified ? "Gỡ Tick" : "Cấp Tick"}</button>
            <button class="btn ${u.isBanned ? "btn-emerald" : "btn-danger"} btn-sm" data-adm-ban="${esc(u.id)}">${u.isBanned ? "Mở" : "Khóa"}</button>
          ` : ""}
        </div>`).join("")}
    </div>`;
}

// ============================================================================
// MODALS (CREATE POST, COMMENTS, STORY, WALLET, VOUCHER, INTRO, PROFILE MODES)
// ============================================================================

function showCreatePostModal() {
  if (guardGuest()) return;
  let uploadedImg = "";
  openModal("Tạo bài viết mới", `
    <textarea id="cp-text" class="textarea" rows="4" placeholder="Bạn đang nghĩ gì?"></textarea>
    <div style="margin:10px 0;display:flex;align-items:center;gap:10px;">
      <label class="btn btn-soft btn-sm">📷 Thêm ảnh <input type="file" id="cp-file" accept="image/*" hidden /></label>
      <span id="cp-file-status" style="font-size:12px;color:var(--text-muted);"></span>
    </div>
    <button id="cp-submit" class="btn btn-primary btn-full">Đăng bài viết</button>
  `, () => {
    document.getElementById("cp-file").onchange = async (e) => {
      const f = e.target.files[0];
      if (!f) return;
      document.getElementById("cp-file-status").textContent = "Đang nén ảnh...";
      uploadedImg = await fb.compressImageFile(f, 900, 0.78);
      document.getElementById("cp-file-status").textContent = "✅ Đã đính kèm ảnh";
    };
    document.getElementById("cp-submit").onclick = async () => {
      const txt = document.getElementById("cp-text").value.trim();
      if (!txt && !uploadedImg) return toast("Nhập nội dung hoặc chọn ảnh!");
      try {
        await fb.createPost(liveSelf(), txt, uploadedImg);
        closeModal();
        toast("Đã đăng bài viết!");
      } catch (err) { toast(err.message); }
    };
  });
}

async function showCommentsModal(post) {
  if (guardGuest()) return;
  openModal(`Bình luận (${post.authorName})`, `<div id="cmt-list" style="margin-bottom:12px;">Đang tải...</div>
    <form id="cmt-form" style="display:flex;gap:8px;">
      <input id="cmt-input" class="input" placeholder="Viết bình luận..." required />
      <button class="btn btn-primary btn-sm" type="submit">Gửi</button>
    </form>`, async () => {
    const load = async () => {
      const list = await fb.fetchPostComments(post.id);
      document.getElementById("cmt-list").innerHTML = list.length === 0
        ? `<div style="color:var(--text-muted);font-size:13px;">Chưa có bình luận nào.</div>`
        : list.map((c) => `
          <div style="display:flex;gap:8px;margin-bottom:10px;">
            ${avatarHtml(c.authorAvatar, 30)}
            <div style="background:var(--surface-alt);padding:8px 12px;border-radius:12px;flex:1;">
              <div style="font-weight:700;font-size:12.5px;">${esc(c.authorName)}</div>
              <div style="font-size:13.5px;">${esc(c.content)}</div>
            </div>
          </div>`).join("");
    };
    await load();
    document.getElementById("cmt-form").onsubmit = async (e) => {
      e.preventDefault();
      const inp = document.getElementById("cmt-input");
      await fb.addPostComment(post, liveSelf(), inp.value);
      inp.value = "";
      await load();
    };
  });
}

function showCreateStoryModal() {
  if (guardGuest()) return;
  let imgData = "";
  openModal("Tạo Tin 24h (Story)", `
    <textarea id="st-text" class="textarea" placeholder="Viết nội dung tin 24h..."></textarea>
    <div style="margin:10px 0;"><label class="btn btn-soft btn-sm">📷 Chọn ảnh nền <input type="file" id="st-file" accept="image/*" hidden /></label> <span id="st-status" style="font-size:12px;color:var(--text-muted);"></span></div>
    <button id="st-submit" class="btn btn-primary btn-full">Đăng tin 24h</button>
  `, () => {
    document.getElementById("st-file").onchange = async (e) => {
      const f = e.target.files[0];
      if (!f) return;
      imgData = await fb.compressImageFile(f, 900, 0.78);
      document.getElementById("st-status").textContent = "✅ Đã chọn ảnh";
    };
    document.getElementById("st-submit").onclick = async () => {
      const txt = document.getElementById("st-text").value.trim();
      if (!txt && !imgData) return toast("Nhập nội dung hoặc chọn ảnh!");
      await fb.createStory(liveSelf(), txt, imgData);
      closeModal();
      toast("Đã đăng Tin 24h!");
    };
  });
}

function showWalletModal() {
  if (guardGuest()) return;
  const me = liveSelf();
  const isVerified = Boolean(state.userMeta[me.id]?.isVerified);
  openModal("Đơn hàng & Thanh toán", `
    <div style="background:linear-gradient(135deg,#1877f2,#4f46e5);color:#fff;padding:18px;border-radius:14px;margin-bottom:14px;">
      <div style="font-size:12px;opacity:0.85;">Số dư ví hiện tại</div>
      <div style="font-size:26px;font-weight:800;">${state.wallet.balance.toLocaleString("vi-VN")} đ</div>
      ${state.sysConfig.adminZaloPhone ? `<div style="font-size:12px;margin-top:6px;">Nạp tiền qua Zalo Admin: <strong>${esc(state.sysConfig.adminZaloPhone)}</strong></div>` : ""}
    </div>
    <div class="card card-pad" style="margin-bottom:12px;">
      <div style="font-weight:800;margin-bottom:4px;">Mua Tick xanh kích hoạt ngay</div>
      <div style="font-size:12.5px;color:var(--text-muted);margin-bottom:10px;">
        ${isVerified ? "Tài khoản của bạn đã có Tick xanh chính chủ." : "Giá: 50.000đ • Tự động cấp Tick xanh ngay sau khi thanh toán thành công."}
      </div>
      <button id="btn-buy-tick" class="btn btn-primary btn-full" ${isVerified ? "disabled" : ""}>
        ${isVerified ? "✓ Đã sở hữu Tick xanh" : "Mua Tick xanh ngay (50.000đ)"}
      </button>
    </div>
    <div style="font-weight:800;margin-bottom:8px;">Lịch sử giao dịch (${state.walletTx.length})</div>
    ${state.walletTx.slice(0, 15).map((t) => `
      <div style="display:flex;justify-content:space-between;padding:7px 0;border-bottom:1px solid var(--border);font-size:12.5px;">
        <div><div>${esc(t.description)}</div><div style="color:var(--text-muted);font-size:11px;">${formatTime(t.timestamp)}</div></div>
        <strong style="color:${t.amount >= 0 ? "var(--emerald)" : "var(--danger)"};">${t.amount >= 0 ? "+" : ""}${Number(t.amount).toLocaleString("vi-VN")}đ</strong>
      </div>`).join("") || `<div style="color:var(--text-muted);font-size:12.5px;">Chưa có giao dịch nào.</div>`}
  `, () => {
    const btn = document.getElementById("btn-buy-tick");
    if (btn && !isVerified) {
      btn.onclick = async () => {
        try {
          await fb.purchaseTickXanhInstant(me, 50000);
          toast("🎉 Đã cấp Tick xanh cho tài khoản của bạn!");
          closeModal();
        } catch (err) { toast(err.message); }
      };
    }
  });
}

function showVoucherModal() {
  if (guardGuest()) return;
  openModal("Nhập mã Voucher cộng tiền", `
    <div class="form-group">
      <label class="form-label">Mã Voucher</label>
      <input id="v-code-input" class="input" placeholder="Nhập mã Voucher..." style="text-transform:uppercase;" />
    </div>
    <button id="v-redeem-btn" class="btn btn-indigo btn-full">Áp dụng Voucher</button>
  `, () => {
    document.getElementById("v-redeem-btn").onclick = async () => {
      try {
        const amt = await fb.redeemCreditVoucher(liveSelf(), document.getElementById("v-code-input").value);
        toast(`🎉 Cộng thành công +${amt.toLocaleString("vi-VN")}đ vào ví!`);
        closeModal();
      } catch (err) { toast(err.message); }
    };
  });
}

function showCreatePageModal() {
  if (guardGuest()) return;
  openModal("Tạo Trang mới", `
    <div class="form-group"><label class="form-label">Tên Trang</label><input id="pg-name" class="input" placeholder="vd: Cộng đồng lập trình" /></div>
    <div class="form-group"><label class="form-label">Danh mục</label><input id="pg-cat" class="input" value="Cộng đồng" /></div>
    <div class="form-group"><label class="form-label">Giới thiệu Trang</label><textarea id="pg-bio" class="textarea"></textarea></div>
    <button id="pg-submit" class="btn btn-primary btn-full">Tạo Trang</button>
  `, () => {
    document.getElementById("pg-submit").onclick = async () => {
      const name = document.getElementById("pg-name").value.trim();
      if (name.length < 2) return toast("Tên Trang tối thiểu 2 ký tự");
      await fb.createFanpage(liveSelf(), name, document.getElementById("pg-cat").value, document.getElementById("pg-bio").value);
      closeModal();
      toast("Đã tạo Trang mới!");
    };
  });
}

function showEditIntroModal() {
  if (guardGuest()) return;
  const me = liveSelf();
  openModal("Chỉnh sửa giới thiệu & suy nghĩ", `
    <div class="form-group"><label class="form-label">Suy nghĩ ngắn (hiển thị trên Avatar)</label><input id="in-thought" class="input" value="${esc(me.thoughtNote)}" /></div>
    <div class="form-group"><label class="form-label">Sống tại</label><input id="in-city" class="input" value="${esc(me.currentCity)}" /></div>
    <div class="form-group"><label class="form-label">Đến từ</label><input id="in-home" class="input" value="${esc(me.hometown)}" /></div>
    <div class="form-group"><label class="form-label">Học vấn</label><input id="in-edu" class="input" value="${esc(me.education)}" /></div>
    <div class="form-group"><label class="form-label">Mối quan hệ</label><input id="in-rel" class="input" value="${esc(me.relationshipStatus)}" /></div>
    <button id="in-save" class="btn btn-primary btn-full">Lưu giới thiệu</button>
  `, () => {
    document.getElementById("in-save").onclick = async () => {
      await fb.updateProfile(me, {
        thoughtNote: document.getElementById("in-thought").value.trim(),
        currentCity: document.getElementById("in-city").value.trim(),
        hometown: document.getElementById("in-home").value.trim(),
        education: document.getElementById("in-edu").value.trim(),
        relationshipStatus: document.getElementById("in-rel").value.trim()
      });
      closeModal();
      toast("Đã cập nhật giới thiệu!");
    };
  });
}

function showProfileModesModal() {
  if (guardGuest()) return;
  const me = liveSelf();
  const meta = state.userMeta[me.id] || {};
  let locked = Boolean(meta.isProfileLocked);
  let pro = Boolean(meta.isProfessionalMode);

  const draw = () => {
    openModal("Cài đặt trang cá nhân", `
      <div style="display:flex;flex-direction:column;gap:12px;">
        <div class="card card-pad" style="margin:0;">
          <div style="display:flex;justify-content:space-between;align-items:center;">
            <div>
              <strong>🛡️ Khóa bảo vệ trang cá nhân</strong>
              <div style="font-size:12px;color:var(--text-muted);">Chỉ bạn bè xem được bài viết. Không dùng chung với Chế độ chuyên nghiệp.</div>
            </div>
            <button id="pm-lock-btn" class="btn ${locked ? "btn-primary" : "btn-soft"} btn-sm">${locked ? "ĐANG BẬT" : "TẮT"}</button>
          </div>
        </div>
        <div class="card card-pad" style="margin:0;">
          <div style="display:flex;justify-content:space-between;align-items:center;">
            <div>
              <strong>💼 Chế độ chuyên nghiệp</strong>
              <div style="font-size:12px;color:var(--text-muted);">Hiển thị danh mục nhà sáng tạo. Không dùng chung với Khóa bảo vệ.</div>
            </div>
            <button id="pm-pro-btn" class="btn ${pro ? "btn-indigo" : "btn-soft"} btn-sm">${pro ? "ĐANG BẬT" : "TẮT"}</button>
          </div>
        </div>
      </div>
    `, () => {
      document.getElementById("pm-lock-btn").onclick = async () => {
        if (!locked && pro) return toast("Hãy tắt Chế độ chuyên nghiệp trước khi bật Khóa bảo vệ!");
        locked = !locked;
        await fb.updateProfileModes(me.id, { isProfileLocked: locked, isProfessionalMode: pro });
        toast(locked ? "Đã bật Khóa bảo vệ trang cá nhân" : "Đã tắt Khóa bảo vệ");
        draw();
      };
      document.getElementById("pm-pro-btn").onclick = async () => {
        if (!pro && locked) return toast("Hãy tắt Khóa bảo vệ trước khi bật Chế độ chuyên nghiệp!");
        pro = !pro;
        await fb.updateProfileModes(me.id, { isProfileLocked: locked, isProfessionalMode: pro });
        toast(pro ? "Đã bật Chế độ chuyên nghiệp" : "Đã tắt Chế độ chuyên nghiệp");
        draw();
      };
    });
  };
  draw();
}

function showMobileMenuModal() {
  const me = liveSelf();
  const guestCls = isGuest() ? "guest-locked" : "";
  const isAdmin = me.role === "ADMIN" || me.role === "COLLABORATOR";
  openModal("Menu Chat Online", `
    <div class="menu-item ${guestCls}" id="mm-orders">💰 Đơn hàng & Thanh toán</div>
    <div class="menu-item ${guestCls}" id="mm-voucher">🎟️ Nhập Voucher</div>
    <div class="menu-item ${guestCls}" id="mm-groups">👥 Hội nhóm cộng đồng</div>
    <div class="menu-item" id="mm-settings">⚙️ Cài đặt & Hồ sơ</div>
    ${isAdmin ? `<div class="menu-item" id="mm-admin" style="color:var(--danger);">🛡️ Quản trị hệ thống</div>` : ""}
    <div class="menu-item" id="mm-logout" style="color:var(--danger);">🚪 Đăng xuất</div>
  `, () => {
    document.getElementById("mm-orders").onclick = () => { closeModal(); showWalletModal(); };
    document.getElementById("mm-voucher").onclick = () => { closeModal(); showVoucherModal(); };
    document.getElementById("mm-groups").onclick = () => { closeModal(); if (!guardGuest()) toast("Hội nhóm cộng đồng đang đồng bộ trên bản Android & Web!"); };
    document.getElementById("mm-settings").onclick = () => { closeModal(); state.viewingProfileId = null; state.tab = "settings"; render(); };
    const adm = document.getElementById("mm-admin");
    if (adm) adm.onclick = () => { closeModal(); state.viewingProfileId = null; state.tab = "admin"; render(); };
    document.getElementById("mm-logout").onclick = () => { closeModal(); performLogout(); };
  });
}

// ============================================================================
// EVENT WIRING
// ============================================================================

function wireGlobalEvents() {
  const me = liveSelf();
  document.querySelectorAll("[data-nav]").forEach((el) => {
    el.onclick = () => {
      state.viewingProfileId = null;
      state.viewingPageId = null;
      state.tab = el.dataset.nav;
      render();
    };
  });
  document.getElementById("brand-home").onclick = () => { state.viewingProfileId = null; state.tab = "feed"; render(); };
  document.getElementById("btn-theme-toggle").onclick = () => { state.darkMode = !state.darkMode; applyTheme(); render(); };
  document.getElementById("btn-top-create").onclick = showCreatePostModal;
  const mobBtn = document.getElementById("btn-mobile-menu");
  if (mobBtn) mobBtn.onclick = showMobileMenuModal;

  const byId = (id, fn) => { const el = document.getElementById(id); if (el) el.onclick = fn; };
  byId("menu-orders", showWalletModal);
  byId("menu-voucher", showVoucherModal);
  byId("menu-groups", () => { if (!guardGuest()) toast("Hội nhóm cộng đồng đang hoạt động cùng dữ liệu Cloud!"); });
  byId("menu-logout", performLogout);

  // Feed
  byId("btn-open-create-post", showCreatePostModal);
  byId("btn-open-create-post-img", showCreatePostModal);
  byId("btn-create-story", showCreateStoryModal);

  const feedSearch = document.getElementById("feed-search");
  if (feedSearch) {
    feedSearch.oninput = (e) => { state.searchQuery = e.target.value; render(); document.getElementById("feed-search")?.focus(); };
  }
  document.querySelectorAll("[data-feed-mode]").forEach((el) => {
    el.onclick = () => { state.feedMode = Number(el.dataset.feedMode); render(); };
  });
  document.querySelectorAll("[data-view-story]").forEach((el) => {
    el.onclick = () => {
      const s = state.stories.find((x) => x.id === el.dataset.viewStory);
      if (!s) return;
      openModal(`Tin 24h • ${s.authorName}`, `
        ${s.imageUrl ? `<img src="${esc(s.imageUrl)}" style="width:100%;border-radius:12px;margin-bottom:10px;" />` : ""}
        <div style="font-size:15px;white-space:pre-wrap;">${esc(s.textContent || "")}</div>
        <div style="font-size:11.5px;color:var(--text-muted);margin-top:8px;">${formatTime(s.createdAt)}</div>
      `);
    };
  });

  // Post interactions
  document.querySelectorAll("[data-like-post]").forEach((el) => {
    el.onclick = async () => {
      if (guardGuest()) return;
      const p = state.posts.find((x) => x.id === el.dataset.likePost);
      if (p) await fb.toggleLikePost(p, me).catch((err) => toast(err.message));
    };
  });
  document.querySelectorAll("[data-comment-post]").forEach((el) => {
    el.onclick = () => {
      const p = state.posts.find((x) => x.id === el.dataset.commentPost);
      if (p) showCommentsModal(p);
    };
  });
  document.querySelectorAll("[data-share-post]").forEach((el) => {
    el.onclick = async () => {
      if (guardGuest()) return;
      const p = state.posts.find((x) => x.id === el.dataset.sharePost);
      if (p) { await fb.sharePost(p, me); toast("Đã chia sẻ bài viết lên bảng tin!"); }
    };
  });
  document.querySelectorAll("[data-delete-post]").forEach((el) => {
    el.onclick = async () => {
      if (confirm("Xóa bài viết này?")) {
        await fb.deletePost(el.dataset.deletePost);
        toast("Đã xóa bài viết");
      }
    };
  });
  document.querySelectorAll("[data-zoom-img]").forEach((el) => {
    el.onclick = () => openModal("Xem hình ảnh", `<img src="${esc(el.dataset.zoomImg)}" style="width:100%;border-radius:10px;" />`);
  });

  // Profile navigation & actions
  document.querySelectorAll("[data-open-profile]").forEach((el) => {
    el.onclick = () => { state.viewingProfileId = el.dataset.openProfile; render(); };
  });
  byId("btn-profile-back", () => { state.viewingProfileId = null; render(); });
  byId("btn-edit-intro", showEditIntroModal);
  byId("btn-edit-intro-pill", showEditIntroModal);
  byId("btn-profile-goto-settings", () => { if (!guardGuest()) { state.viewingProfileId = null; state.tab = "settings"; render(); } });
  byId("btn-profile-modes", showProfileModesModal);

  document.querySelectorAll("[data-follow-user]").forEach((el) => {
    el.onclick = async () => {
      if (guardGuest()) return;
      const target = state.users.find((x) => x.id === el.dataset.followUser);
      if (!target) return;
      const nowFollowing = await fb.toggleFollowUser(me, target);
      toast(nowFollowing ? `Đã theo dõi ${target.displayName}` : `Đã bỏ theo dõi ${target.displayName}`);
    };
  });
  document.querySelectorAll("[data-add-friend]").forEach((el) => {
    el.onclick = async () => {
      await fb.sendFriendRequest(me, el.dataset.addFriend);
      toast("Đã gửi lời mời kết bạn!");
    };
  });
  document.querySelectorAll("[data-msg-user]").forEach((el) => {
    el.onclick = () => {
      state.viewingProfileId = null;
      state.tab = "chat";
      state.chatSubTab = "private";
      selectPrivatePartner(el.dataset.msgUser);
    };
  });

  // Chat
  byId("chat-tab-global", () => { state.chatSubTab = "global"; render(); });
  byId("chat-tab-private", () => { state.chatSubTab = "private"; render(); });
  document.querySelectorAll("[data-select-partner]").forEach((el) => {
    el.onclick = () => selectPrivatePartner(el.dataset.selectPartner);
  });
  const chatScroll = document.getElementById("chat-scroll-box");
  if (chatScroll) chatScroll.scrollTop = chatScroll.scrollHeight;
  const chatForm = document.getElementById("chat-send-form");
  if (chatForm) {
    chatForm.onsubmit = async (e) => {
      e.preventDefault();
      const inp = document.getElementById("chat-text-input");
      const text = inp.value.trim();
      if (!text) return;
      inp.value = "";
      try {
        if (state.chatSubTab === "global") await fb.sendGlobalMessage(me, text);
        else {
          const partner = state.users.find((u) => u.id === state.activePartnerId);
          if (partner) await fb.sendPrivateMessage(me, partner, text);
        }
      } catch (err) { toast(err.message); }
    };
    const imgInp = document.getElementById("chat-img-file");
    if (imgInp) {
      imgInp.onchange = async (e) => {
        const f = e.target.files[0];
        if (!f) return;
        const b64 = await fb.compressImageFile(f, 800, 0.76);
        if (state.chatSubTab === "global") await fb.sendGlobalMessage(me, "", b64);
        else {
          const partner = state.users.find((u) => u.id === state.activePartnerId);
          if (partner) await fb.sendPrivateMessage(me, partner, "", b64);
        }
      };
    }
  }

  // Pages
  byId("btn-create-page", showCreatePageModal);
  byId("btn-back-pages", () => { state.viewingPageId = null; render(); });
  document.querySelectorAll("[data-open-page]").forEach((el) => {
    el.onclick = () => {
      state.viewingPageId = el.dataset.openPage;
      if (state.pagePostsUnsub) { try { state.pagePostsUnsub(); } catch {} }
      state.pagePostsUnsub = fb.subscribeFanpagePosts(state.viewingPageId, (posts) => {
        state.fanpagePosts = posts;
        if (state.tab === "pages") render();
      });
      render();
    };
  });
  document.querySelectorAll("[data-follow-page]").forEach((el) => {
    el.onclick = async () => {
      if (guardGuest()) return;
      const p = state.fanpages.find((x) => x.id === el.dataset.followPage);
      if (p) {
        const nowF = await fb.toggleFollowPage(p, me);
        toast(nowF ? `Đã theo dõi ${p.name}` : `Đã bỏ theo dõi ${p.name}`);
      }
    };
  });
  document.querySelectorAll("[data-like-pagepost]").forEach((el) => {
    el.onclick = async () => {
      if (guardGuest()) return;
      const fp = state.fanpagePosts.find((x) => x.id === el.dataset.likePagepost);
      if (fp) await fb.toggleLikeFanpagePost(fp, me);
    };
  });
  document.querySelectorAll("[data-guest-only-action]").forEach((el) => {
    el.onclick = () => { if (!guardGuest()) toast("Tính năng đang đồng bộ!"); };
  });
  const ppForm = document.getElementById("page-post-form");
  if (ppForm) {
    ppForm.onsubmit = async (e) => {
      e.preventDefault();
      const page = state.fanpages.find((x) => x.id === state.viewingPageId);
      const txt = document.getElementById("page-post-text").value.trim();
      if (page && txt) {
        await fb.createFanpagePost(page, me, txt);
        toast("Đã đăng bài lên Trang!");
      }
    };
  }

  // Notifications
  document.querySelectorAll("[data-accept-req]").forEach((el) => {
    el.onclick = async () => {
      const r = state.friendRequests.find((x) => x.id === el.dataset.acceptReq);
      if (r) { await fb.acceptFriendRequest(r, me); toast("Hai bạn đã trở thành bạn bè!"); }
    };
  });
  document.querySelectorAll("[data-decline-req]").forEach((el) => {
    el.onclick = async () => { await fb.declineFriendRequest(el.dataset.declineReq); toast("Đã xóa lời mời"); };
  });
  document.querySelectorAll("[data-read-notif]").forEach((el) => {
    el.addEventListener("click", () => fb.markNotificationRead(me.id, el.dataset.readNotif));
  });

  // Settings
  byId("settings-guest-overlay", () => toast(GUEST_MSG));
  byId("btn-settings-logout", performLogout);
  document.querySelectorAll("[data-pick-emoji]").forEach((el) => {
    el.onclick = async () => {
      if (guardGuest()) return;
      await fb.updateProfile(me, { avatarUrl: el.dataset.pickEmoji });
      toast("Đã đổi ảnh đại diện!");
    };
  });
  const avFile = document.getElementById("settings-avatar-file");
  if (avFile) {
    avFile.onchange = async (e) => {
      if (guardGuest()) return;
      const f = e.target.files[0];
      if (!f) return;
      const b64 = await fb.compressImageFile(f, 320, 0.8);
      await fb.updateProfile(me, { avatarUrl: b64 });
      toast("Đã cập nhật ảnh đại diện!");
    };
  }
  const spForm = document.getElementById("settings-profile-form");
  if (spForm) {
    spForm.onsubmit = async (e) => {
      e.preventDefault();
      if (guardGuest()) return;
      const links = document.getElementById("set-links").value.split("\n").map((s) => s.trim()).filter(Boolean);
      await fb.updateProfile(me, {
        displayName: document.getElementById("set-name").value.trim(),
        bio: document.getElementById("set-bio").value.trim(),
        gender: document.getElementById("set-gender").value,
        birthday: document.getElementById("set-birthday").value.trim(),
        socialLinks: links
      });
      toast("Đã lưu Profile lên Cloud!");
    };
  }
  const passForm = document.getElementById("settings-pass-form");
  if (passForm) {
    passForm.onsubmit = async (e) => {
      e.preventDefault();
      try {
        await fb.changePassword(me.id, document.getElementById("old-pass").value, document.getElementById("new-pass").value);
        toast("Đổi mật khẩu thành công!");
        passForm.reset();
      } catch (err) { toast(err.message); }
    };
  }

  // Admin
  byId("adm-toggle-guest", async () => {
    await fb.adminUpdateSystemConfig({ guestLoginEnabled: !state.sysConfig.guestLoginEnabled });
    toast("Đã cập nhật chế độ đăng nhập Khách!");
  });
  const annForm = document.getElementById("adm-announce-form");
  if (annForm) {
    annForm.onsubmit = async (e) => {
      e.preventDefault();
      await fb.adminUpdateSystemConfig({ announcement: document.getElementById("adm-announce-input").value.trim() });
      toast("Đã cập nhật thông báo hệ thống!");
    };
  }
  const vForm = document.getElementById("adm-voucher-form");
  if (vForm) {
    vForm.onsubmit = async (e) => {
      e.preventDefault();
      await fb.adminCreateVoucher({
        code: document.getElementById("adm-v-code").value,
        type: "CREDIT_WALLET",
        value: document.getElementById("adm-v-val").value,
        maxUses: 100
      });
      toast("Đã tạo Voucher mới!");
      vForm.reset();
    };
  }
  document.querySelectorAll("[data-adm-verify]").forEach((el) => {
    el.onclick = async () => {
      const uid = el.dataset.admVerify;
      await fb.adminToggleVerified(uid, !state.userMeta[uid]?.isVerified);
      toast("Đã cập nhật Tick xanh!");
    };
  });
  document.querySelectorAll("[data-adm-ban]").forEach((el) => {
    el.onclick = async () => {
      const u = state.users.find((x) => x.id === el.dataset.admBan);
      if (u) { await fb.adminUpdateUser(u.id, { isBanned: !u.isBanned }); toast("Đã cập nhật trạng thái tài khoản!"); }
    };
  });
}

function selectPrivatePartner(partnerId) {
  state.activePartnerId = partnerId;
  if (state.privateUnsub) { try { state.privateUnsub(); } catch {} }
  const roomId = fb.buildPrivateRoomId(liveSelf().id, partnerId);
  state.privateUnsub = fb.subscribePrivateChat(roomId, (msgs) => {
    state.privateMessages = msgs;
    if (state.tab === "chat" && state.chatSubTab === "private") render();
  });
  render();
}

// ============================================================================
// BOOT
// ============================================================================

function bootAfterFirebase() {
  const saved = fb.getSavedSession();
  if (saved && saved.id) {
    state.user = saved;
    startSubscriptions();
  }
  render();
}

applyTheme();
if (fb.initFirebase()) {
  bootAfterFirebase();
} else {
  render();
}
