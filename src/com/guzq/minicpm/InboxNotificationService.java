package com.guzq.minicpm;

import android.app.ActivityOptions;
import android.app.Notification;
import android.app.PendingIntent;
import android.content.Context;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.os.Bundle;
import android.service.notification.NotificationListenerService;
import android.service.notification.StatusBarNotification;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;

/**
 * 100% 本地离线通知捕获缓冲队列 + 原生 PendingIntent 精准会话直达缓存：
 * 仅写入应用私有目录 inbox_queue.json，绝不联网上传。
 */
public class InboxNotificationService extends NotificationListenerService {
    public static final ConcurrentHashMap<Long, PendingIntent> LIVE_CONTENT_INTENTS = new ConcurrentHashMap<>();
    private static final int MAX_CACHED_INTENTS = 64;
    private static final AtomicLong LAST_NOTIF_ID = new AtomicLong(0L);

    private static long nextNotifId() {
        long now = System.currentTimeMillis();
        while (true) {
            long prev = LAST_NOTIF_ID.get();
            long next = Math.max(now, prev + 1);
            if (LAST_NOTIF_ID.compareAndSet(prev, next)) {
                return next;
            }
        }
    }

    private static void cachePendingIntent(long id, PendingIntent pi) {
        if (pi == null) return;
        LIVE_CONTENT_INTENTS.put(id, pi);
        while (LIVE_CONTENT_INTENTS.size() > MAX_CACHED_INTENTS) {
            Long oldestKey = null;
            for (Long k : LIVE_CONTENT_INTENTS.keySet()) {
                if (oldestKey == null || k < oldestKey) {
                    oldestKey = k;
                }
            }
            if (oldestKey == null) break;
            LIVE_CONTENT_INTENTS.remove(oldestKey);
        }
    }

    public static String resolveFallbackAppName(String pkg) {
        if (pkg == null || pkg.isEmpty()) return "通知";
        switch (pkg) {
            case "com.tencent.mm":
                return "微信";
            case "com.android.mms":
            case "com.google.android.apps.messaging":
                return "系统短信";
            case "com.eg.android.AlipayGphone":
                return "支付宝";
            case "cmb.pb":
                return "招商银行";
            case "com.cainiao.wireless":
                return "菜鸟";
            case "com.taobao.taobao":
                return "淘宝";
            case "com.jingdong.app.mall":
                return "京东";
            case "com.sankuai.meituan":
                return "美团";
            case "com.alibaba.android.rimet":
                return "钉钉";
            case "com.ss.android.lark":
                return "飞书";
            case "com.tencent.mobileqq":
                return "QQ";
            case "share":
                return "系统分享";
            default:
                String lower = pkg.toLowerCase(Locale.ROOT);
                if (lower.contains("mms") || lower.contains("sms") || lower.contains("messaging")) {
                    return "系统短信";
                }
                if (lower.contains("calendar")) {
                    return "系统日历";
                }
                if (lower.contains("deskclock") || lower.contains("clock")) {
                    return "系统时钟";
                }
                return pkg;
        }
    }

    private String resolveAppName(String pkg) {
        if (pkg == null || pkg.isEmpty()) return "通知";
        try {
            PackageManager pm = getPackageManager();
            if (pm != null) {
                ApplicationInfo ai = pm.getApplicationInfo(pkg, 0);
                CharSequence label = pm.getApplicationLabel(ai);
                if (label != null) {
                    String s = label.toString().trim();
                    if (!s.isEmpty() && !s.equals(pkg)) {
                        return s;
                    }
                }
            }
        } catch (Throwable ignored) {}
        return resolveFallbackAppName(pkg);
    }

    public static boolean fireCachedIntent(long notifId) {
        return fireCachedIntent(null, notifId);
    }

    public static boolean fireCachedIntent(Context ctx, long notifId) {
        if (notifId <= 0) return false;
        PendingIntent pi = LIVE_CONTENT_INTENTS.get(notifId);
        if (pi == null) return false;
        try {
            ActivityOptions opts = ActivityOptions.makeBasic();
            try {
                // Android 14+ (API 34+): MODE_BACKGROUND_ACTIVITY_START_ALLOWED = 1
                Method m = ActivityOptions.class.getMethod(
                        "setPendingIntentBackgroundActivityStartMode", int.class);
                m.invoke(opts, 1);
            } catch (Throwable ignored1) {
                try {
                    // Android 13 (API 33) fallback
                    Method mLegacy = ActivityOptions.class.getMethod(
                            "setPendingIntentBackgroundActivityLaunchAllowed", boolean.class);
                    mLegacy.invoke(opts, true);
                } catch (Throwable ignored2) {}
            }
            pi.send(ctx, 0, null, null, null, null, opts.toBundle());
            return true;
        } catch (Throwable firstErr) {
            try {
                pi.send();
                return true;
            } catch (Throwable secondErr) {
                LIVE_CONTENT_INTENTS.remove(notifId);
                return false;
            }
        }
    }

    @Override
    public void onNotificationPosted(StatusBarNotification sbn) {
        if (sbn == null) return;
        String pkg = sbn.getPackageName();
        if ("com.guzq.minicpm".equals(pkg) || "android".equals(pkg) || "com.android.systemui".equals(pkg)) {
            return;
        }
        Notification n = sbn.getNotification();
        if (n == null || n.extras == null) return;
        Bundle ex = n.extras;
        CharSequence titleCs = ex.getCharSequence(Notification.EXTRA_TITLE);
        CharSequence textCs = ex.getCharSequence(Notification.EXTRA_TEXT);
        CharSequence bigTextCs = ex.getCharSequence(Notification.EXTRA_BIG_TEXT);
        String title = titleCs != null ? titleCs.toString().trim() : "";
        String text = textCs != null ? textCs.toString().trim() : "";
        String bigText = bigTextCs != null ? bigTextCs.toString().trim() : "";
        if (bigText.length() > text.length()) {
            text = bigText;
        }
        if (text.isEmpty() || text.length() < 4) return;

        long id = nextNotifId();
        boolean hasIntent = (n.contentIntent != null);
        if (hasIntent) {
            cachePendingIntent(id, n.contentIntent);
        }
        String appName = resolveAppName(pkg);

        try {
            File dir = new File(getFilesDir(), "personal_db");
            if (!dir.exists()) dir.mkdirs();
            File f = new File(dir, "inbox_queue.json");
            JSONArray arr = new JSONArray();
            if (f.exists() && f.length() > 0) {
                byte[] buf = new byte[(int) Math.min(f.length(), 65536)];
                try (FileInputStream in = new FileInputStream(f)) {
                    int len = in.read(buf);
                    if (len > 0) arr = new JSONArray(new String(buf, 0, len, StandardCharsets.UTF_8));
                } catch (Exception ignored) {}
            }
            JSONObject item = new JSONObject();
            item.put("id", id);
            item.put("pkg", pkg);
            item.put("appName", appName);
            item.put("title", title);
            item.put("text", text);
            item.put("time", new SimpleDateFormat("MM-dd HH:mm", Locale.CHINA).format(new Date()));
            item.put("hasIntent", hasIntent);
            arr.put(item);
            // Keep latest 30 notifications
            JSONArray trimmed = new JSONArray();
            int start = Math.max(0, arr.length() - 30);
            for (int i = start; i < arr.length(); i++) trimmed.put(arr.get(i));
            try (FileOutputStream out = new FileOutputStream(f)) {
                out.write(trimmed.toString().getBytes(StandardCharsets.UTF_8));
            }
        } catch (Exception ignored) {}
    }
}
