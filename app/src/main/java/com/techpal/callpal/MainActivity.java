package com.techpal.callpal;

import android.app.Activity;
import android.app.role.RoleManager;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.content.res.Configuration;
import android.graphics.Color;
import android.graphics.Insets;
import android.os.Bundle;
import android.provider.Settings;
import android.view.View;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.webkit.JavascriptInterface;
import android.webkit.WebResourceRequest;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;

import com.techpal.callpal.core.Entry;
import com.techpal.callpal.core.Numbers;
import com.techpal.callpal.core.Screen;
import com.techpal.callpal.core.Waves;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Shows the interface (assets/index.html) and answers its requests.
 * Calls and rules never leave the phone; CallPal has no internet access.
 */
public final class MainActivity extends Activity {
    private static final int ROLE = 7;

    private final ExecutorService work = Executors.newSingleThreadExecutor();
    private WebView web;
    private Store store;
    private View root;
    private boolean closed;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        store = Store.get(this);
        web = new WebView(this);
        web.setBackgroundColor(Color.TRANSPARENT);
        web.setOverScrollMode(View.OVER_SCROLL_NEVER);
        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setAllowFileAccess(false);
        s.setAllowContentAccess(false);
        s.setTextZoom(Math.round(100 * Math.min(1.3f, getResources().getConfiguration().fontScale)));
        web.addJavascriptInterface(new Bridge(), "Native");
        web.setWebViewClient(new WebViewClient() {
            @Override
            public boolean shouldOverrideUrlLoading(WebView v, WebResourceRequest r) { return true; }

            @Override
            public void onPageFinished(WebView v, String url) { root.requestApplyInsets(); }
        });
        getWindow().setDecorFitsSystemWindows(false);

        root = web;
        root.setOnApplyWindowInsetsListener((v, in) -> {
            Insets bars = in.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout()
                    | WindowInsets.Type.ime());
            float d = getResources().getDisplayMetrics().density;
            js("__insets(" + Math.round(bars.top / d) + "," + Math.round(bars.bottom / d) + ")");
            return WindowInsets.CONSUMED;
        });
        setContentView(web);
        web.loadUrl("file:///android_asset/index.html");
        store.onChange(() -> event("calls", new JSONObject()));
    }

    @Override
    protected void onResume() {
        super.onResume();
        event("resume", new JSONObject());
    }

    @Override
    protected void onDestroy() {
        store.onChange(null);
        work.shutdown();
        closed = true;
        web.destroy();
        super.onDestroy();
    }

    @Override
    @SuppressWarnings("deprecation") // the manifest opts out of predictive back, so this is still called
    public void onBackPressed() {
        web.evaluateJavascript("__back()", handled -> { if (!"true".equals(handled)) finish(); });
    }

    @Override
    protected void onActivityResult(int request, int result, Intent data) {
        super.onActivityResult(request, result, data);
        if (request == ROLE) {
            JSONObject o = new JSONObject();
            try { o.put("ok", held()); } catch (JSONException ignored) { }
            event("role", o);
        }
    }

    private void js(String code) {
        runOnUiThread(() -> { if (!closed) web.evaluateJavascript(code, null); });
    }

    private void event(String name, JSONObject data) {
        js("__event(" + JSONObject.quote(name) + "," + data + ")");
    }

    private final class Bridge {
        /** Every request from the interface arrives here and is answered with __reply. */
        @JavascriptInterface
        public void call(int id, String method, String args) {
            if (work.isShutdown()) return;
            work.execute(() -> {
                String out;
                try {
                    out = "{\"ok\":" + run(method, new JSONObject(args)) + "}";
                } catch (Exception e) {
                    out = "{\"error\":" + JSONObject.quote(String.valueOf(e.getMessage())) + "}";
                }
                js("__reply(" + id + "," + out + ")");
            });
        }
    }

    private Object run(String method, JSONObject a) throws Exception {
        switch (method) {
            case "status": return new JSONObject().put("role", held()).put("canAsk", available());
            case "rules": return store.rulesJson();
            case "setRules": store.setRules(a.getJSONObject("rules")); return store.rulesJson();
            case "add": return JSONObject.quote(store.add(a.getString("list"), a.getString("text")));
            case "remove": store.remove(a.getString("list"), a.getString("p")); return true;
            case "log": return log();
            case "waves": return waves();
            case "clearLog": store.clearLog(); return true;
            case "forget": store.forget(a.getString("n")); return true;
            case "role": askRole(); return true;
            case "defaults": open(new Intent(Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS)); return true;
            case "bars": bars(a.getBoolean("darkIcons")); return true;
            default: throw new IllegalArgumentException("Unknown request");
        }
    }

    private JSONArray log() throws JSONException {
        List<Entry> l;
        synchronized (store) { l = new ArrayList<>(store.log()); }
        JSONArray out = new JSONArray();
        for (Entry e : l)
            out.put(new JSONObject().put("at", e.at).put("n", e.number).put("show", Numbers.show(e.number))
                    .put("prefix", Numbers.prefix(e.number) == null ? "" : Numbers.prefix(e.number))
                    .put("a", e.action.name()).put("r", e.reason));
        return out;
    }

    private JSONArray waves() throws JSONException {
        List<Waves.Wave> w;
        synchronized (store) { w = Waves.find(new ArrayList<>(store.log()), store.rules(), System.currentTimeMillis() - 7 * Screen.DAY); }
        JSONArray out = new JSONArray();
        for (Waves.Wave x : w)
            out.put(new JSONObject().put("prefix", x.prefix).put("show", Numbers.show(x.prefix + "*"))
                    .put("numbers", x.numbers.size()).put("calls", x.calls).put("caught", x.caught).put("last", x.last));
        return out;
    }

    private boolean available() {
        RoleManager rm = getSystemService(RoleManager.class);
        return rm != null && rm.isRoleAvailable(RoleManager.ROLE_CALL_SCREENING);
    }

    private boolean held() {
        RoleManager rm = getSystemService(RoleManager.class);
        return rm != null && rm.isRoleHeld(RoleManager.ROLE_CALL_SCREENING);
    }

    /** Android asks the person whether CallPal may be their caller ID and spam app. */
    private void askRole() {
        runOnUiThread(() -> {
            RoleManager rm = getSystemService(RoleManager.class);
            if (rm == null || !rm.isRoleAvailable(RoleManager.ROLE_CALL_SCREENING)) {
                onActivityResult(ROLE, RESULT_CANCELED, null);
                return;
            }
            try {
                startActivityForResult(rm.createRequestRoleIntent(RoleManager.ROLE_CALL_SCREENING), ROLE);
            } catch (ActivityNotFoundException e) {
                open(new Intent(Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS));
            }
        });
    }

    private void open(Intent i) {
        runOnUiThread(() -> {
            try { startActivity(i); } catch (ActivityNotFoundException ignored) { }
        });
    }

    private void bars(boolean darkIcons) {
        runOnUiThread(() -> {
            WindowInsetsController c = getWindow().getInsetsController();
            if (c == null) return;
            boolean night = (getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK)
                    == Configuration.UI_MODE_NIGHT_YES;
            int top = WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS;
            int bottom = WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS;
            c.setSystemBarsAppearance((darkIcons ? top : 0) | (night ? 0 : bottom), top | bottom);
        });
    }
}
