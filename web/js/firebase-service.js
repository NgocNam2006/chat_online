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
  increment
} from "https://www.gstatic.com/firebasejs/10.12.2/firebase-firestore.js";

const API_KEY_STORAGE = "chat_online_firebase_apikey";
const SESSION_STORAGE = "chat_online_user_session";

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

// SHA-256 hex lowercase — 100% compatible with Android AppStorage.hashPassword()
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
  const rightRotate = (value, amount) => (value >>> amount) | (value << (32 - amount));
  const mathPow = Math.pow;
  const maxWord = mathPow(2, 32);
  let result = "";
  const words = [];
  const asciiBitLength = ascii.length * 8;
  let hash = [];
  const k = [];
  let primeCounter = 0;
  const isComposite = {};
  for (let candidate = 2; primeCounter < 64; candidate++) {
    if (!isComposite[candidate]) {
      for (let i = 0; i < 313; i += candidate) isComposite[i] = candidate;
      hash[primeCounter] = (mathPow(candidate, 0.5) * maxWord) | 0;
      k[primeCounter++] = (mathPow(candidate, 1 / 3) * maxWord) | 0;
    }
  }
  ascii += "\x80";
  while ((ascii.length % 64) - 56) ascii += "\x00";
  for (let i = 0; i < ascii.length; i++) {
    const j = ascii.charCodeAt(i);
    words[i >> 2] |= j << (((3 - i) % 4) * 8);
  }
  words[words.length] = (asciiBitLength / maxWord) | 0;
  words[words.length] = asciiBitLength;
  for (let j = 0; j < words.length; ) {
    const w = words.slice(j, (j += 16));
    const oldHash = hash;
    hash = hash.slice(0, 8);
    for (let i = 0; i < 64; i++) {
      const w15 = w[i - 15], w2 = w[i - 2];
      const a = hash[0], e = hash[4];
      const temp1 =
        hash[7] +
        (rightRotate(e, 6) ^ rightRotate(e, 11) ^ rightRotate(e, 25)) +
        ((e & hash[5]) ^ (~e & hash[6])) +
        k[i] +
        (w[i] =
          i < 16
            ? w[i]
            : (w[i - 16] +
                (rightRotate(w15, 7) ^ rightRotate(w15, 18) ^ (w15 >>> 3)) +
                w[i - 7] +
                (rightRotate(w2, 17) ^ rightRotate(w2, 19) ^ (w2 >>> 10))) |
              0);
      const temp2 =
        (rightRotate(a, 2) ^ rightRotate(a, 13) ^ rightRotate(a, 22)) +
        ((a & hash[1]) ^ (a & hash[2]) ^ (hash[1] & hash[2]));
      hash = [(temp1 + temp2) | 0].concat(hash);
      hash[4] = (hash[4] + temp1) | 0;
    }
    for (let i = 0; i < 8; i++) hash[i] = (hash[i] + oldHash[i]) | 0;
  }
  for (let i = 0; i < 8; i++) {
    for (let j = 3; j + 1; j--) {
      const b = (hash[i] >> (j * 8)) & 255;
      result += (b < 16 ? "0" : "") + b.toString(16);
    }
  }
  return result;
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
  } catch {
    return null;
  }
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

// ============================================================================
// AUTHENTICATION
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
  if (cleanUser.length < 3) throw new Error("Tên đăng nhập tối thiểu 3 ký tự (chữ thường, số, ., _)");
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
  const hashed = await hashPassword(password);

  const payload = {
    username: cleanUser,
    passwordHash: hashed,
    displayName: cleanName,
    email: cleanEmail,
    avatarUrl: "😀",
    coverUrl: "",
    thoughtNote: "",
    bio: "",
    currentCity: "",
    hometown: "",
    relationshipStatus: "",
    education: "",
    gender: "Chưa cập nhật",
    birthday: "",
    socialLinks: [],
    friendIds: [],
    followerIds: [],
    boostedFollowers: 0,
    blockedIds: [],
    role,
    isBanned: false,
    isChatBanned: false,
    lastActive: now,
    createdAt: now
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
    username: `khach_${suffix}`,
    passwordHash: "",
    displayName: `Khách #${suffix}`,
    avatarUrl: "🧭",
    coverUrl: "",
    thoughtNote: "",
    bio: "",
    gender: "Chưa cập nhật",
    birthday: "",
    socialLinks: [],
    friendIds: [],
    followerIds: [],
    boostedFollowers: 0,
    blockedIds: [],
    role: "GUEST",
    isBanned: false,
    isChatBanned: false,
    lastActive: now,
    createdAt: now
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
  const tryDel = (ref) => deleteDoc(ref).catch(() => {});
  await Promise.all([
    tryDel(doc(firestore, "users", userId)),
    tryDel(doc(firestore, "user_social_meta", userId)),
    tryDel(doc(firestore, "user_security", userId)),
    tryDel(doc(firestore, "user_wallets", userId))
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
// REAL-TIME SUBSCRIPTIONS
// ============================================================================

export function subscribeSystemConfig(cb) {
  return onSnapshot(doc(getDb(), "system", "config"), (snap) => {
    const d = snap.exists() ? snap.data() : {};
    cb({
      announcement: d.announcement || "",
      maintenanceEnabled: Boolean(d.maintenanceEnabled),
      maintenanceMessage: d.maintenanceMessage || "Hệ thống đang bảo trì. Vui lòng quay lại sau!",
      guestLoginEnabled: d.guestLoginEnabled !== false,
      adminZaloPhone: d.adminZaloPhone || ""
    });
  });
}

export function subscribeAllUsers(cb) {
  return onSnapshot(collection(getDb(), "users"), (snap) => {
    cb(snap.docs.map(parseUser));
  });
}

export function subscribeUserMeta(cb) {
  return onSnapshot(collection(getDb(), "user_social_meta"), (snap) => {
    const map = {};
    snap.docs.forEach((d) => { map[d.id] = d.data(); });
    cb(map);
  });
}

export function subscribeSocialPosts(cb) {
  const q = query(collection(getDb(), "social_posts"), orderBy("timestamp", "desc"), limit(120));
  return onSnapshot(q, (snap) => {
    cb(snap.docs.map((d) => ({ id: d.id, ...d.data() })));
  });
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
    cb(
      snap.docs
        .map((d) => ({ id: d.id, ...d.data() }))
        .filter((s) => !s.expiresAt || s.expiresAt > now)
    );
  });
}

export function subscribeGlobalChat(cb) {
  const q = query(collection(getDb(), "global_chat"), orderBy("timestamp", "asc"), limit(150));
  return onSnapshot(q, (snap) => {
    cb(snap.docs.map((d) => ({ id: d.id, ...d.data() })));
  });
}

export function buildPrivateRoomId(a, b) {
  return [a, b].sort().join("_");
}

export function subscribePrivateChat(roomId, cb) {
  const q = query(
    collection(getDb(), "private_chats", roomId, "messages"),
    orderBy("timestamp", "asc"),
    limit(150)
  );
  return onSnapshot(q, (snap) => {
    cb(snap.docs.map((d) => ({ id: d.id, ...d.data() })));
  });
}

export function subscribeNotifications(userId, cb) {
  const q = query(
    collection(getDb(), "users", userId, "notifications"),
    orderBy("timestamp", "desc"),
    limit(60)
  );
  return onSnapshot(q, (snap) => {
    cb(snap.docs.map((d) => ({ id: d.id, ...d.data() })));
  });
}

export function subscribeFriendRequests(cb) {
  return onSnapshot(collection(getDb(), "friend_requests"), (snap) => {
    cb(snap.docs.map((d) => ({ id: d.id, ...d.data() })));
  });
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

export function subscribeWallet(userId, cb) {
  return onSnapshot(doc(getDb(), "user_wallets", userId), (snap) => {
    const d = snap.exists() ? snap.data() : {};
    cb({
      userId,
      balance: Number(d.balance || 0),
      debtAmount: Number(d.debtAmount || 0),
      isBadDebt: Boolean(d.isBadDebt)
    });
  });
}

export function subscribeWalletTransactions(userId, cb) {
  const q = query(collection(getDb(), "wallet_transactions"), where("userId", "==", userId));
  return onSnapshot(q, (snap) => {
    cb(snap.docs.map((d) => ({ id: d.id, ...d.data() })).sort((a, b) => (b.timestamp || 0) - (a.timestamp || 0)));
  });
}

// ============================================================================
// MUTATIONS
// ============================================================================

export async function pushNotification(targetUserId, type, actor, targetId, previewText) {
  if (!targetUserId || targetUserId === actor.id) return;
  await setDoc(doc(getDb(), "users", targetUserId, "notifications", uuid()), {
    type,
    actorId: actor.id,
    actorName: actor.displayName,
    actorAvatar: actor.avatarUrl || "😀",
    targetId,
    previewText,
    isRead: false,
    timestamp: Date.now()
  }).catch(() => {});
}

export async function createPost(user, content, imageUrl = "") {
  if (user.role === "GUEST") throw new Error("Vui lòng đăng ký tài khoản mới được sử dụng tính năng này!");
  const id = uuid();
  await setDoc(doc(getDb(), "social_posts", id), {
    authorId: user.id,
    authorName: user.displayName,
    authorAvatar: user.avatarUrl || "😀",
    content: content.trim(),
    imageUrl,
    likedBy: [],
    boostedLikes: 0,
    commentCount: 0,
    shareCount: 0,
    timestamp: Date.now()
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

export async function deletePost(postId) {
  await deleteDoc(doc(getDb(), "social_posts", postId));
}

export async function sharePost(post, user) {
  if (user.role === "GUEST") throw new Error("Vui lòng đăng ký tài khoản mới được sử dụng tính năng này!");
  const newId = uuid();
  await setDoc(doc(getDb(), "social_posts", newId), {
    authorId: user.id,
    authorName: user.displayName,
    authorAvatar: user.avatarUrl || "😀",
    content: `🔁 Chia sẻ bài viết của ${post.authorName}:\n${post.content || ""}`,
    imageUrl: post.imageUrl || "",
    likedBy: [],
    boostedLikes: 0,
    commentCount: 0,
    shareCount: 0,
    timestamp: Date.now()
  });
  await updateDoc(doc(getDb(), "social_posts", post.id), { shareCount: increment(1) });
  await pushNotification(post.authorId, "SHARE", user, post.id, "đã chia sẻ bài viết của bạn");
}

export async function fetchPostComments(postId) {
  const snap = await getDocs(
    query(collection(getDb(), "social_posts", postId, "comments"), orderBy("timestamp", "asc"))
  );
  return snap.docs.map((d) => ({ id: d.id, ...d.data() }));
}

export async function addPostComment(post, user, content) {
  if (user.role === "GUEST") throw new Error("Vui lòng đăng ký tài khoản mới được sử dụng tính năng này!");
  const text = content.trim();
  if (!text) return;
  const cid = uuid();
  await setDoc(doc(getDb(), "social_posts", post.id, "comments", cid), {
    postId: post.id,
    authorId: user.id,
    authorName: user.displayName,
    authorAvatar: user.avatarUrl || "😀",
    content: text,
    timestamp: Date.now()
  });
  await updateDoc(doc(getDb(), "social_posts", post.id), { commentCount: increment(1) });
  await pushNotification(post.authorId, "COMMENT", user, post.id, `đã bình luận: "${text.slice(0, 50)}"`);
}

export async function createStory(user, textContent, imageUrl = "", bgColorHex = 0xFF1877F2) {
  if (user.role === "GUEST") throw new Error("Vui lòng đăng ký tài khoản mới được sử dụng tính năng này!");
  const now = Date.now();
  await addDoc(collection(getDb(), "stories"), {
    authorId: user.id,
    authorName: user.displayName,
    authorAvatar: user.avatarUrl || "😀",
    textContent: textContent.trim(),
    imageUrl,
    bgColorHex,
    viewerIds: [user.id],
    createdAt: now,
    expiresAt: now + 24 * 60 * 60 * 1000
  });
}

export async function sendGlobalMessage(user, content, imageUrl = "") {
  if (user.isChatBanned && user.role !== "ADMIN") throw new Error("Bạn đã bị cấm chat!");
  await setDoc(doc(getDb(), "global_chat", uuid()), {
    senderId: user.id,
    senderName: user.displayName,
    senderAvatar: user.avatarUrl || "😀",
    senderRole: user.role || "USER",
    content: content.trim(),
    imageUrl,
    reactions: {},
    pollQuestion: "",
    pollOptions: [],
    timestamp: Date.now(),
    isPinned: false
  });
}

export async function sendPrivateMessage(sender, receiver, content, imageUrl = "") {
  if (sender.isChatBanned && sender.role !== "ADMIN") throw new Error("Bạn đã bị cấm chat!");
  const roomId = buildPrivateRoomId(sender.id, receiver.id);
  await setDoc(doc(getDb(), "private_chats", roomId, "messages", uuid()), {
    senderId: sender.id,
    senderName: sender.displayName,
    receiverId: receiver.id,
    content: content.trim(),
    imageUrl,
    reactions: {},
    pollQuestion: "",
    pollOptions: [],
    timestamp: Date.now()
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
  const reqId = `${actor.id}_${targetUserId}`;
  await setDoc(doc(getDb(), "friend_requests", reqId), {
    fromUserId: actor.id,
    fromUserName: actor.displayName,
    fromUserAvatar: actor.avatarUrl || "😀",
    toUserId: targetUserId,
    status: "PENDING",
    timestamp: Date.now()
  });
}

export async function acceptFriendRequest(req, myUser) {
  await updateDoc(doc(getDb(), "users", myUser.id), { friendIds: arrayUnion(req.fromUserId) });
  await updateDoc(doc(getDb(), "users", req.fromUserId), { friendIds: arrayUnion(myUser.id) });
  await deleteDoc(doc(getDb(), "friend_requests", req.id));
  await pushNotification(req.fromUserId, "FRIEND_ACCEPT", myUser, myUser.id, "đã chấp nhận lời mời kết bạn");
}

export async function declineFriendRequest(reqId) {
  await deleteDoc(doc(getDb(), "friend_requests", reqId));
}

export async function updateProfile(user, fields) {
  if (user.role === "GUEST") throw new Error("Vui lòng đăng ký tài khoản mới được sử dụng tính năng này!");
  await setDoc(doc(getDb(), "users", user.id), fields, { merge: true });
}

export async function updateProfileModes(userId, { isProfileLocked, isProfessionalMode, professionalCategory }) {
  await setDoc(
    doc(getDb(), "user_social_meta", userId),
    {
      isProfileLocked: Boolean(isProfileLocked),
      isProfessionalMode: Boolean(isProfessionalMode),
      professionalCategory: professionalCategory || "Người sáng tạo nội dung số"
    },
    { merge: true }
  );
}

export async function changePassword(userId, oldPass, newPass) {
  if (newPass.length < 6) throw new Error("Mật khẩu mới tối thiểu 6 ký tự");
  const snap = await getDoc(doc(getDb(), "users", userId));
  if (!snap.exists()) throw new Error("Không tìm thấy tài khoản");
  const oldHash = await hashPassword(oldPass);
  if (snap.data().passwordHash !== oldHash) throw new Error("Mật khẩu hiện tại không đúng!");
  const newHash = await hashPassword(newPass);
  await updateDoc(doc(getDb(), "users", userId), { passwordHash: newHash });
}

export async function createFanpage(user, name, category, bio) {
  if (user.role === "GUEST") throw new Error("Vui lòng đăng ký tài khoản mới được sử dụng tính năng này!");
  const ref = await addDoc(collection(getDb(), "fanpages"), {
    name: name.trim(),
    category: category.trim() || "Cộng đồng",
    bio: bio.trim(),
    avatarUrl: "🚩",
    coverUrl: "",
    creatorId: user.id,
    creatorName: user.displayName,
    followerIds: [user.id],
    boostedFollowers: 0,
    isVerified: false,
    createdAt: Date.now()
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
    pageId: page.id,
    pageName: page.name,
    pageAvatar: page.avatarUrl || "🚩",
    authorId: user.id,
    content: content.trim(),
    imageUrl,
    extraImages: [],
    likedBy: [],
    boostedLikes: 0,
    commentCount: 0,
    shareCount: 0,
    timestamp: Date.now()
  });
}

export async function toggleLikeFanpagePost(post, user) {
  if (user.role === "GUEST") throw new Error("Vui lòng đăng ký tài khoản mới được sử dụng tính năng này!");
  const liked = (post.likedBy || []).includes(user.id);
  await updateDoc(doc(getDb(), "fanpage_posts", post.id), {
    likedBy: liked ? arrayRemove(user.id) : arrayUnion(user.id)
  });
}

export async function redeemCreditVoucher(user, rawCode) {
  if (user.role === "GUEST") throw new Error("Vui lòng đăng ký tài khoản mới được sử dụng tính năng này!");
  const code = rawCode.trim().toUpperCase();
  if (!code) throw new Error("Vui lòng nhập mã Voucher");
  const vRef = doc(getDb(), "vouchers", code);
  const vSnap = await getDoc(vRef);
  if (!vSnap.exists()) throw new Error("Mã Voucher không tồn tại!");
  const v = vSnap.data();
  if (v.isActive === false) throw new Error("Mã Voucher đã bị tắt!");
  if (v.type !== "CREDIT_WALLET") throw new Error("Voucher này là mã giảm giá khi thanh toán, không phải mã cộng tiền!");
  const usedBy = Array.isArray(v.usedBy) ? v.usedBy : [];
  if (usedBy.includes(user.id)) throw new Error("Bạn đã sử dụng mã Voucher này rồi!");
  if (v.maxUses > 0 && usedBy.length >= v.maxUses) throw new Error("Mã Voucher đã hết lượt sử dụng!");

  const amount = Number(v.value || 0);
  const wRef = doc(getDb(), "user_wallets", user.id);
  const wSnap = await getDoc(wRef);
  const curBal = wSnap.exists() ? Number(wSnap.data().balance || 0) : 0;
  const newBal = curBal + amount;

  await setDoc(wRef, { userId: user.id, balance: newBal, updatedAt: Date.now() }, { merge: true });
  await updateDoc(vRef, { usedBy: arrayUnion(user.id) });
  await addDoc(collection(getDb(), "wallet_transactions"), {
    userId: user.id,
    type: "TOPUP",
    amount,
    description: `Nhập Voucher cộng tiền ${code}`,
    balanceAfter: newBal,
    timestamp: Date.now()
  });
  return amount;
}

export async function purchaseTickXanhInstant(user, price = 50000) {
  if (user.role === "GUEST") throw new Error("Vui lòng đăng ký tài khoản mới được sử dụng tính năng này!");
  const metaSnap = await getDoc(doc(getDb(), "user_social_meta", user.id));
  if (metaSnap.exists() && metaSnap.data().isVerified) {
    throw new Error("Tài khoản của bạn đã có Tick xanh rồi!");
  }
  const wRef = doc(getDb(), "user_wallets", user.id);
  const wSnap = await getDoc(wRef);
  const curBal = wSnap.exists() ? Number(wSnap.data().balance || 0) : 0;
  if (curBal < price) throw new Error(`Số dư ví không đủ! Cần ${price.toLocaleString("vi-VN")}đ (hiện có ${curBal.toLocaleString("vi-VN")}đ).`);

  const newBal = curBal - price;
  await setDoc(wRef, { userId: user.id, balance: newBal, updatedAt: Date.now() }, { merge: true });
  await setDoc(doc(getDb(), "user_social_meta", user.id), { isVerified: true }, { merge: true });
  await addDoc(collection(getDb(), "wallet_transactions"), {
    userId: user.id,
    type: "PURCHASE",
    amount: -price,
    description: "Mua Tick xanh cá nhân (kích hoạt ngay)",
    balanceAfter: newBal,
    timestamp: Date.now()
  });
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

export async function adminToggleVerified(userId, isVerified) {
  await setDoc(doc(getDb(), "user_social_meta", userId), { isVerified }, { merge: true });
}

export async function adminDeleteUser(userId) {
  await deleteDoc(doc(getDb(), "users", userId));
}

export async function adminCreateVoucher({ code, type, value, maxUses }) {
  const clean = code.trim().toUpperCase();
  if (!clean) throw new Error("Vui lòng nhập mã Voucher");
  await setDoc(doc(getDb(), "vouchers", clean), {
    code: clean,
    type,
    value: Number(value || 0),
    maxUses: Number(maxUses || 100),
    usedBy: [],
    isActive: true,
    createdAt: Date.now()
  });
}

export async function markNotificationRead(userId, notifId) {
  await updateDoc(doc(getDb(), "users", userId, "notifications", notifId), { isRead: true }).catch(() => {});
}

// Compress image file to Base64 JPEG (matching Android app Base64 storage)
export function compressImageFile(file, maxSize = 900, quality = 0.78) {
  return new Promise((resolve, reject) => {
    const reader = new FileReader();
    reader.onerror = () => reject(new Error("Không thể đọc ảnh"));
    reader.onload = () => {
      const img = new Image();
      img.onerror = () => reject(new Error("File không phải hình ảnh hợp lệ"));
      img.onload = () => {
        let w = img.width;
        let h = img.height;
        if (w > maxSize || h > maxSize) {
          if (w > h) { h = Math.round((h * maxSize) / w); w = maxSize; }
          else { w = Math.round((w * maxSize) / h); h = maxSize; }
        }
        const canvas = document.createElement("canvas");
        canvas.width = w;
        canvas.height = h;
        canvas.getContext("2d").drawImage(img, 0, 0, w, h);
        resolve(canvas.toDataURL("image/jpeg", quality));
      };
      img.src = reader.result;
    };
    reader.readAsDataURL(file);
  });
}
