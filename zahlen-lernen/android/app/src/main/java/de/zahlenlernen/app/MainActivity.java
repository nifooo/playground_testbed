package de.zahlenlernen.app;

import android.annotation.SuppressLint;
import android.app.Activity;
import android.os.Bundle;
import android.speech.tts.TextToSpeech;
import android.speech.tts.UtteranceProgressListener;
import android.speech.tts.Voice;
import android.view.WindowManager;
import android.webkit.JavascriptInterface;
import android.webkit.WebResourceRequest;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Zeigt das Zahlen-Lernspiel (assets/index.html) in einer WebView und
 * stellt ihm die Android-Sprachausgabe als window.AndroidTTS bereit.
 */
public class MainActivity extends Activity implements TextToSpeech.OnInitListener {

    private WebView web;
    private TextToSpeech tts;
    private volatile boolean ready = false;
    private volatile boolean failed = false;
    private String pendingText, pendingLang, pendingId;
    private float pendingPitch = 1f, pendingRate = 1f;
    private final Map<String, Voice> bestVoice = new HashMap<>();

    @SuppressLint("SetJavaScriptEnabled")
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);

        web = new WebView(this);
        web.setBackgroundColor(0xFFFFD447);
        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setMediaPlaybackRequiresUserGesture(false);
        s.setTextZoom(100);
        web.setWebViewClient(new WebViewClient() {
            @Override
            public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest req) {
                return true; // Das Spiel verlässt die eigene Seite nie.
            }
        });
        web.addJavascriptInterface(new Bridge(), "AndroidTTS");
        setContentView(web);

        tts = new TextToSpeech(this, this);
        web.loadUrl("file:///android_asset/index.html");
    }

    @Override
    public void onInit(int status) {
        if (status != TextToSpeech.SUCCESS) {
            failed = true;
            runJs("window.__ttsFail&&window.__ttsFail()");
            String id;
            synchronized (this) { id = pendingId; pendingId = null; }
            if (id != null) done(id);
            return;
        }
        tts.setOnUtteranceProgressListener(new UtteranceProgressListener() {
            @Override public void onStart(String id) { }
            @Override public void onDone(String id) { done(id); }
            @Override public void onError(String id) { done(id); }
            @Override public void onStop(String id, boolean interrupted) { done(id); }
        });
        ready = true;
        String text, lang, id;
        float pitch, rate;
        synchronized (this) {
            text = pendingText; lang = pendingLang; id = pendingId;
            pitch = pendingPitch; rate = pendingRate;
            pendingText = pendingLang = pendingId = null;
        }
        if (text != null && !speakNow(text, lang, id, pitch, rate)) {
            runJs("window.__ttsFail&&window.__ttsFail()");
            done(id);
        }
    }

    private boolean speakNow(String text, String lang, String id, float pitch, float rate) {
        boolean en = "en".equals(lang);
        Voice v = findVoice(en ? "en" : "de", en ? new String[]{"AU", "GB", "US"} : new String[]{"DE", "AT", "CH"});
        boolean set = false;
        if (v != null) {
            try { set = tts.setVoice(v) == TextToSpeech.SUCCESS; } catch (Exception ignored) { }
        }
        if (!set) {
            int r = tts.setLanguage(en ? Locale.US : Locale.GERMANY);
            if (r == TextToSpeech.LANG_MISSING_DATA || r == TextToSpeech.LANG_NOT_SUPPORTED) return false;
        }
        tts.setPitch(pitch);
        tts.setSpeechRate(rate);
        return tts.speak(text, TextToSpeech.QUEUE_FLUSH, null, id) == TextToSpeech.SUCCESS;
    }

    /** Beste installierte Stimme: Wunschland zuerst, dann Qualität, offline vor online. */
    private Voice findVoice(String language, String[] countries) {
        if (bestVoice.containsKey(language)) return bestVoice.get(language);
        Voice best = null;
        int bestScore = Integer.MIN_VALUE;
        Set<Voice> all = null;
        try { all = tts.getVoices(); } catch (Exception ignored) { }
        if (all != null) {
            for (Voice v : all) {
                Locale l = v.getLocale();
                if (l == null || !language.equals(l.getLanguage())) continue;
                Set<String> f = v.getFeatures();
                if (f != null && f.contains(TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED)) continue;
                int score = v.getQuality();
                if (v.isNetworkConnectionRequired()) score -= 150;
                for (int i = 0; i < countries.length; i++) {
                    if (countries[i].equalsIgnoreCase(l.getCountry())) { score += 1000 - i * 100; break; }
                }
                if (score > bestScore) { bestScore = score; best = v; }
            }
        }
        bestVoice.put(language, best);
        return best;
    }

    private void done(String id) {
        if (id == null) return;
        String safe = id.replaceAll("[^A-Za-z0-9]", "");
        runJs("window.__ttsDone&&window.__ttsDone('" + safe + "')");
    }

    private void runJs(String js) {
        runOnUiThread(() -> { if (web != null) web.evaluateJavascript(js, null); });
    }

    private class Bridge {
        @JavascriptInterface
        public boolean speak(String text, String lang, String id, double pitch, double rate) {
            if (failed) return false;
            float p = (float) Math.max(0.5, Math.min(2.0, pitch));
            float r = (float) Math.max(0.5, Math.min(2.0, rate));
            if (!ready) {
                synchronized (MainActivity.this) {
                    pendingText = text; pendingLang = lang; pendingId = id;
                    pendingPitch = p; pendingRate = r;
                }
                return true;
            }
            return speakNow(text, lang, id, p, r);
        }
    }

    @Override
    @SuppressWarnings("deprecation")
    public void onBackPressed() {
        web.evaluateJavascript("window.appBack?window.appBack():false", v -> {
            if (!"true".equals(v)) finish();
        });
    }

    @Override
    protected void onPause() {
        super.onPause();
        if (tts != null) tts.stop();
    }

    @Override
    protected void onDestroy() {
        if (tts != null) { tts.stop(); tts.shutdown(); }
        if (web != null) { web.destroy(); web = null; }
        super.onDestroy();
    }
}
