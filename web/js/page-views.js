import * as fb from "./firebase-service.js?v=7.3.14";

function vnd(n) {
  return Number(n || 0).toLocaleString("vi-VN") + "đ";
}

function fmtDate(ts) {
  const d = new Date(ts);
  const p = (x) => String(x).padStart(2, "0");
  return `${p(d.getDate())}/${p(d.getMonth() + 1)}/${d.getFullYear()}`;
}

export function createDefaultAdDraft(page, boostPost = null) {
  return {
    objective: "PAGE_VISITS", // PAGE_VISITS | POST_ENGAGEMENT | MESSAGES | PAGE_FOLLOWERS
    headline: `Ghé thăm ${page.name}`,
    bodyText: boostPost?.content?.trim() || page.bio?.trim() || `Theo dõi ${page.name} để không bỏ lỡ nội dung nổi bật nhất!`,
    imageUrl: boostPost?.imageUrl || "",
    ctaLabel: "Truy cập Trang",
    location: "Việt Nam",
    ageRange: "18 - 65+",
    gender: "Tất cả",
    dailyBudget: 50000,
    durationDays: 5,
    voucherCode: "",
    voucherPreview: null, // { code, discount, finalAmount }
    paymentMode: "BALANCE", // BALANCE | INSTALLMENT
    installmentMonths: 9
  };
}

// ============================================================================
// MAIN ROUTER FOR PAGES OVERLAY (HUB | DETAIL | OPTIONS | AD_CREATOR | AD_MANAGER)
// ============================================================================

export function buildFullPagesOverlayHtml(state, helpers) {
  const page = state.viewingPageId ? state.fanpages.find((p) => p.id === state.viewingPageId) : null;
  if (!page) return buildPagesHubHtml(state, helpers);
  if (state.pageSubScreen === "OPTIONS") return buildPageOptionsHtml(page, state, helpers);
  if (state.pageSubScreen === "AD_CREATOR") return buildPageAdCreatorHtml(page, state, helpers);
  if (state.pageSubScreen === "AD_MANAGER") return buildPageAdManagerHtml(page, state, helpers);
  return buildPageDetailHtml(page, state, helpers);
}

function buildPagesHubHtml(state, helpers) {
  const { esc, avatarHtml, liveSelf, isGuest } = helpers;
  const me = liveSelf();
  const guestCls = isGuest() ? "guest-locked" : "";
  const hubTab = state.pageHubTab || 0; // 0: Khám phá, 1: Trang của bạn, 2: Đang theo dõi
  const q = (state.pageSearch || "").trim().toLowerCase();

  const visible = state.fanpages.filter((p) => {
    if (hubTab === 1 && p.creatorId !== me.id) return false;
    if (hubTab === 2 && !(p.followerIds || []).includes(me.id)) return false;
    if (q && !(p.name || "").toLowerCase().includes(q) && !(p.category || "").toLowerCase().includes(q)) return false;
    return true;
  });

  return `
    <div class="overlay-page"><div class="overlay-inner">
      <div class="overlay-header">
        <button class="hdr-btn" id="pg-ov-close"><span class="material-symbols-rounded">arrow_back</span></button>
        <strong style="flex:1;font-size:20px;">Trang</strong>
        <button class="btn btn-primary btn-sm ${guestCls}" id="btn-create-page">+ Tạo Trang</button>
      </div>
      <div class="page-body">
        <div class="chips-row">
          <button class="chip ${hubTab === 0 ? "active" : ""}" data-pgh-tab="0">Khám phá</button>
          <button class="chip ${hubTab === 1 ? "active" : ""}" data-pgh-tab="1">Trang của bạn</button>
          <button class="chip ${hubTab === 2 ? "active" : ""}" data-pgh-tab="2">Đang theo dõi</button>
        </div>
        <input id="pg-hub-search" class="input" placeholder="🔍 Tìm kiếm Trang, thương hiệu, danh mục..." value="${esc(state.pageSearch || "")}" />
        ${visible.map((p) => {
          const following = (p.followerIds || []).includes(me.id);
          return `
            <div class="card card-pad" style="display:flex;align-items:center;gap:12px;">
              <div style="cursor:pointer;" data-open-page="${esc(p.id)}">${avatarHtml(p.avatarUrl || "🚩", 52)}</div>
              <div style="flex:1;cursor:pointer;min-width:0;" data-open-page="${esc(p.id)}">
                <div style="font-weight:700;font-size:15px;">${esc(p.name)} ${p.isVerified ? `<span class="material-symbols-rounded verified-icon">verified</span>` : ""}</div>
                <div style="font-size:12px;color:var(--text-muted);">${esc(p.category)}</div>
                <div style="font-size:11.5px;color:var(--text-muted);">${((p.followerIds?.length || 0) + (p.boostedFollowers || 0)).toLocaleString("vi-VN")} người theo dõi</div>
              </div>
              <button class="btn ${following ? "btn-soft" : "btn-primary"} btn-xs ${guestCls}" data-follow-page="${esc(p.id)}">${following ? "Đang theo dõi" : "Theo dõi"}</button>
            </div>`;
        }).join("") || `<div class="card card-pad" style="text-align:center;color:var(--text-muted);padding:32px;">Chưa có Trang nào.</div>`}
      </div>
    </div></div>`;
}

// ============================================================================
// SCREENSHOT 4: CHI TIẾT TRANG (FACEBOOK FANPAGE DETAIL)
// ============================================================================

function buildPageDetailHtml(page, state, helpers) {
  const { esc, avatarHtml, formatTime, liveSelf, isGuest } = helpers;
  const me = liveSelf();
  const guestCls = isGuest() ? "guest-locked" : "";
  const isOwner = page.creatorId === me.id || me.role === "ADMIN";
  const following = (page.followerIds || []).includes(me.id);
  const totalFollowers = (page.followerIds?.length || 0) + (page.boostedFollowers || 0);
  const adsCount = (state.pageAds || []).length;
  const subTab = state.pageDetailTab || 0; // 0: Tất cả, 1: Ảnh, 2: Reels, 3: Lượt nhắc
  const posts = subTab === 1 ? state.fanpagePosts.filter((x) => x.imageUrl) : state.fanpagePosts;

  return `
    <div class="overlay-page"><div class="overlay-inner">
      <div style="position:relative;height:165px;background:linear-gradient(135deg,#334155,#64748b);overflow:hidden;">
        ${page.coverUrl ? `<img src="${esc(page.coverUrl)}" style="width:100%;height:100%;object-fit:cover;" />` : ""}
        <div style="position:absolute;top:0;left:0;right:0;display:flex;align-items:center;justify-content:space-between;padding:10px 12px;background:linear-gradient(180deg,rgba(0,0,0,0.5),transparent);">
          <button class="hdr-btn" id="pg-ov-close" style="color:#fff;background:rgba(0,0,0,0.35);"><span class="material-symbols-rounded">arrow_back</span></button>
          <div style="display:flex;gap:6px;">
            <button class="hdr-btn" id="pg-btn-options" style="color:#fff;background:rgba(0,0,0,0.35);"><span class="material-symbols-rounded">more_horiz</span></button>
            <button class="hdr-btn" id="pg-btn-share" style="color:#fff;background:rgba(0,0,0,0.35);"><span class="material-symbols-rounded">share</span></button>
          </div>
        </div>
      </div>

      <div style="background:var(--surface);border-bottom:1px solid var(--border);padding:0 14px 14px;">
        <div style="display:flex;flex-direction:column;align-items:center;margin-top:-54px;position:relative;z-index:2;">
          <div style="position:relative;border:4px solid var(--surface);border-radius:50%;">
            ${avatarHtml(page.avatarUrl || "🚩", 104)}
            ${isOwner ? `
              <label style="position:absolute;bottom:2px;right:2px;width:30px;height:30px;border-radius:50%;background:var(--surface-2);border:2px solid var(--surface);display:flex;align-items:center;justify-content:center;cursor:pointer;">
                <span class="material-symbols-rounded" style="font-size:16px;">photo_camera</span>
                <input type="file" id="pg-avatar-upload" accept="image/*" hidden />
              </label>` : ""}
          </div>
          <div style="margin-top:8px;font-size:22px;font-weight:800;font-style:italic;display:flex;align-items:center;">
            ${esc(page.name)}${page.isVerified ? `<span class="material-symbols-rounded verified-icon" style="font-size:20px;">verified</span>` : ""}
          </div>
          <div style="font-size:13px;color:var(--text-muted);">${esc(page.category)}</div>
          <div style="font-size:13px;margin-top:4px;"><strong>${totalFollowers.toLocaleString("vi-VN")}</strong> <span style="color:var(--text-muted);">người theo dõi •</span> <strong>0</strong> <span style="color:var(--text-muted);">đang theo dõi</span></div>

          <div style="display:grid;grid-template-columns:1fr 1fr;gap:8px;width:100%;margin-top:14px;">
            <button class="btn ${following ? "btn-soft" : "btn-primary"} ${guestCls}" data-follow-page="${esc(page.id)}">
              <span class="material-symbols-rounded" style="font-size:18px;">${following ? "check" : "library_add"}</span> ${following ? "Đang theo dõi" : "Theo dõi"}
            </button>
            <button class="btn btn-soft" id="pg-btn-message">
              <span class="material-symbols-rounded" style="font-size:18px;">chat</span> Nhắn tin
            </button>
          </div>
        </div>

        ${isOwner ? `
          <div class="card-inner" style="margin-top:14px;">
            <div style="font-weight:800;font-size:14.5px;margin-bottom:4px;">Quyền truy cập nhanh của quản trị viên</div>
            <div style="font-size:12px;color:var(--text-muted);margin-bottom:10px;">Bạn có thể quảng bá hoặc quảng cáo bài viết cho Trang <strong>${esc(page.name)}</strong>.</div>
            <div class="sec-row" id="pg-quick-ad" style="padding:10px 4px;border-color:var(--border);">
              <div style="display:flex;gap:10px;align-items:center;">
                <span class="material-symbols-rounded">campaign</span>
                <div><div style="font-weight:700;">Quảng cáo</div><div style="font-size:11.5px;color:var(--text-muted);">Dùng văn bản, ảnh hoặc video để tạo quảng cáo quảng bá Trang của bạn.</div></div>
              </div>
              <span class="material-symbols-rounded" style="color:var(--text-muted);">chevron_right</span>
            </div>
            <div class="sec-row" id="pg-quick-visit" style="padding:10px 4px;border:none;">
              <div style="display:flex;gap:10px;align-items:center;">
                <span class="material-symbols-rounded">flag</span>
                <div><div style="font-weight:700;">Thu hút mọi người truy cập vào Trang của bạn</div><div style="font-size:11.5px;color:var(--text-muted);">Tăng lưu lượng truy cập & người theo dõi Trang.</div></div>
              </div>
              <span class="material-symbols-rounded" style="color:var(--text-muted);">chevron_right</span>
            </div>
            <div style="display:grid;grid-template-columns:1fr 1fr;gap:8px;margin-top:10px;">
              <button class="btn btn-outline btn-sm" id="pg-btn-new-post" style="color:#60a5fa;">✏️ Đăng bài Trang</button>
              <button class="btn btn-soft btn-sm" id="pg-btn-ad-mgr" style="color:#60a5fa;">📊 Quản lý QC (${adsCount})</button>
            </div>
          </div>` : ""}

        <div class="chips-row" style="margin-top:14px;">
          ${["Tất cả", "Ảnh", "Reels", "Lượt nhắc"].map((l, i) => `<button class="chip ${subTab === i ? "active" : ""}" data-pgd-tab="${i}">${l}</button>`).join("")}
        </div>
      </div>

      <div class="page-body">
        <div class="card card-pad">
          <div style="font-weight:800;font-size:15px;margin-bottom:6px;">Xem nhanh</div>
          <div style="font-size:13px;color:var(--text-muted);">☆ Chưa đánh giá</div>
          ${page.bio ? `<div style="font-size:13.5px;margin-top:6px;">💬 ${esc(page.bio)}</div>` : ""}
        </div>

        <div style="display:flex;justify-content:space-between;align-items:center;padding:0 4px;">
          <strong style="font-size:15px;">Tất cả bài viết</strong>
          ${isOwner ? `<button id="pg-inline-post" style="border:none;background:transparent;color:var(--primary);font-weight:700;cursor:pointer;">+ Đăng bài</button>` : ""}
        </div>

        ${posts.map((fp) => {
          const liked = (fp.likedBy || []).includes(me.id);
          const likes = (fp.likedBy?.length || 0) + (fp.boostedLikes || 0);
          return `
            <div class="card">
              <div class="post-header">
                ${avatarHtml(page.avatarUrl || "🚩", 38)}
                <div style="flex:1;">
                  <div style="font-weight:700;">${esc(page.name)}</div>
                  <div style="font-size:11.5px;color:var(--text-muted);">${formatTime(fp.timestamp)} • 🌐 ${adsCount > 0 ? `• <span style="color:#38bdf8;font-weight:700;">📢 Đang quảng cáo</span>` : ""}</div>
                </div>
              </div>
              ${fp.content ? `<div class="post-content">${esc(fp.content)}</div>` : ""}
              ${fp.imageUrl ? `<img class="post-image" src="${esc(fp.imageUrl)}" data-zoom-img="${esc(fp.imageUrl)}" />` : ""}
              ${isOwner ? `
                <div style="display:flex;align-items:center;justify-content:space-between;padding:8px 14px;border-top:1px solid var(--border);">
                  <span style="font-size:12px;color:var(--text-muted);">Bài viết có thể quảng bá</span>
                  <button class="btn btn-primary btn-xs" data-boost-post="${esc(fp.id)}">Quảng cáo bài viết</button>
                </div>` : ""}
              <div class="post-stats"><span>${likes > 0 ? `👍 ${likes.toLocaleString("vi-VN")}` : ""}</span><span></span></div>
              <div class="post-actions">
                <button class="post-action-btn ${liked ? "liked" : ""} ${guestCls}" data-like-pagepost="${esc(fp.id)}">👍 ${liked ? "Đã thích" : "Thích"}</button>
                <button class="post-action-btn ${guestCls}" data-guest-only-action="1">💬 Bình luận</button>
                <button class="post-action-btn ${guestCls}" data-share-pagepost="${esc(fp.id)}">↗ Chia sẻ</button>
              </div>
            </div>`;
        }).join("") || `<div class="card card-pad" style="text-align:center;color:var(--text-muted);">Trang chưa có bài viết nào.</div>`}
      </div>
    </div></div>`;
}

// ============================================================================
// SCREENSHOT 1: MENU ⋯ CỦA TRANG (PAGE OPTIONS)
// ============================================================================

function buildPageOptionsHtml(page, state, helpers) {
  const { esc, liveSelf } = helpers;
  const me = liveSelf();
  const isOwner = page.creatorId === me.id || me.role === "ADMIN";
  const adsCount = (state.pageAds || []).length;

  return `
    <div class="overlay-page"><div class="overlay-inner">
      <div class="overlay-header">
        <button class="hdr-btn" id="pg-sub-back"><span class="material-symbols-rounded">arrow_back</span></button>
        <strong style="flex:1;text-align:center;font-size:17px;font-style:italic;padding-right:38px;">${esc(page.name)}</strong>
      </div>
      <div class="page-body">
        <div style="font-weight:800;font-size:16px;">Chia sẻ</div>
        <div class="sec-group">
          <div class="sec-row" id="pgo-copy-link"><div style="display:flex;gap:12px;align-items:center;"><span class="material-symbols-rounded">link</span><span>Liên kết đến Trang của <em>${esc(page.name)}</em></span></div></div>
          <div class="sec-row" id="pgo-share-feed"><div style="display:flex;gap:12px;align-items:center;"><span class="material-symbols-rounded">share</span><span>Chia sẻ trang cá nhân</span></div></div>
        </div>

        ${isOwner ? `
          <div style="font-weight:800;font-size:16px;color:var(--primary);margin-top:8px;">Quản lý Trang</div>
          <div class="sec-group">
            <div class="sec-row" id="pgo-ad-mgr"><div style="display:flex;gap:12px;align-items:center;color:var(--primary);"><span class="material-symbols-rounded">campaign</span><strong>Trình quản lý quảng cáo (${adsCount})</strong></div></div>
            <div class="sec-row" id="pgo-tick"><div style="display:flex;gap:12px;align-items:center;color:var(--primary);"><span class="material-symbols-rounded">verified</span><strong>${page.isVerified ? "Trang đã có tick xanh ✓" : "Mua Tick xanh cho Trang (150.000đ)"}</strong></div></div>
            <div class="sec-row" id="pgo-edit-info"><div style="display:flex;gap:12px;align-items:center;"><span class="material-symbols-rounded">edit</span><span>Chỉnh sửa thông tin Trang</span></div></div>
            <label class="sec-row" style="cursor:pointer;"><div style="display:flex;gap:12px;align-items:center;"><span class="material-symbols-rounded">photo_camera</span><span>Đổi ảnh đại diện Trang</span></div><input type="file" id="pg-avatar-upload" accept="image/*" hidden /></label>
            <label class="sec-row" style="cursor:pointer;"><div style="display:flex;gap:12px;align-items:center;"><span class="material-symbols-rounded">image</span><span>Đổi ảnh bìa Trang</span></div><input type="file" id="pg-cover-upload" accept="image/*" hidden /></label>
            <div class="sec-row" id="pgo-delete"><div style="display:flex;gap:12px;align-items:center;color:var(--danger);"><span class="material-symbols-rounded">delete_forever</span><strong>Xóa Trang vĩnh viễn</strong></div></div>
          </div>` : ""}
      </div>
    </div></div>`;
}

// ============================================================================
// SCREENSHOTS 2 & 3: TẠO QUẢNG CÁO TRANG (5-SECTION AD BUILDER + LIVE PREVIEW)
// ============================================================================

function buildPageAdCreatorHtml(page, state, helpers) {
  const { esc, avatarHtml } = helpers;
  const d = state.adDraft || createDefaultAdDraft(page);
  const w = state.wallet;
  const baseBudget = d.dailyBudget * d.durationDays;
  const effectivePay = d.voucherPreview ? d.voucherPreview.finalAmount : baseBudget;
  const reachMin = Math.round(d.dailyBudget / 45);
  const reachMax = Math.round(d.dailyBudget / 18);
  const rate = fb.INSTALLMENT_RATES[d.installmentMonths] || 0.5;
  const interest = Math.round((effectivePay * rate) / 100);
  const totalDebt = effectivePay + interest;
  const monthly = Math.ceil(totalDebt / d.installmentMonths);
  const firstDue = fmtDate(Date.now() + 30 * 86400000);

  return `
    <div class="overlay-page"><div class="overlay-inner" style="padding-bottom:84px;">
      <div class="overlay-header">
        <button class="hdr-btn" id="pg-sub-back"><span class="material-symbols-rounded">arrow_back</span></button>
        <span class="material-symbols-rounded" style="color:var(--primary);">campaign</span>
        <div>
          <div style="font-weight:800;font-size:16px;">Tạo quảng cáo Trang</div>
          <div style="font-size:12px;color:var(--text-muted);">${esc(page.name)}</div>
        </div>
      </div>

      <div class="page-body">
        <div style="font-weight:800;font-size:14.5px;">1. Mục tiêu quảng cáo</div>
        <div class="chips-row">
          ${[
            ["PAGE_VISITS", "Thu hút truy cập Trang"],
            ["POST_ENGAGEMENT", "Tăng tương tác bài viết"],
            ["MESSAGES", "Nhận thêm tin nhắn"],
            ["PAGE_FOLLOWERS", "Tăng người theo dõi"]
          ].map(([k, l]) => `<button class="chip ${d.objective === k ? "active" : ""}" data-ad-obj="${k}">${l}</button>`).join("")}
        </div>

        <div style="font-weight:800;font-size:14.5px;margin-top:4px;">2. Nội dung quảng cáo</div>
        <div class="form-group"><label class="form-label">Tiêu đề nổi bật</label><input id="ad-in-hl" class="input" value="${esc(d.headline)}" /></div>
        <div class="form-group"><label class="form-label">Văn bản chính của quảng cáo</label><textarea id="ad-in-bd" class="textarea">${esc(d.bodyText)}</textarea></div>
        <label class="btn btn-outline btn-full" style="color:#38bdf8;">
          🖼️ ${d.imageUrl ? "Đổi ảnh quảng cáo (đã chọn ✓)" : "Chọn ảnh quảng cáo"}
          <input type="file" id="ad-in-img" accept="image/*" hidden />
        </label>

        <div style="font-weight:700;font-size:13px;margin-top:4px;">Nút kêu gọi hành động (CTA)</div>
        <div class="chips-row">
          ${["Truy cập Trang", "Tìm hiểu thêm", "Nhắn tin ngay", "Theo dõi Trang"].map((c) => `<button class="chip ${d.ctaLabel === c ? "active" : ""}" data-ad-cta="${esc(c)}">${esc(c)}</button>`).join("")}
        </div>

        <div style="font-weight:800;font-size:14.5px;margin-top:4px;">3. Đối tượng mục tiêu</div>
        <div style="display:grid;grid-template-columns:1fr 1fr;gap:8px;">
          <div><label class="form-label">Vị trí</label><input id="ad-in-loc" class="input" value="${esc(d.location)}" /></div>
          <div><label class="form-label">Độ tuổi</label><input id="ad-in-age" class="input" value="${esc(d.ageRange)}" /></div>
        </div>
        <div class="chips-row">
          ${["Tất cả", "Nam", "Nữ"].map((g) => `<button class="chip ${d.gender === g ? "active" : ""}" data-ad-gen="${g}">${g}</button>`).join("")}
        </div>

        <div style="font-weight:800;font-size:14.5px;margin-top:4px;">4. Ngân sách & Thanh toán</div>
        <div class="card card-pad">
          <div style="display:flex;justify-content:space-between;font-weight:700;margin-bottom:6px;">
            <span>Ngân sách mỗi ngày</span><span style="color:#38bdf8;">${vnd(d.dailyBudget)}</span>
          </div>
          <input id="ad-sl-budget" type="range" min="10000" max="500000" step="10000" value="${d.dailyBudget}" style="width:100%;accent-color:var(--primary);margin-bottom:14px;" />

          <div style="display:flex;justify-content:space-between;font-weight:700;margin-bottom:6px;">
            <span>Thời lượng chạy</span><span style="color:#38bdf8;">${d.durationDays} ngày</span>
          </div>
          <input id="ad-sl-days" type="range" min="1" max="30" step="1" value="${d.durationDays}" style="width:100%;accent-color:var(--primary);margin-bottom:12px;" />

          <div style="font-size:12.5px;color:#38bdf8;font-weight:700;margin-bottom:12px;">
            📊 Ước tính tiếp cận: ${reachMin} - ${reachMax} người / ngày
          </div>

          <div style="display:flex;gap:8px;margin-bottom:10px;">
            <input id="ad-in-voucher" class="input" placeholder="🎟️ Mã Voucher giảm giá (nếu có)" value="${esc(d.voucherCode)}" style="text-transform:uppercase;" />
            <button class="btn btn-soft btn-sm" id="ad-apply-voucher" style="white-space:nowrap;">Áp dụng</button>
          </div>
          ${d.voucherPreview ? `<div style="font-size:12px;color:var(--emerald);font-weight:700;margin-bottom:8px;">✓ Đã áp mã ${esc(d.voucherPreview.code)}: giảm -${vnd(d.voucherPreview.discount)}</div>` : ""}

          <div style="display:flex;justify-content:space-between;font-weight:700;margin-bottom:4px;">
            <span>Tiền cần thanh toán:</span><span style="color:#38bdf8;font-size:16px;">${vnd(effectivePay)}</span>
          </div>
          <div style="display:flex;justify-content:space-between;font-size:12.5px;color:var(--text-muted);margin-bottom:12px;">
            <span>Số dư ví hiện tại:</span><strong style="color:#38bdf8;">${vnd(w.balanceVnd)}</strong>
          </div>

          <div style="font-weight:700;font-size:13px;margin-bottom:8px;">Phương thức thanh toán:</div>
          <div style="display:grid;grid-template-columns:1fr 1fr;gap:8px;margin-bottom:12px;">
            <button class="chip ${d.paymentMode === "BALANCE" ? "active" : ""}" style="justify-content:center;" data-ad-pm="BALANCE">Trừ trực tiếp ví</button>
            <button class="chip ${d.paymentMode === "INSTALLMENT" ? "active" : ""}" style="justify-content:center;" data-ad-pm="INSTALLMENT">Ghi nợ trả góp</button>
          </div>

          ${d.paymentMode === "INSTALLMENT" ? `
            <div style="font-weight:700;font-size:12.5px;margin-bottom:8px;">Chọn kỳ hạn trả góp (theo tháng + lãi suất):</div>
            <div class="chips-row" style="margin-bottom:10px;">
              ${[1, 3, 5, 7, 9].map((m) => `<button class="chip ${d.installmentMonths === m ? "active" : ""}" data-ad-mo="${m}">${m}T (${fb.INSTALLMENT_RATES[m]}%)</button>`).join("")}
            </div>
            <div style="background:rgba(217,119,6,0.14);border:1px solid rgba(217,119,6,0.4);border-radius:12px;padding:12px;font-size:12.5px;color:#fbbf24;line-height:1.55;">
              <div><strong>Kỳ hạn ${d.installmentMonths} tháng • Lãi suất ${rate}% (+${vnd(interest)})</strong></div>
              <div>• Tổng phải trả: <strong>${vnd(totalDebt)}</strong> (~${vnd(monthly)}/tháng)</div>
              <div>• Hạn trả kỳ đầu: <strong>${firstDue}</strong> (mỗi tháng tính từ ngày trả góp, không quá 30 ngày). Trễ hạn quá 1 ngày sẽ tạm thời hạn chế các tính năng liên quan đến tiền.</div>
            </div>` : ""}
        </div>

        <div style="font-weight:800;font-size:14.5px;margin-top:4px;">5. Xem trước trên Bảng tin</div>
        <div class="card">
          <div class="post-header">
            ${avatarHtml(page.avatarUrl || "🚩", 40)}
            <div style="flex:1;">
              <div style="font-weight:700;font-style:italic;">${esc(page.name)}</div>
              <div style="font-size:11.5px;color:var(--text-muted);">Được tài trợ • 🌐</div>
            </div>
            <span class="material-symbols-rounded" style="color:var(--primary);">campaign</span>
          </div>
          <div class="post-content">${esc(d.bodyText)}</div>
          ${d.imageUrl ? `<img class="post-image" src="${esc(d.imageUrl)}" />` : ""}
          <div style="display:flex;align-items:center;justify-content:space-between;padding:12px 14px;background:var(--surface-2);">
            <div style="min-width:0;padding-right:10px;">
              <div style="font-size:11px;color:var(--text-muted);text-transform:uppercase;">${esc(page.name)}</div>
              <div style="font-weight:800;font-size:14px;">${esc(d.headline)}</div>
            </div>
            <span class="btn btn-primary btn-xs">${esc(d.ctaLabel)}</span>
          </div>
        </div>
      </div>

      <div style="position:fixed;bottom:0;left:0;right:0;padding:10px 14px;background:var(--surface);border-top:1px solid var(--border);z-index:20;">
        <div style="max-width:612px;margin:0 auto;">
          <button class="btn btn-primary btn-full" id="ad-submit-final" style="padding:12px;font-size:14.5px;">
            📢 ${d.paymentMode === "INSTALLMENT" ? `Ghi nợ ${vnd(totalDebt)} (${d.installmentMonths}T)` : `Trừ ${vnd(effectivePay)} & Quảng cáo ngay`}
          </button>
        </div>
      </div>
    </div></div>`;
}

// ============================================================================
// TRÌNH QUẢN LÝ QUẢNG CÁO (ADS MANAGER)
// ============================================================================

function buildPageAdManagerHtml(page, state, helpers) {
  const { esc, formatTime } = helpers;
  const ads = state.pageAds || [];
  return `
    <div class="overlay-page"><div class="overlay-inner">
      <div class="overlay-header">
        <button class="hdr-btn" id="pg-sub-back"><span class="material-symbols-rounded">arrow_back</span></button>
        <strong style="flex:1;font-size:17px;">📢 Quản lý quảng cáo (${ads.length})</strong>
        <button class="btn btn-primary btn-xs" id="pg-mgr-new-ad">+ Tạo QC</button>
      </div>
      <div class="page-body">
        ${ads.map((a) => `
          <div class="card card-pad">
            <div style="display:flex;justify-content:space-between;align-items:center;margin-bottom:4px;">
              <strong>${esc(a.headline || page.name)}</strong>
              <span style="font-size:11px;font-weight:800;padding:2px 8px;border-radius:99px;background:${a.status === "ACTIVE" ? "rgba(16,185,129,0.2)" : "rgba(148,163,184,0.2)"};color:${a.status === "ACTIVE" ? "var(--emerald)" : "var(--text-muted)"};">${a.status === "ACTIVE" ? "Đang chạy" : "Tạm dừng"}</span>
            </div>
            <div style="font-size:12.5px;color:var(--text-muted);margin-bottom:6px;">${esc(a.bodyText || "")}</div>
            <div style="font-size:12px;color:#38bdf8;font-weight:700;margin-bottom:10px;">Ngân sách: ${vnd(a.budgetVnd)} • Lượt xem: ${a.impressions || 0} • Click: ${a.clicks || 0} • ${formatTime(a.createdAt)}</div>
            <div style="display:flex;gap:8px;">
              <button class="btn btn-soft btn-xs" data-ad-toggle="${esc(a.id)}">${a.status === "ACTIVE" ? "Tạm dừng" : "Chạy lại"}</button>
              <button class="btn btn-outline btn-xs" style="color:var(--danger);" data-ad-del="${esc(a.id)}">Xóa QC</button>
            </div>
          </div>`).join("") || `<div class="card card-pad" style="text-align:center;padding:34px;color:var(--text-muted);">Trang chưa có chiến dịch quảng cáo nào.</div>`}
      </div>
    </div></div>`;
}
