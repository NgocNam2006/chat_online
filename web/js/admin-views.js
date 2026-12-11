import * as fb from "./firebase-service.js?v=7.3.13";

function vnd(n) {
  return Number(n || 0).toLocaleString("vi-VN") + "đ";
}

function fmtFullTime(ts) {
  if (!ts) return "";
  const d = new Date(ts);
  const pad = (x) => String(x).padStart(2, "0");
  return `${pad(d.getHours())}:${pad(d.getMinutes())} ${pad(d.getDate())}/${pad(d.getMonth() + 1)}/${d.getFullYear()}`;
}

// ============================================================================
// 1. ADMIN CONTROL PANEL (5 TABS — EXACT SCREENSHOTS 1, 3, 6, 10, 11)
// ============================================================================

export function buildAdminPanelHtml(state, helpers) {
  const { esc, avatarHtml, verifiedHtml, formatTime, liveSelf } = helpers;
  const me = liveSelf();
  const isFullAdmin = me.role === "ADMIN";
  const tab = state.adminTab; // 0: Hệ thống, 1: Buff, 2: Báo cáo, 3: Tick xanh, 4: Voucher

  const tabsHtml = `
    <div class="chips-row">
      <button class="chip ${tab === 0 ? "active" : ""}" data-adm-tab="0"><span class="material-symbols-rounded" style="font-size:16px;color:#38bdf8;">admin_panel_settings</span> Hệ thống</button>
      <button class="chip ${tab === 1 ? "active" : ""}" data-adm-tab="1"><span class="material-symbols-rounded" style="font-size:16px;color:#60a5fa;">rocket_launch</span> Buff</button>
      <button class="chip ${tab === 2 ? "active" : ""}" data-adm-tab="2"><span class="material-symbols-rounded" style="font-size:16px;color:#93c5fd;">flag</span> Báo cáo</button>
      <button class="chip ${tab === 3 ? "active" : ""}" data-adm-tab="3"><span class="material-symbols-rounded" style="font-size:16px;color:#1877f2;">verified</span> Tick xanh</button>
      <button class="chip ${tab === 4 ? "active" : ""}" data-adm-tab="4"><span class="material-symbols-rounded" style="font-size:16px;color:#a855f7;">confirmation_number</span> Voucher</button>
    </div>`;

  if (tab === 0) return tabsHtml + buildAdminSystemTab(state, helpers, isFullAdmin);
  if (tab === 1) return tabsHtml + buildAdminBuffTab(state, helpers);
  if (tab === 2) return tabsHtml + buildAdminReportsTab(state, helpers);
  if (tab === 3) return tabsHtml + buildAdminVerifyTab(state, helpers);
  return tabsHtml + buildAdminVoucherTab(state, helpers);
}

function buildAdminSystemTab(state, helpers, isFullAdmin) {
  const { esc, avatarHtml, verifiedHtml, formatTime, liveSelf } = helpers;
  const me = liveSelf();
  const users = state.users;
  const badDebtCount = users.filter((u) => state.allWallets[u.id]?.isOverdueBadDebt).length;
  const q = (state.adminUserSearch || "").trim().toLowerCase();
  const filtered = users.filter((u) => {
    if (state.adminBadDebtOnly && !state.allWallets[u.id]?.isOverdueBadDebt) return false;
    if (q && !u.displayName.toLowerCase().includes(q) && !u.username.toLowerCase().includes(q)) return false;
    return true;
  });

  return `
    <div class="stat-grid-5">
      <div class="stat-box"><div class="stat-val" style="color:#60a5fa;">${users.length}</div><div class="stat-lbl">Tổng TK</div></div>
      <div class="stat-box"><div class="stat-val" style="color:#38bdf8;">${users.filter((u) => u.role === "ADMIN").length}</div><div class="stat-lbl">Admin</div></div>
      <div class="stat-box"><div class="stat-val" style="color:#34d399;">${users.filter((u) => u.role === "COLLABORATOR").length}</div><div class="stat-lbl">CTV</div></div>
      <div class="stat-box"><div class="stat-val" style="color:#fbbf24;">${users.filter((u) => u.role === "GUEST").length}</div><div class="stat-lbl">Guest</div></div>
      <div class="stat-box"><div class="stat-val" style="color:#f87171;">${users.filter((u) => u.isBanned).length}</div><div class="stat-lbl">Bị chặn</div></div>
    </div>

    ${isFullAdmin ? `
      <div class="card card-pad" style="display:flex;align-items:center;gap:12px;">
        <div style="width:40px;height:40px;border-radius:50%;background:rgba(16,185,129,0.15);display:flex;align-items:center;justify-content:center;color:var(--emerald);flex-shrink:0;">
          <span class="material-symbols-rounded">explore</span>
        </div>
        <div style="flex:1;">
          <div style="font-weight:700;">Đăng nhập chế độ Khách (Guest)</div>
          <div style="font-size:12px;color:${state.sysConfig.guestLoginEnabled ? "#38bdf8" : "var(--danger)"};">
            ${state.sysConfig.guestLoginEnabled ? "Đang bật: Người dùng có thể vào nhanh không cần tài khoản" : "Đang tắt: Chỉ tài khoản chính thức được đăng nhập"}
          </div>
        </div>
        <div class="switch ${state.sysConfig.guestLoginEnabled ? "on" : ""}" id="adm-sw-guest"></div>
      </div>

      <div class="card card-pad">
        <div style="display:flex;align-items:center;gap:12px;margin-bottom:10px;">
          <span class="material-symbols-rounded" style="color:#60a5fa;">engineering</span>
          <div style="flex:1;">
            <div style="font-weight:700;">Chế độ bảo trì hệ thống</div>
            <div style="font-size:12px;color:var(--text-muted);">${state.sysConfig.maintenanceEnabled ? "Đang BẬT bảo trì" : "Đang tắt (Mọi người truy cập bình thường)"}</div>
          </div>
          <div class="switch ${state.sysConfig.maintenanceEnabled ? "on" : ""}" id="adm-sw-maint"></div>
        </div>
        <div class="form-group">
          <label class="form-label">Nội dung thông báo bảo trì</label>
          <input id="adm-maint-msg" class="input" value="${esc(state.sysConfig.maintenanceMessage)}" />
        </div>
        <div style="text-align:right;">
          <button class="btn btn-primary btn-sm" id="adm-save-maint">Lưu thông báo bảo trì</button>
        </div>
      </div>

      <div class="card card-pad">
        <div style="font-weight:700;margin-bottom:8px;">Thông báo chạy trên đầu ứng dụng</div>
        <input id="adm-ann-input" class="input" value="${esc(state.sysConfig.announcement)}" placeholder="Nhập thông báo..." style="margin-bottom:8px;" />
        <div style="display:flex;gap:8px;margin-bottom:14px;">
          <button class="btn btn-primary btn-sm" id="adm-ann-save">Phát thông báo</button>
          <button class="btn btn-outline btn-sm" id="adm-ann-clear">Gỡ bỏ</button>
        </div>
        <div style="border-top:1px solid var(--border);padding-top:12px;">
          <div style="font-weight:700;margin-bottom:8px;">Số điện thoại Zalo hỗ trợ quên mật khẩu</div>
          <div style="display:flex;gap:8px;margin-bottom:12px;">
            <input id="adm-zalo-input" class="input" value="${esc(state.sysConfig.adminZaloPhone)}" placeholder="0338..." />
            <button class="btn btn-primary btn-sm" id="adm-zalo-save">Lưu</button>
          </div>
          <button class="btn btn-outline btn-full" id="adm-clear-chat" style="color:var(--danger);border-color:rgba(239,68,68,0.4);">
            <span class="material-symbols-rounded" style="font-size:18px;">delete_sweep</span> Xóa toàn bộ lịch sử Chat Chung
          </button>
        </div>
      </div>` : ""}

    <div style="font-weight:800;font-size:15px;">Quản lý thành viên (${users.length})</div>
    <input id="adm-user-search" class="input" placeholder="🔍 Tìm theo tên hiển thị hoặc @username..." value="${esc(state.adminUserSearch || "")}" />
    <div class="chips-row">
      <button class="chip ${!state.adminBadDebtOnly ? "active" : ""}" id="adm-filter-all">Tất cả (${users.length})</button>
      <button class="chip ${state.adminBadDebtOnly ? "active" : ""}" id="adm-filter-bad">⚠️ Nợ xấu (${badDebtCount})</button>
    </div>

    ${filtered.map((u) => {
      const w = state.allWallets[u.id] || { balanceVnd: 0, debtVnd: 0, isOverdueBadDebt: false };
      const isVer = Boolean(state.userMeta[u.id]?.isVerified);
      const roleColor = u.role === "ADMIN" ? "#ef4444" : u.role === "COLLABORATOR" ? "#0ea5e9" : u.role === "GUEST" ? "#f59e0b" : "#3b82f6";
      const online = u.lastActive && Date.now() - u.lastActive < 120000;
      return `
        <div class="card card-pad">
          <div style="display:flex;gap:12px;align-items:center;margin-bottom:10px;">
            ${avatarHtml(u.avatarUrl, 44)}
            <div style="flex:1;min-width:0;">
              <div style="display:flex;align-items:center;gap:6px;flex-wrap:wrap;">
                <strong style="font-size:15px;">${esc(u.displayName)}</strong>${verifiedHtml(u.id)}
                <span style="font-size:10px;font-weight:800;padding:2px 7px;border-radius:6px;background:${roleColor}22;color:${roleColor};">${u.role === "COLLABORATOR" ? "CỘNG TÁC VIÊN" : u.role}</span>
                ${w.isOverdueBadDebt ? `<span style="font-size:10px;font-weight:800;padding:2px 7px;border-radius:6px;background:#ef444422;color:#ef4444;">NỢ XẤU</span>` : ""}
              </div>
              <div style="font-size:12px;color:var(--text-muted);">@${esc(u.username)} • ${(u.followerIds?.length || 0) + (u.boostedFollowers || 0)} theo dõi</div>
              <div style="font-size:12px;font-weight:700;color:#38bdf8;">💰 Ví: ${vnd(w.balanceVnd)}${w.debtVnd > 0 ? ` • <span style="color:#f59e0b;">Nợ: ${vnd(w.debtVnd)}</span>` : ""}</div>
              <div style="font-size:11px;color:${online ? "var(--emerald)" : "var(--text-muted)"};">${online ? "● Đang hoạt động" : "● Hoạt động " + (formatTime(u.lastActive) || "gần đây")}</div>
            </div>
          </div>
          ${isFullAdmin ? `
            <div style="display:grid;grid-template-columns:1fr 1fr;gap:6px;margin-bottom:6px;">
              <button class="btn btn-outline btn-xs" style="color:#38bdf8;" data-adm-verify="${esc(u.id)}">✓ ${isVer ? "Gỡ tích xanh" : "Cấp tích xanh"}</button>
              <button class="btn btn-outline btn-xs" style="color:#34d399;" data-adm-wallet="${esc(u.id)}">💰 Ví tiền (+/-)</button>
            </div>
            ${u.id !== me.id ? `
              <div style="display:grid;grid-template-columns:repeat(3,1fr);gap:6px;">
                <button class="btn btn-outline btn-xs" style="color:${u.isBanned ? "var(--emerald)" : "var(--danger)"};" data-adm-ban="${esc(u.id)}">${u.isBanned ? "Mở khóa" : "Khóa TK"}</button>
                <button class="btn btn-outline btn-xs" style="color:var(--amber);" data-adm-mute="${esc(u.id)}">${u.isChatBanned ? "Bỏ cấm chat" : "Cấm chat"}</button>
                <button class="btn btn-outline btn-xs" style="color:#38bdf8;" data-adm-ctv="${esc(u.id)}">${u.role === "COLLABORATOR" ? "Gỡ CTV" : "Cấp CTV"}</button>
                <button class="btn btn-outline btn-xs" style="color:#60a5fa;" data-adm-mkadmin="${esc(u.id)}">${u.role === "ADMIN" ? "Hạ User" : "Lên Admin"}</button>
                <button class="btn btn-outline btn-xs" data-adm-pass="${esc(u.id)}">Đổi MK</button>
                <button class="btn btn-outline btn-xs" style="color:var(--danger);" data-adm-del="${esc(u.id)}">Xóa TK</button>
              </div>` : ""}` : ""}
        </div>`;
    }).join("")}`;
}

function buildAdminBuffTab(state, helpers) {
  const { esc } = helpers;
  const scope = state.admBuffScope; // USER | PAGE
  const metric = state.admBuffMetric; // FOLLOW | LIKE | SHARE
  const exact = state.admBuffExact;
  const q = (state.admBuffSearch || "").trim().toLowerCase();

  let targets = [];
  if (scope === "USER" && metric === "FOLLOW") {
    targets = state.users
      .filter((u) => !q || u.displayName.toLowerCase().includes(q) || u.username.toLowerCase().includes(q))
      .map((u) => ({ id: u.id, label: `${u.displayName} (@${u.username}) • ${(u.followerIds?.length || 0) + (u.boostedFollowers || 0)} follow` }));
  } else if (scope === "USER") {
    targets = state.posts
      .filter((p) => !q || (p.content || "").toLowerCase().includes(q) || (p.authorName || "").toLowerCase().includes(q))
      .slice(0, 30)
      .map((p) => ({ id: p.id, label: `${p.authorName}: ${(p.content || "[Ảnh]").slice(0, 45)}` }));
  } else {
    targets = state.fanpages
      .filter((p) => !q || (p.name || "").toLowerCase().includes(q))
      .map((p) => ({ id: p.id, label: `🚩 ${p.name} • ${(p.followerIds?.length || 0) + (p.boostedFollowers || 0)} follow` }));
  }

  return `
    <div class="card card-pad">
      <div style="font-size:17px;font-weight:800;margin-bottom:12px;">⚡ Buff Like • Theo dõi • Share</div>
      <div class="chips-row" style="margin-bottom:8px;">
        <button class="chip ${scope === "USER" ? "active" : ""}" data-ab-scope="USER">👤 Cho Người dùng</button>
        <button class="chip ${scope === "PAGE" ? "active" : ""}" data-ab-scope="PAGE">🚩 Cho Trang (${state.fanpages.length})</button>
      </div>
      <div class="chips-row" style="margin-bottom:8px;">
        <button class="chip ${metric === "FOLLOW" ? "active" : ""}" data-ab-metric="FOLLOW">Theo dõi</button>
        <button class="chip ${metric === "LIKE" ? "active" : ""}" data-ab-metric="LIKE">Like bài</button>
        <button class="chip ${metric === "SHARE" ? "active" : ""}" data-ab-metric="SHARE">Share bài</button>
      </div>
      <div class="chips-row" style="margin-bottom:12px;">
        <button class="chip ${!exact ? "active" : ""}" data-ab-exact="0">+ Cộng thêm</button>
        <button class="chip ${exact ? "active" : ""}" data-ab-exact="1">🎯 Đặt số trực tiếp</button>
      </div>
      <div class="form-group">
        <label class="form-label">Nhập số lượng muốn buff</label>
        <input id="ab-amount" type="number" class="input" value="${state.admBuffAmount}" />
      </div>
      <div style="display:grid;grid-template-columns:repeat(5,1fr);gap:6px;margin-bottom:12px;">
        ${[50, 100, 500, 1000, 10000].map((n) => `<button class="btn btn-outline btn-xs" data-ab-preset="${n}">${n}</button>`).join("")}
      </div>
      <button class="btn btn-primary btn-full" id="ab-exec-btn">🚀 Thực hiện Buff ngay</button>
    </div>

    <div class="card card-pad">
      <div style="font-weight:800;margin-bottom:8px;">Chọn mục tiêu nhận Buff (${targets.length})</div>
      <input id="ab-search" class="input" placeholder="🔍 Tìm tên hoặc @username..." value="${esc(state.admBuffSearch || "")}" style="margin-bottom:10px;" />
      <div style="display:flex;flex-direction:column;gap:6px;max-height:260px;overflow-y:auto;">
        ${targets.map((t) => `
          <button class="chip ${state.admBuffTargetId === t.id ? "active" : ""}" style="justify-content:flex-start;padding:10px 12px;" data-ab-target="${esc(t.id)}">
            ${esc(t.label)}
          </button>`).join("") || `<div style="color:var(--text-muted);font-size:12.5px;">Không có mục tiêu phù hợp.</div>`}
      </div>
    </div>`;
}

function buildAdminReportsTab(state, helpers) {
  const { esc, formatTime } = helpers;
  const pending = state.contentReports.filter((r) => r.status === "PENDING");
  const list = state.adminReportFilter === "ALL" ? state.contentReports : pending;
  return `
    <div class="chips-row">
      <button class="chip ${state.adminReportFilter !== "ALL" ? "active" : ""}" data-ar-filter="PENDING">Chờ xử lý (${pending.length})</button>
      <button class="chip ${state.adminReportFilter === "ALL" ? "active" : ""}" data-ar-filter="ALL">Tất cả (${state.contentReports.length})</button>
    </div>
    ${list.length === 0
      ? `<div class="card card-pad" style="text-align:center;padding:34px;color:var(--text-muted);"><div style="font-size:36px;">🛡️</div><div style="font-weight:700;margin-top:6px;">Không có báo cáo vi phạm nào đang chờ xử lý</div></div>`
      : list.map((r) => `
        <div class="card card-pad">
          <div style="font-weight:700;">🚩 ${esc(r.targetLabel || r.targetType)}</div>
          <div style="font-size:12.5px;color:var(--text-muted);margin:4px 0;">Người báo cáo: ${esc(r.reporterName)} • ${formatTime(r.createdAt)}</div>
          <div style="font-size:13px;margin-bottom:10px;">Lý do: <strong>${esc(r.reason)}</strong></div>
          <div style="display:flex;gap:8px;">
            <button class="btn btn-emerald btn-xs" data-ar-resolve="${esc(r.id)}">Đã xử lý</button>
            <button class="btn btn-soft btn-xs" data-ar-dismiss="${esc(r.id)}">Bỏ qua</button>
          </div>
        </div>`).join("")}`;
}

function buildAdminVerifyTab(state, helpers) {
  const { esc, avatarHtml } = helpers;
  const pending = state.verificationRequests.filter((r) => r.status === "PENDING");
  const verifiedUsers = state.users.filter((u) => state.userMeta[u.id]?.isVerified).length;
  const verifiedPages = state.fanpages.filter((p) => p.isVerified).length;
  const sub = state.adminVerifySub; // 0: Yêu cầu, 1: Người dùng, 2: Trang

  return `
    <div class="card card-pad">
      <div style="font-weight:800;color:#38bdf8;margin-bottom:12px;">✓ Quản lý & Duyệt Tick xanh</div>
      <div class="stat-grid-3" style="margin-bottom:12px;">
        <div class="stat-box-inner"><div class="stat-val" style="color:var(--amber);">${pending.length}</div><div class="stat-lbl">Chờ duyệt</div></div>
        <div class="stat-box-inner"><div class="stat-val" style="color:var(--primary);">${verifiedUsers}</div><div class="stat-lbl">User tích xanh</div></div>
        <div class="stat-box-inner"><div class="stat-val" style="color:var(--primary);">${verifiedPages}</div><div class="stat-lbl">Trang tích xanh</div></div>
      </div>
      <div class="chips-row">
        <button class="chip ${sub === 0 ? "active" : ""}" data-av-sub="0">Yêu cầu (${pending.length})</button>
        <button class="chip ${sub === 1 ? "active" : ""}" data-av-sub="1">👤 Người dùng (${state.users.length})</button>
        <button class="chip ${sub === 2 ? "active" : ""}" data-av-sub="2">🚩 Trang (${state.fanpages.length})</button>
      </div>
    </div>

    ${sub === 0 ? (pending.length === 0
      ? `<div class="card card-pad" style="text-align:center;padding:34px;color:var(--text-muted);">Không có yêu cầu cấp tick xanh nào đang chờ duyệt.</div>`
      : pending.map((r) => `
        <div class="card card-pad">
          <div style="font-weight:700;">${r.targetType === "PAGE" ? "🚩 Trang" : "👤 User"}: ${esc(r.targetName)}</div>
          <div style="font-size:12px;color:var(--text-muted);margin:4px 0;">${esc(r.category)} • ${esc(r.reason)}</div>
          <div style="display:flex;gap:8px;margin-top:8px;">
            <button class="btn btn-primary btn-xs" data-av-approve="${esc(r.id)}">Duyệt cấp Tick</button>
            <button class="btn btn-danger btn-xs" data-av-reject="${esc(r.id)}">Từ chối</button>
          </div>
        </div>`).join(""))
      : sub === 1 ? state.users.map((u) => {
          const isV = Boolean(state.userMeta[u.id]?.isVerified);
          return `<div class="card card-pad" style="display:flex;align-items:center;gap:10px;">
            ${avatarHtml(u.avatarUrl, 38)}
            <div style="flex:1;"><strong>${esc(u.displayName)}</strong><div style="font-size:12px;color:var(--text-muted);">@${esc(u.username)}</div></div>
            <button class="btn ${isV ? "btn-soft" : "btn-primary"} btn-xs" data-adm-verify="${esc(u.id)}">${isV ? "Gỡ Tick" : "Cấp Tick"}</button>
          </div>`;
        }).join("")
      : state.fanpages.map((p) => `
          <div class="card card-pad" style="display:flex;align-items:center;gap:10px;">
            ${avatarHtml(p.avatarUrl || "🚩", 38)}
            <div style="flex:1;"><strong>${esc(p.name)}</strong><div style="font-size:12px;color:var(--text-muted);">${esc(p.category)}</div></div>
            <button class="btn ${p.isVerified ? "btn-soft" : "btn-primary"} btn-xs" data-adm-verify-page="${esc(p.id)}">${p.isVerified ? "Gỡ Tick" : "Cấp Tick"}</button>
          </div>`).join("")}`;
}

function buildAdminVoucherTab(state, helpers) {
  const { esc } = helpers;
  const vType = state.admVoucherType; // CREDIT_WALLET | DISCOUNT_PERCENT | DISCOUNT_AMOUNT
  return `
    <div class="card card-pad">
      <div style="font-weight:800;color:#c084fc;margin-bottom:12px;">🎟️ Tạo Voucher mới</div>
      <div style="display:flex;gap:8px;margin-bottom:10px;">
        <input id="av-code" class="input" placeholder="Mã Voucher (VD: NAP50K)" value="${esc(state.admVoucherCode || "")}" style="text-transform:uppercase;" />
        <button class="btn btn-outline btn-sm" id="av-random-btn" style="color:#60a5fa;white-space:nowrap;">Ngẫu nhiên</button>
      </div>
      <div style="font-size:12px;font-weight:700;margin-bottom:6px;">Loại Voucher:</div>
      <div class="chips-row" style="margin-bottom:10px;">
        <button class="chip ${vType === "CREDIT_WALLET" ? "active" : ""}" data-av-type="CREDIT_WALLET">💰 Cộng tiền ví</button>
        <button class="chip ${vType === "DISCOUNT_PERCENT" ? "active" : ""}" data-av-type="DISCOUNT_PERCENT">🏷️ Giảm % thanh toán</button>
        <button class="chip ${vType === "DISCOUNT_AMOUNT" ? "active" : ""}" data-av-type="DISCOUNT_AMOUNT">💸 Giảm tiền thanh toán</button>
      </div>
      <div style="display:grid;grid-template-columns:1fr 1fr;gap:8px;margin-bottom:10px;">
        <div><label class="form-label">${vType === "DISCOUNT_PERCENT" ? "Giảm (%)" : "Số tiền (VNĐ)"}</label><input id="av-val" type="number" class="input" value="50000" /></div>
        <div><label class="form-label">Số lượt (0=∞)</label><input id="av-max" type="number" class="input" value="100" /></div>
      </div>
      <div class="form-group"><input id="av-desc" class="input" placeholder="Mô tả ngắn (không bắt buộc)" /></div>
      <button class="btn btn-indigo btn-full" id="av-create-btn">+ Tạo Voucher ngay</button>
    </div>

    <div style="font-weight:800;font-size:15px;">Danh sách Voucher đã tạo (${state.vouchers.length})</div>
    ${state.vouchers.map((v) => {
      const badge = v.type === "CREDIT_WALLET" ? "CỘNG TIỀN VÍ" : v.type === "DISCOUNT_PERCENT" ? "GIẢM % THANH TOÁN" : "GIẢM TIỀN THANH TOÁN";
      const valStr = v.type === "DISCOUNT_PERCENT" ? `-${v.value}%` : v.type === "CREDIT_WALLET" ? `+${vnd(v.value)}` : `-${vnd(v.value)}`;
      const usedCount = (v.usedByUserIds || []).length;
      return `
        <div class="card card-pad">
          <div style="display:flex;align-items:center;justify-content:space-between;gap:8px;">
            <div style="display:flex;align-items:center;gap:8px;flex-wrap:wrap;">
              <strong style="color:#c084fc;font-size:15px;">${esc(v.code)}</strong>
              <span style="font-size:10px;font-weight:800;padding:2px 7px;border-radius:6px;background:rgba(147,51,234,0.2);color:#c084fc;">${badge}</span>
            </div>
            <strong style="color:${v.type === "CREDIT_WALLET" ? "var(--emerald)" : "#f472b6"};">${valStr}</strong>
          </div>
          <div style="font-size:12px;color:var(--text-muted);margin:6px 0;">
            Đã dùng: ${usedCount}/${v.maxUses > 0 ? v.maxUses : "∞"} lượt • Trạng thái: ${v.isActive !== false ? "Đang hoạt động" : "Đã tắt"}
          </div>
          <div style="display:flex;gap:8px;">
            <button class="btn btn-soft btn-xs" data-av-toggle="${esc(v.code)}">${v.isActive !== false ? "Tắt mã" : "Bật mã"}</button>
            <button class="btn btn-outline btn-xs" style="color:var(--danger);" data-av-del="${esc(v.code)}">Xóa</button>
          </div>
        </div>`;
    }).join("")}`;
}

// ============================================================================
// 2. ĐƠN HÀNG VÀ THANH TOÁN OVERLAY (3 TABS — EXACT SCREENSHOTS 2, 5, 8)
// ============================================================================

export function buildOrdersOverlayHtml(state, helpers) {
  const { esc, liveSelf } = helpers;
  const me = liveSelf();
  const w = state.wallet;
  const tab = state.ordersTab; // 0: Ví & Nạp tiền, 1: Dịch vụ Tick xanh & Buff, 2: Lịch sử

  let body = "";
  if (tab === 0) {
    body = `
      <div class="wallet-hero">
        <div style="display:flex;justify-content:space-between;align-items:center;">
          <span style="font-size:12px;font-weight:700;opacity:0.85;">VÍ CHAT ONLINE</span>
          <span style="background:rgba(255,255,255,0.2);padding:3px 10px;border-radius:99px;font-size:12px;font-weight:700;">@${esc(me.username)}</span>
        </div>
        <div style="font-size:32px;font-weight:800;margin:8px 0 4px;">${vnd(w.balanceVnd)}</div>
        <div style="font-size:12.5px;opacity:0.88;">Số dư khả dụng để mua Tick xanh, Buff tương tác và chạy Quảng cáo Trang</div>
        <div class="wallet-actions-3">
          <button class="wallet-btn-white" id="wo-scroll-topup">💳 Nạp tiền</button>
          <button class="wallet-btn-ghost" id="wo-open-voucher">🎟️ Voucher</button>
          <button class="wallet-btn-ghost" data-wo-tab="1">🛍️ Dịch vụ</button>
        </div>
      </div>

      ${w.debtVnd > 0 ? `
        <div class="debt-card">
          <div style="display:flex;justify-content:space-between;align-items:center;margin-bottom:6px;">
            <strong style="font-size:15px;">🧾 Dư nợ trả góp quảng cáo</strong>
            <strong style="color:var(--danger);font-size:16px;">${vnd(w.debtVnd)}</strong>
          </div>
          <div style="font-size:12.5px;color:#38bdf8;font-weight:600;margin-bottom:6px;">
            Gói ${w.debtMonthsTotal || 1} tháng (lãi ${w.debtInterestRatePercent || 0.5}%) • Còn ${w.debtMonthsRemaining || 1} kỳ • Dự kiến kỳ này: ${vnd(Math.min(w.debtVnd, w.debtMonthlyDueVnd || w.debtVnd))}
          </div>
          ${w.debtDueAt ? `<div style="font-size:12px;color:var(--text-muted);margin-bottom:6px;">Hạn thanh toán kỳ này: ${fmtFullTime(w.debtDueAt)}</div>` : ""}
          <div style="font-size:11.5px;color:var(--text-muted);margin-bottom:12px;">
            Hạn trả mỗi tháng tính từ ngày trả góp (tối đa 30 ngày/tháng). Trễ hạn quá 1 ngày sẽ tạm thời hạn chế các tính năng liên quan đến tiền cho đến khi thanh toán đủ nợ.
          </div>
          <button class="btn btn-primary btn-full" id="wo-repay-debt">💵 Thanh toán nợ từ số dư ví</button>
        </div>` : ""}

      <div class="card card-pad" id="wo-zalo-box">
        <div style="font-weight:800;font-size:15px;">🎧 Nạp tiền qua Zalo Admin</div>
        <div style="font-size:13px;color:#38bdf8;font-weight:700;margin:4px 0 6px;">Zalo hỗ trợ: ${esc(state.sysConfig.adminZaloPhone || "Liên hệ Admin")}</div>
        <div style="font-size:12.5px;color:var(--text-muted);margin-bottom:10px;">
          Nhắn Zalo Admin kèm mã nạp <strong>NAP_${esc(me.username.toUpperCase())}</strong> để được cộng số dư trực tiếp vào ví trong vài phút.
        </div>
        ${state.sysConfig.adminZaloPhone ? `<a href="https://zalo.me/${esc(state.sysConfig.adminZaloPhone.replace(/[^0-9]/g, ""))}" target="_blank" class="btn btn-primary btn-full" style="text-decoration:none;">Mở Zalo Admin để nạp tiền</a>` : ""}
      </div>`;
  } else if (tab === 1) {
    const isMeVer = Boolean(state.userMeta[me.id]?.isVerified);
    const myPages = state.fanpages.filter((p) => p.creatorId === me.id);
    const tType = state.woTickType; // USER | PAGE
    const bScope = state.woBuffScope; // USER | PAGE
    const bMetric = state.woBuffMetric; // FOLLOW | LIKE | SHARE
    const q = (state.woBuffSearch || "").trim().toLowerCase();
    const unitPrice = bMetric === "FOLLOW" ? fb.PRICES.FOLLOW : bMetric === "LIKE" ? fb.PRICES.LIKE : fb.PRICES.SHARE;
    const estTotal = Math.max(1, Number(state.woBuffQty || 100)) * unitPrice;

    const buffTargets = bScope === "USER" && bMetric === "FOLLOW"
      ? state.users.filter((u) => !q || u.displayName.toLowerCase().includes(q) || u.username.toLowerCase().includes(q)).slice(0, 12).map((u) => ({ id: u.id, label: `${u.displayName} (@${u.username})` }))
      : bScope === "USER"
        ? state.posts.filter((p) => !q || (p.content || "").toLowerCase().includes(q) || (p.authorName || "").toLowerCase().includes(q)).slice(0, 12).map((p) => ({ id: p.id, label: `${p.authorName}: ${(p.content || "[Ảnh]").slice(0, 32)}` }))
        : state.fanpages.filter((p) => !q || (p.name || "").toLowerCase().includes(q)).slice(0, 12).map((p) => ({ id: p.id, label: p.name }));

    body = `
      <div class="card card-pad">
        <div style="font-size:17px;font-weight:800;color:#38bdf8;margin-bottom:4px;">✓ Mua Tick xanh kích hoạt ngay</div>
        <div style="font-size:12px;color:#60a5fa;margin-bottom:12px;">Bỏ qua chờ duyệt • Cấp Tick xanh trực tiếp ngay sau khi thanh toán</div>
        <div class="chips-row" style="margin-bottom:12px;">
          <button class="chip ${tType === "USER" ? "active" : ""}" data-wot-type="USER">User • 100.000đ</button>
          <button class="chip ${tType === "PAGE" ? "active" : ""}" data-wot-type="PAGE">Trang • 150.000đ</button>
        </div>
        ${tType === "USER" && isMeVer ? `
          <div style="background:rgba(24,119,242,0.16);color:#60a5fa;padding:12px;border-radius:12px;font-weight:700;font-size:13px;">
            ✓ Tài khoản ${esc(me.displayName)} đã có huy hiệu Tick xanh!
          </div>` : `
          ${tType === "PAGE" ? `
            <div class="form-group">
              <label class="form-label">Chọn Trang của bạn</label>
              <select id="wo-tick-page" class="select">
                ${myPages.map((p) => `<option value="${esc(p.id)}">${esc(p.name)} ${p.isVerified ? "(Đã có Tick)" : ""}</option>`).join("") || `<option value="">Bạn chưa tạo Trang nào</option>`}
              </select>
            </div>` : ""}
          <div class="form-group">
            <input id="wo-tick-voucher" class="input" placeholder="🎟️ Mã Voucher giảm giá (tùy chọn)" style="text-transform:uppercase;" />
          </div>
          <button class="btn btn-primary btn-full" id="wo-buy-tick-btn">
            Thanh toán & Kích hoạt ngay (${tType === "PAGE" ? "150.000đ" : "100.000đ"})
          </button>`}
      </div>

      <div class="card card-pad">
        <div style="font-size:17px;font-weight:800;color:#38bdf8;margin-bottom:10px;">🚀 Mua Buff Like • Follow • Share</div>
        <div class="chips-row" style="margin-bottom:8px;">
          <button class="chip ${bScope === "USER" ? "active" : ""}" data-wob-scope="USER">👤 Cho Người dùng</button>
          <button class="chip ${bScope === "PAGE" ? "active" : ""}" data-wob-scope="PAGE">🚩 Cho Trang</button>
        </div>
        <div class="chips-row" style="margin-bottom:10px;">
          <button class="chip ${bMetric === "FOLLOW" ? "active" : ""}" data-wob-metric="FOLLOW">Follow (100đ)</button>
          <button class="chip ${bMetric === "LIKE" ? "active" : ""}" data-wob-metric="LIKE">Like (50đ)</button>
          <button class="chip ${bMetric === "SHARE" ? "active" : ""}" data-wob-metric="SHARE">Share (1đ)</button>
        </div>
        <input id="wo-buff-search" class="input" placeholder="🔍 Lọc nhanh tên người dùng, Trang hoặc nội dung bài..." value="${esc(state.woBuffSearch || "")}" style="margin-bottom:10px;" />
        <div style="font-size:12px;font-weight:700;margin-bottom:6px;">Chọn mục tiêu:</div>
        <div class="chips-row" style="margin-bottom:10px;">
          ${buffTargets.map((t) => `<button class="chip ${state.woBuffTargetId === t.id ? "active" : ""}" data-wob-target="${esc(t.id)}" data-wob-label="${esc(t.label)}">${esc(t.label)}</button>`).join("")}
        </div>
        <div class="form-group">
          <label class="form-label">Số lượng cần buff</label>
          <input id="wo-buff-qty" type="number" class="input" value="${state.woBuffQty}" />
        </div>
        <div class="form-group">
          <input id="wo-buff-voucher" class="input" placeholder="🎟️ Mã Voucher giảm giá (tùy chọn)" style="text-transform:uppercase;" />
        </div>
        <button class="btn btn-primary btn-full" id="wo-buy-buff-btn">Thanh toán Buff ngay (${vnd(estTotal)})</button>
      </div>`;
  } else if (tab === 2) {
    const { avatarHtml, verifiedHtml } = helpers;
    const isRestricted = Boolean(w.isOverdueBadDebt);
    const q = (state.woTransferSearch || "").trim().toLowerCase();
    const eligible = state.users.filter((u) => u.id !== me.id && u.role !== "GUEST" && !u.isBanned);
    const filtered = (q
      ? eligible.filter((u) => (u.displayName || "").toLowerCase().includes(q) || (u.username || "").toLowerCase().includes(q))
      : eligible
    ).slice(0, 12);
    const selUser = eligible.find((u) => u.id === state.woTransferTargetId) || null;
    const amt = Math.floor(Number(String(state.woTransferAmount || "").replace(/[^0-9]/g, "") || 0));
    const afterBal = Number(w.balanceVnd || 0) - amt;
    const presets = [10000, 20000, 50000, 100000, 200000, 500000];

    body = `
      <div style="background:linear-gradient(135deg,#0f766e,#059669,#10b981);color:#fff;border-radius:16px;padding:16px;">
        <div style="font-size:16px;font-weight:800;display:flex;align-items:center;gap:6px;">💸 Chuyển tiền nội bộ</div>
        <div style="font-size:15px;font-weight:700;margin-top:4px;">Số dư khả dụng: ${vnd(w.balanceVnd)}</div>
        <div style="font-size:12px;opacity:0.9;margin-top:4px;">Miễn phí giao dịch • Tự động ghi vào lịch sử cộng/trừ tiền của cả 2 bên.</div>
      </div>

      ${isRestricted ? `
        <div class="debt-card" style="color:var(--danger);font-size:12.5px;font-weight:700;">
          ⚠️ Tài khoản đang bị hạn chế do trễ hạn trả góp quá 1 ngày. Vui lòng thanh toán đủ nợ ${vnd(w.debtVnd)} trước khi chuyển tiền.
        </div>` : ""}

      <div class="card card-pad">
        <div style="font-weight:800;font-size:14.5px;margin-bottom:10px;">1. Chọn người nhận</div>
        <input id="wo-tr-search" class="input" placeholder="Tìm tên hoặc @username..." value="${esc(state.woTransferSearch || "")}" style="margin-bottom:10px;" />
        ${selUser ? `
          <div style="display:flex;align-items:center;gap:10px;padding:10px;border-radius:12px;background:rgba(16,185,129,0.12);border:1px solid rgba(16,185,129,0.45);">
            ${avatarHtml(selUser.avatarUrl, 36)}
            <div style="flex:1;min-width:0;">
              <div style="font-weight:700;font-size:14px;">${esc(selUser.displayName)}${verifiedHtml(selUser.id)}</div>
              <div style="font-size:12px;color:var(--text-muted);">@${esc(selUser.username)}</div>
            </div>
            <button class="btn btn-soft btn-xs" id="wo-tr-clear-target">Đổi</button>
          </div>` : `
          <div style="display:flex;flex-direction:column;gap:6px;max-height:240px;overflow-y:auto;">
            ${filtered.length === 0 ? `<div style="font-size:12.5px;color:var(--text-muted);padding:8px 0;">Không tìm thấy người dùng phù hợp.</div>` :
              filtered.map((u) => `
                <div class="card-inner" style="padding:8px 10px;display:flex;align-items:center;gap:10px;cursor:pointer;" data-wo-tr-pick="${esc(u.id)}">
                  ${avatarHtml(u.avatarUrl, 34)}
                  <div style="flex:1;min-width:0;">
                    <div style="font-weight:700;font-size:13.5px;white-space:nowrap;overflow:hidden;text-overflow:ellipsis;">${esc(u.displayName)}${verifiedHtml(u.id)}</div>
                    <div style="font-size:11.5px;color:var(--text-muted);">@${esc(u.username)}</div>
                  </div>
                  <span class="material-symbols-rounded" style="font-size:18px;color:var(--text-muted);">chevron_right</span>
                </div>`).join("")}
          </div>`}
      </div>

      <div class="card card-pad">
        <div style="font-weight:800;font-size:14.5px;margin-bottom:10px;">2. Số tiền & lời nhắn</div>
        <div class="form-group">
          <label class="form-label">Số tiền chuyển (VNĐ)</label>
          <input id="wo-tr-amount" type="number" min="1000" step="1000" class="input" placeholder="Tối thiểu 1.000đ" value="${esc(state.woTransferAmount || "")}" />
        </div>
        <div class="chips-row" style="margin-bottom:10px;">
          ${presets.map((p) => `<button class="chip ${amt === p ? "active" : ""}" data-wo-tr-preset="${p}">${vnd(p)}</button>`).join("")}
        </div>
        <div class="form-group">
          <label class="form-label">Lời nhắn (tùy chọn)</label>
          <input id="wo-tr-note" class="input" maxlength="160" placeholder="VD: Cảm ơn bạn nhé!" value="${esc(state.woTransferNote || "")}" />
        </div>
        ${amt > 0 ? `
          <div style="padding:10px;border-radius:10px;margin-bottom:10px;background:${afterBal >= 0 ? "rgba(24,119,242,0.1)" : "rgba(239,68,68,0.12)"};font-size:12.5px;">
            <div style="font-weight:800;color:${afterBal >= 0 ? "#38bdf8" : "var(--danger)"};">Số tiền chuyển: ${vnd(amt)}</div>
            <div style="color:${afterBal >= 0 ? "var(--text-muted)" : "var(--danger)"};margin-top:2px;">
              ${afterBal >= 0 ? `Số dư còn lại sau khi chuyển: ${vnd(afterBal)}` : `Số dư không đủ (thiếu ${vnd(-afterBal)})`}
            </div>
          </div>` : ""}
        <button class="btn btn-primary btn-full" style="background:#059669;" id="wo-tr-submit" ${isRestricted || !selUser || amt < 1000 || afterBal < 0 ? "disabled" : ""}>
          💸 Chuyển tiền ngay
        </button>
      </div>`;
  } else {
    const histSub = state.ordersHistSub; // 0: Giao dịch, 1: Đơn hàng
    body = `
      <div class="chips-row">
        <button class="chip ${histSub === 0 ? "active" : ""}" data-woh-sub="0">Lịch sử cộng / trừ tiền (${state.walletTx.length})</button>
        <button class="chip ${histSub === 1 ? "active" : ""}" data-woh-sub="1">Đơn hàng (${state.walletOrders.length})</button>
      </div>
      ${histSub === 0 ? state.walletTx.map((t) => {
        const isCredit = t.type === "CREDIT";
        const isDebtAdd = t.type === "DEBT_ADD";
        const isDebtRepay = t.type === "DEBT_REPAY";
        const color = isCredit ? "var(--emerald)" : isDebtAdd ? "var(--amber)" : isDebtRepay ? "#38bdf8" : "var(--danger)";
        const amtText = isCredit ? `+${vnd(t.amountVnd)}` : isDebtAdd ? `Nợ +${vnd(t.amountVnd)}` : isDebtRepay ? `Trả nợ -${vnd(t.amountVnd)}` : `-${vnd(t.amountVnd)}`;
        return `
          <div class="card card-pad" style="display:flex;justify-content:space-between;gap:10px;align-items:center;">
            <div style="flex:1;min-width:0;">
              <div style="font-weight:700;font-size:14px;">${esc(t.title || t.description || "Giao dịch")}</div>
              ${t.note ? `<div style="font-size:12px;color:var(--text-muted);">${esc(t.note)}</div>` : ""}
              <div style="font-size:11px;color:var(--text-muted);margin-top:3px;">${fmtFullTime(t.timestamp)} • Số dư sau: ${vnd(t.balanceAfterVnd)}</div>
            </div>
            <strong style="color:${color};white-space:nowrap;">${amtText}</strong>
          </div>`;
      }).join("") || `<div class="card card-pad" style="text-align:center;color:var(--text-muted);">Chưa có lịch sử giao dịch.</div>`
      : state.walletOrders.map((o) => `
          <div class="card card-pad" style="display:flex;justify-content:space-between;gap:10px;align-items:center;">
            <div>
              <div style="font-weight:700;">${esc(o.serviceDetail || o.orderType)} • ${esc(o.targetName)}</div>
              <div style="font-size:11.5px;color:var(--text-muted);">${fmtFullTime(o.timestamp)} • ${esc(o.status)}</div>
            </div>
            <strong style="color:#38bdf8;">${vnd(o.amountVnd)}</strong>
          </div>`).join("") || `<div class="card card-pad" style="text-align:center;color:var(--text-muted);">Chưa có đơn hàng nào.</div>`}`;
  }

  return `
    <div class="overlay-page">
      <div class="overlay-inner">
        <div class="overlay-header">
          <button class="hdr-btn" id="wo-close"><span class="material-symbols-rounded">arrow_back</span></button>
          <span class="material-symbols-rounded" style="color:#38bdf8;">account_balance_wallet</span>
          <div style="flex:1;">
            <div style="font-weight:800;font-size:16px;">Đơn hàng và thanh toán</div>
            <div style="font-size:12px;font-weight:700;color:#38bdf8;">Số dư: ${vnd(w.balanceVnd)}</div>
          </div>
          <button class="btn btn-soft btn-sm" id="wo-hdr-voucher">🎟️ Voucher</button>
        </div>
        <div class="page-body">
          <div class="chips-row">
            <button class="chip ${tab === 0 ? "active" : ""}" data-wo-tab="0">💳 Ví & Nạp tiền</button>
            <button class="chip ${tab === 1 ? "active" : ""}" data-wo-tab="1">🛒 Dịch vụ Tick xanh & Buff</button>
            <button class="chip ${tab === 2 ? "active" : ""}" data-wo-tab="2">💸 Chuyển tiền</button>
            <button class="chip ${tab === 3 ? "active" : ""}" data-wo-tab="3">🕒 Lịch sử (${state.walletTx.length})</button>
          </div>
          ${body}
        </div>
      </div>
    </div>`;
}

// ============================================================================
// 3. ĐĂNG NHẬP VÀ BẢO MẬT (EXACT SCREENSHOT 7)
// ============================================================================

export function buildSecurityOverlayHtml(state, helpers) {
  const { esc, liveSelf } = helpers;
  const me = liveSelf();
  const sec = state.userSecurity || {};
  const has2fa = Boolean(sec.twoFactorEnabled || sec.authenticatorEnabled);
  const activeSessions = (state.loginSessions || []).filter((s) => s.isActive !== false);
  const latestSession = activeSessions[0];
  const emailLogs = state.emailLogs || [];
  const savedLogin = sec.savedLoginEnabled !== false;

  return `
    <div class="overlay-page">
      <div class="overlay-inner">
        <div class="overlay-header">
          <button class="hdr-btn" id="sec-close"><span class="material-symbols-rounded">arrow_back</span></button>
          <strong style="font-size:18px;">Đăng nhập và bảo mật</strong>
        </div>
        <div class="page-body">
          <div class="sec-group">
            <div class="sec-row" id="sec-check-row">
              <div style="display:flex;align-items:center;gap:12px;">
                <span class="material-symbols-rounded" style="color:${has2fa && sec.emailVerified ? "var(--emerald)" : "var(--amber)"};font-size:26px;">verified_user</span>
                <div>
                  <div style="font-weight:700;">Kiểm tra bảo mật tài khoản</div>
                  <div style="font-size:12px;color:${has2fa && sec.emailVerified ? "var(--emerald)" : "var(--amber)"};">${has2fa && sec.emailVerified ? "Tài khoản đã được bảo vệ tốt" : "Nhấn để xem các đề xuất bảo mật"}</div>
                </div>
              </div>
              <span class="material-symbols-rounded" style="color:var(--text-muted);">chevron_right</span>
            </div>
          </div>

          <div style="font-weight:800;font-size:15px;margin-top:6px;">Đăng nhập và khôi phục</div>
          <div class="sec-group">
            <div class="sec-row" id="sec-contact-row">
              <div><div style="font-weight:700;">Thông tin liên hệ</div><div style="font-size:12px;color:var(--text-muted);">${esc(sec.email || me.email || "Chưa liên kết Email")} ${sec.emailVerified ? "• Đã xác minh" : "• Chưa xác minh"}</div></div>
              <span class="material-symbols-rounded" style="color:var(--text-muted);">chevron_right</span>
            </div>
            <div class="sec-row" id="sec-change-pass-row">
              <div><div style="font-weight:700;">Đổi mật khẩu</div><div style="font-size:12px;color:var(--text-muted);">Cập nhật mật khẩu tài khoản</div></div>
              <span class="material-symbols-rounded" style="color:var(--text-muted);">chevron_right</span>
            </div>
            <div class="sec-row" id="sec-2fa-row">
              <div><div style="font-weight:700;">Xác thực 2 yếu tố</div><div style="font-size:12px;color:var(--text-muted);">${sec.twoFactorEnabled && sec.authenticatorEnabled ? "Đang bật • Gmail & Authenticator" : sec.twoFactorEnabled ? "Đang bật • Gửi mã qua Gmail" : sec.authenticatorEnabled ? "Đang bật • Ứng dụng Authenticator" : "Chưa bật"}</div></div>
              <span class="material-symbols-rounded" style="color:var(--text-muted);">chevron_right</span>
            </div>
            <div class="sec-row" id="sec-saved-login-row">
              <div><div style="font-weight:700;">Thông tin đăng nhập đã lưu</div><div style="font-size:12px;color:var(--text-muted);">${savedLogin ? "Đang bật trên thiết bị này" : "Đã tắt lưu đăng nhập"}</div></div>
              <span class="material-symbols-rounded" style="color:var(--text-muted);">chevron_right</span>
            </div>
          </div>

          <div style="font-weight:800;font-size:15px;margin-top:6px;">Kiểm tra bảo mật</div>
          <div class="sec-group">
            <div class="sec-row" id="sec-sessions-row">
              <div><div style="font-weight:700;">Nơi bạn đăng nhập</div><div style="font-size:12px;color:var(--text-muted);">${latestSession ? `${esc(latestSession.deviceName || "Thiết bị")} • ${fmtFullTime(latestSession.loginAt)}` : "Trình duyệt Web • hongocnam.id.vn"}</div></div>
              <span class="material-symbols-rounded" style="color:var(--text-muted);">chevron_right</span>
            </div>
            <div class="sec-row" id="sec-emails-row">
              <div><div style="font-weight:700;">Email từ hệ thống</div><div style="font-size:12px;color:var(--text-muted);">${emailLogs.length} email bảo mật gần đây</div></div>
              <span class="material-symbols-rounded" style="color:var(--text-muted);">chevron_right</span>
            </div>
          </div>
        </div>
      </div>
    </div>`;
}
