package com.guzq.minicpm;

import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.widget.RemoteViews;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.io.FileInputStream;
import java.nio.charset.StandardCharsets;
import java.util.Locale;

/**
 * 小米桌面 4x2 实时毛玻璃看板小组件：不打开 App 即可直看取件码、停车位、消费总额与 NAS 文件归档状态。
 */
public class AuraWidgetProvider extends AppWidgetProvider {

    public static void updateAllWidgets(Context ctx) {
        try {
            AppWidgetManager mgr = AppWidgetManager.getInstance(ctx);
            int[] ids = mgr.getAppWidgetIds(new ComponentName(ctx, AuraWidgetProvider.class));
            if (ids != null && ids.length > 0) {
                for (int id : ids) updateSingle(ctx, mgr, id);
            }
        } catch (Exception ignored) {}
    }

    private static void updateSingle(Context ctx, AppWidgetManager mgr, int appWidgetId) {
        RemoteViews views = new RemoteViews(ctx.getPackageName(), R.layout.widget_aura);

        String pkgLine = "📦 暂无待取包裹";
        String parkLine = "🚗 随口记车位 / 用药 / 备忘，断网秒查";
        String expLine = "累计 ¥0.00";
        String fileLine = "🗄️ 微信任意文件点「其他应用打开」即转存 NAS";

        try {
            File sf = new File(new File(ctx.getFilesDir(), "personal_db"), "state.json");
            if (sf.exists() && sf.length() > 0) {
                byte[] buf = new byte[(int) Math.min(sf.length(), 512 * 1024)];
                try (FileInputStream in = new FileInputStream(sf)) {
                    int n = in.read(buf);
                    if (n > 0) {
                        JSONObject st = new JSONObject(new String(buf, 0, n, StandardCharsets.UTF_8));
                        JSONArray pkgs = st.optJSONArray("packages");
                        if (pkgs != null) {
                            int unpicked = 0;
                            String latestCode = "";
                            String latestStation = "";
                            for (int i = pkgs.length() - 1; i >= 0; i--) {
                                JSONObject p = pkgs.getJSONObject(i);
                                if (!p.optBoolean("picked")) {
                                    unpicked++;
                                    if (latestCode.isEmpty()) {
                                        latestCode = p.optString("code");
                                        latestStation = p.optString("station");
                                    }
                                }
                            }
                            if (unpicked > 0) {
                                pkgLine = "📦 待取 " + unpicked + " 件 · " + latestCode + " (" + latestStation + ")";
                            }
                        }

                        JSONArray exps = st.optJSONArray("expenses");
                        if (exps != null) {
                            double tot = 0;
                            for (int i = 0; i < exps.length(); i++) tot += exps.getJSONObject(i).optDouble("amount", 0);
                            expLine = String.format(Locale.CHINA, "账本 ¥%.2f", tot);
                        }

                        JSONArray mems = st.optJSONArray("memories");
                        if (mems != null) {
                            for (int i = mems.length() - 1; i >= 0; i--) {
                                JSONObject m = mems.getJSONObject(i);
                                String cat = m.optString("category");
                                String title = m.optString("title");
                                if (cat.contains("停车") || title.contains("车")) {
                                    parkLine = "🚗 停车位：" + m.optString("detail");
                                    break;
                                }
                            }
                        }

                        JSONArray files = st.optJSONArray("files");
                        if (files != null && files.length() > 0) {
                            int nasCnt = 0;
                            for (int i = 0; i < files.length(); i++) {
                                if (files.getJSONObject(i).optBoolean("nasSynced")) nasCnt++;
                            }
                            JSONObject latest = files.getJSONObject(files.length() - 1);
                            fileLine = "🗄️ 已归档 " + files.length() + " 份 (NAS " + nasCnt + ") · 最近: " + latest.optString("name");
                        }
                    }
                }
            }
        } catch (Exception ignored) {}

        views.setTextViewText(R.id.wg_pkg, pkgLine);
        views.setTextViewText(R.id.wg_parking, parkLine);
        views.setTextViewText(R.id.wg_expense, expLine);
        views.setTextViewText(R.id.wg_files, fileLine);

        Intent openIntent = new Intent(ctx, MainActivity.class);
        PendingIntent pi = PendingIntent.getActivity(
                ctx, 0, openIntent, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        views.setOnClickPendingIntent(R.id.widget_root, pi);

        mgr.updateAppWidget(appWidgetId, views);
    }

    @Override
    public void onUpdate(Context context, AppWidgetManager appWidgetManager, int[] appWidgetIds) {
        for (int id : appWidgetIds) {
            updateSingle(context, appWidgetManager, id);
        }
    }
}
