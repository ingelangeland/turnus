package no.turnus.app;

import android.app.Activity;
import android.app.PendingIntent;
import android.content.Intent;
import android.content.pm.PackageInstaller;
import android.net.Uri;
import android.os.Bundle;
import android.provider.Settings;
import android.webkit.JavascriptInterface;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.FrameLayout;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;

public class MainActivity extends Activity {
    /** GitHub-repoet som nye versjoner hentes fra (Releases med en .apk vedlagt). */
    static final String REPO = "ingelangeland/turnus";

    private WebView web;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        web = new WebView(this);
        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setAllowFileAccess(true);
        web.setWebViewClient(new WebViewClient());
        web.setBackgroundColor(getResources().getColor(R.color.bg, getTheme()));
        web.addJavascriptInterface(new Bridge(), "Android");

        FrameLayout root = new FrameLayout(this);
        root.setFitsSystemWindows(true);
        root.addView(web);
        setContentView(root);

        if (state != null) web.restoreState(state);
        else web.loadUrl("file:///android_asset/index.html");
    }

    @Override
    protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        web.saveState(out);
    }

    @Override
    public void onBackPressed() {
        web.evaluateJavascript("(window.handleBack && window.handleBack()) ? '1' : '0'", v -> {
            if (!"\"1\"".equals(v)) finish();
        });
    }

    // ---------- oppdatering via GitHub Releases ----------

    private void js(String code) {
        runOnUiThread(() -> web.evaluateJavascript(code, null));
    }

    private void state(String st, Object value) {
        String v = value instanceof String ? JSONObject.quote((String) value) : String.valueOf(value);
        js("window.onUpdateState && window.onUpdateState(" + JSONObject.quote(st) + "," + v + ")");
    }

    private void result(JSONObject o) {
        js("window.onUpdate && window.onUpdate(" + o + ")");
    }

    private void error(String msg) {
        try { result(new JSONObject().put("error", msg)); } catch (Exception ignored) { }
    }

    String currentVersion() {
        try { return getPackageManager().getPackageInfo(getPackageName(), 0).versionName; }
        catch (Exception e) { return "0"; }
    }

    static int compareVersions(String a, String b) {
        String[] x = a.replaceAll("^[vV]", "").split("\\.");
        String[] y = b.replaceAll("^[vV]", "").split("\\.");
        for (int i = 0; i < Math.max(x.length, y.length); i++) {
            int xi = i < x.length ? num(x[i]) : 0;
            int yi = i < y.length ? num(y[i]) : 0;
            if (xi != yi) return Integer.compare(xi, yi);
        }
        return 0;
    }

    static int num(String s) {
        try { return Integer.parseInt(s.replaceAll("\\D", "")); } catch (Exception e) { return 0; }
    }

    static HttpURLConnection open(String url) throws Exception {
        HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
        c.setConnectTimeout(10000);
        c.setReadTimeout(30000);
        c.setInstanceFollowRedirects(true);
        return c;
    }

    static String read(InputStream in) throws Exception {
        ByteArrayOutputStream b = new ByteArrayOutputStream();
        byte[] buf = new byte[8192];
        int n;
        while ((n = in.read(buf)) > 0) b.write(buf, 0, n);
        in.close();
        return b.toString("UTF-8");
    }

    class Bridge {
        @JavascriptInterface
        public String version() { return currentVersion(); }

        /** Lagrer rotasjonen slik at CarLink kan lese den (se RotationProvider). */
        @JavascriptInterface
        public void saveRotation(int on, int off, String start) {
            RotationStore.save(MainActivity.this, on, off, start);
        }

        @JavascriptInterface
        public void checkUpdate() {
            new Thread(() -> {
                try {
                    HttpURLConnection c = open("https://api.github.com/repos/" + REPO + "/releases/latest");
                    c.setRequestProperty("Accept", "application/vnd.github+json");
                    int code = c.getResponseCode();
                    if (code != 200) {
                        error(code == 404 ? "Fant ingen utgivelser på GitHub ennå." : "GitHub svarte med feil " + code + ".");
                        return;
                    }
                    JSONObject r = new JSONObject(read(c.getInputStream()));
                    String tag = r.optString("tag_name", "0");
                    String url = null;
                    JSONArray assets = r.optJSONArray("assets");
                    if (assets != null) {
                        for (int i = 0; i < assets.length(); i++) {
                            JSONObject a = assets.getJSONObject(i);
                            if (a.optString("name").toLowerCase().endsWith(".apk")
                                    && a.optString("browser_download_url").startsWith("https://github.com/" + REPO + "/")) {
                                url = a.optString("browser_download_url");
                                break;
                            }
                        }
                    }
                    JSONObject out = new JSONObject();
                    out.put("current", currentVersion());
                    out.put("latest", tag.replaceAll("^[vV]", ""));
                    out.put("notes", r.optString("body", ""));
                    out.put("url", url == null ? JSONObject.NULL : url);
                    out.put("available", url != null && compareVersions(tag, currentVersion()) > 0);
                    result(out);
                } catch (Exception e) {
                    error("Fikk ikke kontakt med GitHub. Sjekk nettforbindelsen.");
                }
            }).start();
        }

        @JavascriptInterface
        public void install(String url) {
            // Last bare ned fra utgivelsene i vårt eget repo, over https.
            if (url == null || !url.startsWith("https://github.com/" + REPO + "/releases/download/")) {
                state("error", "Ugyldig nedlastingsadresse.");
                return;
            }
            if (!getPackageManager().canRequestPackageInstalls()) {
                runOnUiThread(() -> startActivity(new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                        Uri.parse("package:" + getPackageName()))));
                state("permission", "");
                return;
            }
            new Thread(() -> {
                try {
                    HttpURLConnection c = open(url);
                    long total = c.getContentLengthLong();
                    PackageInstaller pi = getPackageManager().getPackageInstaller();
                    PackageInstaller.SessionParams p =
                            new PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL);
                    p.setAppPackageName(getPackageName());
                    int id = pi.createSession(p);
                    PackageInstaller.Session session = pi.openSession(id);
                    try (InputStream in = c.getInputStream();
                         OutputStream o = session.openWrite("turnus.apk", 0, total > 0 ? total : -1)) {
                        byte[] buf = new byte[65536];
                        long done = 0;
                        int n, last = -1;
                        while ((n = in.read(buf)) > 0) {
                            o.write(buf, 0, n);
                            done += n;
                            if (total > 0) {
                                int pct = (int) (done * 100 / total);
                                if (pct != last) { last = pct; state("progress", pct); }
                            }
                        }
                        session.fsync(o);
                    }
                    Intent i = new Intent(MainActivity.this, InstallReceiver.class);
                    PendingIntent pend = PendingIntent.getBroadcast(MainActivity.this, id, i,
                            PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_MUTABLE);
                    session.commit(pend.getIntentSender());
                    session.close();
                    state("installing", "");
                } catch (Exception e) {
                    state("error", "Nedlastingen feilet. Prøv igjen.");
                }
            }).start();
        }
    }
}
