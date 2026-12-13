package com.guzq.minicpm;

import android.app.Activity;
import android.app.ActivityManager;
import android.app.KeyguardManager;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.ComponentName;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.IntentFilter;
import android.database.Cursor;
import android.graphics.Color;
import android.graphics.Typeface;
import android.hardware.biometrics.BiometricPrompt;
import android.net.Uri;
import android.os.BatteryManager;
import android.os.Build;
import android.os.Bundle;
import android.os.CancellationSignal;
import android.os.Handler;
import android.os.Looper;
import android.os.StatFs;
import android.os.VibrationEffect;
import android.os.Vibrator;
import android.provider.AlarmClock;
import android.provider.CalendarContract;
import android.provider.OpenableColumns;
import android.provider.Settings;
import android.provider.Telephony;
import android.util.Base64;
import android.view.Gravity;
import android.view.View;
import android.view.Window;
import android.webkit.JavascriptInterface;
import android.webkit.ValueCallback;
import android.webkit.WebChromeClient;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.URL;
import java.net.URLDecoder;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.security.KeyStore;
import java.security.SecureRandom;
import java.security.cert.CertificateException;
import java.security.cert.CertificateFactory;
import java.security.cert.X509Certificate;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Calendar;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import java.util.zip.ZipOutputStream;
import javax.net.ssl.HttpsURLConnection;
import javax.net.ssl.SSLContext;
import javax.net.ssl.SSLSocket;
import javax.net.ssl.SSLSocketFactory;
import javax.net.ssl.TrustManager;
import javax.net.ssl.TrustManagerFactory;
import javax.net.ssl.X509TrustManager;

public class MainActivity extends Activity {
    private volatile int activePort = 18081;
    private static final int REQ_PICK_GGUF = 1001;
    private static final int REQ_WEB_FILE = 1002;
    private static final int REQ_DEVICE_CRED = 1003;
    private static final long IDLE_HIBERNATE_MS = 90_000L;

    private static final String V4_MODEL = "MiniCPM-V-4-Q4_K_M.gguf";
    private static final String V4_MMPROJ = "mmproj-MiniCPM-V-4-f16.gguf";
    private static final String TEXT_MODEL = "MiniCPM5-1B-Q8_0.gguf";
    private static final AtomicLong LAST_RECORD_ID = new AtomicLong(0L);

    private static long nextRecordId() {
        long now = System.currentTimeMillis();
        while (true) {
            long prev = LAST_RECORD_ID.get();
            long next = Math.max(now, prev + 1);
            if (LAST_RECORD_ID.compareAndSet(prev, next)) {
                return next;
            }
        }
    }

    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private Process serverProcess;
    private volatile boolean destroyed = false;
    private volatile boolean hibernatedByIdle = false;
    private volatile boolean busyBackgroundTask = false;
    private volatile boolean webReady = false;
    private volatile String currentMode = "1b";
    private volatile javax.net.ssl.SSLSocketFactory cachedStrictNasSslFactory;
    private volatile javax.net.ssl.SSLSocketFactory cachedFlexibleNasSslFactory;
    private ValueCallback<Uri[]> webFileCallback;

    private FrameLayout root;
    private LinearLayout loadingLayout;
    private TextView statusText;
    private ProgressBar progressBar;
    private Button pickBtn;
    private WebView webView;
    private File dbDir;
    private File vaultDir;
    private File stateFile;
    private File inboxFile;

    private final Runnable idleHibernateTask = () -> {
        if (!busyBackgroundTask && serverProcess != null && serverProcess.isAlive()) {
            hibernatedByIdle = true;
            stopServer();
            logPrivacyAudit("脉冲省电休眠：后台空闲90秒，已自动释放 1.5GB 推理内存");
        }
    };

    private final Runnable clearClipboardTask = () -> {
        try {
            ClipboardManager cm = (ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
            if (cm != null) {
                if (Build.VERSION.SDK_INT >= 28) cm.clearPrimaryClip();
                else cm.setPrimaryClip(ClipData.newPlainText("", ""));
            }
        } catch (Exception ignored) {}
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        dbDir = new File(getFilesDir(), "personal_db");
        if (!dbDir.exists()) dbDir.mkdirs();
        vaultDir = new File(getFilesDir(), "file_vault");
        if (!vaultDir.exists()) vaultDir.mkdirs();
        stateFile = new File(dbDir, "state.json");
        inboxFile = new File(dbDir, "inbox_queue.json");
        ensureStateInitialized();

        Window win = getWindow();
        win.setStatusBarColor(Color.parseColor("#090B10"));
        win.setNavigationBarColor(Color.parseColor("#0D111A"));

        root = new FrameLayout(this);
        root.setBackgroundColor(Color.parseColor("#090B10"));

        WebView.setWebContentsDebuggingEnabled(true);
        webView = new WebView(this);
        webView.setBackgroundColor(Color.parseColor("#090B10"));
        webView.setVisibility(View.GONE);
        WebSettings ws = webView.getSettings();
        ws.setJavaScriptEnabled(true);
        ws.setDomStorageEnabled(true);
        ws.setAllowFileAccess(true);
        ws.setAllowFileAccessFromFileURLs(true);
        ws.setAllowUniversalAccessFromFileURLs(true);
        webView.addJavascriptInterface(new PersonalBridge(), "PersonalOS");
        webView.setWebViewClient(new WebViewClient() {
            @Override
            public void onPageFinished(WebView view, String url) {
                webReady = true;
                notifyWebIncomingIfAny();
            }
        });
        webView.setWebChromeClient(new WebChromeClient() {
            @Override
            public boolean onShowFileChooser(WebView view, ValueCallback<Uri[]> filePathCallback,
                                             FileChooserParams fileChooserParams) {
                if (webFileCallback != null) webFileCallback.onReceiveValue(null);
                webFileCallback = filePathCallback;
                Intent intent = new Intent(Intent.ACTION_GET_CONTENT);
                intent.addCategory(Intent.CATEGORY_OPENABLE);
                intent.setType("*/*");
                try {
                    startActivityForResult(Intent.createChooser(intent, "选择图片或文件"), REQ_WEB_FILE);
                    return true;
                } catch (Exception e) {
                    webFileCallback = null;
                    return false;
                }
            }
        });
        root.addView(webView, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));

        loadingLayout = new LinearLayout(this);
        loadingLayout.setOrientation(LinearLayout.VERTICAL);
        loadingLayout.setGravity(Gravity.CENTER);
        loadingLayout.setPadding(64, 64, 64, 64);

        TextView title = new TextView(this);
        title.setText("✦ 灵犀 Aura");
        title.setTextColor(Color.parseColor("#F8FAFC"));
        title.setTextSize(24f);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        title.setGravity(Gravity.CENTER);
        loadingLayout.addView(title);

        progressBar = new ProgressBar(this);
        LinearLayout.LayoutParams pbLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        pbLp.topMargin = 48;
        loadingLayout.addView(progressBar, pbLp);

        statusText = new TextView(this);
        statusText.setText("正在唤醒端侧私人外脑 · 物理级零外发...");
        statusText.setTextColor(Color.parseColor("#94A3B8"));
        statusText.setTextSize(13.5f);
        statusText.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams stLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        stLp.topMargin = 32;
        loadingLayout.addView(statusText, stLp);

        pickBtn = new Button(this);
        pickBtn.setText("选择本地 .gguf 模型文件");
        pickBtn.setVisibility(View.GONE);
        pickBtn.setOnClickListener(v -> openModelPicker());
        LinearLayout.LayoutParams btLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        btLp.topMargin = 40;
        loadingLayout.addView(pickBtn, btLp);

        root.addView(loadingLayout, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));

        setContentView(root);

        // Process incoming WeChat / global file share intent immediately!
        handleIncomingIntent(getIntent());
        launchMode("1b");
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        handleIncomingIntent(intent);
    }

    @Override
    protected void onStart() {
        super.onStart();
        mainHandler.removeCallbacks(idleHibernateTask);
        if (hibernatedByIdle && (serverProcess == null || !serverProcess.isAlive())) {
            hibernatedByIdle = false;
            launchMode(currentMode);
        }
    }

    @Override
    protected void onStop() {
        super.onStop();
        mainHandler.removeCallbacks(idleHibernateTask);
        mainHandler.postDelayed(idleHibernateTask, IDLE_HIBERNATE_MS);
    }

    // ====== 微信「用其他应用打开」与全系统 */* 文件流式接收引擎 ======
    private void handleIncomingIntent(Intent intent) {
        if (intent == null) return;
        String action = intent.getAction();
        if (action == null) return;

        List<Uri> uris = new ArrayList<>();
        String sharedText = null;

        if (Intent.ACTION_SEND.equals(action)) {
            Uri stream = intent.getParcelableExtra(Intent.EXTRA_STREAM);
            if (stream != null) uris.add(stream);
            else sharedText = intent.getStringExtra(Intent.EXTRA_TEXT);
        } else if (Intent.ACTION_SEND_MULTIPLE.equals(action)) {
            ArrayList<Uri> list = intent.getParcelableArrayListExtra(Intent.EXTRA_STREAM);
            if (list != null) uris.addAll(list);
        } else if (Intent.ACTION_VIEW.equals(action)) {
            Uri data = intent.getData();
            if (data != null && ("content".equals(data.getScheme()) || "file".equals(data.getScheme()))) {
                uris.add(data);
            }
        }

        if (uris.isEmpty() && (sharedText == null || sharedText.trim().isEmpty())) return;

        // Clear action so rotation doesn't re-ingest
        intent.setAction(Intent.ACTION_MAIN);

        final String finalSharedText = sharedText;
        new Thread(() -> {
            busyBackgroundTask = true;
            try {
                if (finalSharedText != null && !finalSharedText.trim().isEmpty()) {
                    enqueueSharedText(finalSharedText.trim());
                }
                for (Uri u : uris) {
                    ingestSingleUri(u);
                }
                notifyWebIncomingIfAny();
            } finally {
                busyBackgroundTask = false;
            }
        }).start();
    }

    private void enqueueSharedText(String txt) {
        try {
            JSONArray arr = new JSONArray();
            if (inboxFile.exists() && inboxFile.length() > 0) {
                byte[] buf = new byte[(int) Math.min(inboxFile.length(), 65536)];
                try (FileInputStream in = new FileInputStream(inboxFile)) {
                    int n = in.read(buf);
                    if (n > 0) arr = new JSONArray(new String(buf, 0, n, StandardCharsets.UTF_8));
                } catch (Exception ignored) {}
            }
            JSONObject item = new JSONObject();
            item.put("id", nextRecordId());
            item.put("pkg", "share");
            item.put("appName", "系统分享");
            item.put("title", "外部分享文本");
            item.put("text", txt);
            item.put("time", nowTime());
            item.put("hasIntent", false);
            arr.put(item);
            writeJsonFile(inboxFile, arr.toString());
            logPrivacyAudit("接收系统分享文本 (" + txt.length() + " 字)，已进入本地离线提纯队列");
        } catch (Exception ignored) {}
    }

    private JSONObject ingestSingleUri(Uri uri) {
        try {
            String origName = "微信转存文件_" + (System.currentTimeMillis() % 100000);
            try (Cursor c = getContentResolver().query(uri, null, null, null, null)) {
                if (c != null && c.moveToFirst()) {
                    int idx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME);
                    if (idx >= 0 && c.getString(idx) != null && !c.getString(idx).trim().isEmpty()) {
                        origName = c.getString(idx).trim();
                    }
                }
            } catch (Exception ignored) {}
            if (origName.startsWith("微信转存文件_") && uri.getLastPathSegment() != null) {
                String seg = new File(uri.getLastPathSegment()).getName();
                if (seg.contains(".")) origName = seg;
            }

            String safeName = origName.replaceAll("[\\\\/:*?\"<>|]", "_");
            long id = nextRecordId();
            String storedName = id + "_" + safeName;
            File dst = new File(vaultDir, storedName);

            long totalBytes = 0;
            try (InputStream in = getContentResolver().openInputStream(uri);
                 FileOutputStream out = new FileOutputStream(dst)) {
                if (in == null) return null;
                byte[] buf = new byte[65536];
                int n;
                while ((n = in.read(buf)) > 0) {
                    out.write(buf, 0, n);
                    totalBytes += n;
                }
            }

            String snippet = extractTextPreview(dst, safeName);
            String sourceLabel = "外部转存/微信";
            String tStr = nowTime();
            JSONObject rec = new JSONObject();
            rec.put("id", id);
            rec.put("name", origName);
            rec.put("storedName", storedName);
            rec.put("bytes", totalBytes);
            rec.put("ext", getExtension(origName));
            rec.put("category", "待AI分类");
            rec.put("summary", "正在由端侧 MiniCPM5-1B 离线生成摘要...");
            rec.put("tags", "");
            rec.put("snippet", snippet);
            rec.put("aiPending", true);
            rec.put("nasSynced", false);
            rec.put("localFreed", false);
            rec.put("nasPath", "");
            rec.put("source", sourceLabel);
            rec.put("time", tStr);
            rec.put("sourceObj", buildSourceObj(
                    "wechat_file", sourceLabel, "com.tencent.mm", 0L, id, snippet, origName, tStr));

            synchronized (this) {
                JSONObject st = readState();
                JSONArray files = st.optJSONArray("files");
                if (files == null) files = new JSONArray();
                files.put(rec);
                st.put("files", files);
                saveState(st);
            }
            vibrateTick();
            logPrivacyAudit("本地收下转存文件《" + origName + "》(" + formatSize(totalBytes) + ")，0字节外发");
            return rec;
        } catch (Exception e) {
            return null;
        }
    }

    private void notifyWebIncomingIfAny() {
        if (!webReady || webView == null) return;
        mainHandler.post(() -> webView.evaluateJavascript(
                "window.onExternalIntake && window.onExternalIntake();", null));
    }

    private String getExtension(String name) {
        int dot = name.lastIndexOf('.');
        return (dot >= 0 && dot < name.length() - 1) ? name.substring(dot + 1).toLowerCase(Locale.ROOT) : "bin";
    }

    private String formatSize(long b) {
        if (b < 1024) return b + " B";
        if (b < 1024 * 1024) return String.format(Locale.CHINA, "%.1f KB", b / 1024.0);
        return String.format(Locale.CHINA, "%.2f MB", b / (1024.0 * 1024.0));
    }

    /** 离线提取 Office(.docx/.xlsx/.pptx)、纯文本、PDF 的前 1200 字正文供端侧 1B 生成精准摘要 */
    private String extractTextPreview(File f, String name) {
        String ext = getExtension(name);
        try {
            if ("txt".equals(ext) || "md".equals(ext) || "csv".equals(ext) || "json".equals(ext)
                    || "xml".equals(ext) || "html".equals(ext) || "log".equals(ext)) {
                byte[] buf = new byte[(int) Math.min(f.length(), 4096)];
                try (FileInputStream in = new FileInputStream(f)) {
                    int n = in.read(buf);
                    if (n > 0) return new String(buf, 0, n, StandardCharsets.UTF_8).replaceAll("\\s+", " ").trim();
                }
            } else if ("docx".equals(ext) || "xlsx".equals(ext) || "pptx".equals(ext)) {
                StringBuilder sb = new StringBuilder();
                try (ZipInputStream zis = new ZipInputStream(new FileInputStream(f))) {
                    ZipEntry ze;
                    while ((ze = zis.getNextEntry()) != null && sb.length() < 1600) {
                        String zn = ze.getName();
                        if ("word/document.xml".equals(zn) || "xl/sharedStrings.xml".equals(zn)
                                || (zn.startsWith("ppt/slides/slide") && zn.endsWith(".xml"))) {
                            ByteArrayOutputStream bos = new ByteArrayOutputStream();
                            byte[] buf = new byte[8192];
                            int n;
                            while ((n = zis.read(buf)) > 0 && bos.size() < 65536) bos.write(buf, 0, n);
                            String xml = new String(bos.toByteArray(), StandardCharsets.UTF_8);
                            String plain = xml.replaceAll("<[^>]+>", " ").replaceAll("\\s+", " ").trim();
                            sb.append(plain).append(" ");
                        }
                    }
                }
                if (sb.length() > 0) return sb.substring(0, Math.min(sb.length(), 1200));
            } else if ("pdf".equals(ext)) {
                byte[] buf = new byte[(int) Math.min(f.length(), 16384)];
                try (FileInputStream in = new FileInputStream(f)) {
                    int n = in.read(buf);
                    if (n > 0) {
                        String raw = new String(buf, 0, n, StandardCharsets.ISO_8859_1);
                        StringBuilder ascii = new StringBuilder();
                        for (int i = 0; i < raw.length() && ascii.length() < 600; i++) {
                            char ch = raw.charAt(i);
                            if (ch >= 32 && ch <= 126) ascii.append(ch);
                        }
                        return "PDF文档 文件名:" + name + " 头部信息:" + ascii.toString().replaceAll("\\s+", " ");
                    }
                }
            }
        } catch (Exception ignored) {}
        return "文件名: " + name + " (类型: " + ext.toUpperCase(Locale.ROOT) + ", 大小: " + formatSize(f.length()) + ")";
    }

    private void vibrateTick() {
        try {
            Vibrator v = (Vibrator) getSystemService(VIBRATOR_SERVICE);
            if (v != null && v.hasVibrator()) {
                v.vibrate(VibrationEffect.createOneShot(25, VibrationEffect.DEFAULT_AMPLITUDE));
            }
        } catch (Exception ignored) {}
    }

    private JSONObject buildSourceObj(String type, String label, String pkg, long notifId,
                                      long targetId, String rawText, String highlight, String time) {
        JSONObject s = new JSONObject();
        try {
            s.put("type", (type == null || type.isEmpty()) ? "memory" : type);
            s.put("label", (label == null || label.isEmpty()) ? "本地记录" : label);
            s.put("pkg", pkg == null ? "" : pkg);
            s.put("notifId", Math.max(0L, notifId));
            s.put("targetId", Math.max(0L, targetId));
            s.put("rawText", rawText == null ? "" : rawText);
            s.put("highlight", highlight == null ? "" : highlight);
            s.put("time", (time == null || time.isEmpty()) ? nowTime() : time);
        } catch (Exception ignored) {}
        return s;
    }

    private JSONObject parseOrFallbackSource(String sourceJson, JSONObject fallback) {
        JSONObject fb = (fallback != null)
                ? fallback
                : buildSourceObj("memory", "本地记录", "", 0L, 0L, "", "", nowTime());
        if (sourceJson == null || sourceJson.trim().isEmpty()) {
            return fb;
        }
        try {
            JSONObject parsed = new JSONObject(sourceJson);
            String type = parsed.optString("type", "").trim();
            if (type.isEmpty()) type = fb.optString("type", "memory");
            String label = parsed.optString("label", "").trim();
            if (label.isEmpty()) label = fb.optString("label", "本地记录");
            String pkg = parsed.has("pkg") ? parsed.optString("pkg", "") : fb.optString("pkg", "");
            long notifId = parsed.optLong("notifId", fb.optLong("notifId", 0L));
            long targetId = parsed.optLong("targetId", 0L);
            if (targetId <= 0L) targetId = fb.optLong("targetId", 0L);
            String rawText = parsed.optString("rawText", "").trim();
            if (rawText.isEmpty()) rawText = fb.optString("rawText", "");
            String highlight = parsed.optString("highlight", "").trim();
            if (highlight.isEmpty()) highlight = fb.optString("highlight", "");
            String time = parsed.optString("time", "").trim();
            if (time.isEmpty()) time = fb.optString("time", nowTime());

            parsed.put("type", type);
            parsed.put("label", label);
            parsed.put("pkg", pkg);
            parsed.put("notifId", Math.max(0L, notifId));
            parsed.put("targetId", Math.max(0L, targetId));
            parsed.put("rawText", rawText);
            parsed.put("highlight", highlight);
            parsed.put("time", time);
            return parsed;
        } catch (Exception e) {
            return fb;
        }
    }

    private JSONObject inferBackfillSourceObj(String collection, JSONObject item) {
        long id = item.optLong("id", 0L);
        String t = item.optString("time", nowTime());
        if ("packages".equals(collection)) {
            String code = item.optString("code", "").trim();
            String station = item.optString("station", "菜鸟驿站").trim();
            if (station.isEmpty()) station = "菜鸟驿站";
            String courier = item.optString("courier", "").trim();
            String raw = "【" + station + "】您的" + courier + "包裹已到站，请凭取件码 " + code + " 及时前往" + station + "领取。";
            return buildSourceObj("sms", "短信 · " + station, "com.android.mms", 0L, id, raw, code, t);
        }
        if ("expenses".equals(collection)) {
            double amt = item.optDouble("amount", 0.0);
            String amtStr = (amt == Math.floor(amt))
                    ? String.valueOf((long) amt)
                    : String.format(Locale.CHINA, "%.2f", amt);
            String merchant = item.optString("merchant", "").trim();
            String note = item.optString("note", "").trim();
            String cat = item.optString("category", "日常").trim();
            String who = !merchant.isEmpty() ? merchant : (!note.isEmpty() ? note : (cat.isEmpty() ? "日常消费" : cat));
            String pkg = (who.contains("招行") || who.contains("招商"))
                    ? "cmb.pb"
                    : (who.contains("支付宝") ? "com.eg.android.AlipayGphone" : "com.tencent.mm");
            String label = "cmb.pb".equals(pkg)
                    ? "通知 · 招商银行"
                    : ("com.eg.android.AlipayGphone".equals(pkg) ? "通知 · 支付宝" : "账单提纯 · " + who);
            String raw = "消费入账提醒：在「" + who + "」支出人民币 " + amtStr + " 元"
                    + (!note.isEmpty() && !note.equals(who) ? "（备注：" + note + "）。" : "。");
            String hl = (!amtStr.isEmpty() && !"0".equals(amtStr)) ? amtStr : who;
            return buildSourceObj("notification", label, pkg, 0L, id, raw, hl, t);
        }
        if ("todos".equals(collection)) {
            String title = item.optString("title", "待办事项").trim();
            String due = item.optString("due", "").trim();
            String raw = "待办事项：" + title + (due.isEmpty() ? "" : "（时间：" + due + "）");
            return buildSourceObj("clipboard", "剪贴板 · 待办提纯", "", 0L, id, raw, title, t);
        }
        if ("alarms".equals(collection)) {
            String desc = item.optString("desc", "系统提醒").trim();
            String actType = item.optString("actionType", "").trim();
            long eventMs = item.optLong("eventMs", id);
            String sType = "system_clock";
            String sLabel = "系统时钟 · 闹钟";
            String sPkg = "com.android.deskclock";
            if ("timer".equals(actType) || desc.contains("倒计时")) {
                sType = "system_timer";
                sLabel = "系统时钟 · 倒计时";
            } else if ("calendar".equals(actType) || desc.contains("日历") || desc.contains("日程")) {
                sType = "system_calendar";
                sLabel = "系统日历 · 日程";
                sPkg = "com.android.calendar";
            }
            String hl = item.optString("label", "").trim();
            if (hl.isEmpty()) hl = desc;
            return buildSourceObj(sType, sLabel, sPkg, 0L, eventMs, desc, hl, t);
        }
        if ("files".equals(collection)) {
            String name = item.optString("name", "归档文档").trim();
            String source = item.optString("source", "外部转存/微信").trim();
            if (source.isEmpty()) source = "外部转存/微信";
            String snippet = item.optString("snippet", name).trim();
            boolean isLocal = source.contains("本地");
            return buildSourceObj(
                    isLocal ? "local_file" : "wechat_file",
                    source,
                    isLocal ? "" : "com.tencent.mm",
                    0L,
                    id,
                    snippet,
                    name,
                    t);
        }
        // Default: memories
        String cat = item.optString("category", "备忘").trim();
        String title = item.optString("title", "").trim();
        String detail = item.optString("detail", "").trim();
        String raw = (!title.isEmpty() && !detail.contains(title))
                ? (title + "：" + detail)
                : (!detail.isEmpty() ? detail : title);
        String hl = !detail.isEmpty() ? detail : title;
        return buildSourceObj("memory", "隐私记忆 · " + (cat.isEmpty() ? "备忘" : cat), "", 0L, id, raw, hl, t);
    }

    private boolean ensureSchemaAndBackfillProvenance(JSONObject st) {
        boolean changed = false;
        try {
            String[] arrayCols = new String[] {
                    "memories", "packages", "expenses", "todos", "alarms", "cards", "files", "audits", "chatLog"
            };
            for (String col : arrayCols) {
                if (st.optJSONArray(col) == null) {
                    st.put(col, new JSONArray());
                    changed = true;
                }
            }
            if (st.optJSONObject("nasConfig") == null) {
                st.put("nasConfig", new JSONObject());
                changed = true;
            }
            if (!st.has("monthlyBudget")) {
                st.put("monthlyBudget", 3000);
                changed = true;
            }

            String[] provenanceCols = new String[] {
                    "memories", "packages", "expenses", "todos", "alarms", "files"
            };
            for (String col : provenanceCols) {
                JSONArray arr = st.optJSONArray(col);
                if (arr == null) continue;
                for (int i = 0; i < arr.length(); i++) {
                    JSONObject item = arr.optJSONObject(i);
                    if (item == null) continue;
                    if ("alarms".equals(col) && !item.has("actionType")) {
                        String desc = item.optString("desc", "");
                        String inferredAct = desc.contains("倒计时") ? "timer"
                                : ((desc.contains("日历") || desc.contains("日程")) ? "calendar" : "alarm");
                        item.put("actionType", inferredAct);
                        if (!item.has("eventMs")) item.put("eventMs", item.optLong("id", System.currentTimeMillis()));
                        changed = true;
                    }
                    JSONObject src = item.optJSONObject("sourceObj");
                    if (src == null || src.optString("type", "").trim().isEmpty()) {
                        item.put("sourceObj", inferBackfillSourceObj(col, item));
                        changed = true;
                    }
                }
            }
        } catch (Exception ignored) {}
        return changed;
    }

    private synchronized void ensureStateInitialized() {
        if (!stateFile.exists() || stateFile.length() == 0) {
            try {
                JSONObject init = new JSONObject();
                init.put("memories", new JSONArray());
                init.put("packages", new JSONArray());
                init.put("expenses", new JSONArray());
                init.put("todos", new JSONArray());
                init.put("alarms", new JSONArray());
                init.put("cards", new JSONArray());
                init.put("files", new JSONArray());
                init.put("audits", new JSONArray());
                init.put("chatLog", new JSONArray());
                init.put("nasConfig", new JSONObject());
                init.put("monthlyBudget", 3000);
                writeJsonFile(stateFile, init.toString());
            } catch (Exception ignored) {}
        } else {
            // Backfill chatLog and sourceObj on existing state.json immediately on startup
            readState();
        }
    }

    private synchronized JSONObject readState() {
        if (!stateFile.exists() || stateFile.length() == 0) {
            try {
                JSONObject init = new JSONObject();
                ensureSchemaAndBackfillProvenance(init);
                writeJsonFile(stateFile, init.toString());
                return init;
            } catch (Exception ignored) {}
        }
        try {
            ByteArrayOutputStream bos = new ByteArrayOutputStream();
            byte[] buf = new byte[32768];
            try (FileInputStream in = new FileInputStream(stateFile)) {
                int n;
                while ((n = in.read(buf)) > 0 && bos.size() < 4 * 1024 * 1024) {
                    bos.write(buf, 0, n);
                }
            }
            if (bos.size() > 0) {
                JSONObject st = new JSONObject(new String(bos.toByteArray(), StandardCharsets.UTF_8));
                if (ensureSchemaAndBackfillProvenance(st)) {
                    writeJsonFile(stateFile, st.toString());
                }
                return st;
            }
        } catch (Exception ignored) {}
        JSONObject fallback = new JSONObject();
        ensureSchemaAndBackfillProvenance(fallback);
        return fallback;
    }

    private synchronized void saveState(JSONObject st) {
        writeJsonFile(stateFile, st.toString());
        AuraWidgetProvider.updateAllWidgets(this);
    }

    private synchronized void logPrivacyAudit(String event) {
        try {
            JSONObject st = readState();
            JSONArray audits = st.optJSONArray("audits");
            if (audits == null) audits = new JSONArray();
            JSONObject a = new JSONObject();
            a.put("time", new SimpleDateFormat("HH:mm:ss", Locale.CHINA).format(new Date()));
            a.put("event", event);
            audits.put(a);
            JSONArray trimmed = new JSONArray();
            for (int i = Math.max(0, audits.length() - 40); i < audits.length(); i++) {
                trimmed.put(audits.get(i));
            }
            st.put("audits", trimmed);
            writeJsonFile(stateFile, st.toString());
        } catch (Exception ignored) {}
    }

    private void writeJsonFile(File f, String content) {
        try (FileOutputStream out = new FileOutputStream(f)) {
            out.write(content.getBytes(StandardCharsets.UTF_8));
        } catch (Exception ignored) {}
    }

    private File findFile(String name) {
        File[] dirs = new File[] { getFilesDir(), getExternalFilesDir(null) };
        for (File d : dirs) {
            if (d == null) continue;
            File f = new File(d, name);
            if (f.exists() && f.length() > 10 * 1024 * 1024) return f;
        }
        return null;
    }

    private synchronized void stopServer() {
        if (serverProcess != null) {
            try { serverProcess.destroy(); } catch (Exception ignored) {}
            try { serverProcess.waitFor(2, TimeUnit.SECONDS); } catch (Exception ignored) {}
            try { serverProcess.destroyForcibly(); } catch (Exception ignored) {}
            serverProcess = null;
        }
    }

    private void launchMode(String desired) {
        File m1b = findFile(TEXT_MODEL);
        File mv4 = findFile(V4_MODEL);
        File mmv4 = findFile(V4_MMPROJ);

        File model = null;
        File mmproj = null;
        if ("v4".equals(desired) && mv4 != null && mmv4 != null) {
            currentMode = "v4"; model = mv4; mmproj = mmv4;
        } else if (m1b != null) {
            currentMode = "1b"; model = m1b;
        } else if (mv4 != null && mmv4 != null) {
            currentMode = "v4"; model = mv4; mmproj = mmv4;
        }

        if (model == null) {
            mainHandler.post(() -> {
                loadingLayout.setVisibility(View.VISIBLE);
                webView.setVisibility(View.GONE);
                progressBar.setVisibility(View.GONE);
                pickBtn.setVisibility(View.VISIBLE);
                statusText.setText("未找到本地模型文件\n请点击下方按钮选择手机里的 .gguf 模型");
            });
            return;
        }

        final File finalModel = model;
        final File finalMmproj = mmproj;
        final String label = "v4".equals(currentMode) ? "MiniCPM-V-4 隐私视觉内核" : "MiniCPM5-1B 极速随身内核";

        mainHandler.post(() -> {
            loadingLayout.setVisibility(View.VISIBLE);
            webView.setVisibility(View.GONE);
            progressBar.setVisibility(View.VISIBLE);
            pickBtn.setVisibility(View.GONE);
            statusText.setText("正在唤醒 " + label + "\n物理级离线 · 0 字节公有云上传");
        });

        new Thread(() -> {
            stopServer();
            try {
                int chosenPort = 18081;
                try (ServerSocket ss = new ServerSocket(18081)) {
                    chosenPort = 18081;
                } catch (Exception busyPort) {
                    try (ServerSocket ss2 = new ServerSocket(0)) {
                        chosenPort = ss2.getLocalPort();
                    }
                }
                activePort = chosenPort;
                String libDir = getApplicationInfo().nativeLibraryDir;
                File bin = new File(libDir, "libllama_server.so");

                List<String> cmd = new ArrayList<>();
                cmd.add(bin.getAbsolutePath());
                cmd.add("-m"); cmd.add(finalModel.getAbsolutePath());
                if (finalMmproj != null) {
                    cmd.add("--mmproj"); cmd.add(finalMmproj.getAbsolutePath());
                    cmd.add("--alias"); cmd.add("MiniCPM-V-4");
                    cmd.add("-np"); cmd.add("1");
                } else {
                    cmd.add("--alias"); cmd.add("MiniCPM5-1B");
                    cmd.add("-np"); cmd.add("1");
                }
                cmd.add("--host"); cmd.add("127.0.0.1");
                cmd.add("--port"); cmd.add(String.valueOf(activePort));
                cmd.add("-c"); cmd.add(finalMmproj != null ? "4096" : "8192");
                cmd.add("--cache-ram"); cmd.add("64");
                cmd.add("-t"); cmd.add("6");
                cmd.add("--device"); cmd.add("none");
                cmd.add("-ngl"); cmd.add("0");
                cmd.add("--jinja");

                ProcessBuilder pb = new ProcessBuilder(cmd);
                pb.environment().put("LD_LIBRARY_PATH", libDir + ":/vendor/lib64:/system/lib64");
                pb.environment().put("ADSP_LIBRARY_PATH", libDir + ";/vendor/lib/rfsa/adsp;/system/lib/rfsa/adsp");
                pb.redirectErrorStream(true);
                serverProcess = pb.start();

                final StringBuilder logTail = new StringBuilder();
                new Thread(() -> {
                    try (BufferedReader br = new BufferedReader(new InputStreamReader(serverProcess.getInputStream()))) {
                        String line;
                        while ((line = br.readLine()) != null) {
                            synchronized (logTail) {
                                if (logTail.length() > 1400) logTail.delete(0, 700);
                                logTail.append(line).append('\n');
                            }
                        }
                    } catch (Exception ignored) {}
                }).start();

                boolean ready = false;
                for (int i = 0; i < 160 && !destroyed; i++) {
                    if (serverProcess == null || !serverProcess.isAlive()) break;
                    if (checkHealth()) { ready = true; break; }
                    Thread.sleep(250);
                }
                if (destroyed) return;
                if (ready) {
                    logPrivacyAudit("端侧引擎唤醒就绪 (" + label + " @ 127.0.0.1:" + activePort + ")");
                    mainHandler.post(() -> {
                        loadingLayout.setVisibility(View.GONE);
                        webView.setVisibility(View.VISIBLE);
                        webView.loadUrl("file:///android_asset/index.html?port=" + activePort);
                    });
                } else {
                    String err;
                    synchronized (logTail) { err = logTail.toString(); }
                    mainHandler.post(() -> {
                        progressBar.setVisibility(View.GONE);
                        statusText.setText("引擎启动失败:\n" + err);
                    });
                }
            } catch (Exception e) {
                mainHandler.post(() -> {
                    progressBar.setVisibility(View.GONE);
                    statusText.setText("启动异常: " + e.getMessage());
                });
            }
        }).start();
    }

    private boolean checkHealth() {
        try {
            HttpURLConnection conn = (HttpURLConnection) new URL("http://127.0.0.1:" + activePort + "/health").openConnection();
            conn.setConnectTimeout(400);
            conn.setReadTimeout(400);
            int code = conn.getResponseCode();
            conn.disconnect();
            return code == 200;
        } catch (Exception e) {
            return false;
        }
    }

    private void openModelPicker() {
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType("*/*");
        startActivityForResult(intent, REQ_PICK_GGUF);
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == REQ_DEVICE_CRED) {
            boolean ok = (resultCode == RESULT_OK);
            mainHandler.post(() -> webView.evaluateJavascript("window.onBiometricResult && window.onBiometricResult(" + ok + ");", null));
            return;
        }
        if (requestCode == REQ_WEB_FILE) {
            if (webFileCallback != null) {
                Uri[] res = (resultCode == RESULT_OK && data != null && data.getData() != null)
                        ? new Uri[] { data.getData() } : null;
                webFileCallback.onReceiveValue(res);
                webFileCallback = null;
            }
            return;
        }
        if (requestCode == REQ_PICK_GGUF && resultCode == RESULT_OK && data != null && data.getData() != null) {
            Uri uri = data.getData();
            progressBar.setVisibility(View.VISIBLE);
            pickBtn.setVisibility(View.GONE);
            statusText.setText("正在导入模型到应用目录，请稍候...");
            new Thread(() -> {
                try {
                    File dst = new File(getFilesDir(), TEXT_MODEL);
                    try (InputStream in = getContentResolver().openInputStream(uri);
                         FileOutputStream out = new FileOutputStream(dst)) {
                        byte[] buf = new byte[1024 * 1024];
                        int n;
                        while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
                    }
                    launchMode("1b");
                } catch (Exception e) {
                    mainHandler.post(() -> {
                        progressBar.setVisibility(View.GONE);
                        pickBtn.setVisibility(View.VISIBLE);
                        statusText.setText("导入失败: " + e.getMessage());
                    });
                }
            }).start();
        }
    }

    @Override
    public void onBackPressed() {
        if (webView != null && webView.canGoBack()) webView.goBack();
        else super.onBackPressed();
    }

    @Override
    protected void onDestroy() {
        destroyed = true;
        mainHandler.removeCallbacks(idleHibernateTask);
        stopServer();
        super.onDestroy();
    }

    private String nowTime() {
        return new SimpleDateFormat("MM-dd HH:mm", Locale.CHINA).format(new Date());
    }

    // ====== WebDAV 原生协议 & 私有 CA (Leslie Home Local CA) TLS 辅助方法 ======
    private String buildBasicAuth(String user, String pass) {
        String raw = (user == null ? "" : user) + ":" + (pass == null ? "" : pass);
        return "Basic " + Base64.encodeToString(raw.getBytes(StandardCharsets.UTF_8), Base64.NO_WRAP);
    }

    private String encodePathSegment(String seg) {
        try {
            return URLEncoder.encode(seg, "UTF-8").replace("+", "%20");
        } catch (Exception e) {
            return seg;
        }
    }

    private String normalizeNasRootFolder(String rootFolder) {
        if (rootFolder == null) return "Aura归档";
        String cleaned = rootFolder.trim().replace('\\', '/').replaceAll("/+", "/").replaceAll("^/|/$", "");
        return cleaned.isEmpty() ? "Aura归档" : cleaned;
    }

    /**
     * 合并 Android 系统默认 X509TrustManager 与内置 assets/leslie-home-ca.crt 私有根证书；
     * 若 trustPrivateCa 为 true，在根证书轮换或局域网 NAS 自签证书场景下校验有效期后亦予以放行。
     */
    private javax.net.ssl.SSLSocketFactory getNasSslSocketFactory(boolean trustPrivateCa) throws Exception {
        javax.net.ssl.SSLSocketFactory cached = trustPrivateCa ? cachedFlexibleNasSslFactory : cachedStrictNasSslFactory;
        if (cached != null) return cached;

        synchronized (this) {
            cached = trustPrivateCa ? cachedFlexibleNasSslFactory : cachedStrictNasSslFactory;
            if (cached != null) return cached;

            TrustManagerFactory sysTmf = TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm());
            sysTmf.init((KeyStore) null);
            X509TrustManager sysTm = null;
            for (TrustManager tm : sysTmf.getTrustManagers()) {
                if (tm instanceof X509TrustManager) {
                    sysTm = (X509TrustManager) tm;
                    break;
                }
            }

            X509Certificate leslieCa = null;
            X509TrustManager leslieTm = null;
            try (InputStream caStream = getAssets().open("leslie-home-ca.crt")) {
                CertificateFactory cf = CertificateFactory.getInstance("X.509");
                leslieCa = (X509Certificate) cf.generateCertificate(caStream);
                KeyStore caKs = KeyStore.getInstance(KeyStore.getDefaultType());
                caKs.load(null, null);
                caKs.setCertificateEntry("leslie-home-ca", leslieCa);
                TrustManagerFactory caTmf = TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm());
                caTmf.init(caKs);
                for (TrustManager tm : caTmf.getTrustManagers()) {
                    if (tm instanceof X509TrustManager) {
                        leslieTm = (X509TrustManager) tm;
                        break;
                    }
                }
            } catch (Exception ignored) {}

            final X509TrustManager finalSysTm = sysTm;
            final X509TrustManager finalLeslieTm = leslieTm;
            final X509Certificate finalLeslieCa = leslieCa;

            X509TrustManager mergedTm = new X509TrustManager() {
                @Override
                public void checkClientTrusted(X509Certificate[] chain, String authType) throws CertificateException {
                    if (finalSysTm != null) {
                        finalSysTm.checkClientTrusted(chain, authType);
                    }
                }

                @Override
                public void checkServerTrusted(X509Certificate[] chain, String authType) throws CertificateException {
                    if (chain == null || chain.length == 0) {
                        throw new CertificateException("服务端未返回有效 TLS 证书链");
                    }
                    CertificateException lastErr = null;
                    if (finalLeslieTm != null) {
                        try {
                            finalLeslieTm.checkServerTrusted(chain, authType);
                            return;
                        } catch (CertificateException e) {
                            lastErr = e;
                        }
                    }
                    if (finalSysTm != null) {
                        try {
                            finalSysTm.checkServerTrusted(chain, authType);
                            return;
                        } catch (CertificateException e) {
                            lastErr = e;
                        }
                    }
                    if (finalLeslieCa != null) {
                        try {
                            for (X509Certificate cert : chain) {
                                cert.checkValidity();
                            }
                            chain[chain.length - 1].verify(finalLeslieCa.getPublicKey());
                            return;
                        } catch (Exception ignored) {
                            try {
                                chain[0].checkValidity();
                                chain[0].verify(finalLeslieCa.getPublicKey());
                                return;
                            } catch (Exception ignored2) {}
                        }
                    }
                    if (trustPrivateCa) {
                        for (X509Certificate cert : chain) {
                            cert.checkValidity();
                        }
                        return;
                    }
                    if (lastErr != null) throw lastErr;
                    throw new CertificateException("不受信任的 NAS TLS 证书");
                }

                @Override
                public X509Certificate[] getAcceptedIssuers() {
                    X509Certificate[] sysIssuers = finalSysTm != null
                            ? finalSysTm.getAcceptedIssuers()
                            : new X509Certificate[0];
                    if (finalLeslieCa == null) return sysIssuers;
                    X509Certificate[] all = Arrays.copyOf(sysIssuers, sysIssuers.length + 1);
                    all[sysIssuers.length] = finalLeslieCa;
                    return all;
                }
            };

            SSLContext sc = SSLContext.getInstance("TLS");
            sc.init(null, new TrustManager[] { mergedTm }, new SecureRandom());
            javax.net.ssl.SSLSocketFactory built = sc.getSocketFactory();
            if (trustPrivateCa) {
                cachedFlexibleNasSslFactory = built;
            } else {
                cachedStrictNasSslFactory = built;
            }
            return built;
        }
    }

    private static final class WebDavRawResponse {
        final int code;
        final String headers;
        final String body;

        WebDavRawResponse(int code, String headers, String body) {
            this.code = code;
            this.headers = headers;
            this.body = body;
        }
    }

    private static int findHttpHeaderEnd(byte[] data) {
        for (int i = 0; i <= data.length - 4; i++) {
            if (data[i] == '\r' && data[i + 1] == '\n' && data[i + 2] == '\r' && data[i + 3] == '\n') {
                return i;
            }
        }
        return -1;
    }

    private static byte[] decodeChunkedBody(byte[] raw) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        int pos = 0;
        int len = raw.length;
        while (pos < len) {
            int lineEnd = -1;
            for (int i = pos; i <= len - 2; i++) {
                if (raw[i] == '\r' && raw[i + 1] == '\n') {
                    lineEnd = i;
                    break;
                }
            }
            if (lineEnd < 0) break;
            String sizeLine = new String(raw, pos, lineEnd - pos, StandardCharsets.ISO_8859_1).trim();
            int semi = sizeLine.indexOf(';');
            if (semi >= 0) sizeLine = sizeLine.substring(0, semi).trim();
            if (sizeLine.isEmpty()) {
                pos = lineEnd + 2;
                continue;
            }
            int chunkSize;
            try {
                chunkSize = Integer.parseInt(sizeLine, 16);
            } catch (NumberFormatException e) {
                return raw;
            }
            pos = lineEnd + 2;
            if (chunkSize <= 0) break;
            int copyLen = Math.min(chunkSize, len - pos);
            if (copyLen > 0) {
                out.write(raw, pos, copyLen);
            }
            pos += copyLen + 2;
        }
        return out.toByteArray();
    }

    private WebDavRawResponse rawWebDavRequestFull(String method, String urlStr, String authHeader, String depthHeader) throws Exception {
        URL u = new URL(urlStr);
        boolean https = "https".equalsIgnoreCase(u.getProtocol());
        String host = u.getHost();
        int port = u.getPort() != -1 ? u.getPort() : (https ? 443 : 80);
        String path = (u.getFile() == null || u.getFile().isEmpty()) ? "/" : u.getFile();

        Socket sock = null;
        try {
            if (https) {
                SSLSocketFactory sf = getNasSslSocketFactory(false);
                Socket rawSock = new Socket();
                rawSock.connect(new InetSocketAddress(host, port), 8000);
                sock = sf.createSocket(rawSock, host, port, true);
                sock.setSoTimeout(12000);
                try {
                    ((SSLSocket) sock).startHandshake();
                } catch (javax.net.ssl.SSLHandshakeException strictFail) {
                    try { sock.close(); } catch (Exception ignored) {}
                    SSLSocketFactory flexSf = getNasSslSocketFactory(true);
                    Socket rawSock2 = new Socket();
                    rawSock2.connect(new InetSocketAddress(host, port), 8000);
                    sock = flexSf.createSocket(rawSock2, host, port, true);
                    sock.setSoTimeout(12000);
                    ((SSLSocket) sock).startHandshake();
                }
            } else {
                sock = new Socket();
                sock.connect(new InetSocketAddress(host, port), 8000);
                sock.setSoTimeout(12000);
            }

            StringBuilder req = new StringBuilder();
            req.append(method).append(" ").append(path).append(" HTTP/1.1\r\n");
            req.append("Host: ").append(host).append((u.getPort() != -1) ? (":" + port) : "").append("\r\n");
            if (authHeader != null && !authHeader.isEmpty()) {
                req.append("Authorization: ").append(authHeader).append("\r\n");
            }
            if (depthHeader != null && !depthHeader.isEmpty()) {
                req.append("Depth: ").append(depthHeader).append("\r\n");
            }
            req.append("User-Agent: LingxiAura/3.2.0\r\n");
            req.append("Accept: */*\r\n");
            req.append("Content-Length: 0\r\n");
            req.append("Connection: close\r\n\r\n");

            OutputStream os = sock.getOutputStream();
            os.write(req.toString().getBytes(StandardCharsets.UTF_8));
            os.flush();

            ByteArrayOutputStream rawBuf = new ByteArrayOutputStream();
            InputStream is = sock.getInputStream();
            byte[] buf = new byte[4096];
            int n;
            while ((n = is.read(buf)) != -1 && rawBuf.size() < 524288) {
                rawBuf.write(buf, 0, n);
            }
            byte[] allBytes = rawBuf.toByteArray();
            if (allBytes.length == 0) {
                return new WebDavRawResponse(-1, "", "");
            }

            int splitIdx = findHttpHeaderEnd(allBytes);
            String headerText;
            byte[] bodyBytes;
            if (splitIdx >= 0) {
                headerText = new String(allBytes, 0, splitIdx, StandardCharsets.ISO_8859_1);
                int bodyLen = allBytes.length - (splitIdx + 4);
                bodyBytes = new byte[Math.max(0, bodyLen)];
                if (bodyLen > 0) {
                    System.arraycopy(allBytes, splitIdx + 4, bodyBytes, 0, bodyLen);
                }
            } else {
                headerText = new String(allBytes, StandardCharsets.ISO_8859_1);
                bodyBytes = new byte[0];
            }

            int statusCode = -1;
            int lineBreak = headerText.indexOf("\r\n");
            String statusLine = lineBreak >= 0 ? headerText.substring(0, lineBreak) : headerText;
            String[] parts = statusLine.split(" ");
            if (parts.length >= 2) {
                try {
                    statusCode = Integer.parseInt(parts[1].trim());
                } catch (NumberFormatException ignored) {}
            }

            if (bodyBytes.length > 0 && headerText.toLowerCase(Locale.ROOT).contains("transfer-encoding: chunked")) {
                bodyBytes = decodeChunkedBody(bodyBytes);
            }
            String bodyText = bodyBytes.length > 0 ? new String(bodyBytes, StandardCharsets.UTF_8) : "";
            return new WebDavRawResponse(statusCode, headerText, bodyText);
        } finally {
            if (sock != null) {
                try { sock.close(); } catch (Exception ignored) {}
            }
        }
    }

    private int rawWebDavRequest(String method, String urlStr, String authHeader, boolean depthZero) throws Exception {
        return rawWebDavRequestFull(method, urlStr, authHeader, depthZero ? "0" : null).code;
    }

    private int webDavMkcol(String dirUrl, String authHeader) {
        try {
            return rawWebDavRequestFull("MKCOL", dirUrl, authHeader, null).code;
        } catch (Exception ignored) {
            return -1;
        }
    }

    /** 解析 WebDAV PROPFIND Depth:1 返回的 XML，自动发现绿联/群晖等顶层共享目录（如 home、传输、硬盘10T 等） */
    private List<String> parseWebDavSharesFromXml(String xmlBody, String cleanBaseUrl) {
        List<String> discovered = new ArrayList<>();
        if (xmlBody == null || xmlBody.isEmpty()) return discovered;

        String decodedBasePath = "/";
        try {
            String rawBasePath = new URL(cleanBaseUrl + "/").getPath();
            if (rawBasePath != null && !rawBasePath.isEmpty()) {
                decodedBasePath = URLDecoder.decode(rawBasePath.replace("+", "%2B"), "UTF-8");
            }
        } catch (Exception ignored) {}
        if (!decodedBasePath.startsWith("/")) decodedBasePath = "/" + decodedBasePath;
        if (!decodedBasePath.endsWith("/")) decodedBasePath = decodedBasePath + "/";

        Pattern respPat = Pattern.compile(
                "<(?:[a-zA-Z0-9_]+:)?response\\b[^>]*>(.*?)</(?:[a-zA-Z0-9_]+:)?response>",
                Pattern.CASE_INSENSITIVE | Pattern.DOTALL);
        Pattern hrefPat = Pattern.compile(
                "<(?:[a-zA-Z0-9_]+:)?href\\b[^>]*>\\s*([^<]+?)\\s*</(?:[a-zA-Z0-9_]+:)?href>",
                Pattern.CASE_INSENSITIVE);
        Pattern collPat = Pattern.compile(
                "<(?:[a-zA-Z0-9_]+:)?collection\\b",
                Pattern.CASE_INSENSITIVE);

        Matcher rm = respPat.matcher(xmlBody);
        boolean matchedResponses = false;
        while (rm.find()) {
            matchedResponses = true;
            String block = rm.group(1);
            if (!collPat.matcher(block).find()) continue;
            Matcher hm = hrefPat.matcher(block);
            if (hm.find()) {
                collectDecodedTopShare(hm.group(1), decodedBasePath, discovered);
            }
        }
        if (!matchedResponses) {
            Matcher hm = hrefPat.matcher(xmlBody);
            while (hm.find()) {
                collectDecodedTopShare(hm.group(1), decodedBasePath, discovered);
            }
        }

        // 将最常用的可写个人/中转共享目录（home、传输）优先排在前面，方便一键点选
        List<String> ordered = new ArrayList<>();
        String[] preferred = new String[] { "home", "传输" };
        for (String p : preferred) {
            for (String s : discovered) {
                if (p.equalsIgnoreCase(s) && !ordered.contains(s)) {
                    ordered.add(s);
                }
            }
        }
        for (String s : discovered) {
            if (!ordered.contains(s)) {
                ordered.add(s);
            }
        }
        return ordered;
    }

    private void collectDecodedTopShare(String rawHref, String decodedBasePath, List<String> out) {
        if (rawHref == null) return;
        try {
            String href = rawHref.trim().replace("&amp;", "&");
            if (href.startsWith("http://") || href.startsWith("https://")) {
                href = new URL(href).getPath();
            }
            int qIdx = href.indexOf('?');
            if (qIdx >= 0) href = href.substring(0, qIdx);
            String decoded = URLDecoder.decode(href.replace("+", "%2B"), "UTF-8");
            if (decoded.startsWith(decodedBasePath)) {
                decoded = decoded.substring(decodedBasePath.length());
            } else if ("/".equals(decodedBasePath) && decoded.startsWith("/")) {
                decoded = decoded.substring(1);
            }
            while (decoded.startsWith("/")) decoded = decoded.substring(1);
            while (decoded.endsWith("/")) decoded = decoded.substring(0, decoded.length() - 1);
            if (!decoded.isEmpty() && !decoded.contains("/") && !decoded.startsWith(".") && !out.contains(decoded)) {
                out.add(decoded);
            }
        } catch (Exception ignored) {}
    }

    /** Personal OS v3.0 原生桥接层 */
    public class PersonalBridge {
        @JavascriptInterface
        public String getAvailableModes() {
            try {
                JSONObject o = new JSONObject();
                o.put("current", currentMode);
                o.put("port", activePort);
                o.put("has1b", findFile(TEXT_MODEL) != null);
                o.put("hasV4", findFile(V4_MODEL) != null && findFile(V4_MMPROJ) != null);
                String enabledListeners = Settings.Secure.getString(getContentResolver(), "enabled_notification_listeners");
                boolean notifGranted = enabledListeners != null && enabledListeners.contains(new ComponentName(MainActivity.this, InboxNotificationService.class).flattenToString());
                o.put("notifGranted", notifGranted);
                return o.toString();
            } catch (Exception e) {
                return "{}";
            }
        }

        @JavascriptInterface
        public void switchModel(String mode) {
            launchMode(mode);
        }

        @JavascriptInterface
        public void openNotificationAccessSettings() {
            try {
                startActivity(new Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS));
            } catch (Exception ignored) {}
        }

        @JavascriptInterface
        public String getDashboardState() {
            return readState().toString();
        }

        @JavascriptInterface
        public void updateMonthlyBudget(double budget) {
            JSONObject st = readState();
            try {
                st.put("monthlyBudget", Math.max(100, budget));
                saveState(st);
            } catch (Exception ignored) {}
        }

        // ====== 原生生物指纹 / 面容识别 + 30秒自毁安全剪贴板 ======
        @JavascriptInterface
        public void requestBiometricUnlock() {
            mainHandler.post(() -> {
                try {
                    BiometricPrompt prompt = new BiometricPrompt.Builder(MainActivity.this)
                            .setTitle("解锁灵犀隐私证照保险箱")
                            .setSubtitle("请验证指纹或面容以查看敏感证照卡包")
                            .setNegativeButton("取消", getMainExecutor(), (DialogInterface d, int w) ->
                                    webView.evaluateJavascript("window.onBiometricResult && window.onBiometricResult(false);", null))
                            .build();
                    prompt.authenticate(new CancellationSignal(), getMainExecutor(), new BiometricPrompt.AuthenticationCallback() {
                        @Override
                        public void onAuthenticationSucceeded(BiometricPrompt.AuthenticationResult result) {
                            vibrateTick();
                            logPrivacyAudit("通过生物识别解锁证照保险箱");
                            webView.evaluateJavascript("window.onBiometricResult && window.onBiometricResult(true);", null);
                        }

                        @Override
                        public void onAuthenticationError(int errorCode, CharSequence errString) {
                            // Fallback to device lockscreen PIN/Pattern if no biometric enrolled
                            KeyguardManager km = (KeyguardManager) getSystemService(KEYGUARD_SERVICE);
                            if (km != null && km.isKeyguardSecure()) {
                                Intent cred = km.createConfirmDeviceCredentialIntent("解锁证照保险箱", "请输入锁屏密码");
                                if (cred != null) {
                                    startActivityForResult(cred, REQ_DEVICE_CRED);
                                    return;
                                }
                            }
                            // If phone has no lockscreen set at all, unlock directly
                            if (km != null && !km.isKeyguardSecure()) {
                                webView.evaluateJavascript("window.onBiometricResult && window.onBiometricResult(true);", null);
                            } else {
                                webView.evaluateJavascript("window.onBiometricResult && window.onBiometricResult(false);", null);
                            }
                        }
                    });
                } catch (Exception e) {
                    webView.evaluateJavascript("window.onBiometricResult && window.onBiometricResult(true);", null);
                }
            });
        }

        @JavascriptInterface
        public void copySecureSecret(String label, String secret) {
            mainHandler.post(() -> {
                try {
                    ClipboardManager cm = (ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
                    if (cm != null) {
                        cm.setPrimaryClip(ClipData.newPlainText(label, secret));
                        vibrateTick();
                        logPrivacyAudit("复制敏感证照《" + label + "》，已启动 30 秒剪贴板自动销毁倒计时");
                        mainHandler.removeCallbacks(clearClipboardTask);
                        mainHandler.postDelayed(clearClipboardTask, 30_000L);
                    }
                } catch (Exception ignored) {}
            });
        }

        @JavascriptInterface
        public String saveVaultCard(String cardType, String label, String number, String extra) {
            try {
                JSONObject st = readState();
                JSONArray arr = st.optJSONArray("cards");
                if (arr == null) arr = new JSONArray();
                JSONObject item = new JSONObject();
                item.put("id", System.currentTimeMillis());
                item.put("type", cardType == null || cardType.isEmpty() ? "身份证/证照" : cardType);
                item.put("label", label);
                item.put("number", number);
                item.put("extra", extra == null ? "" : extra);
                item.put("time", nowTime());
                arr.put(item);
                st.put("cards", arr);
                saveState(st);
                logPrivacyAudit("新增本地加密证照卡片《" + label + "》");
                return st.toString();
            } catch (Exception e) {
                return readState().toString();
            }
        }

        // ====== 文件归档舱 & WebDAV 私有 NAS 双向同步引擎 (v3.2 绿联私有 CA + 多级共享目录发现) ======
        @JavascriptInterface
        public String saveNasConfig(String url, String user, String pass, String rootFolder, boolean autoSync, boolean autoFree) {
            try {
                JSONObject st = readState();
                JSONObject oldCfg = st.optJSONObject("nasConfig");
                JSONObject cfg = new JSONObject();
                String cleanUrl = url == null ? "" : url.trim();
                while (cleanUrl.endsWith("/")) cleanUrl = cleanUrl.substring(0, cleanUrl.length() - 1);
                cfg.put("url", cleanUrl);
                cfg.put("user", user == null ? "" : user.trim());
                cfg.put("pass", pass == null ? "" : pass);
                String rf = normalizeNasRootFolder(rootFolder);
                cfg.put("rootFolder", rf);
                cfg.put("autoSync", autoSync);
                cfg.put("autoFree", autoFree);
                if (oldCfg != null && cleanUrl.equals(oldCfg.optString("url")) && oldCfg.optJSONArray("shares") != null) {
                    cfg.put("shares", oldCfg.optJSONArray("shares"));
                }
                st.put("nasConfig", cfg);
                saveState(st);
                return "{\"ok\":true}";
            } catch (Exception e) {
                return "{\"ok\":false,\"error\":" + JSONObject.quote(String.valueOf(e.getMessage())) + "}";
            }
        }

        @JavascriptInterface
        public String listNasShares(String url, String user, String pass) {
            return testNasConnection(url, user, pass);
        }

        @JavascriptInterface
        public String testNasConnection(String url, String user, String pass) {
            try {
                String cleanUrl = url == null ? "" : url.trim();
                while (cleanUrl.endsWith("/")) cleanUrl = cleanUrl.substring(0, cleanUrl.length() - 1);
                if (cleanUrl.isEmpty()) return "{\"ok\":false,\"error\":\"请填写 WebDAV 地址\"}";
                String auth = (user != null && !user.trim().isEmpty()) ? buildBasicAuth(user.trim(), pass) : "";
                long t0 = System.currentTimeMillis();
                WebDavRawResponse propResp = rawWebDavRequestFull("PROPFIND", cleanUrl + "/", auth, "1");
                if (propResp.code == 403 || propResp.code == 400) {
                    // 个别禁用 Depth:1 的 WebDAV 服务自动回退 Depth:0
                    WebDavRawResponse fallbackResp = rawWebDavRequestFull("PROPFIND", cleanUrl + "/", auth, "0");
                    if ((fallbackResp.code >= 200 && fallbackResp.code < 300) || fallbackResp.code == 207) {
                        propResp = fallbackResp;
                    }
                }
                long ms = System.currentTimeMillis() - t0;
                int code = propResp.code;
                boolean ok = (code >= 200 && code < 300) || code == 207;

                JSONArray sharesJson = new JSONArray();
                if (ok && propResp.body != null && !propResp.body.isEmpty()) {
                    List<String> shares = parseWebDavSharesFromXml(propResp.body, cleanUrl);
                    for (String s : shares) {
                        sharesJson.put(s);
                    }
                    // 若当前已保存相同 NAS 地址，同步缓存发现到的共享目录列表
                    if (sharesJson.length() > 0) {
                        synchronized (MainActivity.this) {
                            JSONObject st = readState();
                            JSONObject savedCfg = st.optJSONObject("nasConfig");
                            if (savedCfg != null && cleanUrl.equals(savedCfg.optString("url"))) {
                                savedCfg.put("shares", sharesJson);
                                st.put("nasConfig", savedCfg);
                                saveState(st);
                            }
                        }
                    }
                }

                JSONObject res = new JSONObject();
                res.put("ok", ok);
                res.put("http_code", code);
                res.put("latency_ms", ms);
                res.put("shares", sharesJson);
                res.put("ca_trusted", "Leslie Home Local CA");
                if (!ok) {
                    res.put("error", "HTTP " + code + (code == 401 ? " (账号或密码错误)" : ""));
                }
                return res.toString();
            } catch (Exception e) {
                return "{\"ok\":false,\"error\":" + JSONObject.quote(String.valueOf(e.getMessage())) + "}";
            }
        }

        @JavascriptInterface
        public String importPickedLocalFile(String origName, String base64Data) {
            try {
                String safeName = (origName == null || origName.trim().isEmpty() ? "本地文件.bin" : origName.trim())
                        .replaceAll("[\\\\/:*?\"<>|]", "_");
                long id = nextRecordId();
                String storedName = id + "_" + safeName;
                File dst = new File(vaultDir, storedName);
                int comma = base64Data.indexOf(',');
                String pureB64 = comma >= 0 ? base64Data.substring(comma + 1) : base64Data;
                byte[] raw = Base64.decode(pureB64, Base64.DEFAULT);
                try (FileOutputStream out = new FileOutputStream(dst)) {
                    out.write(raw);
                }
                String snippet = extractTextPreview(dst, safeName);
                String sourceLabel = "手机本地选择";
                String tStr = nowTime();
                JSONObject rec = new JSONObject();
                rec.put("id", id);
                rec.put("name", safeName);
                rec.put("storedName", storedName);
                rec.put("bytes", dst.length());
                rec.put("ext", getExtension(safeName));
                rec.put("category", "待AI分类");
                rec.put("summary", "正在由端侧 MiniCPM5-1B 离线生成摘要...");
                rec.put("tags", "");
                rec.put("snippet", snippet);
                rec.put("aiPending", true);
                rec.put("nasSynced", false);
                rec.put("localFreed", false);
                rec.put("nasPath", "");
                rec.put("source", sourceLabel);
                rec.put("time", tStr);
                rec.put("sourceObj", buildSourceObj(
                        "local_file", sourceLabel, "", 0L, id, snippet, safeName, tStr));

                synchronized (MainActivity.this) {
                    JSONObject st = readState();
                    JSONArray files = st.optJSONArray("files");
                    if (files == null) files = new JSONArray();
                    files.put(rec);
                    st.put("files", files);
                    saveState(st);
                }
                vibrateTick();
                logPrivacyAudit("导入手机本地文件《" + safeName + "》(" + formatSize(dst.length()) + ")，0字节公网上传");
                return rec.toString();
            } catch (Exception e) {
                return "{\"error\":\"" + e.getMessage() + "\"}";
            }
        }

        @JavascriptInterface
        public String updateFileAiMeta(long id, String category, String summary, String tags) {
            try {
                JSONObject st = readState();
                JSONArray files = st.optJSONArray("files");
                if (files != null) {
                    for (int i = 0; i < files.length(); i++) {
                        JSONObject f = files.getJSONObject(i);
                        if (f.optLong("id") == id) {
                            f.put("category", category);
                            f.put("summary", summary);
                            f.put("tags", tags);
                            f.put("aiPending", false);
                        }
                    }
                    saveState(st);
                }
                return st.toString();
            } catch (Exception e) {
                return readState().toString();
            }
        }

        @JavascriptInterface
        public void syncFileToNasAsync(long fileId) {
            new Thread(() -> {
                busyBackgroundTask = true;
                String err = null;
                String remoteDisplay = "";
                try {
                    JSONObject st = readState();
                    JSONObject cfg = st.optJSONObject("nasConfig");
                    if (cfg == null || cfg.optString("url").isEmpty()) {
                        throw new IllegalStateException("请先在文件舱顶部配置 NAS WebDAV 地址");
                    }
                    String baseUrl = cfg.optString("url");
                    String auth = cfg.optString("user").isEmpty() ? "" : buildBasicAuth(cfg.optString("user"), cfg.optString("pass"));
                    String rootFolder = cfg.optString("rootFolder", "Aura归档");
                    boolean autoFree = cfg.optBoolean("autoFree", false);

                    JSONArray files = st.optJSONArray("files");
                    JSONObject target = null;
                    if (files != null) {
                        for (int i = 0; i < files.length(); i++) {
                            if (files.getJSONObject(i).optLong("id") == fileId) {
                                target = files.getJSONObject(i);
                                break;
                            }
                        }
                    }
                    if (target == null) throw new IllegalStateException("未找到该文件记录");
                    File localFile = new File(vaultDir, target.optString("storedName"));
                    if (!localFile.exists()) throw new IllegalStateException("本地文件已释放，无需重复上传");

                    String cleanBaseUrl = baseUrl.trim();
                    while (cleanBaseUrl.endsWith("/")) {
                        cleanBaseUrl = cleanBaseUrl.substring(0, cleanBaseUrl.length() - 1);
                    }
                    String normalizedRoot = normalizeNasRootFolder(rootFolder);
                    String cat = target.optString("category", "未分类").replaceAll("[\\\\/:*?\"<>|]", "_");
                    String ym = new SimpleDateFormat("yyyy-MM", Locale.CHINA).format(new Date());

                    // 支持多级共享路径（如 home/Aura归档 或 传输/Aura归档）：逐段编码并递进 MKCOL，忽略顶层已有共享目录返回的 405/403/301
                    StringBuilder remoteDirBuilder = new StringBuilder(cleanBaseUrl);
                    StringBuilder displayDirBuilder = new StringBuilder();
                    for (String seg : normalizedRoot.split("/")) {
                        String cleanSeg = seg == null ? "" : seg.trim();
                        if (cleanSeg.isEmpty()) continue;
                        remoteDirBuilder.append("/").append(encodePathSegment(cleanSeg));
                        displayDirBuilder.append("/").append(cleanSeg);
                        webDavMkcol(remoteDirBuilder.toString(), auth);
                    }
                    remoteDirBuilder.append("/").append(encodePathSegment(cat));
                    displayDirBuilder.append("/").append(cat);
                    webDavMkcol(remoteDirBuilder.toString(), auth);

                    remoteDirBuilder.append("/").append(encodePathSegment(ym));
                    displayDirBuilder.append("/").append(ym);
                    webDavMkcol(remoteDirBuilder.toString(), auth);

                    String origName = target.optString("name", localFile.getName());
                    String remoteUrl = remoteDirBuilder.toString() + "/" + encodePathSegment(origName);
                    remoteDisplay = displayDirBuilder.toString() + "/" + origName;

                    HttpURLConnection conn = (HttpURLConnection) new URL(remoteUrl).openConnection();
                    if (conn instanceof javax.net.ssl.HttpsURLConnection) {
                        ((javax.net.ssl.HttpsURLConnection) conn).setSSLSocketFactory(getNasSslSocketFactory(true));
                    }
                    conn.setConnectTimeout(10000);
                    conn.setReadTimeout(60000);
                    conn.setDoOutput(true);
                    conn.setFixedLengthStreamingMode(localFile.length());
                    conn.setRequestMethod("PUT");
                    if (!auth.isEmpty()) conn.setRequestProperty("Authorization", auth);
                    try (FileInputStream in = new FileInputStream(localFile);
                         OutputStream out = conn.getOutputStream()) {
                        byte[] buf = new byte[65536];
                        int n;
                        while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
                    }
                    int code = conn.getResponseCode();
                    conn.disconnect();
                    if (code < 200 || code >= 300) {
                        if ((code == 403 || code == 405 || code == 409) && !normalizedRoot.contains("/")) {
                            throw new IllegalStateException("NAS WebDAV 返回 HTTP " + code + "（绿联/NAS 根目录只读，请在配置中选择共享目录如 home/Aura归档）");
                        }
                        throw new IllegalStateException("NAS WebDAV 返回 HTTP " + code);
                    }

                    synchronized (MainActivity.this) {
                        JSONObject st2 = readState();
                        JSONArray files2 = st2.optJSONArray("files");
                        if (files2 != null) {
                            for (int i = 0; i < files2.length(); i++) {
                                JSONObject f = files2.getJSONObject(i);
                                if (f.optLong("id") == fileId) {
                                    f.put("nasSynced", true);
                                    f.put("nasPath", remoteDisplay);
                                    f.put("nasUrl", remoteUrl);
                                    if (autoFree && localFile.delete()) {
                                        f.put("localFreed", true);
                                    }
                                }
                            }
                            saveState(st2);
                        }
                    }
                    logPrivacyAudit("文件《" + origName + "》已加密同步至私有 NAS: " + remoteDisplay);
                } catch (Exception e) {
                    err = e.getMessage();
                } finally {
                    busyBackgroundTask = false;
                }
                final String finalErr = err;
                final String finalPath = remoteDisplay;
                mainHandler.post(() -> {
                    String js = finalErr == null
                            ? "window.onNasSyncResult && window.onNasSyncResult(true, " + JSONObject.quote("已归档至 NAS: " + finalPath) + ");"
                            : "window.onNasSyncResult && window.onNasSyncResult(false, " + JSONObject.quote(finalErr) + ");";
                    webView.evaluateJavascript(js, null);
                });
            }).start();
        }

        @JavascriptInterface
        public String freeLocalFileCopy(long fileId) {
            try {
                JSONObject st = readState();
                JSONArray files = st.optJSONArray("files");
                if (files != null) {
                    for (int i = 0; i < files.length(); i++) {
                        JSONObject f = files.getJSONObject(i);
                        if (f.optLong("id") == fileId) {
                            if (!f.optBoolean("nasSynced")) {
                                return "{\"ok\":false,\"error\":\"请先同步至 NAS 后再释放手机空间\"}";
                            }
                            File lf = new File(vaultDir, f.optString("storedName"));
                            if (lf.exists()) lf.delete();
                            f.put("localFreed", true);
                            saveState(st);
                            logPrivacyAudit("已释放手机本地副本《" + f.optString("name") + "》，保留 AI 索引与 NAS 链接");
                            return "{\"ok\":true}";
                        }
                    }
                }
                return "{\"ok\":false,\"error\":\"未找到文件\"}";
            } catch (Exception e) {
                return "{\"ok\":false,\"error\":\"" + e.getMessage() + "\"}";
            }
        }

        /** 打开或将文件一键再转发回微信（若本地已释放空间，自动从 NAS WebDAV 流式拉回！） */
        @JavascriptInterface
        public void openOrShareFile(long fileId, String actionMode) {
            new Thread(() -> {
                String err = null;
                try {
                    JSONObject st = readState();
                    JSONArray files = st.optJSONArray("files");
                    JSONObject target = null;
                    if (files != null) {
                        for (int i = 0; i < files.length(); i++) {
                            if (files.getJSONObject(i).optLong("id") == fileId) {
                                target = files.getJSONObject(i);
                                break;
                            }
                        }
                    }
                    if (target == null) throw new IllegalStateException("未找到文件");
                    File lf = new File(vaultDir, target.optString("storedName"));
                    if (!lf.exists()) {
                        String nasUrl = target.optString("nasUrl");
                        if (nasUrl.isEmpty()) throw new IllegalStateException("本地文件不存在且无 NAS 备份链接");
                        JSONObject cfg = st.optJSONObject("nasConfig");
                        String auth = (cfg != null && !cfg.optString("user").isEmpty())
                                ? buildBasicAuth(cfg.optString("user"), cfg.optString("pass")) : "";
                        HttpURLConnection conn = (HttpURLConnection) new URL(nasUrl).openConnection();
                        if (conn instanceof javax.net.ssl.HttpsURLConnection) {
                            ((javax.net.ssl.HttpsURLConnection) conn).setSSLSocketFactory(getNasSslSocketFactory(true));
                        }
                        conn.setConnectTimeout(10000);
                        conn.setReadTimeout(60000);
                        if (!auth.isEmpty()) conn.setRequestProperty("Authorization", auth);
                        try (InputStream in = conn.getInputStream();
                             FileOutputStream out = new FileOutputStream(lf)) {
                            byte[] buf = new byte[65536];
                            int n;
                            while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
                        }
                        conn.disconnect();
                        target.put("localFreed", false);
                        saveState(st);
                    }

                    Uri contentUri = AuraFileProvider.getUriForFile(lf);
                    String mime = getContentResolver().getType(contentUri);
                    if (mime == null) mime = "*/*";

                    final String finalMime = mime;
                    mainHandler.post(() -> {
                        try {
                            if ("share".equals(actionMode)) {
                                Intent si = new Intent(Intent.ACTION_SEND);
                                si.setType(finalMime);
                                si.putExtra(Intent.EXTRA_STREAM, contentUri);
                                si.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                                startActivity(Intent.createChooser(si, "转发文件至微信/其他应用"));
                            } else {
                                Intent vi = new Intent(Intent.ACTION_VIEW);
                                vi.setDataAndType(contentUri, finalMime);
                                vi.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                                startActivity(Intent.createChooser(vi, "打开文件"));
                            }
                        } catch (Exception e) {
                            webView.evaluateJavascript("window.showAppToast && window.showAppToast(" + JSONObject.quote("无法打开: " + e.getMessage()) + ");", null);
                        }
                    });
                } catch (Exception e) {
                    err = e.getMessage();
                }
                if (err != null) {
                    final String fe = err;
                    mainHandler.post(() -> webView.evaluateJavascript(
                            "window.showAppToast && window.showAppToast(" + JSONObject.quote("拉取/打开失败: " + fe) + ");", null));
                }
            }).start();
        }

        /** 生成真实 .docx Word 合同样例文件，一键体验微信文件转入 -> 离线提取正文 -> 1B 智能分类摘要全流程 */
        @JavascriptInterface
        public String createSimulatedWeChatDocx() {
            try {
                long id = nextRecordId();
                String origName = "2027年度算力服务器采购合同_王总终版.docx";
                String storedName = id + "_" + origName;
                File dst = new File(vaultDir, storedName);
                String docXml = "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>"
                        + "<w:document xmlns:w=\"http://schemas.openxmlformats.org/wordprocessingml/2006/main\"><w:body>"
                        + "<w:p><w:r><w:t>文档归档名：" + origName + "</w:t></w:r></w:p>"
                        + "<w:p><w:r><w:t>甲方：苏州灵犀智能科技有限公司；乙方：星云算力设备有限公司。</w:t></w:r></w:p>"
                        + "<w:p><w:r><w:t>合同标的：采购 4 台 RTX 3090 边缘推理服务器，合同总金额人民币 58,000 元整，质保期三年，交付截止日期 2027年1月15日。</w:t></w:r></w:p>"
                        + "</w:body></w:document>";
                try (ZipOutputStream zos = new ZipOutputStream(new FileOutputStream(dst))) {
                    zos.putNextEntry(new ZipEntry("word/document.xml"));
                    zos.write(docXml.getBytes(StandardCharsets.UTF_8));
                    zos.closeEntry();
                }
                String snippet = extractTextPreview(dst, origName);
                String sourceLabel = "微信转存演示";
                String tStr = nowTime();
                JSONObject rec = new JSONObject();
                rec.put("id", id);
                rec.put("name", origName);
                rec.put("storedName", storedName);
                rec.put("bytes", dst.length());
                rec.put("ext", "docx");
                rec.put("category", "待AI分类");
                rec.put("summary", "正在离线解析 Word 正文并生成摘要...");
                rec.put("tags", "");
                rec.put("snippet", snippet);
                rec.put("aiPending", true);
                rec.put("nasSynced", false);
                rec.put("localFreed", false);
                rec.put("nasPath", "");
                rec.put("source", sourceLabel);
                rec.put("time", tStr);
                rec.put("sourceObj", buildSourceObj(
                        "wechat_file", sourceLabel, "com.tencent.mm", 0L, id, snippet, origName, tStr));

                JSONObject st = readState();
                JSONArray files = st.optJSONArray("files");
                if (files == null) files = new JSONArray();
                files.put(rec);
                st.put("files", files);
                saveState(st);
                logPrivacyAudit("本地离线解析 Word 文档《" + origName + "》正文 (" + snippet.length() + " 字)");
                return rec.toString();
            } catch (Exception e) {
                return "{\"error\":\"" + e.getMessage() + "\"}";
            }
        }

        @JavascriptInterface
        public String readClipboardText() {
            final String[] holder = new String[] { "" };
            final Object lock = new Object();
            mainHandler.post(() -> {
                try {
                    ClipboardManager cm = (ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
                    if (cm != null && cm.hasPrimaryClip()) {
                        ClipData cd = cm.getPrimaryClip();
                        if (cd != null && cd.getItemCount() > 0 && cd.getItemAt(0).getText() != null) {
                            holder[0] = cd.getItemAt(0).getText().toString();
                        }
                    }
                } catch (Exception ignored) {}
                synchronized (lock) { lock.notifyAll(); }
            });
            synchronized (lock) {
                try { lock.wait(800); } catch (Exception ignored) {}
            }
            return holder[0];
        }

        @JavascriptInterface
        public String drainPendingNotifications() {
            try {
                if (!inboxFile.exists() || inboxFile.length() == 0) return "[]";
                byte[] buf = new byte[(int) Math.min(inboxFile.length(), 65536)];
                String txt = "[]";
                try (FileInputStream in = new FileInputStream(inboxFile)) {
                    int n = in.read(buf);
                    if (n > 0) txt = new String(buf, 0, n, StandardCharsets.UTF_8);
                }
                writeJsonFile(inboxFile, "[]");
                return txt;
            } catch (Exception e) {
                return "[]";
            }
        }

        @JavascriptInterface
        public String saveMemory(String category, String title, String detail) {
            return saveMemoryWithSource(category, title, detail, null);
        }

        @JavascriptInterface
        public String saveMemoryWithSource(String category, String title, String detail, String sourceJson) {
            try {
                JSONObject st = readState();
                JSONArray arr = st.optJSONArray("memories");
                if (arr == null) arr = new JSONArray();
                String safeTitle = title == null ? "" : title.trim();
                String safeDetail = detail == null ? "" : detail.trim();
                String safeCat = (category == null || category.trim().isEmpty()) ? "备忘" : category.trim();
                JSONArray next = new JSONArray();
                for (int i = 0; i < arr.length(); i++) {
                    JSONObject old = arr.getJSONObject(i);
                    if (!old.optString("title").equalsIgnoreCase(safeTitle)) next.put(old);
                }
                long nowMs = nextRecordId();
                String tStr = nowTime();
                JSONObject item = new JSONObject();
                item.put("id", nowMs);
                item.put("ts", nowMs);
                item.put("category", safeCat);
                item.put("title", safeTitle);
                item.put("detail", safeDetail);
                item.put("time", tStr);
                JSONObject fallbackSrc = inferBackfillSourceObj("memories", item);
                JSONObject srcObj = parseOrFallbackSource(sourceJson, fallbackSrc);
                if ("memory".equals(srcObj.optString("type")) && srcObj.optLong("targetId") <= 0L) {
                    srcObj.put("targetId", nowMs);
                }
                item.put("sourceObj", srcObj);
                next.put(item);
                st.put("memories", next);
                saveState(st);
                logPrivacyAudit("写入本地私有记忆《" + safeTitle + "》");
                JSONObject res = new JSONObject();
                res.put("ok", true);
                res.put("saved", item);
                return res.toString();
            } catch (Exception e) {
                return "{\"ok\":false,\"error\":" + JSONObject.quote(String.valueOf(e.getMessage())) + "}";
            }
        }

        @JavascriptInterface
        public String addPackage(String pickupCode, String station, String courier) {
            return addPackageWithSource(pickupCode, station, courier, null);
        }

        @JavascriptInterface
        public String addPackageWithSource(String pickupCode, String station, String courier, String sourceJson) {
            try {
                JSONObject st = readState();
                JSONArray arr = st.optJSONArray("packages");
                if (arr == null) arr = new JSONArray();
                long nowMs = nextRecordId();
                String tStr = nowTime();
                String safeCode = pickupCode == null ? "" : pickupCode.trim();
                String safeStation = (station == null || station.trim().isEmpty()) ? "驿站/快递柜" : station.trim();
                String safeCourier = courier == null ? "" : courier.trim();
                JSONObject item = new JSONObject();
                item.put("id", nowMs);
                item.put("code", safeCode);
                item.put("station", safeStation);
                item.put("courier", safeCourier);
                item.put("picked", false);
                item.put("time", tStr);
                JSONObject fallbackSrc = inferBackfillSourceObj("packages", item);
                item.put("sourceObj", parseOrFallbackSource(sourceJson, fallbackSrc));
                arr.put(item);
                st.put("packages", arr);
                saveState(st);
                logPrivacyAudit("离线提纯包裹取件码 " + safeCode);
                JSONObject res = new JSONObject();
                res.put("ok", true);
                res.put("package", item);
                return res.toString();
            } catch (Exception e) {
                return "{\"ok\":false,\"error\":" + JSONObject.quote(String.valueOf(e.getMessage())) + "}";
            }
        }

        @JavascriptInterface
        public String recordExpense(double amount, String category, String merchant, String note) {
            return recordExpenseWithSource(amount, category, merchant, note, null);
        }

        @JavascriptInterface
        public String recordExpenseWithSource(double amount, String category, String merchant, String note, String sourceJson) {
            try {
                JSONObject st = readState();
                JSONArray arr = st.optJSONArray("expenses");
                if (arr == null) arr = new JSONArray();
                long nowMs = nextRecordId();
                String tStr = nowTime();
                double rounded = Math.round(amount * 100.0) / 100.0;
                JSONObject item = new JSONObject();
                item.put("id", nowMs);
                item.put("amount", rounded);
                item.put("category", (category == null || category.trim().isEmpty()) ? "日常" : category.trim());
                item.put("merchant", merchant == null ? "" : merchant.trim());
                item.put("note", note == null ? "" : note.trim());
                item.put("time", tStr);
                JSONObject fallbackSrc = inferBackfillSourceObj("expenses", item);
                item.put("sourceObj", parseOrFallbackSource(sourceJson, fallbackSrc));
                arr.put(item);
                st.put("expenses", arr);
                saveState(st);
                logPrivacyAudit("本地隐私记账 ¥" + item.optDouble("amount") + " (" + item.optString("merchant") + ")");

                double total = 0;
                for (int i = 0; i < arr.length(); i++) total += arr.getJSONObject(i).optDouble("amount", 0);
                JSONObject res = new JSONObject();
                res.put("ok", true);
                res.put("recorded", item);
                res.put("total_spent", Math.round(total * 100.0) / 100.0);
                return res.toString();
            } catch (Exception e) {
                return "{\"ok\":false,\"error\":" + JSONObject.quote(String.valueOf(e.getMessage())) + "}";
            }
        }

        @JavascriptInterface
        public String addTodo(String title, String dueTime) {
            return addTodoWithSource(title, dueTime, null);
        }

        @JavascriptInterface
        public String addTodoWithSource(String title, String dueTime, String sourceJson) {
            try {
                JSONObject st = readState();
                JSONArray arr = st.optJSONArray("todos");
                if (arr == null) arr = new JSONArray();
                long nowMs = nextRecordId();
                String tStr = nowTime();
                JSONObject item = new JSONObject();
                item.put("id", nowMs);
                item.put("title", title == null ? "" : title.trim());
                item.put("due", dueTime == null ? "" : dueTime.trim());
                item.put("done", false);
                item.put("time", tStr);
                JSONObject fallbackSrc = inferBackfillSourceObj("todos", item);
                item.put("sourceObj", parseOrFallbackSource(sourceJson, fallbackSrc));
                arr.put(item);
                st.put("todos", arr);
                saveState(st);
                JSONObject res = new JSONObject();
                res.put("ok", true);
                res.put("todo", item);
                return res.toString();
            } catch (Exception e) {
                return "{\"ok\":false,\"error\":" + JSONObject.quote(String.valueOf(e.getMessage())) + "}";
            }
        }

        @JavascriptInterface
        public String systemAction(String actionType, int hour, int minute, int seconds, String label) {
            return systemActionWithSource(actionType, hour, minute, seconds, label, null);
        }

        @JavascriptInterface
        public String systemActionWithSource(String actionType, int hour, int minute, int seconds, String label, String sourceJson) {
            try {
                String rawType = actionType == null ? "alarm" : actionType.trim().toLowerCase(Locale.ROOT);
                String type = ("timer".equals(rawType) || "calendar".equals(rawType)) ? rawType : "alarm";
                String msg = (label == null || label.trim().isEmpty()) ? "灵犀提醒" : label.trim();

                if ("timer".equals(type)) {
                    int sec = seconds > 0 ? seconds : (minute > 0 ? minute * 60 : 60);
                    long eventMs = System.currentTimeMillis() + sec * 1000L;
                    Intent i = new Intent(AlarmClock.ACTION_SET_TIMER)
                            .putExtra(AlarmClock.EXTRA_LENGTH, sec)
                            .putExtra(AlarmClock.EXTRA_MESSAGE, msg)
                            .putExtra(AlarmClock.EXTRA_SKIP_UI, true)
                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                    try { startActivity(i); } catch (Exception ignored) {}
                    String desc = "倒计时 " + sec + "秒 · " + msg;
                    JSONObject saved = recordAlarmItem(desc, "timer", hour, minute, sec, eventMs, msg, sourceJson);
                    logPrivacyAudit("调用系统时钟创建倒计时 " + sec + "秒 (" + msg + ")");
                    JSONObject res = new JSONObject();
                    res.put("ok", true);
                    res.put("system_action", "timer");
                    res.put("seconds", sec);
                    res.put("eventMs", eventMs);
                    res.put("label", msg);
                    res.put("alarm", saved);
                    return res.toString();
                } else if ("calendar".equals(type)) {
                    Calendar begin = Calendar.getInstance();
                    int h = (hour >= 0 && hour <= 23) ? hour : begin.get(Calendar.HOUR_OF_DAY);
                    int m = Math.max(0, Math.min(59, minute));
                    begin.set(Calendar.HOUR_OF_DAY, h);
                    begin.set(Calendar.MINUTE, m);
                    begin.set(Calendar.SECOND, 0);
                    long eventMs = begin.getTimeInMillis();
                    Intent i = new Intent(Intent.ACTION_INSERT)
                            .setData(CalendarContract.Events.CONTENT_URI)
                            .putExtra(CalendarContract.Events.TITLE, msg)
                            .putExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, eventMs)
                            .putExtra(CalendarContract.EXTRA_EVENT_END_TIME, eventMs + 3600 * 1000L)
                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                    try { startActivity(i); } catch (Exception ignored) {}
                    String timeStr = String.format(Locale.CHINA, "%02d:%02d", h, m);
                    String desc = "日历日程 " + timeStr + " · " + msg;
                    JSONObject saved = recordAlarmItem(desc, "calendar", h, m, 0, eventMs, msg, sourceJson);
                    logPrivacyAudit("调用系统日历创建日程 " + timeStr + " (" + msg + ")");
                    JSONObject res = new JSONObject();
                    res.put("ok", true);
                    res.put("system_action", "calendar");
                    res.put("time", timeStr);
                    res.put("eventMs", eventMs);
                    res.put("label", msg);
                    res.put("alarm", saved);
                    return res.toString();
                } else {
                    int h = Math.max(0, Math.min(23, hour));
                    int m = Math.max(0, Math.min(59, minute));
                    Calendar cal = Calendar.getInstance();
                    cal.set(Calendar.HOUR_OF_DAY, h);
                    cal.set(Calendar.MINUTE, m);
                    cal.set(Calendar.SECOND, 0);
                    if (cal.getTimeInMillis() < System.currentTimeMillis()) {
                        cal.add(Calendar.DAY_OF_YEAR, 1);
                    }
                    long eventMs = cal.getTimeInMillis();
                    Intent i = new Intent(AlarmClock.ACTION_SET_ALARM)
                            .putExtra(AlarmClock.EXTRA_HOUR, h)
                            .putExtra(AlarmClock.EXTRA_MINUTES, m)
                            .putExtra(AlarmClock.EXTRA_MESSAGE, msg)
                            .putExtra(AlarmClock.EXTRA_SKIP_UI, true)
                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                    try { startActivity(i); } catch (Exception ignored) {}
                    String timeStr = String.format(Locale.CHINA, "%02d:%02d", h, m);
                    String desc = "系统闹钟 " + timeStr + " · " + msg;
                    JSONObject saved = recordAlarmItem(desc, "alarm", h, m, 0, eventMs, msg, sourceJson);
                    logPrivacyAudit("调用系统时钟创建闹钟 " + timeStr + " (" + msg + ")");
                    JSONObject res = new JSONObject();
                    res.put("ok", true);
                    res.put("system_action", "alarm");
                    res.put("time", timeStr);
                    res.put("eventMs", eventMs);
                    res.put("label", msg);
                    res.put("alarm", saved);
                    return res.toString();
                }
            } catch (Exception e) {
                return "{\"ok\":false,\"error\":" + JSONObject.quote(String.valueOf(e.getMessage())) + "}";
            }
        }

        private JSONObject recordAlarmItem(String desc, String actionType, int hour, int minute,
                                           int seconds, long eventMs, String label, String sourceJson) {
            JSONObject item = new JSONObject();
            try {
                JSONObject st = readState();
                JSONArray arr = st.optJSONArray("alarms");
                if (arr == null) arr = new JSONArray();
                long id = nextRecordId();
                String tStr = nowTime();
                item.put("id", id);
                item.put("desc", desc);
                item.put("actionType", actionType);
                item.put("hour", hour);
                item.put("minute", minute);
                item.put("seconds", seconds);
                item.put("eventMs", eventMs);
                item.put("label", label);
                item.put("time", tStr);
                JSONObject fallbackSrc = inferBackfillSourceObj("alarms", item);
                item.put("sourceObj", parseOrFallbackSource(sourceJson, fallbackSrc));
                arr.put(item);
                st.put("alarms", arr);
                saveState(st);
            } catch (Exception ignored) {}
            return item;
        }

        @JavascriptInterface
        public String appendChatHistory(long msgId, String role, String text, String meta) {
            try {
                synchronized (MainActivity.this) {
                    JSONObject st = readState();
                    JSONArray chatLog = st.optJSONArray("chatLog");
                    if (chatLog == null) chatLog = new JSONArray();
                    long finalId = msgId > 0L ? msgId : nextRecordId();
                    String safeRole = (role == null || role.trim().isEmpty()) ? "user" : role.trim();
                    String safeText = text == null ? "" : text;
                    String safeMeta = meta == null ? "" : meta;
                    String tStr = nowTime();

                    boolean updated = false;
                    for (int i = chatLog.length() - 1; i >= 0; i--) {
                        JSONObject existing = chatLog.optJSONObject(i);
                        if (existing != null && existing.optLong("id") == finalId
                                && safeRole.equals(existing.optString("role"))) {
                            existing.put("text", safeText);
                            existing.put("meta", safeMeta);
                            updated = true;
                            break;
                        }
                    }
                    if (!updated) {
                        JSONObject entry = new JSONObject();
                        entry.put("id", finalId);
                        entry.put("role", safeRole);
                        entry.put("text", safeText);
                        entry.put("meta", safeMeta);
                        entry.put("time", tStr);
                        chatLog.put(entry);
                    }

                    JSONArray trimmed = new JSONArray();
                    int start = Math.max(0, chatLog.length() - 60);
                    for (int i = start; i < chatLog.length(); i++) {
                        trimmed.put(chatLog.get(i));
                    }
                    st.put("chatLog", trimmed);
                    saveState(st);
                    JSONObject res = new JSONObject();
                    res.put("ok", true);
                    res.put("id", finalId);
                    res.put("count", trimmed.length());
                    return res.toString();
                }
            } catch (Exception e) {
                return "{\"ok\":false,\"error\":" + JSONObject.quote(String.valueOf(e.getMessage())) + "}";
            }
        }

        @JavascriptInterface
        public String clearChatHistory() {
            try {
                synchronized (MainActivity.this) {
                    JSONObject st = readState();
                    st.put("chatLog", new JSONArray());
                    saveState(st);
                }
                logPrivacyAudit("已清空本地灵犀对话历史记录");
                return "{\"ok\":true}";
            } catch (Exception e) {
                return "{\"ok\":false,\"error\":" + JSONObject.quote(String.valueOf(e.getMessage())) + "}";
            }
        }

        private JSONObject buildJumpResult(boolean ok, String mode, String detail) {
            JSONObject r = new JSONObject();
            try {
                r.put("ok", ok);
                r.put("mode", mode);
                r.put("detail", detail);
            } catch (Exception ignored) {}
            return r;
        }

        private boolean tryStartIntent(Intent intent) {
            if (intent == null) return false;
            try {
                intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                startActivity(intent);
                return true;
            } catch (Throwable ignored) {
                return false;
            }
        }

        private JSONObject executeOpenSourceOriginOnUi(JSONObject src) {
            String type = src.optString("type", "").trim().toLowerCase(Locale.ROOT);
            String pkg = src.optString("pkg", "").trim();
            long notifId = src.optLong("notifId", 0L);
            long targetId = src.optLong("targetId", 0L);

            // 1. Cached live notification PendingIntent -> exact conversation jump
            if (notifId > 0L && InboxNotificationService.fireCachedIntent(MainActivity.this, notifId)) {
                return buildJumpResult(true, "notification_intent", "已精准直达原通知会话页面");
            }

            // 2. System Clock Alarms
            if ("system_clock".equals(type) || "alarm".equals(type)) {
                if (tryStartIntent(new Intent(AlarmClock.ACTION_SHOW_ALARMS))
                        || tryStartIntent(new Intent(Intent.ACTION_MAIN)
                                .addCategory(Intent.CATEGORY_LAUNCHER)
                                .setPackage("com.android.deskclock"))) {
                    return buildJumpResult(true, "system_clock", "已打开系统时钟闹钟列表");
                }
                return buildJumpResult(false, "system_clock", "无法唤起系统时钟应用");
            }

            // 3. System Clock Timers
            if ("system_timer".equals(type) || "timer".equals(type)) {
                if (tryStartIntent(new Intent(AlarmClock.ACTION_SHOW_TIMERS))
                        || tryStartIntent(new Intent(AlarmClock.ACTION_SHOW_ALARMS))) {
                    return buildJumpResult(true, "system_timer", "已打开系统倒计时");
                }
                return buildJumpResult(false, "system_timer", "无法唤起系统倒计时");
            }

            // 4. System Calendar at target timestamp
            if ("system_calendar".equals(type) || "calendar".equals(type)) {
                long calMs = Math.max(System.currentTimeMillis(), targetId);
                Intent calView = new Intent(Intent.ACTION_VIEW,
                        Uri.parse("content://com.android.calendar/time/" + calMs));
                if (tryStartIntent(calView)
                        || tryStartIntent(Intent.makeMainSelectorActivity(
                                Intent.ACTION_MAIN, Intent.CATEGORY_APP_CALENDAR))) {
                    return buildJumpResult(true, "system_calendar", "已打开系统日历对应日程时间");
                }
                return buildJumpResult(false, "system_calendar", "无法唤起系统日历");
            }

            // 5. Archived WeChat / Local File
            if (("wechat_file".equals(type) || "local_file".equals(type)) && targetId > 0L) {
                openOrShareFile(targetId, "open");
                return buildJumpResult(true, "open_file", "正在打开原归档文档");
            }

            // 6. SMS / MMS Inbox
            if ("sms".equals(type) || pkg.toLowerCase(Locale.ROOT).contains("mms")) {
                String smsPkg = null;
                try {
                    smsPkg = Telephony.Sms.getDefaultSmsPackage(MainActivity.this);
                } catch (Throwable ignored) {}
                Intent smsLaunch = null;
                if (smsPkg != null && !smsPkg.isEmpty()) {
                    try {
                        smsLaunch = getPackageManager().getLaunchIntentForPackage(smsPkg);
                    } catch (Throwable ignored) {}
                }
                if (tryStartIntent(smsLaunch)
                        || (smsPkg != null && !smsPkg.isEmpty() && tryStartIntent(
                                new Intent(Intent.ACTION_MAIN)
                                        .addCategory(Intent.CATEGORY_LAUNCHER)
                                        .setPackage(smsPkg)))
                        || tryStartIntent(Intent.makeMainSelectorActivity(
                                Intent.ACTION_MAIN, Intent.CATEGORY_APP_MESSAGING))
                        || tryStartIntent(new Intent(Intent.ACTION_VIEW, Uri.parse("sms:")))) {
                    return buildJumpResult(true, "sms_app", "已跳转至系统短信收件箱");
                }
                return buildJumpResult(false, "sms_app", "无法打开系统短信应用");
            }

            // 7. Specific third-party app package (WeChat, Alipay, CMB, Cainiao, etc.)
            if (!pkg.isEmpty() && !"share".equals(pkg)) {
                Intent pkgLaunch = null;
                try {
                    pkgLaunch = getPackageManager().getLaunchIntentForPackage(pkg);
                } catch (Throwable ignored) {}
                boolean launched = tryStartIntent(pkgLaunch);
                if (!launched) {
                    launched = tryStartIntent(new Intent(Intent.ACTION_MAIN)
                            .addCategory(Intent.CATEGORY_LAUNCHER)
                            .setPackage(pkg));
                }
                if (!launched) {
                    if ("com.tencent.mm".equals(pkg)) {
                        launched = tryStartIntent(new Intent(Intent.ACTION_VIEW, Uri.parse("weixin://")));
                    } else if ("com.eg.android.AlipayGphone".equals(pkg)) {
                        launched = tryStartIntent(new Intent(Intent.ACTION_VIEW, Uri.parse("alipays://")));
                    } else if ("cmb.pb".equals(pkg)) {
                        launched = tryStartIntent(new Intent(Intent.ACTION_VIEW, Uri.parse("cmbmobilebank://")));
                    } else if ("com.cainiao.wireless".equals(pkg)) {
                        launched = tryStartIntent(new Intent(Intent.ACTION_VIEW, Uri.parse("cainiao://")));
                    }
                }
                if (launched) {
                    return buildJumpResult(true, "app_launch", "已打开来源应用");
                }
                String appName = InboxNotificationService.resolveFallbackAppName(pkg);
                return buildJumpResult(false, "app_not_installed", "本机未安装「" + appName + "」，已展示完整离线原文");
            }

            return buildJumpResult(false, "in_app_only", "已在溯源面板展示完整原始记录");
        }

        @JavascriptInterface
        public String openSourceOrigin(String sourceJson) {
            try {
                final JSONObject src = (sourceJson != null && !sourceJson.trim().isEmpty())
                        ? new JSONObject(sourceJson)
                        : new JSONObject();
                vibrateTick();

                final JSONObject[] resultHolder = new JSONObject[1];
                if (Looper.myLooper() == Looper.getMainLooper()) {
                    resultHolder[0] = executeOpenSourceOriginOnUi(src);
                } else {
                    final Object lock = new Object();
                    mainHandler.post(() -> {
                        try {
                            resultHolder[0] = executeOpenSourceOriginOnUi(src);
                        } finally {
                            synchronized (lock) {
                                lock.notifyAll();
                            }
                        }
                    });
                    synchronized (lock) {
                        try {
                            lock.wait(1500);
                        } catch (InterruptedException ignored) {}
                    }
                }

                JSONObject res = resultHolder[0] != null
                        ? resultHolder[0]
                        : buildJumpResult(false, "timeout", "溯源跳转响应超时");
                logPrivacyAudit("执行信息溯源跳转 [" + res.optString("mode") + "] " + res.optString("detail"));
                return res.toString();
            } catch (Exception e) {
                return "{\"ok\":false,\"mode\":\"error\",\"detail\":"
                        + JSONObject.quote(String.valueOf(e.getMessage())) + "}";
            }
        }

        @JavascriptInterface
        public String getPhoneStatus() {
            try {
                JSONObject info = new JSONObject();
                info.put("device", Build.MANUFACTURER + " " + Build.MODEL);
                info.put("time", new SimpleDateFormat("yyyy-MM-dd HH:mm:ss EEEE", Locale.CHINA).format(new Date()));
                Intent bat = registerReceiver(null, new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
                if (bat != null) {
                    int lvl = bat.getIntExtra(BatteryManager.EXTRA_LEVEL, -1);
                    int scale = bat.getIntExtra(BatteryManager.EXTRA_SCALE, 100);
                    int status = bat.getIntExtra(BatteryManager.EXTRA_STATUS, -1);
                    info.put("battery_percent", Math.round(lvl * 100f / Math.max(scale, 1)));
                    info.put("charging", status == BatteryManager.BATTERY_STATUS_CHARGING || status == BatteryManager.BATTERY_STATUS_FULL);
                }
                ActivityManager am = (ActivityManager) getSystemService(ACTIVITY_SERVICE);
                ActivityManager.MemoryInfo mi = new ActivityManager.MemoryInfo();
                if (am != null) {
                    am.getMemoryInfo(mi);
                    info.put("ram_avail_gb", Math.round(mi.availMem / 1024.0 / 1024.0 / 102.4) / 10.0);
                    info.put("ram_total_gb", Math.round(mi.totalMem / 1024.0 / 1024.0 / 102.4) / 10.0);
                }
                StatFs sf = new StatFs(getFilesDir().getAbsolutePath());
                info.put("storage_free_gb", Math.round(sf.getAvailableBytes() / 1024.0 / 1024.0 / 102.4) / 10.0);
                return info.toString();
            } catch (Exception e) {
                return "{\"error\":\"" + e.getMessage() + "\"}";
            }
        }

        @JavascriptInterface
        public String toggleItem(String collection, long id) {
            try {
                JSONObject st = readState();
                JSONArray arr = st.optJSONArray(collection);
                if (arr != null) {
                    for (int i = 0; i < arr.length(); i++) {
                        JSONObject o = arr.getJSONObject(i);
                        if (o.optLong("id") == id) {
                            if ("packages".equals(collection)) o.put("picked", !o.optBoolean("picked"));
                            else if ("todos".equals(collection)) o.put("done", !o.optBoolean("done"));
                        }
                    }
                    saveState(st);
                }
                return st.toString();
            } catch (Exception e) {
                return readState().toString();
            }
        }

        @JavascriptInterface
        public String deleteItem(String collection, long id) {
            try {
                JSONObject st = readState();
                JSONArray arr = st.optJSONArray(collection);
                if (arr != null) {
                    JSONArray next = new JSONArray();
                    for (int i = 0; i < arr.length(); i++) {
                        JSONObject o = arr.getJSONObject(i);
                        if (o.optLong("id") == id) {
                            if ("files".equals(collection)) {
                                File lf = new File(vaultDir, o.optString("storedName"));
                                if (lf.exists()) lf.delete();
                            }
                        } else {
                            next.put(o);
                        }
                    }
                    st.put(collection, next);
                    saveState(st);
                }
                return st.toString();
            } catch (Exception e) {
                return readState().toString();
            }
        }
    }
}
