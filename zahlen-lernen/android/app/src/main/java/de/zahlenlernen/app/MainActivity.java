package de.zahlenlernen.app;

import android.annotation.SuppressLint;
import android.app.Activity;
import android.os.Bundle;
import android.speech.tts.TextToSpeech;
import android.speech.tts.UtteranceProgressListener;
import android.view.WindowManager;
import android.webkit.JavascriptInterface;
import android.webkit.WebResourceRequest;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;

import java.util.Locale;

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
        tts.setSpeechRate(0.85f);
        tts.setPitch(1.1f);
        tts.setOnUtteranceProgressListener(new UtteranceProgressListener() {
            @Override public void onStart(String id) { }
            @Override public void onDone(String id) { done(id); }
            @Override public void onError(String id) { done(id); }
            @Override public void onStop(String id, boolean interrupted) { done(id); }
        });
        ready = true;
        String text, lang, id;
        synchronized (this) {
            text = pendingText; lang = pendingLang; id = pendingId;
            pendingText = pendingLang = pendingId = null;
        }
        if (text != null && !speakNow(text, lang, id)) {
            runJs("window.__ttsFail&&window.__ttsFail()");
            done(id);
        }
    }

    private boolean speakNow(String text, String lang, String id) {
        Locale loc = "en".equals(lang) ? Locale.US : Locale.GERMANY;
        int r = tts.setLanguage(loc);
        if (r == TextToSpeech.LANG_MISSING_DATA || r == TextToSpeech.LANG_NOT_SUPPORTED) return false;
        return tts.speak(text, TextToSpeech.QUEUE_FLUSH, null, id) == TextToSpeech.SUCCESS;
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
        public boolean speak(String text, String lang, String id) {
            if (failed) return false;
            if (!ready) {
                synchronized (MainActivity.this) {
                    pendingText = text; pendingLang = lang; pendingId = id;
                }
                return true;
            }
            return speakNow(text, lang, id);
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
