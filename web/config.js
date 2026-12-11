/**
 * Cấu hình Firebase cho Chat Online Web (hongocnam.id.vn)
 * Đồng bộ trực tiếp cùng dự án Firebase với app Android (Project ID: calendar-b3db0).
 *
 * HƯỚNG DẪN:
 * Dán Firebase Web API Key của project "calendar-b3db0" vào trường apiKey bên dưới
 * (lấy tại Firebase Console -> Project Settings -> General -> Web API Key).
 */
window.CHAT_ONLINE_CONFIG = {
  siteDomain: "hongocnam.id.vn",
  appVersion: "7.3.3-web",
  firebase: {
    apiKey: "PASTE_YOUR_FIREBASE_WEB_API_KEY_HERE",
    authDomain: "calendar-b3db0.firebaseapp.com",
    projectId: "calendar-b3db0",
    storageBucket: "calendar-b3db0.appspot.com",
    messagingSenderId: "520431161544",
    appId: "1:520431161544:android:e063d159830ea22a4d55fd"
  }
};
