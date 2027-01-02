package org.telegram.ui;

import android.content.Context;
import android.content.SharedPreferences;
import android.content.pm.PackageInfo;
import android.text.TextUtils;
import android.text.method.LinkMovementMethod;
import android.util.TypedValue;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONObject;
import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.BuildVars;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.browser.Browser;
import org.telegram.ui.ActionBar.AlertDialog;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Components.BulletinFactory;

import io.noties.markwon.Markwon;
import io.noties.markwon.ext.strikethrough.StrikethroughPlugin;
import io.noties.markwon.ext.tables.TablePlugin;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class GithubUpdateHelper {
    public static class UpdateInfo {
        public String tag;
        public String assetName;
        public String assetUrl;
        public String body;
    }

    private static final String PREFS = "github_update_prefs";

    private static SharedPreferences prefs() {
        return ApplicationLoader.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    public static int currentRunNumber() {
        try { return Integer.parseInt(BuildVars.BUILD_NUMBER); } catch (Throwable ignore) {}
        try {
            Matcher m = Pattern.compile("#(\\d+)|build(\\d+)").matcher(String.valueOf(BuildVars.BUILD_VERSION_STRING));
            if (m.find()) return Integer.parseInt(m.group(1) != null ? m.group(1) : m.group(2));
        } catch (Throwable ignore) {}
        return -1;
    }

    public static boolean isNewer(UpdateInfo info) {
        if (info == null || info.tag == null) return false;
        int run = tagNumber(info.tag);
        int cur = currentRunNumber();
        if (run > 0 && cur > 0) return run > cur;
        String stored = prefs().getString("last_tag", "");
        return !info.tag.equals(stored);
    }

    private static int tagNumber(String t) {
        try {
            int hash = t.lastIndexOf('#');
            if (hash >= 0) return Integer.parseInt(t.substring(hash + 1));
            return Integer.parseInt(t.substring(t.lastIndexOf('-') + 1));
        } catch (Throwable e) { return -1; }
    }

    private static String tagVersion(String tag) {
        String t = tag;
        if (t.startsWith("AnMessenger-")) {
            t = t.substring("AnMessenger-".length());
        } else if (t.startsWith("Telegram-")) {
            t = t.substring("Telegram-".length());
        }
        int hash = t.lastIndexOf('#');
        if (hash >= 0) t = t.substring(0, hash);
        int dash = t.lastIndexOf('-');
        if (dash > 0) t = t.substring(0, dash);
        return t;
    }

    private static boolean isUpdateTag(String t) {
        return t != null && (t.startsWith("AnMessenger-") || t.startsWith("Telegram-"));
    }

    public static UpdateInfo fetchUpdate() {
        final String pkg = ApplicationLoader.applicationContext.getPackageName();
        final UpdateInfo[] res = new UpdateInfo[3];
        Thread[] threads = {
                new Thread(() -> res[0] = fetchFromJsDelivr(pkg)),
                new Thread(() -> res[1] = fetchFromApi(pkg)),
                new Thread(() -> res[2] = fetchFromAtom(pkg))
        };
        for (Thread t : threads) { t.setDaemon(true); t.start(); }
        long deadline = System.currentTimeMillis() + 4500;
        for (Thread t : threads) {
            long left = deadline - System.currentTimeMillis();
            if (left <= 0) break;
            try { t.join(left); } catch (Throwable ignore) {}
        }
        UpdateInfo best = null;
        for (UpdateInfo r : res) {
            if (r != null && (best == null || tagNumber(r.tag) > tagNumber(best.tag))) best = r;
        }
        return best;
    }

    private static String readAll(InputStream in) throws java.io.IOException {
        BufferedReader br = new BufferedReader(new InputStreamReader(in));
        StringBuilder sb = new StringBuilder();
        String line;
        while ((line = br.readLine()) != null) sb.append(line);
        br.close();
        return sb.toString();
    }

    private static String stripHtml(String s) {
        if (s == null) return "";
        s = s.replaceAll("(?i)<br\\s*/?>", "\n").replaceAll("(?i)</p>", "\n");
        s = s.replaceAll("<[^>]+>", "");
        s = s.replace("&lt;", "<").replace("&gt;", ">").replace("&amp;", "&").replace("&quot;", "\"").replace("&#39;", "'").replace("&nbsp;", " ");
        return s.trim();
    }

    private static String assetNameForPackage(String pkg, String tag) {
        String ver = tagVersion(tag);
        int build = tagNumber(tag);
        String buildSuffix = build > 0 ? "-build" + build : "";
        if (pkg.endsWith(".web")) return "AnMessenger-" + ver + buildSuffix + "-arm64-web.apk";
        if (pkg.endsWith(".debug")) return "AnMsgDebug-" + ver + buildSuffix + "-arm64-DEBUG-unsigned.apk";
        return "AnMessenger-" + ver + buildSuffix + "-arm64.apk";
    }

    private static final String XGET_PREFIX = "https://xget.xi-xu.me/gh/";
    private static final String[] ATOM_MIRROR_PREFIXES = {
            "https://ghproxy.monkeyray.net/",
            "https://github.boki.moe/",
            "https://gh-proxy.com/",
            "https://edgeone.gh-proxy.org/",
            "https://ghfast.top/",
            "https://ghproxy.net/",
            "https://ghfile.geekertao.top/",
            "https://ghp.keleyaa.com/",
            "https://wget.la/",
            "https://gh.monlor.com/",
            "https://gh.chjina.com/",
            XGET_PREFIX
    };

    private static String mirrorUrl(String mirror, String githubUrl) {
        if (githubUrl == null) return mirror;
        if (XGET_PREFIX.equals(mirror)) {
            if (githubUrl.startsWith("https://github.com/")) {
                return mirror + githubUrl.substring("https://github.com/".length());
            }
            return mirror + githubUrl;
        }
        return mirror + githubUrl;
    }

    private static UpdateInfo fetchFromAtom(String pkg) {
        String[] prefixes = ATOM_MIRROR_PREFIXES;
        String path = "https://github.com/PersueMyFuture/AnMessenger/releases.atom";
        SharedPreferences p = prefs();
        long now = System.currentTimeMillis();
        java.util.HashSet<Integer> skipped = new java.util.HashSet<>();
        if (now - p.getLong("atom_skip_time", 0L) < 120000L) {
            String saved = p.getString("atom_skip_mirrors", "");
            if (!TextUtils.isEmpty(saved)) {
                for (String part : saved.split(",")) {
                    try { int idx = Integer.parseInt(part.trim()); if (idx >= 0 && idx < prefixes.length) skipped.add(idx); } catch (Throwable ignore) {}
                }
            }
        }
        if (skipped.size() >= prefixes.length) skipped.clear();
        java.util.ArrayList<Integer> failed = new java.util.ArrayList<>();
        for (int i = 0; i < prefixes.length; i++) {
            if (skipped.contains(i)) continue;
            String prefix = prefixes[i];
            try {
                HttpURLConnection conn = (HttpURLConnection) new URL(mirrorUrl(prefix, path)).openConnection();
                conn.setConnectTimeout(3500);
                conn.setReadTimeout(3500);
                conn.setInstanceFollowRedirects(true);
                conn.setRequestProperty("User-Agent", "TelegramAndroid");
                if (conn.getResponseCode() != 200) { conn.disconnect(); failed.add(i); continue; }
                String xml = readAll(conn.getInputStream());
                conn.disconnect();
                if (xml == null || !xml.contains("<feed") || !xml.contains("<entry")) { failed.add(i); continue; }
                Matcher em = Pattern.compile("<entry>([\\s\\S]*?)</entry>").matcher(xml);
                UpdateInfo best = null;
                while (em.find()) {
                    String entry = em.group(1);
                    Matcher lm = Pattern.compile("<link[^>]*href=\"([^\"]*/releases/tag/[^\"]+)\"").matcher(entry);
                    if (!lm.find()) continue;
                    String href = lm.group(1).replace("&amp;", "&");
                    String t = android.net.Uri.decode(href.substring(href.indexOf("/releases/tag/") + "/releases/tag/".length()));
                    if (!isUpdateTag(t)) continue;
                    if (best != null && tagNumber(t) <= tagNumber(best.tag)) continue;
                    UpdateInfo info = new UpdateInfo();
                    info.tag = t;
                    info.assetName = assetNameForPackage(pkg, t);
                    String entryContent = "";
                    Matcher cm = Pattern.compile("<content[^>]*>([\\s\\S]*?)</content>").matcher(entry);
                    if (cm.find()) entryContent = cm.group(1);
                    if (!entryContent.contains(info.assetName)) continue;
                    info.assetUrl = "https://github.com/PersueMyFuture/AnMessenger/releases/download/" + android.net.Uri.encode(t) + "/" + info.assetName;
                    if (!entryContent.isEmpty()) info.body = stripHtml(entryContent);
                    best = info;
                }
                if (best != null) {
                    saveAtomSkipped(p, now, failed);
                    return best;
                }
                failed.add(i);
            } catch (Throwable e) {
                FileLog.e(e);
                failed.add(i);
            }
        }
        saveAtomSkipped(p, now, failed);
        return null;
    }

    private static void saveAtomSkipped(SharedPreferences p, long now, java.util.ArrayList<Integer> failed) {
        if (failed.isEmpty()) return;
        java.util.HashSet<Integer> all = new java.util.HashSet<>(failed);
        if (now - p.getLong("atom_skip_time", 0L) < 120000L) {
            String saved = p.getString("atom_skip_mirrors", "");
            if (!TextUtils.isEmpty(saved)) {
                for (String part : saved.split(",")) {
                    try { all.add(Integer.parseInt(part.trim())); } catch (Throwable ignore) {}
                }
            }
        }
        StringBuilder sb = new StringBuilder();
        for (Integer idx : all) {
            if (idx < 0 || idx > 10) continue;
            if (sb.length() > 0) sb.append(',');
            sb.append(idx);
        }
        p.edit().putLong("atom_skip_time", now).putString("atom_skip_mirrors", sb.toString()).apply();
    }

    private static UpdateInfo fetchFromJsDelivr(String pkg) {
        try {
            HttpURLConnection conn = (HttpURLConnection) new URL("https://cdn.jsdelivr.net/gh/PersueMyFuture/AnMessenger@release-info/release.json").openConnection();
            conn.setConnectTimeout(3500);
            conn.setReadTimeout(3500);
            conn.setInstanceFollowRedirects(true);
            conn.setRequestProperty("User-Agent", "TelegramAndroid");
            if (conn.getResponseCode() != 200) { conn.disconnect(); return null; }
            String body = readAll(conn.getInputStream());
            conn.disconnect();
            JSONObject obj = new JSONObject(body);
            String t = obj.optString("tag");
            String key = pkg.endsWith(".web") ? "web" : pkg.endsWith(".debug") ? "debug" : "release";
            JSONObject assets = obj.optJSONObject("assets");
            if (t.isEmpty() || assets == null) return null;
            String url = assets.optString(key);
            if (url.isEmpty()) return null;
            UpdateInfo info = new UpdateInfo();
            info.tag = t;
            info.assetUrl = url;
            info.assetName = url.substring(url.lastIndexOf('/') + 1);
            info.body = obj.optString("body");
            return info;
        } catch (Throwable e) {
            FileLog.e(e);
            return null;
        }
    }

    private static UpdateInfo fetchFromApi(String pkg) {
        try {
            URL url = new URL("https://api.github.com/repos/PersueMyFuture/AnMessenger/releases?per_page=100");
            HttpURLConnection conn = (HttpURLConnection) url.openConnection();
            conn.setConnectTimeout(4000);
            conn.setReadTimeout(5000);
            conn.setRequestProperty("Accept", "application/vnd.github+json");
            conn.setRequestProperty("User-Agent", "TelegramAndroid");
            if (conn.getResponseCode() != 200) { conn.disconnect(); return null; }
            String body = readAll(conn.getInputStream());
            conn.disconnect();
            JSONArray arr = new JSONArray(body);
            UpdateInfo best = null;
            for (int i = 0; i < arr.length(); i++) {
                JSONObject rel = arr.getJSONObject(i);
                if (rel.optBoolean("draft") || rel.optBoolean("prerelease")) continue;
                String t = rel.optString("tag_name");
                if (!isUpdateTag(t)) continue;
                if (best != null && tagNumber(t) <= tagNumber(best.tag)) continue;
                JSONArray assets = rel.optJSONArray("assets");
                if (assets == null || assets.length() == 0) continue;
                for (int j = 0; j < assets.length(); j++) {
                    JSONObject a = assets.getJSONObject(j);
                    String name = a.optString("name");
                    if (!name.endsWith(".apk")) continue;
                    String lower = name.toLowerCase();
                    boolean ok;
                    if (pkg.endsWith(".web")) {
                        ok = lower.contains("-web.apk");
                    } else if (pkg.endsWith(".debug")) {
                        ok = lower.contains("debug-unsigned.apk");
                    } else {
                        ok = !lower.contains("-web.apk") && !lower.contains("debug-unsigned.apk") && lower.endsWith("-arm64.apk");
                    }
                    if (ok) {
                        UpdateInfo info = new UpdateInfo();
                        info.tag = t;
                        info.assetName = name;
                        info.assetUrl = a.optString("browser_download_url");
                        info.body = stripHtml(rel.optString("body"));
                        best = info;
                        break;
                    }
                }
            }
            return best;
        } catch (Throwable e) {
            FileLog.e(e);
        }
        return null;
    }

    public interface UpdateCallback {
        void onUpdate(UpdateInfo info);
    }

    public static void showUpdateDialog(BaseFragment fragment, UpdateInfo info) {
        if (fragment == null) return;
        showUpdateDialog(fragment.getParentActivity(), info);
    }

    private static String getCurrentVersionName(Context context) {
        try {
            PackageInfo pInfo = context.getPackageManager().getPackageInfo(context.getPackageName(), 0);
            if (pInfo != null && !TextUtils.isEmpty(pInfo.versionName)) {
                return pInfo.versionName;
            }
        } catch (Throwable ignore) {}
        return BuildVars.BUILD_VERSION_STRING + " (#" + BuildVars.BUILD_NUMBER + ")";
    }

    public static void showUpdateDialog(Context context, UpdateInfo info) {
        if (context == null || info == null) return;
        String curVer = getCurrentVersionName(context);
        String body = TextUtils.isEmpty(info.body) ? "暂无说明" : info.body;

        LinearLayout content = new LinearLayout(context);
        content.setOrientation(LinearLayout.VERTICAL);
        int pad = AndroidUtilities.dp(24);
        content.setPadding(pad, AndroidUtilities.dp(8), pad, 0);

        TextView header = new TextView(context);
        header.setText("当前版本：" + curVer + "\n新版本：" + info.tag + "\n\n新版特性：");
        header.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
        header.setTextColor(Theme.getColor(Theme.key_dialogTextBlack));
        header.setLineSpacing(0, 1.15f);
        content.addView(header);

        TextView bodyView = new TextView(context);
        bodyView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
        bodyView.setTextColor(Theme.getColor(Theme.key_dialogTextBlack));
        bodyView.setLinkTextColor(Theme.getColor(Theme.key_dialogTextLink));
        bodyView.setLineSpacing(0, 1.15f);
        bodyView.setMovementMethod(LinkMovementMethod.getInstance());
        try {
            Markwon markwon = Markwon.builder(context)
                    .usePlugin(StrikethroughPlugin.create())
                    .usePlugin(TablePlugin.create(context))
                    .build();
            markwon.setMarkdown(bodyView, body);
        } catch (Throwable e) {
            FileLog.e(e);
            bodyView.setText(body);
        }
        content.addView(bodyView, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        ScrollView scrollView = new ScrollView(context);
        scrollView.addView(content, new ScrollView.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        new AlertDialog.Builder(context)
                .setTitle("发现新版本")
                .setView(scrollView)
                .setPositiveButton("更新", (di, wi) -> startDownload(context, info.assetUrl))
                .setNegativeButton("取消", null)
                .show();
    }

    public static void startDownload(final Context context, final String githubUrl) {
        if (context == null) return;
        new Thread(() -> {
            final String[] mirrors = {
                    "",
                    "https://gh-proxy.com/",
                    "https://edgeone.gh-proxy.org/",
                    "https://ghfast.top/",
                    "https://ghproxy.net/",
                    "https://ghproxy.monkeyray.net/",
                    "https://github.boki.moe/",
                    "https://ghfile.geekertao.top/",
                    "https://ghp.keleyaa.com/",
                    "https://wget.la/",
                    "https://gh.monlor.com/",
                    "https://gh.chjina.com/",
                    XGET_PREFIX
            };
            synchronized (GithubUpdateHelper.class) {
                final SharedPreferences p = prefs();
                final long now = System.currentTimeMillis();
                final long last = p.getLong("download_skip_time", 0L);
                final java.util.HashSet<Integer> skipped = new java.util.HashSet<>();
                if (now - last < 120000L) {
                    String saved = p.getString("download_skip_mirrors", "");
                    if (!TextUtils.isEmpty(saved)) {
                        for (String part : saved.split(",")) {
                            try {
                                int idx = Integer.parseInt(part.trim());
                                if (idx >= 0 && idx < mirrors.length) skipped.add(idx);
                            } catch (Throwable ignore) {}
                        }
                    }
                }
                java.util.ArrayList<Integer> candidates = new java.util.ArrayList<>();
                for (int i = 0; i < mirrors.length; i++) {
                    if (!skipped.contains(i)) candidates.add(i);
                }
                if (candidates.isEmpty()) {
                    skipped.clear();
                    for (int i = 0; i < mirrors.length; i++) candidates.add(i);
                }
                final long[] speeds = new long[mirrors.length];
                java.util.Arrays.fill(speeds, -1L);
                Thread[] threads = new Thread[candidates.size()];
                for (int ti = 0; ti < candidates.size(); ti++) {
                    final int idx = candidates.get(ti);
                    threads[ti] = new Thread(() -> speeds[idx] = probeSpeed(mirrorUrl(mirrors[idx], githubUrl)));
                    threads[ti].setDaemon(true);
                    threads[ti].start();
                }
                long deadline = System.currentTimeMillis() + 3500;
                for (Thread t : threads) {
                    long left = deadline - System.currentTimeMillis();
                    if (left <= 0) break;
                    try { t.join(left); } catch (Throwable ignore) {}
                }
                int best = -1;
                for (Integer idx : candidates) {
                    if (speeds[idx] > 0 && (best == -1 || speeds[idx] > speeds[best])) best = idx;
                }
                if (best == -1) best = candidates.get(0);
                for (Integer idx : candidates) {
                    if (speeds[idx] <= 0) skipped.add(idx);
                }
                if (skipped.size() >= mirrors.length) {
                    skipped.clear();
                }
                StringBuilder sb = new StringBuilder();
                for (Integer idx : skipped) {
                    if (sb.length() > 0) sb.append(',');
                    sb.append(idx);
                }
                p.edit()
                        .putLong("download_skip_time", now)
                        .putString("download_skip_mirrors", sb.toString())
                        .apply();
                final String chosen = mirrorUrl(mirrors[best], githubUrl);
                AndroidUtilities.runOnUIThread(() -> Browser.openUrl(context, chosen));
            }
        }).start();
    }

    private static long probeSpeed(String urlStr) {
        HttpURLConnection conn = null;
        try {
            URL u = new URL(urlStr);
            conn = (HttpURLConnection) u.openConnection();
            conn.setConnectTimeout(3000);
            conn.setReadTimeout(3000);
            conn.setInstanceFollowRedirects(true);
            conn.setRequestProperty("User-Agent", "TelegramAndroid");
            conn.setRequestProperty("Range", "bytes=0-524287");
            conn.connect();
            int code = conn.getResponseCode();
            if (code != 200 && code != 206) return -1;
            String contentType = conn.getContentType();
            if (contentType != null && contentType.toLowerCase(java.util.Locale.ROOT).contains("text/html")) return -1;
            long contentLength = -1L;
            try {
                String cl = conn.getHeaderField("Content-Length");
                if (cl != null) contentLength = Long.parseLong(cl.trim());
            } catch (Throwable ignore) {}
            if (code == 206) {
                String cr = conn.getHeaderField("Content-Range");
                long totalSize = -1L;
                if (cr != null) {
                    int slash = cr.lastIndexOf('/');
                    if (slash >= 0) {
                        try { totalSize = Long.parseLong(cr.substring(slash + 1).trim()); } catch (Throwable ignore) {}
                    }
                }
                if (totalSize > 0 && totalSize < 1048576L) return -1;
            } else if (contentLength > 0 && contentLength < 1048576L) {
                return -1;
            }
            long start = System.nanoTime();
            InputStream in = conn.getInputStream();
            byte[] buf = new byte[8192];
            long total = 0;
            long deadline = System.currentTimeMillis() + 2500;
            boolean first = true;
            while (total < 524288 && System.currentTimeMillis() < deadline) {
                int n = in.read(buf);
                if (n <= 0) break;
                if (first) {
                    first = false;
                    String head = new String(buf, 0, Math.min(n, 256), java.nio.charset.StandardCharsets.UTF_8).trim().toLowerCase(java.util.Locale.ROOT);
                    if (head.startsWith("<!doctype html") || head.startsWith("<html") || head.contains("just a moment") || head.contains("attention required")) {
                        in.close();
                        return -1;
                    }
                }
                total += n;
            }
            in.close();
            long ms = (System.nanoTime() - start) / 1_000_000L;
            if (total <= 0) return -1;
            return total * 1000L / Math.max(1, ms);
        } catch (Throwable e) {
            return -1;
        } finally {
            if (conn != null) conn.disconnect();
        }
    }

    public static void savePending(UpdateInfo info) {
        if (info == null || info.tag == null) return;
        prefs().edit()
                .putString("pending_tag", info.tag)
                .putString("pending_asset_name", info.assetName == null ? "" : info.assetName)
                .putString("pending_asset_url", info.assetUrl == null ? "" : info.assetUrl)
                .putString("pending_body", info.body == null ? "" : info.body)
                .apply();
    }

    public static void clearPending() {
        prefs().edit().remove("pending_tag").remove("pending_asset_name")
                .remove("pending_asset_url").remove("pending_body").apply();
    }

    public static UpdateInfo getPending() {
        SharedPreferences p = prefs();
        String tag = p.getString("pending_tag", "");
        if (TextUtils.isEmpty(tag)) return null;
        UpdateInfo info = new UpdateInfo();
        info.tag = tag;
        info.assetName = p.getString("pending_asset_name", "");
        info.assetUrl = p.getString("pending_asset_url", "");
        info.body = p.getString("pending_body", "");
        if (!isNewer(info)) {
            clearPending();
            return null;
        }
        return info;
    }

    public static void checkDaily(BaseFragment fragment, UpdateCallback onNewVersion) {
        SharedPreferences p = prefs();
        long now = System.currentTimeMillis();
        long last = p.getLong("last_check", 0);
        if (now - last < 24L * 60 * 60 * 1000) return;
        p.edit().putLong("last_check", now).apply();
        new Thread(() -> {
            UpdateInfo info = fetchUpdate();
            if (info == null) return;
            boolean newer = isNewer(info);
            AndroidUtilities.runOnUIThread(() -> {
                if (newer) {
                    savePending(info);
                    if (onNewVersion != null) onNewVersion.onUpdate(info);
                } else {
                    clearPending();
                }
            });
        }).start();
    }
}
