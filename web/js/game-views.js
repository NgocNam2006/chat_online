import * as fb from "./firebase-service.js?v=7.3.14";

function vnd(n) {
  return Number(n || 0).toLocaleString("vi-VN") + "đ";
}

function fmtDateTime(ts) {
  if (!ts) return "";
  const d = new Date(ts);
  const pad = (x) => String(x).padStart(2, "0");
  return `${pad(d.getHours())}:${pad(d.getMinutes())}:${pad(d.getSeconds())} ${pad(d.getDate())}/${pad(d.getMonth() + 1)}`;
}

function fmtHM(ts) {
  if (!ts) return "";
  const d = new Date(ts);
  const pad = (x) => String(x).padStart(2, "0");
  return `${pad(d.getHours())}:${pad(d.getMinutes())}`;
}

export function renderDiceCubeHtml(value, isRolling = false) {
  const v = Number(value) || 1;
  const pipColor = v === 1 || v === 4 ? "#dc2626" : "#111827";
  const pipMap = {
    1: [4],
    2: [0, 8],
    3: [0, 4, 8],
    4: [0, 2, 6, 8],
    5: [0, 2, 4, 6, 8],
    6: [0, 2, 3, 5, 6, 8]
  };
  const active = new Set(pipMap[v] || [4]);
  const bg = isRolling ? "#fef3c7" : "#f8fafc";
  const border = isRolling ? "#f59e0b" : "#cbd5e1";
  let cells = "";
  for (let i = 0; i < 9; i++) {
    const isBig = v === 1 && i === 4;
    const sz = isBig ? 15 : 10;
    cells += `<div style="display:flex;align-items:center;justify-content:center;">
      <span style="width:${sz}px;height:${sz}px;border-radius:50%;background:${active.has(i) ? pipColor : "transparent"};display:block;"></span>
    </div>`;
  }
  return `<div style="width:62px;height:62px;border-radius:14px;background:${bg};border:2px solid ${border};box-shadow:0 6px 14px rgba(0,0,0,0.4);padding:7px;display:grid;grid-template-columns:repeat(3,1fr);grid-template-rows:repeat(3,1fr);">${cells}</div>`;
}

export function buildGamesOverlayHtml(state, helpers) {
  const { esc, avatarHtml, liveSelf } = helpers;
  const me = liveSelf();
  const w = state.wallet || { balanceVnd: 0, debtVnd: 0, isOverdueBadDebt: false };
  const g = state.doden;
  const isRestricted = Boolean(w.isOverdueBadDebt);
  const shortNo = g.roundId % 100000;
  const dice = g.displayDice || [3, 4, 5];
  const total = dice.reduce((a, b) => a + b, 0);
  const isTaiRes = total >= 11;
  const parsedAmt = Math.floor(Number(String(g.betInput || "").replace(/[^0-9]/g, "") || 0));
  const quickChips = [1000, 5000, 10000, 50000, 100000, 500000];
  const betHistory = (state.walletTx || []).filter((t) => (t.title || "").toLowerCase().includes("đỏ đen"));

  const statusText =
    g.phase === "BETTING" ? `ĐANG ĐẶT CƯỢC • ${g.countdownSec}s` :
    g.phase === "ROLLING" ? "ĐANG VĂNG XÍ NGẦU..." :
    `KẾT QUẢ: ${isTaiRes ? "TÀI" : "XỈU"} (${total})`;
  const statusColor =
    g.phase === "BETTING" ? (g.countdownSec <= 3 ? "#ef4444" : "#10b981") :
    g.phase === "ROLLING" ? "#f59e0b" :
    (isTaiRes ? "#ef4444" : "#38bdf8");

  const canBet = g.phase === "BETTING" && !g.isPlacingBet && !isRestricted && parsedAmt >= 1000 && Number(w.balanceVnd || 0) >= parsedAmt;

  return `
    <div class="overlay-page" style="background:#0b1120;color:#fff;">
      <div class="overlay-inner" style="background:#0b1120;color:#fff;">
        <div class="overlay-header" style="background:#111827;border-bottom:1px solid #1f2937;">
          <button class="hdr-btn" id="games-ov-close" style="color:#fff;"><span class="material-symbols-rounded">arrow_back</span></button>
          <span class="material-symbols-rounded" style="color:#ef4444;">sports_esports</span>
          <div style="flex:1;min-width:0;">
            <div style="font-weight:800;font-size:16px;color:#fff;">Trò chơi • Đỏ Đen Online</div>
            <div style="font-size:11.5px;color:#94a3b8;">Đồng bộ toàn server • ${fb.DODEN_CONFIG.BETTING_SECONDS} giây / phiên</div>
          </div>
          <div style="background:rgba(16,185,129,0.18);border:1px solid rgba(16,185,129,0.5);color:#10b981;border-radius:99px;padding:4px 10px;font-size:12px;font-weight:800;white-space:nowrap;">
            💰 ${vnd(w.balanceVnd)}
          </div>
        </div>

        <div class="page-body" style="padding:12px;display:flex;flex-direction:column;gap:12px;">
          <!-- THÔNG BÁO TỔNG ĐỎ ĐEN >= 50 TRIỆU -->
          <div style="border-radius:16px;border:1.5px solid rgba(250,204,21,0.65);background:linear-gradient(90deg,#451a03,#78350f,#450a0a);padding:12px;">
            <div style="display:flex;align-items:center;gap:6px;color:#fde047;font-weight:800;font-size:12px;margin-bottom:6px;">
              <span class="material-symbols-rounded" style="font-size:19px;">campaign</span>
              <span>THÔNG BÁO TỔNG ĐỎ ĐEN (≥ 50.000.000đ)</span>
            </div>
            ${g.announcements.length === 0 ? `
              <div style="font-size:12px;color:rgba(254,243,199,0.85);">Chưa có đại gia nào cược hoặc thắng trên 50.000.000đ. Hãy là người đầu tiên lên bảng vàng!</div>
            ` : g.announcements.slice(0, 3).map((a) => `
              <div style="background:rgba(0,0,0,0.3);border-radius:10px;padding:7px 10px;margin-top:5px;">
                <div style="font-size:12px;font-weight:700;color:${a.type === "BIG_WIN" ? "#86efac" : "#fde68a"};">${esc(a.message)}</div>
                <div style="font-size:10px;color:rgba(253,230,138,0.65);margin-top:2px;">${fmtDateTime(a.timestamp)}</div>
              </div>
            `).join("")}
          </div>

          ${isRestricted ? `
            <div style="background:rgba(239,68,68,0.16);border:1px solid rgba(239,68,68,0.5);border-radius:14px;padding:12px;color:#fca5a5;font-size:12px;font-weight:700;">
              ⚠️ Tài khoản đang bị hạn chế do trễ hạn trả góp quá 1 ngày. Thanh toán đủ nợ ${vnd(w.debtVnd)} để tiếp tục đặt cược.
            </div>` : ""}

          <!-- BÀN XÍ NGẦU CHÍNH -->
          <div style="border-radius:20px;border:1.5px solid rgba(245,158,11,0.45);background:linear-gradient(180deg,#3b0a0a,#1f0a14,#0f172a);padding:16px;text-align:center;">
            <div style="display:flex;justify-content:space-between;align-items:center;margin-bottom:14px;">
              <span id="dd-round-no" style="background:rgba(255,255,255,0.12);color:#fde68a;border-radius:99px;padding:4px 10px;font-size:12px;font-weight:800;">PHIÊN #${shortNo}</span>
              <span id="dd-status-pill" style="background:${statusColor}33;border:1px solid ${statusColor};color:#fff;border-radius:99px;padding:4px 10px;font-size:12px;font-weight:800;">${statusText}</span>
            </div>

            <div id="dd-dice-row" style="display:flex;justify-content:center;gap:14px;margin:10px 0 14px;">
              ${dice.map((f) => renderDiceCubeHtml(f, g.phase === "ROLLING")).join("")}
            </div>

            <div id="dd-phase-foot">
              ${g.phase === "BETTING" ? `
                <div style="height:7px;background:rgba(255,255,255,0.14);border-radius:99px;overflow:hidden;margin-bottom:6px;">
                  <div id="dd-timer-bar" style="height:100%;width:${Math.round((g.countdownSec / fb.DODEN_CONFIG.BETTING_SECONDS) * 100)}%;background:${g.countdownSec <= 3 ? "#ef4444" : "#f59e0b"};transition:width 0.15s linear;"></div>
                </div>
                <div id="dd-timer-text" style="font-size:12px;color:#cbd5e1;font-weight:600;">Còn ${g.countdownSec} giây để đặt cược chung bàn...</div>
              ` : g.phase === "ROLLING" ? `
                <div style="font-size:14px;color:#fde68a;font-weight:800;">🎲 Xí ngầu đang lăn...</div>
              ` : `
                <div style="display:inline-block;background:${isTaiRes ? "#dc2626" : "#1d4ed8"};color:#fff;font-weight:800;font-size:14px;padding:7px 16px;border-radius:12px;">
                  ${isTaiRes ? "🔴 TÀI" : "⚫ XỈU"} • ${dice.join(" + ")} = ${total} ĐIỂM
                </div>
              `}
            </div>
          </div>

          ${g.lastSettlement ? `
            <div style="border-radius:12px;padding:11px;font-size:12.5px;font-weight:700;background:${g.lastSettlement.won ? "rgba(16,185,129,0.16)" : "rgba(239,68,68,0.16)"};border:1px solid ${g.lastSettlement.won ? "rgba(16,185,129,0.5)" : "rgba(239,68,68,0.5)"};color:${g.lastSettlement.won ? "#6ee7b7" : "#fca5a5"};">
              ${esc(g.lastSettlement.msg)}
            </div>` : ""}

          <!-- LỊCH SỬ CẦU CHUNG -->
          ${g.sharedHistory.length > 0 ? `
            <div style="background:#111827;border:1px solid #1f2937;border-radius:14px;padding:12px;">
              <div style="font-size:12px;font-weight:700;color:#94a3b8;margin-bottom:8px;">Lịch sử cầu chung (${g.sharedHistory.length} phiên gần nhất)</div>
              <div style="display:flex;gap:7px;overflow-x:auto;padding-bottom:2px;">
                ${g.sharedHistory.map((h) => `
                  <div style="display:flex;flex-direction:column;align-items:center;flex:0 0 auto;">
                    <div style="width:28px;height:28px;border-radius:50%;display:flex;align-items:center;justify-content:center;font-weight:800;font-size:12px;color:#fff;background:${h.isTai ? "#dc2626" : "#1e293b"};border:1px solid ${h.isTai ? "#fca5a5" : "#64748b"};">${h.isTai ? "T" : "X"}</div>
                    <div style="font-size:10px;color:#94a3b8;margin-top:2px;">${h.total}</div>
                  </div>
                `).join("")}
              </div>
            </div>` : ""}

          <!-- 2 CỬA CƯỢC TÀI & XỈU -->
          <div style="display:grid;grid-template-columns:1fr 1fr;gap:10px;">
            <div id="dd-pick-tai" style="cursor:pointer;border-radius:18px;padding:14px 10px;text-align:center;background:linear-gradient(180deg,#b91c1c,#dc2626);border:${g.selectedSide === "TAI" || (g.phase === "RESULT" && isTaiRes) ? "2.5px solid #facc15" : "1px solid rgba(255,255,255,0.18)"};">
              <div style="font-size:26px;font-weight:900;color:#fff;">TÀI</div>
              <div style="font-size:11.5px;color:rgba(255,255,255,0.85);font-weight:600;">11 – 18 điểm • x2</div>
              <div id="dd-tai-total" style="font-size:11px;color:#fde68a;font-weight:700;margin-top:4px;">Tổng bàn: ${vnd(g.liveRound.totalTaiVnd)} (${g.liveRound.taiBetsCount || 0})</div>
              <div style="margin-top:6px;display:inline-block;background:rgba(0,0,0,0.32);border-radius:99px;padding:4px 10px;font-size:11.5px;font-weight:700;color:${g.betOnTai > 0 ? "#86efac" : "#cbd5e1"};">
                ${g.betOnTai > 0 ? `Bạn cược: ${vnd(g.betOnTai)}` : "Chạm để chọn"}
              </div>
            </div>

            <div id="dd-pick-xiu" style="cursor:pointer;border-radius:18px;padding:14px 10px;text-align:center;background:linear-gradient(180deg,#1e293b,#0f172a);border:${g.selectedSide === "XIU" || (g.phase === "RESULT" && !isTaiRes) ? "2.5px solid #facc15" : "1px solid rgba(255,255,255,0.18)"};">
              <div style="font-size:26px;font-weight:900;color:#fff;">XỈU</div>
              <div style="font-size:11.5px;color:rgba(255,255,255,0.85);font-weight:600;">3 – 10 điểm • x2</div>
              <div id="dd-xiu-total" style="font-size:11px;color:#fde68a;font-weight:700;margin-top:4px;">Tổng bàn: ${vnd(g.liveRound.totalXiuVnd)} (${g.liveRound.xiuBetsCount || 0})</div>
              <div style="margin-top:6px;display:inline-block;background:rgba(0,0,0,0.32);border-radius:99px;padding:4px 10px;font-size:11.5px;font-weight:700;color:${g.betOnXiu > 0 ? "#86efac" : "#cbd5e1"};">
                ${g.betOnXiu > 0 ? `Bạn cược: ${vnd(g.betOnXiu)}` : "Chạm để chọn"}
              </div>
            </div>
          </div>

          <!-- ĐẶT CƯỢC + ALL IN -->
          <div style="background:#111827;border:1px solid #1f2937;border-radius:18px;padding:14px;">
            <div style="display:flex;justify-content:space-between;align-items:center;margin-bottom:10px;">
              <strong style="font-size:14px;color:#fff;">Mức cược (${g.selectedSide === "TAI" ? "Cửa TÀI" : "Cửa XỈU"})</strong>
              <button id="dd-allin-btn" class="btn btn-xs" style="background:#f59e0b;color:#111827;font-weight:800;border-radius:10px;padding:6px 12px;" ${Number(w.balanceVnd || 0) < 1000 || g.phase !== "BETTING" || isRestricted ? "disabled" : ""}>🔥 ALL IN</button>
            </div>
            <input id="dd-bet-input" type="number" min="1000" step="1000" class="input" style="background:#0b1120;color:#fff;border-color:#334155;margin-bottom:10px;" placeholder="Nhập số tiền cược (VNĐ)" value="${esc(g.betInput)}" />
            <div class="chips-row" style="margin-bottom:10px;">
              ${quickChips.map((c) => `<button class="chip ${parsedAmt === c ? "active" : ""}" data-dd-chip="${c}">${vnd(c)}</button>`).join("")}
            </div>
            <button id="dd-place-bet-btn" class="btn btn-primary btn-full" style="height:46px;font-weight:800;background:${g.selectedSide === "TAI" ? "#dc2626" : "#2563eb"};" ${canBet ? "" : "disabled"}>
              🎲 ${g.isPlacingBet ? "Đang đặt cược..." : g.phase !== "BETTING" ? "Đang khóa cược..." : parsedAmt > Number(w.balanceVnd || 0) ? "Số dư không đủ" : `ĐẶT CƯỢC ${g.selectedSide === "TAI" ? "TÀI" : "XỈU"} (${vnd(parsedAmt)})`}
            </button>
          </div>

          <!-- PHÒNG CHAT ĐỎ ĐEN -->
          <div style="background:#111827;border:1px solid #1f2937;border-radius:18px;padding:14px;">
            <div style="display:flex;align-items:center;gap:8px;margin-bottom:10px;">
              <span class="material-symbols-rounded" style="color:#38bdf8;font-size:19px;">chat</span>
              <strong style="font-size:14px;color:#fff;">Phòng Chat Đỏ Đen (${g.chatMessages.length})</strong>
            </div>
            <div id="dd-chat-list" style="background:#0b1120;border:1px solid #1e293b;border-radius:12px;padding:10px;min-height:110px;max-height:210px;overflow-y:auto;display:flex;flex-direction:column;gap:8px;margin-bottom:10px;">
              ${g.chatMessages.length === 0 ? `<div style="color:#64748b;font-size:12px;text-align:center;margin:auto;">Chưa có tin nhắn nào. Hãy giao lưu cùng người chơi khác!</div>` :
                g.chatMessages.map((m) => `
                  <div style="display:flex;gap:8px;align-items:flex-start;">
                    ${avatarHtml(m.senderAvatar, 26)}
                    <div style="flex:1;min-width:0;">
                      <div style="font-size:11.5px;">
                        <strong style="color:${m.senderId === me.id ? "#10b981" : "#38bdf8"};">${esc(m.senderName)}</strong>
                        <span style="color:#64748b;font-size:10px;margin-left:6px;">${fmtHM(m.timestamp)}</span>
                      </div>
                      <div style="font-size:12.5px;color:#e2e8f0;word-break:break-word;">${esc(m.content)}</div>
                    </div>
                  </div>
                `).join("")}
            </div>
            <form id="dd-chat-form" style="display:flex;gap:8px;">
              <input id="dd-chat-input" class="input" style="background:#0b1120;color:#fff;border-color:#334155;" maxlength="240" placeholder="Nhắn tin phòng Đỏ Đen..." value="${esc(g.chatDraft || "")}" />
              <button type="submit" class="btn btn-primary btn-sm" style="white-space:nowrap;">Gửi</button>
            </form>
          </div>

          <!-- LỊCH SỬ ĐẶT CƯỢC CÁ NHÂN -->
          <div style="background:#111827;border:1px solid #1f2937;border-radius:18px;padding:14px;">
            <div style="display:flex;align-items:center;gap:8px;margin-bottom:10px;">
              <span class="material-symbols-rounded" style="color:#f59e0b;font-size:19px;">history</span>
              <strong style="font-size:14px;color:#fff;">Lịch sử đặt cược (${betHistory.length})</strong>
            </div>
            ${betHistory.length === 0 ? `
              <div style="color:#94a3b8;font-size:12px;padding:6px 0;">Chưa có lịch sử đặt cược nào. Hãy chọn cửa TÀI hoặc XỈU để bắt đầu!</div>
            ` : `
              <div style="display:flex;flex-direction:column;gap:8px;">
                ${betHistory.slice(0, 30).map((tx) => {
                  const isWin = tx.type === "CREDIT";
                  return `
                    <div style="background:#0f172a;border:1px solid ${isWin ? "rgba(16,185,129,0.35)" : "#1e293b"};border-radius:12px;padding:9px 12px;display:flex;justify-content:space-between;align-items:center;gap:8px;">
                      <div style="flex:1;min-width:0;">
                        <div style="font-size:12.5px;font-weight:700;color:#fff;">${esc(tx.title)}</div>
                        ${tx.note ? `<div style="font-size:11.5px;color:#94a3b8;">${esc(tx.note)}</div>` : ""}
                        <div style="font-size:10.5px;color:#64748b;margin-top:2px;">${fmtDateTime(tx.timestamp)} • Số dư sau: ${vnd(tx.balanceAfterVnd)}</div>
                      </div>
                      <strong style="color:${isWin ? "#10b981" : "#ef4444"};white-space:nowrap;font-size:13px;">${isWin ? "+" : "-"}${vnd(tx.amountVnd)}</strong>
                    </div>`;
                }).join("")}
              </div>`}
          </div>
        </div>
      </div>
    </div>`;
}
