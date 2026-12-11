import { initializeApp, getApps } from "https://www.gstatic.com/firebasejs/10.12.2/firebase-app.js";
import {
  getFirestore,
  collection,
  doc,
  getDoc,
  getDocs,
  setDoc,
  addDoc,
  updateDoc,
  deleteDoc,
  query,
  where,
  orderBy,
  limit,
  onSnapshot,
  arrayUnion,
  arrayRemove,
  increment,
  runTransaction
} from "https://www.gstatic.com/firebasejs/10.12.2/firebase-firestore.js";

const API_KEY_STORAGE = "chat_online_firebase_apikey";
const SESSION_STORAGE = "chat_online_user_session";

export const PRICES = {
  VERIFY_USER: 100000,
  VERIFY_PAGE: 150000,
  FOLLOW: 100,
  LIKE: 50,
  SHARE: 1
};

let db = null;

export function getResolvedFirebaseConfig() {
  const base = (window.CHAT_ONLINE_CONFIG && window.CHAT_ONLINE_CONFIG.firebase) || {};
  const savedKey = localStorage.getItem(API_KEY_STORAGE) || "";
  const rawKey = (base.apiKey || "").trim();
  const effectiveKey =
    rawKey && !rawKey.includes("PASTE_YOUR_FIREBASE") ? rawKey : savedKey.trim();
  return {
    ...base,
    apiKey: effectiveKey,
    projectId: base.projectId || "calendar-b3db0",
    authDomain: base.authDomain || "calendar-b3db0.firebaseapp.com",
    storageBucket: base.storageBucket || "calendar-b3db0.appspot.com",
    messagingSenderId: base.messagingSenderId || "520431161544",
    appId: base.appId || "1:520431161544:android:e063d159830ea22a4d55fd"
  };
}

export function saveLocalApiKey(key) {
  localStorage.setItem(API_KEY_STORAGE, (key || "").trim());
}

export function initFirebase() {
  if (db) return db;
  const cfg = getResolvedFirebaseConfig();
  if (!cfg.apiKey) return null;
  const app = getApps().length ? getApps()[0] : initializeApp(cfg);
  db = getFirestore(app);
  return db;
}

export function getDb() {
  return db || initFirebase();
}

export async function hashPassword(raw) {
  const bytes = new TextEncoder().encode(raw);
  if (window.crypto && window.crypto.subtle) {
    const hashBuf = await window.crypto.subtle.digest("SHA-256", bytes);
    return Array.from(new Uint8Array(hashBuf))
      .map((b) => b.toString(16).padStart(2, "0"))
      .join("");
  }
  return sha256Fallback(raw);
}

function sha256Fallback(ascii) {
  const rr = (v, a) => (v >>> a) | (v << (32 - a));
  const pow = Math.pow, maxW = pow(2, 32);
  let res = "", words = [], len = ascii.length * 8, hash = [], k = [], pc = 0, comp = {};
  for (let c = 2; pc < 64; c++) {
    if (!comp[c]) {
      for (let i = 0; i < 313; i += c) comp[i] = c;
      hash[pc] = (pow(c, 0.5) * maxW) | 0;
      k[pc++] = (pow(c, 1 / 3) * maxW) | 0;
    }
  }
  ascii += "\x80";
  while ((ascii.length % 64) - 56) ascii += "\x00";
  for (let i = 0; i < ascii.length; i++) words[i >> 2] |= ascii.charCodeAt(i) << (((3 - i) % 4) * 8);
  words[words.length] = (len / maxW) | 0;
  words[words.length] = len;
  for (let j = 0; j < words.length; ) {
    const w = words.slice(j, (j += 16)), oh = hash;
    hash = hash.slice(0, 8);
    for (let i = 0; i < 64; i++) {
      const w15 = w[i - 15], w2 = w[i - 2], a = hash[0], e = hash[4];
      const t1 = hash[7] + (rr(e, 6) ^ rr(e, 11) ^ rr(e, 25)) + ((e & hash[5]) ^ (~e & hash[6])) + k[i] +
        (w[i] = i < 16 ? w[i] : (w[i - 16] + (rr(w15, 7) ^ rr(w15, 18) ^ (w15 >>> 3)) + w[i - 7] + (rr(w2, 17) ^ rr(w2, 19) ^ (w2 >>> 10))) | 0);
      const t2 = (rr(a, 2) ^ rr(a, 13) ^ rr(a, 22)) + ((a & hash[1]) ^ (a & hash[2]) ^ (hash[1] & hash[2]));
      hash = [(t1 + t2) | 0].concat(hash);
      hash[4] = (hash[4] + t1) | 0;
    }
    for (let i = 0; i < 8; i++) hash[i] = (hash[i] + oh[i]) | 0;
  }
  for (let i = 0; i < 8; i++) for (let j = 3; j + 1; j--) {
    const b = (hash[i] >> (j * 8)) & 255;
    res += (b < 16 ? "0" : "") + b.toString(16);
  }
  return res;
}

export function uuid() {
  if (crypto.randomUUID) return crypto.randomUUID();
  return "xxxxxxxx-xxxx-4xxx-yxxx-xxxxxxxxxxxx".replace(/[xy]/g, (c) => {
    const r = (Math.random() * 16) | 0;
    return (c === "x" ? r : (r & 0x3) | 0x8).toString(16);
  });
}

export function getSavedSession() {
  try {
    const raw = localStorage.getItem(SESSION_STORAGE);
    return raw ? JSON.parse(raw) : null;
  } catch { return null; }
}

export function setSavedSession(user) {
  if (!user) localStorage.removeItem(SESSION_STORAGE);
  else localStorage.setItem(SESSION_STORAGE, JSON.stringify(user));
}

export function parseUser(docSnap) {
  const d = docSnap.data() || {};
  return {
    id: docSnap.id,
    username: d.username || "",
    displayName: d.displayName || d.username || "Người dùng",
    email: d.email || "",
    avatarUrl: d.avatarUrl || "😀",
    coverUrl: d.coverUrl || "",
    thoughtNote: d.thoughtNote || "",
    bio: d.bio || "",
    currentCity: d.currentCity || "",
    hometown: d.hometown || "",
    relationshipStatus: d.relationshipStatus || "",
    education: d.education || "",
    gender: d.gender || "Chưa cập nhật",
    birthday: d.birthday || "",
    socialLinks: Array.isArray(d.socialLinks) ? d.socialLinks : [],
    friendIds: Array.isArray(d.friendIds) ? d.friendIds : [],
    followerIds: Array.isArray(d.followerIds) ? d.followerIds : [],
    boostedFollowers: Number(d.boostedFollowers || 0),
    blockedIds: Array.isArray(d.blockedIds) ? d.blockedIds : [],
    role: d.role || "USER",
    isBanned: Boolean(d.isBanned),
    isChatBanned: Boolean(d.isChatBanned),
    lastActive: Number(d.lastActive || 0),
    createdAt: Number(d.createdAt || Date.now())
  };
}

export function parseWallet(id, d = {}) {
  const debtVnd = Number(d.debtVnd || 0);
  const debtDueAt = Number(d.debtDueAt || 0);
  const badDebtFlag = Boolean(d.badDebtFlag);
  const isOverdueBadDebt = debtVnd > 0 && (badDebtFlag || (debtDueAt > 0 && Date.now() > debtDueAt + 86400000));
  return {
    userId: id,
    balanceVnd: Number(d.balanceVnd || 0),
    debtVnd,
    debtDueAt,
    debtMonthsTotal: Number(d.debtMonthsTotal || 0),
    debtMonthsRemaining: Number(d.debtMonthsRemaining || 0),
    debtMonthlyDueVnd: Number(d.debtMonthlyDueVnd || 0),
    debtInterestRatePercent: Number(d.debtInterestRatePercent || 0),
    badDebtFlag,
    isOverdueBadDebt,
    updatedAt: Number(d.updatedAt || 0)
  };
}

// ============================================================================
// AUTH
// ============================================================================

export async function loginOnline(identifier, password) {
  const firestore = getDb();
  const cleanId = identifier.trim().toLowerCase();
  if (!cleanId || !password) throw new Error("Vui lòng nhập đầy đủ tài khoản và mật khẩu");

  const byUser = await getDocs(query(collection(firestore, "users"), where("username", "==", cleanId), limit(1)));
  let userDoc = byUser.docs[0] || null;
  if (!userDoc && cleanId.includes("@")) {
    const byEmail = await getDocs(query(collection(firestore, "users"), where("email", "==", cleanId), limit(1)));
    userDoc = byEmail.docs[0] || null;
  }
  if (!userDoc) throw new Error("Tài khoản không tồn tại!");

  const d = userDoc.data();
  const hashed = await hashPassword(password);
  if (d.passwordHash !== hashed) throw new Error("Mật khẩu không chính xác!");
  if (d.isBanned) throw new Error("Tài khoản của bạn đã bị Quản trị viên khóa!");

  const account = parseUser(userDoc);
  setSavedSession(account);
  return account;
}

export async function registerOnline(username, displayName, email, password) {
  const firestore = getDb();
  const cleanUser = username.trim().toLowerCase().replace(/[^a-z0-9._]/g, "");
  const cleanName = displayName.trim();
  const cleanEmail = email.trim().toLowerCase();
  if (cleanUser.length < 3) throw new Error("Tên đăng nhập tối thiểu 3 ký tự");
  if (cleanName.length < 2) throw new Error("Tên hiển thị tối thiểu 2 ký tự");
  if (password.length < 6) throw new Error("Mật khẩu tối thiểu 6 ký tự");

  const existing = await getDocs(query(collection(firestore, "users"), where("username", "==", cleanUser), limit(1)));
  if (!existing.empty) throw new Error("Tên đăng nhập đã tồn tại!");
  if (cleanEmail) {
    const exEmail = await getDocs(query(collection(firestore, "users"), where("email", "==", cleanEmail), limit(1)));
    if (!exEmail.empty) throw new Error("Email này đã được sử dụng!");
  }

  const allCheck = await getDocs(query(collection(firestore, "users"), limit(1)));
  const role = allCheck.empty ? "ADMIN" : "USER";
  const newId = uuid();
  const now = Date.now();
  const payload = {
    username: cleanUser, passwordHash: await hashPassword(password), displayName: cleanName,
    email: cleanEmail, avatarUrl: "😀", coverUrl: "", thoughtNote: "", bio: "",
    currentCity: "", hometown: "", relationshipStatus: "", education: "",
    gender: "Chưa cập nhật", birthday: "", socialLinks: [], friendIds: [],
    followerIds: [], boostedFollowers: 0, blockedIds: [], role,
    isBanned: false, isChatBanned: false, lastActive: now, createdAt: now
  };
  await setDoc(doc(firestore, "users", newId), payload);
  const account = { id: newId, ...payload };
  setSavedSession(account);
  return account;
}

export async function loginAsGuestOnline() {
  const firestore = getDb();
  const cfgSnap = await getDoc(doc(firestore, "system", "config"));
  if (cfgSnap.exists() && cfgSnap.data().guestLoginEnabled === false) {
    throw new Error("Quản trị viên đã tạm tắt chế độ đăng nhập Khách!");
  }
  const suffix = Math.floor(1000 + Math.random() * 9000);
  const guestId = "guest_" + uuid();
  const now = Date.now();
  const payload = {
    username: `khach_${suffix}`, passwordHash: "", displayName: `Khách #${suffix}`,
    avatarUrl: "🧭", coverUrl: "", thoughtNote: "", bio: "", gender: "Chưa cập nhật",
    birthday: "", socialLinks: [], friendIds: [], followerIds: [], boostedFollowers: 0,
    blockedIds: [], role: "GUEST", isBanned: false, isChatBanned: false, lastActive: now, createdAt: now
  };
  await setDoc(doc(firestore, "users", guestId), payload);
  const account = { id: guestId, ...payload };
  setSavedSession(account);
  return account;
}

export async function deleteGuestAccountComplete(userId) {
  if (!userId) return;
  const firestore = getDb();
  if (!firestore) return;
  const del = (r) => deleteDoc(r).catch(() => {});
  await Promise.all([
    del(doc(firestore, "users", userId)),
    del(doc(firestore, "user_social_meta", userId)),
    del(doc(firestore, "user_security_meta", userId)),
    del(doc(firestore, "user_wallets", userId))
  ]);
  try {
    const out = await getDocs(query(collection(firestore, "friend_requests"), where("fromUserId", "==", userId)));
    out.docs.forEach((d) => deleteDoc(d.ref).catch(() => {}));
    const inc = await getDocs(query(collection(firestore, "friend_requests"), where("toUserId", "==", userId)));
    inc.docs.forEach((d) => deleteDoc(d.ref).catch(() => {}));
  } catch {}
}

export async function updateHeartbeat(userId) {
  if (!userId) return;
  const firestore = getDb();
  if (!firestore) return;
  await updateDoc(doc(firestore, "users", userId), { lastActive: Date.now() }).catch(() => {});
}

// ============================================================================
// REAL-TIME SUBSCRIPTIONS (100% Android Schema Parity)
// ============================================================================

export function subscribeSystemConfig(cb) {
  return onSnapshot(doc(getDb(), "system", "config"), (snap) => {
    const d = snap.exists() ? snap.data() : {};
    cb({
      announcement: d.announcement || "",
      maintenanceEnabled: Boolean(d.maintenanceEnabled),
      maintenanceMessage: d.maintenanceMessage || "Hệ thống đang bảo trì nâng cấp máy chủ. Vui lòng quay lại sau!",
      guestLoginEnabled: d.guestLoginEnabled !== false,
      adminZaloPhone: d.adminZaloPhone || ""
    });
  });
}

export function subscribeAllUsers(cb) {
  return onSnapshot(collection(getDb(), "users"), (snap) => cb(snap.docs.map(parseUser)));
}

export function subscribeUserMeta(cb) {
  return onSnapshot(collection(getDb(), "user_social_meta"), (snap) => {
    const map = {};
    snap.docs.forEach((d) => { map[d.id] = d.data(); });
    cb(map);
  });
}

export function subscribeUserSecurity(userId, cb) {
  return onSnapshot(doc(getDb(), "user_security_meta", userId), (snap) => {
    const d = snap.exists() ? snap.data() : {};
    cb({
      userId,
      email: d.email || "",
      emailVerified: Boolean(d.emailVerified),
      twoFactorEnabled: Boolean(d.twoFactorEnabled),
      authenticatorEnabled: Boolean(d.authenticatorEnabled),
      savedLoginEnabled: d.savedLoginEnabled !== false
    });
  });
}

export function subscribeAllWallets(cb) {
  return onSnapshot(collection(getDb(), "user_wallets"), (snap) => {
    const map = {};
    snap.docs.forEach((d) => { map[d.id] = parseWallet(d.id, d.data()); });
    cb(map);
  });
}

export function subscribeWallet(userId, cb) {
  return onSnapshot(doc(getDb(), "user_wallets", userId), (snap) => {
    cb(parseWallet(userId, snap.exists() ? snap.data() : {}));
  });
}

export function subscribeWalletTransactions(userId, cb) {
  const q = query(collection(getDb(), "wallet_transactions"), where("userId", "==", userId));
  return onSnapshot(q, (snap) => {
    cb(snap.docs.map((d) => ({ id: d.id, ...d.data() })).sort((a, b) => (b.timestamp || 0) - (a.timestamp || 0)));
  });
}

export function subscribeWalletOrders(userId, cb) {
  const q = query(collection(getDb(), "wallet_orders"), where("userId", "==", userId));
  return onSnapshot(q, (snap) => {
    cb(snap.docs.map((d) => ({ id: d.id, ...d.data() })).sort((a, b) => (b.timestamp || 0) - (a.timestamp || 0)));
  });
}

export function subscribeVouchers(cb) {
  return onSnapshot(collection(getDb(), "vouchers"), (snap) => {
    cb(snap.docs.map((d) => ({ code: d.id, ...d.data() })).sort((a, b) => (b.createdAt || 0) - (a.createdAt || 0)));
  });
}

export function subscribeContentReports(cb) {
  return onSnapshot(collection(getDb(), "content_reports"), (snap) => {
    cb(snap.docs.map((d) => ({ id: d.id, ...d.data() })).sort((a, b) => (b.createdAt || 0) - (a.createdAt || 0)));
  });
}

export function subscribeVerificationRequests(cb) {
  return onSnapshot(collection(getDb(), "verification_requests"), (snap) => {
    cb(snap.docs.map((d) => ({ id: d.id, ...d.data() })).sort((a, b) => (b.timestamp || 0) - (a.timestamp || 0)));
  });
}

export function subscribeBuffRequests(cb) {
  return onSnapshot(collection(getDb(), "buff_requests"), (snap) => {
    cb(snap.docs.map((d) => ({ id: d.id, ...d.data() })).sort((a, b) => (b.timestamp || 0) - (a.timestamp || 0)));
  });
}

export function subscribeSocialPosts(cb) {
  const q = query(collection(getDb(), "social_posts"), orderBy("timestamp", "desc"), limit(120));
  return onSnapshot(q, (snap) => cb(snap.docs.map((d) => ({ id: d.id, ...d.data() }))));
}

export function subscribePostExtras(cb) {
  return onSnapshot(collection(getDb(), "post_extras"), (snap) => {
    const map = {};
    snap.docs.forEach((d) => { map[d.id] = d.data(); });
    cb(map);
  });
}

export function subscribeStories(cb) {
  const q = query(collection(getDb(), "stories"), orderBy("createdAt", "desc"), limit(40));
  return onSnapshot(q, (snap) => {
    const now = Date.now();
    cb(snap.docs.map((d) => ({ id: d.id, ...d.data() })).filter((s) => !s.expiresAt || s.expiresAt > now));
  });
}

export function subscribeGlobalChat(cb) {
  const q = query(collection(getDb(), "global_chat"), orderBy("timestamp", "asc"), limit(150));
  return onSnapshot(q, (snap) => cb(snap.docs.map((d) => ({ id: d.id, ...d.data() }))));
}

export function buildPrivateRoomId(a, b) { return [a, b].sort().join("_"); }

export function subscribePrivateChat(roomId, cb) {
  const q = query(collection(getDb(), "private_chats", roomId, "messages"), orderBy("timestamp", "asc"), limit(150));
  return onSnapshot(q, (snap) => cb(snap.docs.map((d) => ({ id: d.id, ...d.data() }))));
}

export function subscribeNotifications(userId, cb) {
  const q = query(collection(getDb(), "users", userId, "notifications"), orderBy("timestamp", "desc"), limit(60));
  return onSnapshot(q, (snap) => cb(snap.docs.map((d) => ({ id: d.id, ...d.data() }))));
}

export function subscribeFriendRequests(cb) {
  return onSnapshot(collection(getDb(), "friend_requests"), (snap) => cb(snap.docs.map((d) => ({ id: d.id, ...d.data() }))));
}

export function subscribeFanpages(cb) {
  return onSnapshot(collection(getDb(), "fanpages"), (snap) => {
    cb(snap.docs.map((d) => ({ id: d.id, ...d.data() })).sort((a, b) => (b.createdAt || 0) - (a.createdAt || 0)));
  });
}

export function subscribeFanpagePosts(pageId, cb) {
  const q = query(collection(getDb(), "fanpage_posts"), where("pageId", "==", pageId));
  return onSnapshot(q, (snap) => {
    cb(snap.docs.map((d) => ({ id: d.id, ...d.data() })).sort((a, b) => (b.timestamp || 0) - (a.timestamp || 0)));
  });
}

// ============================================================================
// SOCIAL & CHAT MUTATIONS
// ============================================================================

export async function pushNotification(targetUserId, type, actor, targetId, previewText) {
  if (!targetUserId || targetUserId === actor.id) return;
  await setDoc(doc(getDb(), "users", targetUserId, "notifications", uuid()), {
    type, actorId: actor.id, actorName: actor.displayName, actorAvatar: actor.avatarUrl || "😀",
    targetId, previewText, isRead: false, timestamp: Date.now()
  }).catch(() => {});
}

export async function createPost(user, content, imageUrl = "") {
  if (user.role === "GUEST") throw new Error("Vui lòng đăng ký tài khoản mới được sử dụng tính năng này!");
  const id = uuid();
  await setDoc(doc(getDb(), "social_posts", id), {
    authorId: user.id, authorName: user.displayName, authorAvatar: user.avatarUrl || "😀",
    content: content.trim(), imageUrl, likedBy: [], boostedLikes: 0, commentCount: 0, shareCount: 0, timestamp: Date.now()
  });
  return id;
}

export async function toggleLikePost(post, user) {
  if (user.role === "GUEST") throw new Error("Vui lòng đăng ký tài khoản mới được sử dụng tính năng này!");
  const liked = (post.likedBy || []).includes(user.id);
  await updateDoc(doc(getDb(), "social_posts", post.id), {
    likedBy: liked ? arrayRemove(user.id) : arrayUnion(user.id)
  });
  if (!liked) await pushNotification(post.authorId, "LIKE", user, post.id, "đã thích bài viết của bạn");
}

export async function deletePost(postId) { await deleteDoc(doc(getDb(), "social_posts", postId)); }

export async function sharePost(post, user) {
  if (user.role === "GUEST") throw new Error("Vui lòng đăng ký tài khoản mới được sử dụng tính năng này!");
  await setDoc(doc(getDb(), "social_posts", uuid()), {
    authorId: user.id, authorName: user.displayName, authorAvatar: user.avatarUrl || "😀",
    content: `🔁 Chia sẻ bài viết của ${post.authorName}:\n${post.content || ""}`,
    imageUrl: post.imageUrl || "", likedBy: [], boostedLikes: 0, commentCount: 0, shareCount: 0, timestamp: Date.now()
  });
  await updateDoc(doc(getDb(), "social_posts", post.id), { shareCount: increment(1) });
  await pushNotification(post.authorId, "SHARE", user, post.id, "đã chia sẻ bài viết của bạn");
}

export async function fetchPostComments(postId) {
  const snap = await getDocs(query(collection(getDb(), "social_posts", postId, "comments"), orderBy("timestamp", "asc")));
  return snap.docs.map((d) => ({ id: d.id, ...d.data() }));
}

export async function addPostComment(post, user, content) {
  if (user.role === "GUEST") throw new Error("Vui lòng đăng ký tài khoản mới được sử dụng tính năng này!");
  const text = content.trim();
  if (!text) return;
  await setDoc(doc(getDb(), "social_posts", post.id, "comments", uuid()), {
    postId: post.id, authorId: user.id, authorName: user.displayName, authorAvatar: user.avatarUrl || "😀",
    content: text, timestamp: Date.now()
  });
  await updateDoc(doc(getDb(), "social_posts", post.id), { commentCount: increment(1) });
  await pushNotification(post.authorId, "COMMENT", user, post.id, `đã bình luận: "${text.slice(0, 50)}"`);
}

export async function createStory(user, textContent, imageUrl = "", bgColorHex = 0xFF1877F2) {
  if (user.role === "GUEST") throw new Error("Vui lòng đăng ký tài khoản mới được sử dụng tính năng này!");
  const now = Date.now();
  await addDoc(collection(getDb(), "stories"), {
    authorId: user.id, authorName: user.displayName, authorAvatar: user.avatarUrl || "😀",
    textContent: textContent.trim(), imageUrl, bgColorHex, viewerIds: [user.id],
    createdAt: now, expiresAt: now + 86400000
  });
}

export async function sendGlobalMessage(user, content, imageUrl = "") {
  if (user.isChatBanned && user.role !== "ADMIN") throw new Error("Bạn đã bị cấm chat!");
  await setDoc(doc(getDb(), "global_chat", uuid()), {
    senderId: user.id, senderName: user.displayName, senderAvatar: user.avatarUrl || "😀",
    senderRole: user.role || "USER", content: content.trim(), imageUrl, reactions: {},
    pollQuestion: "", pollOptions: [], timestamp: Date.now(), isPinned: false
  });
}

export async function sendPrivateMessage(sender, receiver, content, imageUrl = "") {
  if (sender.isChatBanned && sender.role !== "ADMIN") throw new Error("Bạn đã bị cấm chat!");
  const roomId = buildPrivateRoomId(sender.id, receiver.id);
  await setDoc(doc(getDb(), "private_chats", roomId, "messages", uuid()), {
    senderId: sender.id, senderName: sender.displayName, receiverId: receiver.id,
    content: content.trim(), imageUrl, reactions: {}, pollQuestion: "", pollOptions: [], timestamp: Date.now()
  });
  await pushNotification(receiver.id, "MESSAGE", sender, sender.id, content.trim() || "📷 Hình ảnh");
}

export async function toggleFollowUser(actor, targetUser) {
  if (actor.role === "GUEST") throw new Error("Vui lòng đăng ký tài khoản mới được sử dụng tính năng này!");
  const isFollowing = (targetUser.followerIds || []).includes(actor.id);
  await updateDoc(doc(getDb(), "users", targetUser.id), {
    followerIds: isFollowing ? arrayRemove(actor.id) : arrayUnion(actor.id)
  });
  if (!isFollowing) await pushNotification(targetUser.id, "FOLLOW", actor, actor.id, "đã bắt đầu theo dõi bạn");
  return !isFollowing;
}

export async function sendFriendRequest(actor, targetUserId) {
  await setDoc(doc(getDb(), "friend_requests", `${actor.id}_${targetUserId}`), {
    fromUserId: actor.id, fromUserName: actor.displayName, fromUserAvatar: actor.avatarUrl || "😀",
    toUserId: targetUserId, status: "PENDING", timestamp: Date.now()
  });
}

export async function acceptFriendRequest(req, myUser) {
  await updateDoc(doc(getDb(), "users", myUser.id), { friendIds: arrayUnion(req.fromUserId) });
  await updateDoc(doc(getDb(), "users", req.fromUserId), { friendIds: arrayUnion(myUser.id) });
  await deleteDoc(doc(getDb(), "friend_requests", req.id));
  await pushNotification(req.fromUserId, "FRIEND_ACCEPT", myUser, myUser.id, "đã chấp nhận lời mời kết bạn");
}

export async function declineFriendRequest(reqId) { await deleteDoc(doc(getDb(), "friend_requests", reqId)); }

export async function updateProfile(user, fields) {
  if (user.role === "GUEST") throw new Error("Vui lòng đăng ký tài khoản mới được sử dụng tính năng này!");
  await setDoc(doc(getDb(), "users", user.id), fields, { merge: true });
}

export async function updateProfileModes(userId, { isProfileLocked, isProfessionalMode, professionalCategory }) {
  await setDoc(doc(getDb(), "user_social_meta", userId), {
    isProfileLocked: Boolean(isProfileLocked),
    isProfessionalMode: Boolean(isProfessionalMode),
    professionalCategory: professionalCategory || "Người sáng tạo nội dung số"
  }, { merge: true });
}

export async function changePassword(userId, oldPass, newPass) {
  if (newPass.length < 6) throw new Error("Mật khẩu mới tối thiểu 6 ký tự");
  const snap = await getDoc(doc(getDb(), "users", userId));
  if (!snap.exists()) throw new Error("Không tìm thấy tài khoản");
  if (snap.data().passwordHash !== (await hashPassword(oldPass))) throw new Error("Mật khẩu hiện tại không đúng!");
  await updateDoc(doc(getDb(), "users", userId), { passwordHash: await hashPassword(newPass) });
}

export async function createFanpage(user, name, category, bio) {
  if (user.role === "GUEST") throw new Error("Vui lòng đăng ký tài khoản mới được sử dụng tính năng này!");
  const ref = await addDoc(collection(getDb(), "fanpages"), {
    name: name.trim(), category: category.trim() || "Cộng đồng", bio: bio.trim(),
    avatarUrl: "🚩", coverUrl: "", creatorId: user.id, creatorName: user.displayName,
    followerIds: [user.id], boostedFollowers: 0, isVerified: false, createdAt: Date.now()
  });
  return ref.id;
}

export async function toggleFollowPage(page, user) {
  if (user.role === "GUEST") throw new Error("Vui lòng đăng ký tài khoản mới được sử dụng tính năng này!");
  const following = (page.followerIds || []).includes(user.id);
  await updateDoc(doc(getDb(), "fanpages", page.id), {
    followerIds: following ? arrayRemove(user.id) : arrayUnion(user.id)
  });
  return !following;
}

export async function createFanpagePost(page, user, content, imageUrl = "") {
  await addDoc(collection(getDb(), "fanpage_posts"), {
    pageId: page.id, pageName: page.name, pageAvatar: page.avatarUrl || "🚩",
    authorId: user.id, content: content.trim(), imageUrl, extraImages: [],
    likedBy: [], boostedLikes: 0, commentCount: 0, shareCount: 0, timestamp: Date.now()
  });
}

export async function toggleLikeFanpagePost(post, user) {
  if (user.role === "GUEST") throw new Error("Vui lòng đăng ký tài khoản mới được sử dụng tính năng này!");
  const liked = (post.likedBy || []).includes(user.id);
  await updateDoc(doc(getDb(), "fanpage_posts", post.id), {
    likedBy: liked ? arrayRemove(user.id) : arrayUnion(user.id)
  });
}

// ============================================================================
// WALLET, VOUCHERS, TICK XANH & BUFF (100% Android Field Parity)
// ============================================================================

async function recordTx(userId, type, amountVnd, balanceAfterVnd, debtAfterVnd, title, note = "", actorName = "") {
  await addDoc(collection(getDb(), "wallet_transactions"), {
    userId, type, amountVnd, balanceAfterVnd, debtAfterVnd, title, note, actorName, timestamp: Date.now()
  });
}

async function recordOrder(user, orderType, targetId, targetName, serviceDetail, quantity, amountVnd, status = "COMPLETED") {
  await addDoc(collection(getDb(), "wallet_orders"), {
    userId: user.id, userName: user.displayName, orderType, targetId, targetName,
    serviceDetail, quantity, amountVnd, paymentMode: "BALANCE", status, timestamp: Date.now()
  });
}

export async function previewDiscountVoucher(userId, rawCode, originalAmountVnd) {
  const code = (rawCode || "").trim().toUpperCase();
  if (!code) throw new Error("Nhập mã Voucher");
  const snap = await getDoc(doc(getDb(), "vouchers", code));
  if (!snap.exists()) throw new Error("Mã Voucher không tồn tại!");
  const v = snap.data();
  if (v.isActive === false) throw new Error("Mã Voucher đã bị tắt!");
  if (v.type === "CREDIT_WALLET") throw new Error("Voucher cộng tiền phải nhập ở mục Nhập Voucher!");
  const used = Array.isArray(v.usedByUserIds) ? v.usedByUserIds : [];
  if (used.includes(userId)) throw new Error("Bạn đã dùng mã Voucher này rồi!");
  if (v.maxUses > 0 && used.length >= v.maxUses) throw new Error("Mã Voucher đã hết lượt!");
  const discount = v.type === "DISCOUNT_PERCENT"
    ? Math.round((originalAmountVnd * Math.min(100, Number(v.value || 0))) / 100)
    : Math.min(originalAmountVnd, Number(v.value || 0));
  return { code, discount, finalAmount: Math.max(0, originalAmountVnd - discount) };
}

export async function redeemCreditVoucher(user, rawCode) {
  if (user.role === "GUEST") throw new Error("Vui lòng đăng ký tài khoản mới được sử dụng tính năng này!");
  const code = (rawCode || "").trim().toUpperCase();
  if (!code) throw new Error("Vui lòng nhập mã Voucher");
  const vRef = doc(getDb(), "vouchers", code);
  const vSnap = await getDoc(vRef);
  if (!vSnap.exists()) throw new Error("Mã Voucher không tồn tại!");
  const v = vSnap.data();
  if (v.isActive === false) throw new Error("Mã Voucher đã bị tắt!");
  if (v.type !== "CREDIT_WALLET") throw new Error("Voucher này là mã giảm giá khi thanh toán, không phải cộng tiền ví!");
  const used = Array.isArray(v.usedByUserIds) ? v.usedByUserIds : [];
  if (used.includes(user.id)) throw new Error("Bạn đã sử dụng mã Voucher này rồi!");
  if (v.maxUses > 0 && used.length >= v.maxUses) throw new Error("Mã Voucher đã hết lượt sử dụng!");

  const amount = Number(v.value || 0);
  const wRef = doc(getDb(), "user_wallets", user.id);
  const wSnap = await getDoc(wRef);
  const w = parseWallet(user.id, wSnap.exists() ? wSnap.data() : {});
  const newBal = w.balanceVnd + amount;

  await setDoc(wRef, { userId: user.id, balanceVnd: newBal, updatedAt: Date.now() }, { merge: true });
  await updateDoc(vRef, { usedByUserIds: arrayUnion(user.id) });
  await recordTx(user.id, "CREDIT", amount, newBal, w.debtVnd, `Nhập Voucher ${code}`, v.description || "Cộng tiền vào ví", user.displayName);
  return amount;
}

export async function purchaseTickXanhInstant(user, targetType, targetId, targetName, voucherCode = "") {
  if (user.role === "GUEST") throw new Error("Vui lòng đăng ký tài khoản mới được sử dụng tính năng này!");
  if (targetType === "PAGE") {
    const pSnap = await getDoc(doc(getDb(), "fanpages", targetId));
    if (pSnap.exists() && pSnap.data().isVerified) throw new Error("Trang này đã có Tick xanh rồi!");
  } else {
    const mSnap = await getDoc(doc(getDb(), "user_social_meta", targetId));
    if (mSnap.exists() && mSnap.data().isVerified) throw new Error("Tài khoản này đã có Tick xanh rồi!");
  }

  const basePrice = targetType === "PAGE" ? PRICES.VERIFY_PAGE : PRICES.VERIFY_USER;
  let finalPrice = basePrice, note = "Cấp Tick xanh trực tiếp sau thanh toán";
  let appliedCode = "";
  if (voucherCode.trim()) {
    const prev = await previewDiscountVoucher(user.id, voucherCode, basePrice);
    finalPrice = prev.finalAmount;
    appliedCode = prev.code;
    note = `Voucher ${prev.code} (-${prev.discount.toLocaleString("vi-VN")}đ)`;
  }

  const wRef = doc(getDb(), "user_wallets", user.id);
  const w = parseWallet(user.id, (await getDoc(wRef)).data() || {});
  if (w.isOverdueBadDebt) throw new Error("Tài khoản đang có nợ xấu quá hạn. Vui lòng thanh toán nợ trước!");
  if (w.balanceVnd < finalPrice) throw new Error(`Số dư ví không đủ! Cần ${finalPrice.toLocaleString("vi-VN")}đ`);

  const newBal = w.balanceVnd - finalPrice;
  await setDoc(wRef, { userId: user.id, balanceVnd: newBal, updatedAt: Date.now() }, { merge: true });
  if (appliedCode) await updateDoc(doc(getDb(), "vouchers", appliedCode), { usedByUserIds: arrayUnion(user.id) });

  if (targetType === "PAGE") {
    await updateDoc(doc(getDb(), "fanpages", targetId), { isVerified: true });
  } else {
    await setDoc(doc(getDb(), "user_social_meta", targetId), { isVerified: true }, { merge: true });
  }
  await recordTx(user.id, "DEBIT", finalPrice, newBal, w.debtVnd, `Mua & kích hoạt Tick xanh (${targetType === "PAGE" ? "Trang" : "tài khoản"} ${targetName})`, note, user.displayName);
  await recordOrder(user, targetType === "PAGE" ? "VERIFY_PAGE" : "VERIFY_USER", targetId, targetName, "Cấp Tick xanh ngay", 1, finalPrice);
}

export async function purchaseBuffService(user, targetScope, metric, targetId, targetName, quantity, voucherCode = "") {
  if (user.role === "GUEST") throw new Error("Vui lòng đăng ký tài khoản mới được sử dụng tính năng này!");
  const qty = Math.max(1, Number(quantity || 0));
  const unitPrice = metric === "FOLLOW" ? PRICES.FOLLOW : metric === "LIKE" ? PRICES.LIKE : PRICES.SHARE;
  const basePrice = qty * unitPrice;
  let finalPrice = basePrice, note = `Mục tiêu: ${targetName}`, appliedCode = "";

  if (voucherCode.trim()) {
    const prev = await previewDiscountVoucher(user.id, voucherCode, basePrice);
    finalPrice = prev.finalAmount;
    appliedCode = prev.code;
    note = `Mục tiêu: ${targetName} • Voucher ${prev.code} (-${prev.discount.toLocaleString("vi-VN")}đ)`;
  }

  const wRef = doc(getDb(), "user_wallets", user.id);
  const w = parseWallet(user.id, (await getDoc(wRef)).data() || {});
  if (w.isOverdueBadDebt) throw new Error("Tài khoản đang có nợ xấu quá hạn!");
  if (w.balanceVnd < finalPrice) throw new Error(`Số dư ví không đủ! Cần ${finalPrice.toLocaleString("vi-VN")}đ`);

  const newBal = w.balanceVnd - finalPrice;
  await setDoc(wRef, { userId: user.id, balanceVnd: newBal, updatedAt: Date.now() }, { merge: true });
  if (appliedCode) await updateDoc(doc(getDb(), "vouchers", appliedCode), { usedByUserIds: arrayUnion(user.id) });

  if (targetScope === "USER") {
    if (metric === "FOLLOW") await updateDoc(doc(getDb(), "users", targetId), { boostedFollowers: increment(qty) });
    else if (metric === "LIKE") await updateDoc(doc(getDb(), "social_posts", targetId), { boostedLikes: increment(qty) });
    else await updateDoc(doc(getDb(), "social_posts", targetId), { shareCount: increment(qty) });
  } else {
    if (metric === "FOLLOW") await updateDoc(doc(getDb(), "fanpages", targetId), { boostedFollowers: increment(qty) });
    else if (metric === "LIKE") await updateDoc(doc(getDb(), "fanpage_posts", targetId), { boostedLikes: increment(qty) });
    else await updateDoc(doc(getDb(), "fanpage_posts", targetId), { shareCount: increment(qty) });
  }

  const label = metric === "FOLLOW" ? "Follow" : metric === "LIKE" ? "Like" : "Share";
  await recordTx(user.id, "DEBIT", finalPrice, newBal, w.debtVnd, `Mua Buff +${qty} ${label} (${targetName})`, note, user.displayName);
  await recordOrder(user, targetScope === "PAGE" ? "BUFF_PAGE" : "BUFF_USER", targetId, targetName, `+${qty} ${label}`, qty, finalPrice);
}

export async function repayDebtFromBalance(user, payAmountVnd) {
  const wRef = doc(getDb(), "user_wallets", user.id);
  const w = parseWallet(user.id, (await getDoc(wRef)).data() || {});
  if (w.debtVnd <= 0) throw new Error("Bạn không có dư nợ cần thanh toán!");
  const amt = Math.min(w.debtVnd, Math.max(1, Number(payAmountVnd || w.debtVnd)));
  if (w.balanceVnd < amt) throw new Error("Số dư ví không đủ để thanh toán nợ!");
  const newBal = w.balanceVnd - amt;
  const newDebt = w.debtVnd - amt;
  await setDoc(wRef, {
    userId: user.id, balanceVnd: newBal, debtVnd: newDebt,
    badDebtFlag: newDebt > 0 ? w.badDebtFlag : false,
    debtMonthsRemaining: newDebt > 0 ? Math.max(1, w.debtMonthsRemaining - 1) : 0,
    updatedAt: Date.now()
  }, { merge: true });
  await recordTx(user.id, "DEBT_REPAY", amt, newBal, newDebt, "Thanh toán kỳ nợ trả góp", `Còn nợ lại: ${newDebt.toLocaleString("vi-VN")}đ`, user.displayName);
}

// ============================================================================
// ADMIN ACTIONS
// ============================================================================

export async function adminUpdateSystemConfig(fields) {
  await setDoc(doc(getDb(), "system", "config"), fields, { merge: true });
}
export async function adminUpdateUser(userId, fields) {
  await setDoc(doc(getDb(), "users", userId), fields, { merge: true });
}
export async function adminResetUserPassword(userId, newPass) {
  if (newPass.length < 6) throw new Error("Mật khẩu mới tối thiểu 6 ký tự");
  await updateDoc(doc(getDb(), "users", userId), { passwordHash: await hashPassword(newPass) });
}
export async function adminToggleVerified(userId, isVerified) {
  await setDoc(doc(getDb(), "user_social_meta", userId), { isVerified }, { merge: true });
}
export async function adminTogglePageVerified(pageId, isVerified) {
  await updateDoc(doc(getDb(), "fanpages", pageId), { isVerified });
}
export async function adminDeleteUser(userId) {
  await deleteDoc(doc(getDb(), "users", userId));
}
export async function adminClearGlobalChat() {
  const snap = await getDocs(collection(getDb(), "global_chat"));
  await Promise.all(snap.docs.map((d) => deleteDoc(d.ref)));
}
export async function adminAdjustWalletBalance(adminUser, targetUserId, deltaVnd, note = "") {
  const wRef = doc(getDb(), "user_wallets", targetUserId);
  const w = parseWallet(targetUserId, (await getDoc(wRef)).data() || {});
  const newBal = Math.max(0, w.balanceVnd + deltaVnd);
  await setDoc(wRef, { userId: targetUserId, balanceVnd: newBal, updatedAt: Date.now() }, { merge: true });
  await recordTx(
    targetUserId, deltaVnd >= 0 ? "CREDIT" : "DEBIT", Math.abs(deltaVnd), newBal, w.debtVnd,
    deltaVnd >= 0 ? "Admin cộng tiền vào ví" : "Admin trừ tiền từ ví",
    note || `Thực hiện bởi ${adminUser.displayName}`, adminUser.displayName
  );
}
export async function adminBuffDirect(targetScope, metric, targetId, amount, isSetExact) {
  const qty = Math.max(0, Number(amount || 0));
  if (targetScope === "USER") {
    if (metric === "FOLLOW") await updateDoc(doc(getDb(), "users", targetId), { boostedFollowers: isSetExact ? qty : increment(qty) });
    else if (metric === "LIKE") await updateDoc(doc(getDb(), "social_posts", targetId), { boostedLikes: isSetExact ? qty : increment(qty) });
    else await updateDoc(doc(getDb(), "social_posts", targetId), { shareCount: isSetExact ? qty : increment(qty) });
  } else {
    if (metric === "FOLLOW") await updateDoc(doc(getDb(), "fanpages", targetId), { boostedFollowers: isSetExact ? qty : increment(qty) });
    else if (metric === "LIKE") await updateDoc(doc(getDb(), "fanpage_posts", targetId), { boostedLikes: isSetExact ? qty : increment(qty) });
    else await updateDoc(doc(getDb(), "fanpage_posts", targetId), { shareCount: isSetExact ? qty : increment(qty) });
  }
}
export async function adminResolveReport(reportId, status) {
  await updateDoc(doc(getDb(), "content_reports", reportId), { status });
}
export async function adminHandleVerificationReq(req, approve) {
  await updateDoc(doc(getDb(), "verification_requests", req.id), { status: approve ? "APPROVED" : "REJECTED" });
  if (approve) {
    if (req.targetType === "PAGE") await adminTogglePageVerified(req.targetId, true);
    else await adminToggleVerified(req.targetId, true);
  }
}
export async function adminCreateVoucher({ code, type, value, maxUses, description, createdBy }) {
  const clean = code.trim().toUpperCase();
  if (!clean) throw new Error("Vui lòng nhập mã Voucher");
  await setDoc(doc(getDb(), "vouchers", clean), {
    code: clean, type, value: Number(value || 0), maxUses: Number(maxUses || 0),
    usedByUserIds: [], isActive: true, description: (description || "").trim(),
    createdBy: createdBy || "Admin", createdAt: Date.now()
  });
}
export async function adminToggleVoucher(code, isActive) {
  await updateDoc(doc(getDb(), "vouchers", code), { isActive });
}
export async function adminDeleteVoucher(code) {
  await deleteDoc(doc(getDb(), "vouchers", code));
}
export async function markNotificationRead(userId, notifId) {
  await updateDoc(doc(getDb(), "users", userId, "notifications", notifId), { isRead: true }).catch(() => {});
}

export function compressImageFile(file, maxSize = 900, quality = 0.78) {
  return new Promise((resolve, reject) => {
    const reader = new FileReader();
    reader.onerror = () => reject(new Error("Không thể đọc ảnh"));
    reader.onload = () => {
      const img = new Image();
      img.onerror = () => reject(new Error("File không phải hình ảnh hợp lệ"));
      img.onload = () => {
        let w = img.width, h = img.height;
        if (w > maxSize || h > maxSize) {
          if (w > h) { h = Math.round((h * maxSize) / w); w = maxSize; }
          else { w = Math.round((w * maxSize) / h); h = maxSize; }
        }
        const canvas = document.createElement("canvas");
        canvas.width = w; canvas.height = h;
        canvas.getContext("2d").drawImage(img, 0, 0, w, h);
        resolve(canvas.toDataURL("image/jpeg", quality));
      };
      img.src = reader.result;
    };
    reader.readAsDataURL(file);
  });
}


// ============================================================================
// REELS, HỘI NHÓM CỘNG ĐỒNG, CHAT NHÓM, BÀI VIẾT ĐÃ LƯU & QUẢNG CÁO TRANG
// ============================================================================

export function subscribeReels(cb) {
  return onSnapshot(collection(getDb(), "reels_videos"), (snap) => {
    cb(snap.docs.map((d) => ({ id: d.id, ...d.data() })).sort((a, b) => (b.createdAt || b.timestamp || 0) - (a.createdAt || a.timestamp || 0)));
  });
}

export async function createReel(user, caption, videoUrl) {
  if (user.role === "GUEST") throw new Error("Vui lòng đăng ký tài khoản mới được sử dụng tính năng này!");
  const url = (videoUrl || "").trim();
  if (!url) throw new Error("Vui lòng nhập link video (.mp4 / URL trực tiếp)");
  await addDoc(collection(getDb(), "reels_videos"), {
    authorId: user.id, authorName: user.displayName, authorAvatar: user.avatarUrl || "😀",
    caption: (caption || "").trim(), videoUrl: url, likedBy: [], viewCount: 0, createdAt: Date.now()
  });
}

export async function toggleLikeReel(reel, user) {
  if (user.role === "GUEST") throw new Error("Vui lòng đăng ký tài khoản mới được sử dụng tính năng này!");
  const liked = (reel.likedBy || []).includes(user.id);
  await updateDoc(doc(getDb(), "reels_videos", reel.id), { likedBy: liked ? arrayRemove(user.id) : arrayUnion(user.id) });
}

export async function deleteReel(reelId) {
  await deleteDoc(doc(getDb(), "reels_videos", reelId));
}

export function subscribeCommunityGroups(cb) {
  return onSnapshot(collection(getDb(), "community_groups"), (snap) => {
    cb(snap.docs.map((d) => ({ id: d.id, ...d.data() })).sort((a, b) => (b.createdAt || 0) - (a.createdAt || 0)));
  });
}

export async function createCommunityGroup(user, name, description) {
  if (user.role === "GUEST") throw new Error("Vui lòng đăng ký tài khoản mới được sử dụng tính năng này!");
  await addDoc(collection(getDb(), "community_groups"), {
    name: name.trim(), description: (description || "").trim(), coverEmoji: "👥",
    creatorId: user.id, creatorName: user.displayName, memberIds: [user.id], createdAt: Date.now()
  });
}

export async function toggleJoinCommunityGroup(group, user) {
  if (user.role === "GUEST") throw new Error("Vui lòng đăng ký tài khoản mới được sử dụng tính năng này!");
  const joined = (group.memberIds || []).includes(user.id);
  await updateDoc(doc(getDb(), "community_groups", group.id), {
    memberIds: joined ? arrayRemove(user.id) : arrayUnion(user.id)
  });
  return !joined;
}

export function subscribeGroupChats(userId, cb) {
  return onSnapshot(collection(getDb(), "group_chats"), (snap) => {
    cb(
      snap.docs
        .map((d) => ({ id: d.id, ...d.data() }))
        .filter((g) => (g.memberIds || []).includes(userId))
        .sort((a, b) => (b.lastTimestamp || 0) - (a.lastTimestamp || 0))
    );
  });
}

export function subscribeGroupMessages(groupId, cb) {
  const q = query(collection(getDb(), "group_chats", groupId, "messages"), orderBy("timestamp", "asc"), limit(150));
  return onSnapshot(q, (snap) => cb(snap.docs.map((d) => ({ id: d.id, ...d.data() }))));
}

export async function createGroupChat(user, name, memberIds) {
  const members = Array.from(new Set([user.id, ...(memberIds || [])]));
  const ref = await addDoc(collection(getDb(), "group_chats"), {
    name: name.trim(), avatarEmoji: "👥", creatorId: user.id, memberIds: members,
    lastMessage: `${user.displayName} đã tạo nhóm`, lastTimestamp: Date.now()
  });
  return ref.id;
}

export async function sendGroupMessage(groupId, user, content, imageUrl = "") {
  if (user.isChatBanned && user.role !== "ADMIN") throw new Error("Bạn đã bị cấm chat!");
  const now = Date.now();
  await setDoc(doc(getDb(), "group_chats", groupId, "messages", uuid()), {
    groupId, senderId: user.id, senderName: user.displayName, senderAvatar: user.avatarUrl || "😀",
    content: content.trim(), imageUrl, reactions: {}, pollQuestion: "", pollOptions: [], timestamp: now
  });
  await updateDoc(doc(getDb(), "group_chats", groupId), {
    lastMessage: `${user.displayName}: ${content.trim() || "📷 Hình ảnh"}`, lastTimestamp: now
  }).catch(() => {});
}

export async function toggleBookmarkPost(userId, postId, currentlyBookmarked) {
  await updateDoc(doc(getDb(), "users", userId), {
    bookmarkedPostIds: currentlyBookmarked ? arrayRemove(postId) : arrayUnion(postId)
  }).catch(async () => {
    await setDoc(doc(getDb(), "users", userId), { bookmarkedPostIds: currentlyBookmarked ? [] : [postId] }, { merge: true });
  });
}

export function subscribeBookmarkedIds(userId, cb) {
  return onSnapshot(doc(getDb(), "users", userId), (snap) => {
    const arr = snap.exists() ? snap.data().bookmarkedPostIds : [];
    cb(new Set(Array.isArray(arr) ? arr : []));
  });
}

export const INSTALLMENT_RATES = { 1: 0.5, 3: 2, 5: 6, 7: 11, 9: 15 };

export async function createPageAd(user, page, { headline, bodyText, budgetVnd, paymentMode, months, voucherCode = "" }) {
  if (user.role === "GUEST") throw new Error("Vui lòng đăng ký tài khoản mới được sử dụng tính năng này!");
  const principal = Math.max(10000, Number(budgetVnd || 0));
  let finalAmount = principal, appliedCode = "";
  if (voucherCode.trim()) {
    const prev = await previewDiscountVoucher(user.id, voucherCode, principal);
    finalAmount = prev.finalAmount;
    appliedCode = prev.code;
  }

  const wRef = doc(getDb(), "user_wallets", user.id);
  const w = parseWallet(user.id, (await getDoc(wRef)).data() || {});
  if (w.isOverdueBadDebt) throw new Error("Tài khoản đang có nợ xấu quá hạn! Vui lòng thanh toán nợ trước.");

  if (paymentMode === "INSTALLMENT") {
    const m = [1, 3, 5, 7, 9].includes(Number(months)) ? Number(months) : 1;
    const rate = INSTALLMENT_RATES[m] || 0.5;
    const interest = Math.round((finalAmount * rate) / 100);
    const totalDebtAdd = finalAmount + interest;
    const monthly = Math.ceil(totalDebtAdd / m);
    const dueAt = Date.now() + 30 * 86400000;
    const newDebt = w.debtVnd + totalDebtAdd;
    await setDoc(wRef, {
      userId: user.id, debtVnd: newDebt, debtDueAt: dueAt, debtMonthsTotal: m,
      debtMonthsRemaining: m, debtMonthlyDueVnd: monthly, debtInterestRatePercent: rate, updatedAt: Date.now()
    }, { merge: true });
    await recordTx(user.id, "DEBT_ADD", totalDebtAdd, w.balanceVnd, newDebt, `Ghi nợ trả góp quảng cáo ${page.name}`, `Kỳ hạn ${m} tháng (lãi ${rate}%: +${interest.toLocaleString("vi-VN")}đ) • Tổng nợ: ${totalDebtAdd.toLocaleString("vi-VN")}đ`, user.displayName);
  } else {
    if (w.balanceVnd < finalAmount) throw new Error(`Số dư ví không đủ! Cần ${finalAmount.toLocaleString("vi-VN")}đ`);
    const newBal = w.balanceVnd - finalAmount;
    await setDoc(wRef, { userId: user.id, balanceVnd: newBal, updatedAt: Date.now() }, { merge: true });
    await recordTx(user.id, "DEBIT", finalAmount, newBal, w.debtVnd, `Chạy quảng cáo Trang ${page.name}`, headline || bodyText, user.displayName);
  }

  if (appliedCode) await updateDoc(doc(getDb(), "vouchers", appliedCode), { usedByUserIds: arrayUnion(user.id) });
  await addDoc(collection(getDb(), "fanpage_ads"), {
    pageId: page.id, pageName: page.name, pageAvatar: page.avatarUrl || "🚩",
    creatorId: user.id, headline: (headline || page.name).trim(), bodyText: (bodyText || "").trim(),
    ctaLabel: "Truy cập Trang", budgetVnd: finalAmount, status: "ACTIVE",
    impressions: 0, clicks: 0, createdAt: Date.now()
  });
}


// ============================================================================
// EMAIL OTP (ĐĂNG KÝ & QUÊN MẬT KHẨU)
// ============================================================================

export function isValidEmail(email) {
  return /^[^\s@]+@[^\s@]+\.[^\s@]+$/.test((email || "").trim());
}

export function maskEmail(email) {
  const clean = (email || "").trim();
  const parts = clean.split("@");
  if (parts.length !== 2) return clean;
  const local = parts[0];
  const visible = local.length <= 2 ? local[0] : local.slice(0, 2);
  return `${visible}***@${parts[1]}`;
}

export async function checkRegisterAvailability(username, email) {
  const firestore = getDb();
  const cleanUser = (username || "").trim().toLowerCase().replace(/[^a-z0-9._]/g, "");
  const cleanEmail = (email || "").trim().toLowerCase();
  if (cleanUser.length < 3) throw new Error("Tên đăng nhập tối thiểu 3 ký tự (chữ thường, số, ., _)");
  if (!isValidEmail(cleanEmail)) throw new Error("Vui lòng nhập địa chỉ Email hợp lệ!");

  const exUser = await getDocs(query(collection(firestore, "users"), where("username", "==", cleanUser), limit(1)));
  if (!exUser.empty) throw new Error("Tên đăng nhập đã tồn tại!");

  const exEmail = await getDocs(query(collection(firestore, "users"), where("email", "==", cleanEmail), limit(1)));
  if (!exEmail.empty) throw new Error("Email này đã được đăng ký cho tài khoản khác!");

  const exSec = await getDocs(query(collection(firestore, "user_security_meta"), where("email", "==", cleanEmail), limit(1)));
  if (!exSec.empty) throw new Error("Email này đã được liên kết với tài khoản khác!");

  return { cleanUser, cleanEmail };
}

export async function findAccountForPasswordReset(identifier) {
  const firestore = getDb();
  const clean = (identifier || "").trim().toLowerCase();
  if (!clean) throw new Error("Vui lòng nhập tên đăng nhập hoặc Email");

  let userDoc = null;
  let email = "";

  const byUser = await getDocs(query(collection(firestore, "users"), where("username", "==", clean), limit(1)));
  if (!byUser.empty) {
    userDoc = byUser.docs[0];
    email = (userDoc.data().email || "").trim().toLowerCase();
    if (!isValidEmail(email)) {
      const secSnap = await getDoc(doc(firestore, "user_security_meta", userDoc.id));
      if (secSnap.exists()) email = (secSnap.data().email || "").trim().toLowerCase();
    }
  } else if (clean.includes("@")) {
    const byEmail = await getDocs(query(collection(firestore, "users"), where("email", "==", clean), limit(1)));
    if (!byEmail.empty) {
      userDoc = byEmail.docs[0];
      email = clean;
    } else {
      const bySec = await getDocs(query(collection(firestore, "user_security_meta"), where("email", "==", clean), limit(1)));
      if (!bySec.empty) {
        const uid = bySec.docs[0].id;
        const uSnap = await getDoc(doc(firestore, "users", uid));
        if (uSnap.exists()) {
          userDoc = uSnap;
          email = clean;
        }
      }
    }
  }

  if (!userDoc) throw new Error("Không tìm thấy tài khoản phù hợp!");
  const d = userDoc.data();
  if (d.role === "GUEST") throw new Error("Tài khoản Khách không hỗ trợ khôi phục mật khẩu!");
  if (!isValidEmail(email)) throw new Error("Tài khoản này chưa liên kết Email. Vui lòng liên hệ Admin!");

  return {
    userId: userDoc.id,
    username: d.username || "",
    displayName: d.displayName || d.username || "Bạn",
    email,
    maskedEmail: maskEmail(email)
  };
}

export async function requestEmailOtp(email, purpose, recipientName = "Bạn") {
  const cleanEmail = (email || "").trim().toLowerCase();
  if (!isValidEmail(cleanEmail)) throw new Error("Địa chỉ Email không hợp lệ!");

  const otp = String(Math.floor(100000 + Math.random() * 900000));
  const otpHash = await hashPassword(`${purpose}:${cleanEmail}:${otp}`);
  const docId = `${purpose}_${cleanEmail.replace(/[^a-z0-9]/g, "_")}`;

  await setDoc(doc(getDb(), "email_otp_codes", docId), {
    email: cleanEmail,
    purpose,
    otpHash,
    expiresAt: Date.now() + 5 * 60 * 1000,
    used: false,
    createdAt: Date.now()
  });

  const resp = await fetch("api/send-otp.php", {
    method: "POST",
    headers: { "Content-Type": "application/json" },
    body: JSON.stringify({ email: cleanEmail, otp, purpose, recipientName })
  });
  const json = await resp.json().catch(() => ({ ok: false, error: "Phản hồi máy chủ không hợp lệ" }));
  if (!resp.ok || !json.ok) {
    throw new Error(json.error || "Không gửi được mã xác nhận qua Email!");
  }
  return true;
}

export async function verifyEmailOtp(email, purpose, rawCode) {
  const cleanEmail = (email || "").trim().toLowerCase();
  const code = (rawCode || "").replace(/[^0-9]/g, "");
  if (code.length !== 6) throw new Error("Mã xác nhận phải gồm 6 chữ số!");

  const docId = `${purpose}_${cleanEmail.replace(/[^a-z0-9]/g, "_")}`;
  const ref = doc(getDb(), "email_otp_codes", docId);
  const snap = await getDoc(ref);
  if (!snap.exists()) throw new Error("Chưa có mã xác nhận hoặc mã đã hết hạn!");

  const d = snap.data();
  if (d.used) throw new Error("Mã xác nhận này đã được sử dụng!");
  if (Date.now() > Number(d.expiresAt || 0)) throw new Error("Mã xác nhận đã hết hạn (quá 5 phút). Vui lòng gửi lại mã mới!");

  const expectedHash = await hashPassword(`${purpose}:${cleanEmail}:${code}`);
  if (d.otpHash !== expectedHash) throw new Error("Mã xác nhận không chính xác!");

  await updateDoc(ref, { used: true, verifiedAt: Date.now() }).catch(() => {});
  return true;
}

export async function resetPasswordWithVerifiedEmail(userId, newPassword) {
  if (!newPassword || newPassword.length < 6) throw new Error("Mật khẩu mới tối thiểu 6 ký tự");
  const newHash = await hashPassword(newPassword);
  await updateDoc(doc(getDb(), "users", userId), { passwordHash: newHash });
  await setDoc(doc(getDb(), "user_security_meta", userId), { lastPasswordChangeAt: Date.now(), updatedAt: Date.now() }, { merge: true }).catch(() => {});
}

export async function markEmailVerifiedForUser(userId, email) {
  await setDoc(
    doc(getDb(), "user_security_meta", userId),
    { userId, email: email.trim().toLowerCase(), emailVerified: true, updatedAt: Date.now() },
    { merge: true }
  ).catch(() => {});
}


export function subscribeLoginSessions(userId, cb) {
  const q = query(collection(getDb(), "user_login_sessions"), where("userId", "==", userId));
  return onSnapshot(q, (snap) => {
    cb(snap.docs.map((d) => ({ id: d.id, ...d.data() })).sort((a, b) => (b.loginAt || 0) - (a.loginAt || 0)));
  });
}

export async function revokeLoginSession(sessionDocId) {
  await updateDoc(doc(getDb(), "user_login_sessions", sessionDocId), { isActive: false, revokedAt: Date.now() }).catch(() => {});
}

export function subscribeEmailLogs(userId, cb) {
  const q = query(collection(getDb(), "user_email_logs"), where("userId", "==", userId));
  return onSnapshot(q, (snap) => {
    cb(snap.docs.map((d) => ({ id: d.id, ...d.data() })).sort((a, b) => (b.sentAt || 0) - (a.sentAt || 0)));
  });
}

export async function updateSecurityMeta(userId, fields) {
  await setDoc(doc(getDb(), "user_security_meta", userId), { userId, ...fields, updatedAt: Date.now() }, { merge: true });
}

export async function updateVerifiedEmail(userId, email) {
  const clean = (email || "").trim().toLowerCase();
  await setDoc(doc(getDb(), "user_security_meta", userId), { userId, email: clean, emailVerified: true, updatedAt: Date.now() }, { merge: true });
  await updateDoc(doc(getDb(), "users", userId), { email: clean }).catch(() => {});
}


export function subscribePageAds(pageId, cb) {
  const q = query(collection(getDb(), "fanpage_ads"), where("pageId", "==", pageId));
  return onSnapshot(q, (snap) => {
    cb(snap.docs.map((d) => ({ id: d.id, ...d.data() })).sort((a, b) => (b.createdAt || 0) - (a.createdAt || 0)));
  });
}

export async function togglePageAdStatus(adId, currentStatus) {
  await updateDoc(doc(getDb(), "fanpage_ads", adId), { status: currentStatus === "ACTIVE" ? "PAUSED" : "ACTIVE" });
}

export async function deletePageAd(adId) {
  await deleteDoc(doc(getDb(), "fanpage_ads", adId));
}

export async function updateFanpage(pageId, fields) {
  await updateDoc(doc(getDb(), "fanpages", pageId), fields);
}

export async function deleteFanpage(pageId) {
  await deleteDoc(doc(getDb(), "fanpages", pageId));
}


export function subscribeCommunityGroupPosts(groupId, cb) {
  const q = query(collection(getDb(), "community_group_posts"), where("groupId", "==", groupId));
  return onSnapshot(q, (snap) => {
    cb(snap.docs.map((d) => ({ id: d.id, ...d.data() })).sort((a, b) => (b.timestamp || b.createdAt || 0) - (a.timestamp || a.createdAt || 0)));
  });
}

export async function createCommunityGroupPost(group, user, content, imageUrl = "") {
  if (user.role === "GUEST") throw new Error("Vui lòng đăng ký tài khoản mới được sử dụng tính năng này!");
  const ref = doc(collection(getDb(), "community_group_posts"));
  await setDoc(ref, {
    id: ref.id,
    groupId: group.id,
    groupName: group.name,
    authorId: user.id,
    authorName: user.displayName,
    authorAvatar: user.avatarUrl || "😀",
    content: (content || "").trim(),
    imageUrl,
    likedBy: [],
    commentCount: 0,
    timestamp: Date.now()
  });
}

export async function toggleLikeCommunityGroupPost(post, user) {
  if (user.role === "GUEST") throw new Error("Vui lòng đăng ký tài khoản mới được sử dụng tính năng này!");
  const liked = (post.likedBy || []).includes(user.id);
  await updateDoc(doc(getDb(), "community_group_posts", post.id), {
    likedBy: liked ? arrayRemove(user.id) : arrayUnion(user.id)
  });
}

export async function deleteCommunityGroupPost(postId) {
  await deleteDoc(doc(getDb(), "community_group_posts", postId));
}

export async function updateCommunityGroup(groupId, patch) {
  await updateDoc(doc(getDb(), "community_groups", groupId), patch);
}

export async function deleteCommunityGroup(groupId) {
  await deleteDoc(doc(getDb(), "community_groups", groupId));
}

export async function inviteMemberToCommunityGroup(groupId, targetUserId) {
  await updateDoc(doc(getDb(), "community_groups", groupId), {
    memberIds: arrayUnion(targetUserId)
  });
}

export function subscribeCommunityGroupJoinRequests(groupId, cb) {
  const q = query(collection(getDb(), "community_group_join_requests"), where("groupId", "==", groupId));
  return onSnapshot(q, (snap) => {
    cb(
      snap.docs
        .map((d) => ({ id: d.id, ...d.data() }))
        .filter((r) => r.status === "PENDING")
        .sort((a, b) => (b.timestamp || 0) - (a.timestamp || 0))
    );
  });
}

export async function requestJoinCommunityGroup(group, user) {
  if (user.role === "GUEST") throw new Error("Vui lòng đăng ký tài khoản mới được sử dụng tính năng này!");
  const docId = `${group.id}_${user.id}`;
  await setDoc(doc(getDb(), "community_group_join_requests", docId), {
    id: docId,
    groupId: group.id,
    userId: user.id,
    userName: user.displayName,
    userAvatar: user.avatarUrl || "😀",
    status: "PENDING",
    timestamp: Date.now()
  });
}

export async function approveGroupJoinRequest(req) {
  await updateDoc(doc(getDb(), "community_group_join_requests", req.id), { status: "APPROVED" });
  await updateDoc(doc(getDb(), "community_groups", req.groupId), { memberIds: arrayUnion(req.userId) });
}

export async function rejectGroupJoinRequest(requestId) {
  await updateDoc(doc(getDb(), "community_group_join_requests", requestId), { status: "REJECTED" });
}

export async function transferMoney(sender, recipient, rawAmount, note = "") {
  if (!sender || sender.role === "GUEST") throw new Error("Tài khoản Khách không thể sử dụng tính năng chuyển tiền!");
  if (!recipient || recipient.role === "GUEST") throw new Error("Không thể chuyển tiền cho tài khoản Khách!");
  if (!sender.id || !recipient.id) throw new Error("Thông tin tài khoản không hợp lệ!");
  if (sender.id === recipient.id) throw new Error("Bạn không thể tự chuyển tiền cho chính mình!");

  const amountVnd = Math.floor(Number(rawAmount || 0));
  if (!Number.isFinite(amountVnd) || amountVnd < 1000) throw new Error("Số tiền chuyển tối thiểu là 1.000đ!");

  const db = getDb();
  const now = Date.now();
  const sRef = doc(db, "user_wallets", sender.id);
  const rRef = doc(db, "user_wallets", recipient.id);
  const sSnap = await getDoc(sRef);
  const sData = sSnap.exists() ? sSnap.data() : {};
  const sBal = Number(sData.balanceVnd || 0);
  const sDebt = Number(sData.debtVnd || 0);
  const sDue = Number(sData.debtDueAt || 0);
  const isOverdue = sDebt > 0 && (Boolean(sData.badDebtFlag) || (sDue > 0 && now > sDue + 86400000));
  if (isOverdue) {
    await setDoc(sRef, { userId: sender.id, badDebtFlag: true, updatedAt: now }, { merge: true });
    throw new Error(`Tài khoản đang bị hạn chế tạm thời do trễ hạn trả góp quá 1 ngày. Vui lòng thanh toán đủ nợ ${sDebt.toLocaleString("vi-VN")}đ trước!`);
  }
  if (sBal < amountVnd) {
    throw new Error(`Số dư không đủ để chuyển ${amountVnd.toLocaleString("vi-VN")}đ (hiện có ${sBal.toLocaleString("vi-VN")}đ)!`);
  }

  const rSnap = await getDoc(rRef);
  const rData = rSnap.exists() ? rSnap.data() : {};
  const rBal = Number(rData.balanceVnd || 0);
  const rDebt = Number(rData.debtVnd || 0);

  const newSBal = sBal - amountVnd;
  const newRBal = rBal + amountVnd;

  await setDoc(sRef, { userId: sender.id, balanceVnd: newSBal, updatedAt: now }, { merge: true });
  await setDoc(rRef, { userId: recipient.id, balanceVnd: newRBal, updatedAt: now }, { merge: true });

  const cleanNote = (note || "").trim().slice(0, 160);
  await recordTx(
    sender.id,
    "DEBIT",
    amountVnd,
    newSBal,
    sDebt,
    `Chuyển tiền cho ${recipient.displayName}`,
    cleanNote || `Chuyển khoản đến @${recipient.username}`,
    sender.displayName
  );
  await recordTx(
    recipient.id,
    "CREDIT",
    amountVnd,
    newRBal,
    rDebt,
    `Nhận tiền từ ${sender.displayName}`,
    cleanNote || `Nhận chuyển khoản từ @${sender.username}`,
    sender.displayName
  );
  await pushNotification(
    recipient.id,
    "SYSTEM",
    sender,
    "",
    `Bạn vừa nhận được +${amountVnd.toLocaleString("vi-VN")}đ từ ${sender.displayName}${cleanNote ? ` — "${cleanNote}"` : ""}.`
  );
  return { newBalance: newSBal };
}

// ============================================================================
// TRÒ CHƠI: ĐỎ ĐEN ONLINE (TÀI XỈU ĐỒNG BỘ TOÀN SERVER 1:1 VỚI ANDROID v7.3.8)
// ============================================================================

export const DODEN_CONFIG = {
  BETTING_SECONDS: 20,
  ROLLING_MS: 1200,
  RESULT_MS: 2800,
  ROUND_DURATION_MS: 24000,
  HIGH_ROLLER_THRESHOLD_VND: 50000000
};

export function subscribeDoDenRound(roundId, cb) {
  return onSnapshot(doc(getDb(), "doden_rounds", String(roundId)), (snap) => {
    cb(snap.exists() ? { roundId, ...snap.data() } : { roundId, totalTaiVnd: 0, totalXiuVnd: 0, taiBetsCount: 0, xiuBetsCount: 0, settled: false });
  });
}

export function subscribeDoDenRecentRounds(cb) {
  const q = query(collection(getDb(), "doden_rounds"), where("settled", "==", true), limit(40));
  return onSnapshot(q, (snap) => {
    const list = snap.docs
      .map((d) => ({ roundId: Number(d.data().roundId || d.id || 0), ...d.data() }))
      .sort((a, b) => b.roundId - a.roundId)
      .slice(0, 16);
    cb(list);
  });
}

export async function ensureDoDenRoundResult(roundId) {
  const db = getDb();
  const ref = doc(db, "doden_rounds", String(roundId));
  const now = Date.now();
  return runTransaction(db, async (tx) => {
    const snap = await tx.get(ref);
    if (snap.exists() && snap.data().settled === true) {
      return { roundId, ...snap.data() };
    }
    const d1 = Math.floor(Math.random() * 6) + 1;
    const d2 = Math.floor(Math.random() * 6) + 1;
    const d3 = Math.floor(Math.random() * 6) + 1;
    const total = d1 + d2 + d3;
    const isTai = total >= 11;
    const payload = { roundId, d1, d2, d3, total, isTai, settled: true, timestamp: now };
    tx.set(ref, payload, { merge: true });
    return { ...(snap.exists() ? snap.data() : {}), ...payload };
  });
}

async function postDoDenAnnouncement(type, user, side, amountVnd, roundId, message) {
  await addDoc(collection(getDb(), "doden_announcements"), {
    type, userId: user.id, userName: user.displayName, side, amountVnd, roundId, message, timestamp: Date.now()
  }).catch(() => {});
}

export async function placeDoDenBet(user, side, rawAmount, roundId, prevSideTotal = 0) {
  if (!user || user.role === "GUEST") throw new Error("Tài khoản Khách không thể chơi Đỏ Đen!");
  const amountVnd = Math.floor(Number(rawAmount || 0));
  if (!Number.isFinite(amountVnd) || amountVnd < 1000) throw new Error("Mức cược tối thiểu là 1.000đ!");

  const db = getDb();
  const now = Date.now();
  const wRef = doc(db, "user_wallets", user.id);
  const wSnap = await getDoc(wRef);
  const w = wSnap.exists() ? wSnap.data() : {};
  const bal = Number(w.balanceVnd || 0);
  const debt = Number(w.debtVnd || 0);
  const due = Number(w.debtDueAt || 0);
  const isOverdue = debt > 0 && (Boolean(w.badDebtFlag) || (due > 0 && now > due + 86400000));
  if (isOverdue) {
    await setDoc(wRef, { userId: user.id, badDebtFlag: true, updatedAt: now }, { merge: true });
    throw new Error(`Tài khoản đang bị hạn chế do trễ hạn trả góp quá 1 ngày. Vui lòng thanh toán đủ nợ ${debt.toLocaleString("vi-VN")}đ trước!`);
  }
  if (bal < amountVnd) throw new Error(`Số dư không đủ để cược ${amountVnd.toLocaleString("vi-VN")}đ (hiện có ${bal.toLocaleString("vi-VN")}đ)!`);

  const newBal = bal - amountVnd;
  await setDoc(wRef, { userId: user.id, balanceVnd: newBal, updatedAt: now }, { merge: true });
  const shortNo = roundId % 100000;
  const sideLabel = side === "TAI" ? "TÀI" : "XỈU";
  await recordTx(
    user.id,
    "DEBIT",
    amountVnd,
    newBal,
    debt,
    `Cược Đỏ Đen • ${sideLabel} (Phiên #${shortNo})`,
    `Đặt cược ${amountVnd.toLocaleString("vi-VN")}đ vào cửa ${sideLabel}`,
    user.displayName
  );

  const rRef = doc(db, "doden_rounds", String(roundId));
  const patch = { roundId, timestamp: now };
  if (side === "TAI") {
    patch.totalTaiVnd = increment(amountVnd);
    patch.taiBetsCount = increment(1);
  } else {
    patch.totalXiuVnd = increment(amountVnd);
    patch.xiuBetsCount = increment(1);
  }
  await setDoc(rRef, patch, { merge: true }).catch(() => {});

  const cumulative = prevSideTotal + amountVnd;
  if (amountVnd >= DODEN_CONFIG.HIGH_ROLLER_THRESHOLD_VND || cumulative >= DODEN_CONFIG.HIGH_ROLLER_THRESHOLD_VND) {
    const showAmt = Math.max(amountVnd, cumulative);
    await postDoDenAnnouncement(
      "BIG_BET",
      user,
      side,
      showAmt,
      roundId,
      `🔥 ĐẠI GIA ${user.displayName} vừa đặt cược ${showAmt.toLocaleString("vi-VN")}đ vào cửa ${sideLabel} (Phiên #${shortNo})!`
    );
  }
  return { newBalance: newBal };
}

export async function payoutDoDenWin(user, payoutVnd, roundId, dice) {
  if (!payoutVnd || payoutVnd <= 0) return;
  const db = getDb();
  const now = Date.now();
  const wRef = doc(db, "user_wallets", user.id);
  const wSnap = await getDoc(wRef);
  const w = wSnap.exists() ? wSnap.data() : {};
  const bal = Number(w.balanceVnd || 0);
  const debt = Number(w.debtVnd || 0);
  const newBal = bal + payoutVnd;
  await setDoc(wRef, { userId: user.id, balanceVnd: newBal, updatedAt: now }, { merge: true });

  const total = dice.reduce((a, b) => a + b, 0);
  const isTai = total >= 11;
  const resLabel = isTai ? "TÀI" : "XỈU";
  const shortNo = roundId % 100000;
  await recordTx(
    user.id,
    "CREDIT",
    payoutVnd,
    newBal,
    debt,
    `Thắng Đỏ Đen • ${resLabel} (Phiên #${shortNo})`,
    `Xí ngầu: ${dice.join("-")} = ${total} (${resLabel})`,
    user.displayName
  );
  if (payoutVnd >= DODEN_CONFIG.HIGH_ROLLER_THRESHOLD_VND) {
    await postDoDenAnnouncement(
      "BIG_WIN",
      user,
      isTai ? "TAI" : "XIU",
      payoutVnd,
      roundId,
      `🏆 NỔ HŨ! ${user.displayName} vừa thắng lớn +${payoutVnd.toLocaleString("vi-VN")}đ cửa ${resLabel} (Phiên #${shortNo})!`
    );
  }
}

export function subscribeDoDenAnnouncements(cb) {
  const q = query(collection(getDb(), "doden_announcements"), orderBy("timestamp", "desc"), limit(8));
  return onSnapshot(q, (snap) => cb(snap.docs.map((d) => ({ id: d.id, ...d.data() }))));
}

export function subscribeDoDenChat(cb) {
  const q = query(collection(getDb(), "doden_chat"), orderBy("timestamp", "desc"), limit(40));
  return onSnapshot(q, (snap) => cb(snap.docs.map((d) => ({ id: d.id, ...d.data() })).reverse()));
}

export async function sendDoDenChat(user, content) {
  if (!user || user.role === "GUEST") throw new Error("Tài khoản Khách không thể chat trong phòng chơi!");
  if (user.isChatBanned && user.role !== "ADMIN") throw new Error("Bạn đang bị cấm chat!");
  const clean = (content || "").trim().slice(0, 240);
  if (!clean) throw new Error("Vui lòng nhập nội dung tin nhắn!");
  await addDoc(collection(getDb(), "doden_chat"), {
    senderId: user.id,
    senderName: user.displayName,
    senderAvatar: user.avatarUrl || "😀",
    content: clean,
    timestamp: Date.now()
  });
}



