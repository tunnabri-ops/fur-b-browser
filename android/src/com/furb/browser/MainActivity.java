package com.furb.browser;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.DownloadManager;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.PictureInPictureParams;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.ContentValues;
import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.os.Handler;
import android.os.Looper;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.view.Gravity;
import android.provider.MediaStore;
import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;
import android.util.Base64;
import android.util.Rational;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.webkit.CookieManager;
import android.webkit.DownloadListener;
import android.webkit.URLUtil;
import android.webkit.ValueCallback;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebSettings;
import android.webkit.WebStorage;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.ByteArrayInputStream;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.io.UnsupportedEncodingException;
import java.net.URLEncoder;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.security.KeyStore;
import java.security.SecureRandom;
import javax.crypto.Cipher;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;

/**
 * FUR-B Browser for Android.
 * Clean English UI, smooth tabbed browsing on the system WebView engine.
 * Original identity: deep-green chrome, green-to-cyan accent, rounded
 * pill address bar and a bottom toolbar built for one-thumb use.
 * Features: tabs, private tabs, speed-dial home, bookmarks, history,
 * built-in ad/tracker blocking, downloads, find in page, desktop site.
 */
public class MainActivity extends Activity {

    private static final String HOME_URL = "fur-b://home";
    private static final String SEARCH_URL = "https://www.google.com/search?q=";
    private static final String DEFAULT_SEARXNG = "https://searx.be";
    private static final int FILE_CHOOSER_REQUEST = 1001;
    private static final int VOICE_SEARCH_REQUEST = 1002;
    private static final int WALLPAPER_REQUEST = 1003;
    private static final int NOTIFICATION_REQUEST = 1004;
    private static final int EXTENSION_FILE_REQUEST = 1005;

    private static int INK = 0xFF101828;
    private static int MUTED = 0xFF667085;
    private static int GREEN = 0xFF16A34A;
    private static int CYAN = 0xFF0891B2;
    private static int DARK = 0xFF0C1A14;
    private static int BG = 0xFFF7F8FA;
    private static int LINE = 0xFFEAECF0;
    private static int HOME_TEXT = 0xFFFFFFFF;
    private static int HOME_MUTED = 0xFFB7E4C7;
    private static int TILE_BG = 0xFF12291C;
    private static int TILE_TEXT = 0xFFFFFFFF;
    private static int CHROME_BG = 0xFF050D09;
    private static int HOME_TOP = 0xFF07150D;
    private static int HOME_BOTTOM = 0xFF020604;
    private static final int PRIVATE_BG = 0xFF1B1230;

    private static final Set<String> BLOCKED_HOSTS = new HashSet<String>();
    static {
        String[] hosts = {
            "doubleclick.net", "googlesyndication.com", "googleadservices.com",
            "adservice.google.com", "adsystem.com", "amazon-adsystem.com",
            "facebook.net", "connect.facebook.net", "analytics.google.com",
            "google-analytics.com", "googletagmanager.com", "hotjar.com",
            "scorecardresearch.com", "quantserve.com", "adnxs.com",
            "criteo.com", "taboola.com", "outbrain.com", "popads.net",
            "propellerads.com", "adsterra.com", "exoclick.com",
            "mgid.com", "revcontent.com", "zedo.com", "adform.net",
            "smartadserver.com", "pubmatic.com", "rubiconproject.com",
            "openx.net", "casalemedia.com", "moatads.com", "adsafeprotected.com"
        };
        for (String h : hosts) BLOCKED_HOSTS.add(h);
    }

    private static class Tab {
        WebView webView;
        FrameLayout container;
        ScrollView homeView;
        String title = "Home";
        String url = HOME_URL;
        boolean isPrivate = false;
        boolean isHome = true;
        String group = "";
    }

    private final List<Tab> tabs = new ArrayList<Tab>();
    private int currentIndex = 0;

    private LinearLayout root;
    private FrameLayout content;
    private FrameLayout overlay;
    private EditText addressBar;
    private TextView starButton;
    private TextView reloadButton;
    private TextView tabCountButton;
    private TextView backButton;
    private TextView forwardButton;
    private ProgressBar progressBar;
    private LinearLayout topBar;
    private LinearLayout bottomBar;

    private SharedPreferences prefs;
    private boolean adBlockEnabled = true;
    private boolean desktopMode = false;
    private ValueCallback<Uri[]> filePathCallback;
    private View customFullscreenView;
    private WebChromeClient.CustomViewCallback fullscreenCallback;
    private volatile int blockedCount = 0;
    private volatile int totalBlockedCount = 0;
    private FrameLayout suggestionPanel;
    private LinearLayout suggestionList;
    private final Handler uiHandler = new Handler(Looper.getMainLooper());
    private int suggestionToken = 0;
    private View nightShield;
    private TextView pullIndicator;
    private Bitmap wallpaperBitmap;
    private FrameLayout stageView;
    private LinearLayout splitPane;
    private WebView splitWebView;
    private TextView splitTitle;
    private boolean splitFocused = false;
    private boolean cricketHomeRefreshed = false;

    private int dp(int v) {
        return (int) (v * getResources().getDisplayMetrics().density + 0.5f);
    }

    private GradientDrawable rounded(int color, float radiusDp) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(color);
        d.setCornerRadius(dp((int) radiusDp));
        return d;
    }

    private GradientDrawable roundedStroke(int color, int strokeColor, float radiusDp) {
        GradientDrawable d = rounded(color, radiusDp);
        d.setStroke(Math.max(1, dp(1)), strokeColor);
        return d;
    }

    private TextView text(String s, float sizeSp, int color, boolean bold) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(sizeSp);
        t.setTextColor(color);
        if (bold) t.setTypeface(Typeface.DEFAULT_BOLD);
        return t;
    }

    private TextView iconButton(String label, float sizeSp) {
        TextView t = text(label, sizeSp, INK, false);
        t.setGravity(Gravity.CENTER);
        t.setPadding(dp(6), dp(6), dp(6), dp(6));
        return t;
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        prefs = getSharedPreferences("furb", MODE_PRIVATE);
        if (prefs.getBoolean("theme_auto_rotate", true)
                && savedInstanceState == null) {
            String[] order = {"pulse", "river", "orbit"};
            String last = prefs.getString("theme", "pulse");
            int next = 0;
            for (int i = 0; i < order.length; i++) {
                if (order[i].equals(last)) next = (i + 1) % order.length;
            }
            prefs.edit().putString("theme", order[next]).apply();
        }
        applyThemeColors();
        try {
            getWindow().setStatusBarColor(CHROME_BG);
            getWindow().setNavigationBarColor(CHROME_BG);
        } catch (Exception ignored) { }
        adBlockEnabled = prefs.getBoolean("adblock", true);
        totalBlockedCount = prefs.getInt("blocked_total", 0);
        desktopMode = prefs.getBoolean("desktop", false);

        buildChrome();

        String intentUrl = urlFromIntent(getIntent());
        if (intentUrl != null) {
            newTab(intentUrl, false);
        } else if (!prefs.getBoolean("restore_tabs", true) || !restoreTabs()) {
            newTab(HOME_URL, false);
        }
        showTab(currentIndex);
        refreshCricketCache(false);
        uiHandler.postDelayed(new Runnable() {
            @Override public void run() { checkPriceWatches(false); }
        }, 2500);
        if (!prefs.getBoolean("onboarded", false)) {
            prefs.edit().putBoolean("onboarded", true).apply();
            uiHandler.postDelayed(new Runnable() {
                @Override public void run() { showOnboarding(true); }
            }, 450);
        }
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        String url = urlFromIntent(intent);
        if (url != null) {
            newTab(url, false);
            showTab(tabs.size() - 1);
        }
    }

    private String urlFromIntent(Intent intent) {
        if (intent == null) return null;
        if (Intent.ACTION_VIEW.equals(intent.getAction()) && intent.getData() != null) {
            return intent.getData().toString();
        }
        if (Intent.ACTION_WEB_SEARCH.equals(intent.getAction())) {
            String q = intent.getStringExtra("query");
            if (q != null && q.trim().length() > 0) return normalize(q.trim());
        }
        return null;
    }

    private void buildChrome() {
        root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(BG);

        // Top bar: logo mark, pill address bar, star, reload.
        topBar = new LinearLayout(this);
        topBar.setOrientation(LinearLayout.HORIZONTAL);
        topBar.setGravity(Gravity.CENTER_VERTICAL);
        topBar.setBackgroundColor(CHROME_BG);
        topBar.setPadding(dp(10), dp(8), dp(6), dp(8));
        topBar.setElevation(dp(2));

        TextView logo = text("FUR-B", 15, Color.WHITE, true);
        logo.setPadding(dp(2), 0, dp(8), 0);
        topBar.addView(logo);

        addressBar = new EditText(this);
        addressBar.setHint("Search or enter address");
        addressBar.setSingleLine(true);
        addressBar.setTextSize(13.5f);
        addressBar.setTextColor(INK);
        addressBar.setHintTextColor(MUTED);
        addressBar.setBackground(roundedStroke(BG, LINE, 999));
        addressBar.setPadding(dp(14), dp(9), dp(14), dp(9));
        addressBar.setInputType(InputType.TYPE_CLASS_TEXT
                | InputType.TYPE_TEXT_VARIATION_URI
                | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        addressBar.setImeOptions(EditorInfo.IME_ACTION_GO);
        addressBar.setSelectAllOnFocus(true);
        LinearLayout.LayoutParams addrLp = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        topBar.addView(addressBar, addrLp);
        addressBar.setOnEditorActionListener(new TextView.OnEditorActionListener() {
            @Override
            public boolean onEditorAction(TextView v, int actionId, KeyEvent event) {
                String input = addressBar.getText().toString().trim();
                if (input.length() > 0) {
                    loadInCurrentTab(normalize(input));
                    hideKeyboard();
                    addressBar.clearFocus();
                }
                return true;
            }
        });

        addressBar.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence c, int a, int b, int d) { }
            @Override public void onTextChanged(CharSequence c, int a, int b, int d) {
                if (addressBar.hasFocus()) scheduleSuggestions(c.toString());
            }
            @Override public void afterTextChanged(Editable e) { }
        });
        addressBar.setOnFocusChangeListener(new View.OnFocusChangeListener() {
            @Override public void onFocusChange(View v, boolean hasFocus) {
                if (hasFocus) {
                    scheduleSuggestions(addressBar.getText().toString());
                } else {
                    uiHandler.postDelayed(new Runnable() {
                        @Override public void run() {
                            if (!addressBar.hasFocus()) hideSuggestions();
                        }
                    }, 180);
                }
            }
        });

        starButton = iconButton("☆", 19);
        starButton.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { toggleBookmark(); }
        });
        topBar.addView(starButton);

        reloadButton = iconButton("⟳", 18);
        reloadButton.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                Tab t = currentTab();
                if (t != null && !t.isHome) t.webView.reload();
            }
        });
        topBar.addView(reloadButton);
        root.addView(topBar, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        progressBar = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        progressBar.setMax(100);
        progressBar.setProgress(0);
        progressBar.setVisibility(View.GONE);
        root.addView(progressBar, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(3)));

        FrameLayout stage = new FrameLayout(this);
        stageView = stage;
        content = new FrameLayout(this);
        stage.addView(content, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        splitPane = new LinearLayout(this);
        splitPane.setOrientation(LinearLayout.VERTICAL);
        splitPane.setBackgroundColor(Color.WHITE);
        splitPane.setElevation(dp(6));
        splitPane.setVisibility(View.GONE);
        FrameLayout.LayoutParams splitLp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(340));
        splitLp.gravity = Gravity.BOTTOM;
        stage.addView(splitPane, splitLp);
        overlay = new FrameLayout(this);
        overlay.setVisibility(View.GONE);
        stage.addView(overlay, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        suggestionPanel = new FrameLayout(this);
        suggestionPanel.setVisibility(View.GONE);
        stage.addView(suggestionPanel, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        nightShield = new View(this);
        nightShield.setBackgroundColor(0x2EFF8C00);
        nightShield.setClickable(false);
        nightShield.setFocusable(false);
        nightShield.setVisibility(prefs.getBoolean("night_shield", false)
                ? View.VISIBLE : View.GONE);
        stage.addView(nightShield, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        pullIndicator = text("\u2193  Release to refresh", 12.5f, Color.WHITE, true);
        pullIndicator.setGravity(Gravity.CENTER);
        pullIndicator.setBackground(rounded(GREEN, 999));
        pullIndicator.setPadding(dp(16), dp(8), dp(16), dp(8));
        pullIndicator.setVisibility(View.GONE);
        FrameLayout.LayoutParams pullLp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        pullLp.gravity = Gravity.TOP | Gravity.CENTER_HORIZONTAL;
        pullLp.setMargins(0, dp(12), 0, 0);
        stage.addView(pullIndicator, pullLp);
        root.addView(stage, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        // Bottom toolbar: back, forward, home, tabs, menu.
        bottomBar = new LinearLayout(this);
        bottomBar.setOrientation(LinearLayout.HORIZONTAL);
        bottomBar.setGravity(Gravity.CENTER_VERTICAL);
        bottomBar.setBackgroundColor(CHROME_BG);
        bottomBar.setPadding(dp(8), dp(6), dp(8), dp(10));
        bottomBar.setElevation(dp(4));

        backButton = bottomButton("‹", "Back");
        forwardButton = bottomButton("›", "Forward");
        TextView homeButton = bottomButton("⌂", "Home");
        tabCountButton = bottomButton("1", "Tabs");
        TextView extensionsButton = bottomButton("🧩", "Extensions");
        TextView menuButton = bottomButton("☰", "Menu");

        backButton.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { goBack(); }
        });
        forwardButton.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                Tab t = currentTab();
                if (t != null && t.webView.canGoForward()) t.webView.goForward();
            }
        });
        homeButton.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { loadInCurrentTab(HOME_URL); }
        });
        tabCountButton.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { showTabTray(); }
        });
        extensionsButton.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { showExtensionLauncher(); }
        });
        menuButton.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { showMenu(); }
        });

        bottomBar.addView(backButton);
        bottomBar.addView(forwardButton);
        bottomBar.addView(homeButton);
        bottomBar.addView(tabCountButton);
        bottomBar.addView(extensionsButton);
        bottomBar.addView(menuButton);
        root.addView(bottomBar, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        View.OnTouchListener swipeTabs = makeSwipeTabListener();
        topBar.setOnTouchListener(swipeTabs);
        addressBar.setOnTouchListener(swipeTabs);
        starButton.setOnTouchListener(swipeTabs);
        reloadButton.setOnTouchListener(swipeTabs);
        bottomBar.setOnTouchListener(swipeTabs);
        for (int i = 0; i < bottomBar.getChildCount(); i++) {
            bottomBar.getChildAt(i).setOnTouchListener(swipeTabs);
        }
        setContentView(root);
    }

    // Swipe left/right on the address bar (or bottom toolbar) to move
    // between tabs. Observes touches only, so taps and typing still work.
    private View.OnTouchListener makeSwipeTabListener() {
        return new View.OnTouchListener() {
            private float downX;
            private float downY;
            @Override public boolean onTouch(View v, MotionEvent e) {
                if (!prefs.getBoolean("swipe_tabs", true) || tabs.size() < 2) return false;
                if (v == addressBar && addressBar.hasFocus()) return false;
                if (e.getAction() == MotionEvent.ACTION_DOWN) {
                    downX = e.getRawX();
                    downY = e.getRawY();
                } else if (e.getAction() == MotionEvent.ACTION_UP) {
                    float dx = e.getRawX() - downX;
                    float dy = e.getRawY() - downY;
                    if (Math.abs(dx) > dp(72) && Math.abs(dx) > Math.abs(dy) * 2) {
                        int target = dx < 0 ? currentIndex + 1 : currentIndex - 1;
                        if (target >= 0 && target < tabs.size()) {
                            hideKeyboard();
                            addressBar.clearFocus();
                            hideSuggestions();
                            showTab(target);
                        } else {
                            Toast.makeText(MainActivity.this,
                                    dx < 0 ? "Last tab" : "First tab",
                                    Toast.LENGTH_SHORT).show();
                        }
                    }
                }
                return false;
            }
        };
    }

    private TextView bottomButton(String label, String description) {
        TextView t = text(label, 20, Color.WHITE, true);
        t.setGravity(Gravity.CENTER);
        t.setContentDescription(description);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                0, dp(44), 1f);
        t.setLayoutParams(lp);
        return t;
    }

    // ---------- Tabs ----------

    private Tab currentTab() {
        if (tabs.isEmpty()) return null;
        if (currentIndex < 0) currentIndex = 0;
        if (currentIndex >= tabs.size()) currentIndex = tabs.size() - 1;
        return tabs.get(currentIndex);
    }

    private Tab newTab(String url, boolean isPrivate) {
        final Tab tab = new Tab();
        tab.isPrivate = isPrivate;
        tab.url = url;
        tab.isHome = HOME_URL.equals(url);
        tab.title = tab.isHome ? "Home" : url;

        tab.container = new FrameLayout(this);
        tab.webView = new WebView(this);
        tab.container.addView(tab.webView, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        tab.homeView = buildHomeView(tab);
        tab.container.addView(tab.homeView, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        content.addView(tab.container, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        tab.container.setVisibility(View.GONE);

        setupWebView(tab);
        tabs.add(tab);
        if (!tab.isHome) {
            tab.webView.loadUrl(url);
        }
        updateTabUi(tab);
        return tab;
    }

    private void showTab(int index) {
        if (tabs.isEmpty()) return;
        int previous = currentIndex;
        currentIndex = Math.max(0, Math.min(index, tabs.size() - 1));
        for (int i = 0; i < tabs.size(); i++) {
            tabs.get(i).container.setVisibility(i == currentIndex ? View.VISIBLE : View.GONE);
        }
        Tab t = currentTab();
        try {
            CookieManager.getInstance().setAcceptCookie(!t.isPrivate);
            CookieManager.getInstance().setAcceptThirdPartyCookies(t.webView,
                    !t.isPrivate && !prefs.getBoolean("block_3p_cookies", false));
        } catch (Exception ignored) { }
        t.container.animate().cancel();
        int direction = currentIndex > previous ? 1 : (currentIndex < previous ? -1 : 0);
        t.container.setAlpha(0f);
        t.container.setTranslationX(direction * dp(42));
        t.container.animate().alpha(1f).translationX(0).setDuration(230).start();
        updateChrome();
        saveTabs();
    }

    private void closeTab(int index) {
        if (index < 0 || index >= tabs.size()) return;
        Tab t = tabs.remove(index);
        content.removeView(t.container);
        try {
            t.webView.stopLoading();
            t.webView.loadUrl("about:blank");
            t.webView.clearHistory();
            if (t.isPrivate) {
                t.webView.clearCache(true);
                CookieManager.getInstance().flush();
            }
            t.webView.destroy();
        } catch (Exception ignored) { }
        if (tabs.isEmpty()) {
            newTab(HOME_URL, false);
            currentIndex = 0;
        } else if (currentIndex >= tabs.size()) {
            currentIndex = tabs.size() - 1;
        } else if (index < currentIndex) {
            currentIndex--;
        }
        showTab(currentIndex);
    }

    private void updateTabUi(Tab tab) {
        tab.homeView.setVisibility(tab.isHome ? View.VISIBLE : View.GONE);
        tab.webView.setVisibility(tab.isHome ? View.GONE : View.VISIBLE);
    }

    private void updateChrome() {
        Tab t = currentTab();
        if (t == null) return;
        tabCountButton.setText(String.valueOf(tabs.size()));
        boolean priv = t.isPrivate;
        topBar.setBackgroundColor(priv ? PRIVATE_BG : CHROME_BG);
        bottomBar.setBackgroundColor(priv ? PRIVATE_BG : CHROME_BG);
        int fg = Color.WHITE;
        backButton.setTextColor(t.webView.canGoBack() || !t.isHome ? fg : 0xFF7D8A99);
        forwardButton.setTextColor(t.webView.canGoForward() ? fg : 0xFF7D8A99);
        for (int i = 0; i < bottomBar.getChildCount(); i++) {
            View child = bottomBar.getChildAt(i);
            if (child instanceof TextView && child != backButton && child != forwardButton) {
                ((TextView) child).setTextColor(fg);
            }
        }
        if (splitPane != null && splitPane.getVisibility() == View.VISIBLE) {
            splitPane.setBackgroundColor(Color.WHITE);
        }
        starButton.setText(isBookmarked(t.url) ? "★" : "☆");
        starButton.setTextColor(isBookmarked(t.url) ? GREEN : Color.WHITE);
        reloadButton.setTextColor(fg);
        if (!addressBar.hasFocus()) {
            addressBar.setText(t.isHome ? "" : t.url);
        }
    }

    private void loadInCurrentTab(String url) {
        Tab t = currentTab();
        if (t == null) return;
        hideOverlay();
        hideSuggestions();
        if (HOME_URL.equals(url)) {
            t.isHome = true;
            t.url = HOME_URL;
            t.title = "Home";
            updateTabUi(t);
            updateChrome();
            saveTabs();
            return;
        }
        url = upgradeHttps(url);
        t.isHome = false;
        t.url = url;
        updateTabUi(t);
        t.webView.loadUrl(url);
        updateChrome();
    }

    private String normalize(String input) {
        String s = input.trim();
        if (HOME_URL.equals(s)) return s;
        String lower = s.toLowerCase();
        if (lower.startsWith("http://") || lower.startsWith("https://")) return s;
        boolean looksLikeHost = !s.contains(" ") && s.contains(".")
                && !s.startsWith(".") && !s.endsWith(".");
        if (looksLikeHost) return "https://" + s;
        try {
            return searchBaseUrl() + URLEncoder.encode(s, "UTF-8");
        } catch (UnsupportedEncodingException e) {
            return searchBaseUrl() + s;
        }
    }

    private void goBack() {
        if (overlay.getVisibility() == View.VISIBLE) {
            hideOverlay();
            return;
        }
        if (splitFocused && splitWebView != null
                && splitPane.getVisibility() == View.VISIBLE
                && splitWebView.canGoBack()) {
            splitWebView.goBack();
            return;
        }
        Tab t = currentTab();
        if (t != null && !t.isHome && t.webView.canGoBack()) {
            t.webView.goBack();
        } else if (t != null && !t.isHome) {
            loadInCurrentTab(HOME_URL);
        } else {
            moveTaskToBack(true);
        }
    }

    @Override
    public void onBackPressed() {
        if (customFullscreenView != null) {
            hideFullscreen();
            return;
        }
        goBack();
    }

    private void hideKeyboard() {
        try {
            InputMethodManager imm = (InputMethodManager) getSystemService(Context.INPUT_METHOD_SERVICE);
            if (imm != null && getCurrentFocus() != null) {
                imm.hideSoftInputFromWindow(getCurrentFocus().getWindowToken(), 0);
            }
        } catch (Exception ignored) { }
    }

    // ---------- WebView ----------

    private void setupWebView(final Tab tab) {
        WebView wv = tab.webView;
        WebSettings s = wv.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setDatabaseEnabled(true);
        s.setAllowFileAccess(true);
        s.setAllowFileAccessFromFileURLs(false);
        s.setAllowUniversalAccessFromFileURLs(false);
        s.setAllowContentAccess(true);
        s.setLoadWithOverviewMode(true);
        s.setUseWideViewPort(true);
        s.setSupportZoom(true);
        s.setBuiltInZoomControls(true);
        s.setDisplayZoomControls(false);
        s.setMediaPlaybackRequiresUserGesture(false);
        s.setLoadsImagesAutomatically(!prefs.getBoolean("data_saver", false));
        s.setTextZoom(prefs.getInt("text_zoom", 100));
        s.setSupportMultipleWindows(true);
        s.setJavaScriptCanOpenWindowsAutomatically(true);
        s.setMixedContentMode(WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE);
        if (Build.VERSION.SDK_INT >= 26) s.setSafeBrowsingEnabled(true);
        applyUserAgent(tab);

        CookieManager.getInstance().setAcceptCookie(!tab.isPrivate);
        CookieManager.getInstance().setAcceptThirdPartyCookies(wv,
                !tab.isPrivate && !prefs.getBoolean("block_3p_cookies", false));

        wv.setOnTouchListener(new View.OnTouchListener() {
            private float downY;
            private boolean atTop;
            @Override public boolean onTouch(View v, MotionEvent e) {
                if (!prefs.getBoolean("pull_refresh", true) || tab.isHome
                        || tab != currentTab()) return false;
                if (e.getAction() == MotionEvent.ACTION_DOWN) {
                    downY = e.getRawY();
                    atTop = tab.webView.getScrollY() <= 0;
                } else if (e.getAction() == MotionEvent.ACTION_MOVE && atTop) {
                    float dy = e.getRawY() - downY;
                    if (dy > dp(64) && tab.webView.getScrollY() <= 0) {
                        pullIndicator.setText(dy > dp(96)
                                ? "\u21bb  Release to refresh"
                                : "\u2193  Pull to refresh");
                        pullIndicator.setVisibility(View.VISIBLE);
                    } else {
                        pullIndicator.setVisibility(View.GONE);
                    }
                } else if (e.getAction() == MotionEvent.ACTION_UP
                        || e.getAction() == MotionEvent.ACTION_CANCEL) {
                    float dy = e.getRawY() - downY;
                    pullIndicator.setVisibility(View.GONE);
                    if (atTop && dy > dp(96) && tab.webView.getScrollY() <= 0
                            && e.getAction() == MotionEvent.ACTION_UP) {
                        tab.webView.reload();
                    }
                    atTop = false;
                }
                return false;
            }
        });

        wv.setDownloadListener(new DownloadListener() {
            @Override
            public void onDownloadStart(String url, String userAgent,
                                        String contentDisposition, String mimeType,
                                        long contentLength) {
                startDownload(url, userAgent, contentDisposition, mimeType);
            }
        });

        wv.setWebViewClient(new WebViewClient() {
            @Override
            public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
                return handleNavigation(tab, request.getUrl());
            }

            @SuppressWarnings("deprecation")
            @Override
            public boolean shouldOverrideUrlLoading(WebView view, String url) {
                return handleNavigation(tab, Uri.parse(url));
            }

            @Override
            public WebResourceResponse shouldInterceptRequest(WebView view, WebResourceRequest request) {
                if (adBlockEnabled && isBlockedHost(request.getUrl().getHost())) {
                    blockedCount++;
                    totalBlockedCount++;
                    if (totalBlockedCount % 25 == 0) {
                        prefs.edit().putInt("blocked_total", totalBlockedCount).apply();
                    }
                    return new WebResourceResponse("text/plain", "utf-8",
                            new ByteArrayInputStream(new byte[0]));
                }
                return super.shouldInterceptRequest(view, request);
            }

            @Override
            public void onPageStarted(WebView view, String url, Bitmap favicon) {
                tab.url = url;
                runExtensions(tab, "document_start");
                tab.isHome = false;
                updateTabUi(tab);
                if (tab == currentTab()) {
                    progressBar.setVisibility(View.VISIBLE);
                    updateChrome();
                }
            }

            @Override
            public void onPageFinished(WebView view, String url) {
                tab.url = url;
                String title = view.getTitle();
                if (title != null && title.trim().length() > 0) tab.title = title.trim();
                if (!tab.isPrivate && url != null && url.startsWith("http")) {
                    addHistory(tab.title, url);
                }
                runExtensions(tab);
                if (tab == currentTab()) {
                    progressBar.setVisibility(View.GONE);
                    updateChrome();
                    saveTabs();
                }
            }
        });

        wv.setWebChromeClient(new WebChromeClient() {
            @Override
            public void onProgressChanged(WebView view, int newProgress) {
                if (tab != currentTab()) return;
                progressBar.setProgress(newProgress);
                progressBar.setVisibility(newProgress >= 100 ? View.GONE : View.VISIBLE);
            }

            @Override
            public void onReceivedTitle(WebView view, String title) {
                if (title != null && title.trim().length() > 0) tab.title = title.trim();
            }

            @Override
            public boolean onCreateWindow(WebView view, boolean isDialog,
                                          boolean isUserGesture, android.os.Message resultMsg) {
                Tab newTab = newTab(HOME_URL, tab.isPrivate);
                newTab.isHome = false;
                updateTabUi(newTab);
                WebView.WebViewTransport transport = (WebView.WebViewTransport) resultMsg.obj;
                transport.setWebView(newTab.webView);
                resultMsg.sendToTarget();
                showTab(tabs.size() - 1);
                return true;
            }

            @Override
            public boolean onShowFileChooser(WebView view, ValueCallback<Uri[]> callback,
                                             FileChooserParams params) {
                filePathCallback = callback;
                Intent intent = new Intent(Intent.ACTION_GET_CONTENT);
                intent.addCategory(Intent.CATEGORY_OPENABLE);
                intent.setType("*/*");
                try {
                    startActivityForResult(Intent.createChooser(intent, "Choose a file"),
                            FILE_CHOOSER_REQUEST);
                } catch (ActivityNotFoundException e) {
                    filePathCallback = null;
                    Toast.makeText(MainActivity.this, "No file picker available",
                            Toast.LENGTH_SHORT).show();
                    return false;
                }
                return true;
            }

            @Override
            public void onShowCustomView(View view, CustomViewCallback callback) {
                showFullscreen(view, callback);
            }

            @Override
            public void onHideCustomView() {
                hideFullscreen();
            }
        });
    }

    private boolean handleNavigation(Tab tab, Uri uri) {
        if (uri == null) return false;
        String scheme = uri.getScheme() == null ? "" : uri.getScheme().toLowerCase();
        if (scheme.equals("http") && prefs.getBoolean("https_only", false)) {
            tab.webView.loadUrl("https" + uri.toString().substring(4));
            return true;
        }
        if (scheme.equals("http") || scheme.equals("https") || scheme.equals("about")
                || scheme.equals("data") || scheme.equals("blob")
                || scheme.equals("file")) {
            return false;
        }
        try {
            Intent intent;
            if (scheme.equals("intent")) {
                intent = Intent.parseUri(uri.toString(), Intent.URI_INTENT_SCHEME);
            } else {
                intent = new Intent(Intent.ACTION_VIEW, uri);
            }
            startActivity(intent);
        } catch (Exception e) {
            Toast.makeText(this, "No app can open this link", Toast.LENGTH_SHORT).show();
        }
        return true;
    }

    private boolean isBlockedHost(String host) {
        if (host == null) return false;
        String h = host.toLowerCase();
        for (String blocked : BLOCKED_HOSTS) {
            if (h.equals(blocked) || h.endsWith("." + blocked)) return true;
        }
        return false;
    }

    private void applyUserAgent(Tab tab) {
        String ua = WebSettings.getDefaultUserAgent(this);
        if (desktopMode) {
            ua = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 "
                    + "(KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36 FUR-B/1.0";
        } else {
            ua = ua + " FUR-B/1.0";
        }
        tab.webView.getSettings().setUserAgentString(ua);
    }

    private void startDownload(String url, String userAgent,
                               String contentDisposition, String mimeType) {
        try {
            String fileName = URLUtil.guessFileName(url, contentDisposition, mimeType);
            DownloadManager.Request request = new DownloadManager.Request(Uri.parse(url));
            request.setMimeType(mimeType);
            request.addRequestHeader("User-Agent", userAgent);
            String cookies = CookieManager.getInstance().getCookie(url);
            if (cookies != null) request.addRequestHeader("Cookie", cookies);
            request.setTitle(fileName);
            request.setDescription("Downloading with FUR-B");
            request.setNotificationVisibility(
                    DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED);
            request.setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, fileName);
            DownloadManager dm = (DownloadManager) getSystemService(DOWNLOAD_SERVICE);
            if (dm != null) {
                dm.enqueue(request);
                Toast.makeText(this, "Download started: " + fileName, Toast.LENGTH_LONG).show();
            }
        } catch (Exception e) {
            Toast.makeText(this, "Could not start download", Toast.LENGTH_SHORT).show();
        }
    }

    private void showFullscreen(View view, WebChromeClient.CustomViewCallback callback) {
        if (customFullscreenView != null) {
            hideFullscreen();
        }
        customFullscreenView = view;
        fullscreenCallback = callback;
        FrameLayout decor = (FrameLayout) getWindow().getDecorView();
        decor.addView(view, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN);
    }

    private void hideFullscreen() {
        if (customFullscreenView == null) return;
        FrameLayout decor = (FrameLayout) getWindow().getDecorView();
        decor.removeView(customFullscreenView);
        customFullscreenView = null;
        getWindow().clearFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN);
        if (fullscreenCallback != null) {
            fullscreenCallback.onCustomViewHidden();
            fullscreenCallback = null;
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == VOICE_SEARCH_REQUEST && resultCode == RESULT_OK && data != null) {
            java.util.ArrayList<String> results = data.getStringArrayListExtra(
                    android.speech.RecognizerIntent.EXTRA_RESULTS);
            if (results != null && !results.isEmpty()) {
                loadInCurrentTab(normalize(results.get(0)));
            }
            return;
        }
        if (requestCode == WALLPAPER_REQUEST && resultCode == RESULT_OK
                && data != null && data.getData() != null) {
            saveWallpaper(data.getData());
            return;
        }
        if (requestCode == EXTENSION_FILE_REQUEST && resultCode == RESULT_OK
                && data != null && data.getData() != null) {
            installExtensionFromFile(data.getData());
            return;
        }
        if (requestCode == FILE_CHOOSER_REQUEST && filePathCallback != null) {
            Uri[] results = null;
            if (resultCode == RESULT_OK && data != null && data.getData() != null) {
                results = new Uri[]{data.getData()};
            }
            filePathCallback.onReceiveValue(results);
            filePathCallback = null;
        }
    }

    // ---------- Home (speed dial) ----------

    private ScrollView buildHomeView(final Tab tab) {
        ScrollView scroll = new ScrollView(this);
        Bitmap wallpaper = tab.isPrivate ? null : loadWallpaperBitmap();
        if (tab.isPrivate) {
            scroll.setBackgroundColor(PRIVATE_BG);
        } else if (wallpaper != null) {
            scroll.setBackground(new BitmapDrawable(getResources(), wallpaper));
        } else if (themeWallpaper() != null) {
            scroll.setBackground(themeWallpaper());
        } else {
            scroll.setBackground(new GradientDrawable(
                    GradientDrawable.Orientation.TOP_BOTTOM,
                    new int[]{HOME_TOP, HOME_BOTTOM}));
        }
        scroll.setFillViewport(true);

        LinearLayout page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        page.setGravity(Gravity.CENTER_HORIZONTAL);
        page.setPadding(dp(22), dp(44), dp(22), dp(32));
        scroll.addView(page, new ScrollView.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        TextView logo = text(themeSymbol() + "\nFUR-B", 40, tab.isPrivate ? Color.WHITE : HOME_TEXT, true);
        logo.setGravity(Gravity.CENTER);
        if (wallpaper != null) logo.setShadowLayer(dp(3), 0, dp(1), 0xCC000000);
        page.addView(logo);

        TextView tagline = text(tab.isPrivate
                ? "Private browsing. History is not saved."
                : "Fast. Private. Beautiful.",
                13.5f, tab.isPrivate ? 0xFFCFC7E8 : HOME_MUTED, false);
        tagline.setGravity(Gravity.CENTER);
        tagline.setPadding(0, dp(4), 0, dp(6));
        page.addView(tagline);

        TextView decoration = text(tab.isPrivate ? "" : themeDecoration(),
                16, GREEN, true);
        decoration.setGravity(Gravity.CENTER);
        decoration.setPadding(0, 0, 0, dp(16));
        page.addView(decoration);
        if (!tab.isPrivate && "pulse".equals(themeName())) {
            decoration.animate().alpha(0.35f).setDuration(900)
                    .withEndAction(new Runnable() {
                        @Override public void run() {
                            decoration.animate().alpha(1f).setDuration(900).start();
                        }
                    }).start();
        }

        final EditText search = new EditText(this);
        search.setHint("Search the web");
        search.setSingleLine(true);
        search.setTextSize(14.5f);
        search.setTextColor(INK);
        search.setHintTextColor(MUTED);
        search.setBackground(roundedStroke(Color.WHITE, LINE, 999));
        search.setPadding(dp(18), dp(13), dp(18), dp(13));
        search.setInputType(InputType.TYPE_CLASS_TEXT
                | InputType.TYPE_TEXT_VARIATION_URI
                | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        search.setImeOptions(EditorInfo.IME_ACTION_SEARCH);
        search.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence c, int a, int b, int d) { }
            @Override public void onTextChanged(CharSequence c, int a, int b, int d) {
                if (search.hasFocus()) scheduleSuggestions(c.toString());
            }
            @Override public void afterTextChanged(Editable e) { }
        });
        search.setOnFocusChangeListener(new View.OnFocusChangeListener() {
            @Override public void onFocusChange(View v, boolean hasFocus) {
                if (hasFocus) scheduleSuggestions(search.getText().toString());
                else uiHandler.postDelayed(new Runnable() {
                    @Override public void run() { if (!search.hasFocus()) hideSuggestions(); }
                }, 180);
            }
        });
        page.addView(search, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        search.setOnEditorActionListener(new TextView.OnEditorActionListener() {
            @Override
            public boolean onEditorAction(TextView v, int actionId, KeyEvent event) {
                String input = search.getText().toString().trim();
                if (input.length() > 0) {
                    int idx = tabs.indexOf(tab);
                    if (idx >= 0) currentIndex = idx;
                    loadInCurrentTab(normalize(input));
                    search.setText("");
                    hideKeyboard();
                }
                return true;
            }
        });

        if (!prefs.getBoolean("show_shortcuts", true)) {
            TextView noteOnly = text(adBlockEnabled
                    ? "Ad and tracker blocking is on."
                    : "Ad blocking is off. Turn it on in Privacy Dashboard.",
                    12, tab.isPrivate ? 0xFFCFC7E8 : MUTED, false);
            noteOnly.setGravity(Gravity.CENTER);
            noteOnly.setPadding(0, dp(28), 0, 0);
            page.addView(noteOnly);
            return scroll;
        }
        TextView shortcutsLabel = text("Shortcuts", 13, tab.isPrivate ? Color.WHITE : HOME_TEXT, true);
        shortcutsLabel.setPadding(dp(2), dp(26), 0, dp(10));
        shortcutsLabel.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        page.addView(shortcutsLabel);

        String[][] shortcuts = {
            {"YouTube", "https://www.youtube.com", "▶"},
            {"Facebook", "https://www.facebook.com", "f"},
            {"GitHub", "https://github.com", "◉"},
            {"Google", "https://www.google.com", "G"},
            {"Wikipedia", "https://en.wikipedia.org", "W"},
            {"Live TV", "https://sifur-mail.com", "📺"},
            {"News", "https://news.google.com", "📰"},
            {"Maps", "https://maps.google.com", "◎"}
        };
        for (int row = 0; row < shortcuts.length; row += 4) {
            LinearLayout rowLayout = new LinearLayout(this);
            rowLayout.setOrientation(LinearLayout.HORIZONTAL);
            for (int col = 0; col < 4 && row + col < shortcuts.length; col++) {
                final String[] item = shortcuts[row + col];
                LinearLayout tile = new LinearLayout(this);
                tile.setOrientation(LinearLayout.VERTICAL);
                tile.setGravity(Gravity.CENTER);
                tile.setBackground(roundedStroke(tab.isPrivate ? Color.WHITE : TILE_BG, LINE, 16));
                tile.setPadding(dp(4), dp(14), dp(4), dp(12));
                TextView icon = text(item[2], 20, GREEN, true);
                icon.setGravity(Gravity.CENTER);
                TextView name = text(item[0], 11.5f, tab.isPrivate ? INK : TILE_TEXT, true);
                name.setGravity(Gravity.CENTER);
                name.setPadding(0, dp(5), 0, 0);
                tile.addView(icon);
                tile.addView(name);
                LinearLayout.LayoutParams tileLp = new LinearLayout.LayoutParams(
                        0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
                tileLp.setMargins(dp(4), dp(4), dp(4), dp(4));
                tile.setLayoutParams(tileLp);
                tile.setOnClickListener(new View.OnClickListener() {
                    @Override public void onClick(View v) {
                        int idx = tabs.indexOf(tab);
                        if (idx >= 0) currentIndex = idx;
                        loadInCurrentTab(item[1]);
                    }
                });
                rowLayout.addView(tile);
            }
            page.addView(rowLayout, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        }

        if (!tab.isPrivate) {
            LinearLayout cricketCard = new LinearLayout(this);
            cricketCard.setOrientation(LinearLayout.VERTICAL);
            cricketCard.setBackground(roundedStroke(TILE_BG, LINE, 16));
            cricketCard.setPadding(dp(16), dp(13), dp(16), dp(13));
            LinearLayout.LayoutParams cricketLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT);
            cricketLp.setMargins(dp(4), dp(16), dp(4), 0);
            cricketCard.setLayoutParams(cricketLp);
            TextView cricketTitle = text("\uD83C\uDFCF  Live Cricket",
                    14, TILE_TEXT, true);
            cricketCard.addView(cricketTitle);
            TextView cricketDetail = text(cricketHomeDetail(),
                    12, HOME_MUTED, false);
            cricketDetail.setPadding(0, dp(4), 0, 0);
            cricketCard.addView(cricketDetail);
            cricketCard.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) { showCricket(); }
            });
            page.addView(cricketCard);
        }

        TextView note = text(adBlockEnabled
                ? "Ad and tracker blocking is on."
                : "Ad blocking is off. Turn it on in Privacy Dashboard.",
                12, tab.isPrivate ? 0xFFCFC7E8 : HOME_MUTED, false);
        note.setGravity(Gravity.CENTER);
        note.setPadding(0, dp(24), 0, 0);
        page.addView(note);

        return scroll;
    }

    // ---------- Overlays (tab tray, menu, lists) ----------

    private void hideOverlay() {
        overlay.setVisibility(View.GONE);
        overlay.removeAllViews();
    }

    private LinearLayout overlaySheet(String title) {
        overlay.removeAllViews();
        overlay.setBackgroundColor(0x66000000);
        overlay.setVisibility(View.VISIBLE);
        overlay.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { hideOverlay(); }
        });

        LinearLayout sheet = new LinearLayout(this);
        sheet.setOrientation(LinearLayout.VERTICAL);
        sheet.setBackground(rounded(Color.WHITE, 20));
        sheet.setPadding(dp(18), dp(16), dp(18), dp(18));
        sheet.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { /* keep open */ }
        });
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.gravity = Gravity.BOTTOM;
        lp.setMargins(dp(10), dp(10), dp(10), dp(10));
        overlay.addView(sheet, lp);
        sheet.setTranslationY(dp(40));
        sheet.setAlpha(0f);
        sheet.animate().translationY(0).alpha(1f).setDuration(220).start();

        TextView heading = text(title, 17, INK, true);
        heading.setPadding(0, 0, 0, dp(12));
        sheet.addView(heading);
        return sheet;
    }

    private TextView sheetRow(String label, String detail) {
        TextView row = text(detail == null ? label : label + "\n" + detail,
                14.5f, INK, false);
        row.setPadding(dp(12), dp(12), dp(12), dp(12));
        row.setBackground(rounded(BG, 12));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.setMargins(0, 0, 0, dp(7));
        row.setLayoutParams(lp);
        return row;
    }

    private void showTabTray() {
        LinearLayout sheet = overlaySheet("Tabs");
        TextView hint = text("Long-press a tab to group it. Swipe the address bar to switch tabs.",
                11.5f, MUTED, false);
        hint.setPadding(dp(2), 0, dp(2), dp(10));
        sheet.addView(hint);
        ScrollView scroll = new ScrollView(this);
        final LinearLayout list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        scroll.addView(list);
        sheet.addView(scroll, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(320)));

        // Group sections, in the order groups first appear, with headings
        // shown only when at least one group exists.
        java.util.List<String> groupOrder = new ArrayList<String>();
        for (Tab t : tabs) {
            String g = t.group == null ? "" : t.group;
            if (!groupOrder.contains(g)) groupOrder.add(g);
        }
        boolean hasGroups = groupOrder.size() > 1
                || (groupOrder.size() == 1 && groupOrder.get(0).length() > 0);
        java.util.List<Integer> order = new ArrayList<Integer>();
        for (String g : groupOrder) {
            if (hasGroups) {
                int count = 0;
                for (Tab t : tabs) if (g.equals(t.group == null ? "" : t.group)) count++;
                sectionLabel(list, (g.length() == 0 ? "UNGROUPED" : g.toUpperCase())
                        + "  (" + count + ")");
            }
            for (int i = 0; i < tabs.size(); i++) {
                if (g.equals(tabs.get(i).group == null ? "" : tabs.get(i).group)) {
                    order.add(i);
                }
            }
            for (int idx : order) addTabTrayRow(list, idx);
            order.clear();
        }

        LinearLayout actions = new LinearLayout(this);
        actions.setOrientation(LinearLayout.HORIZONTAL);
        TextView newTabBtn = sheetRow("+  New Tab", null);
        newTabBtn.setGravity(Gravity.CENTER);
        newTabBtn.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                hideOverlay();
                newTab(HOME_URL, false);
                showTab(tabs.size() - 1);
            }
        });
        TextView privateBtn = sheetRow("Private Tab", null);
        privateBtn.setGravity(Gravity.CENTER);
        privateBtn.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                hideOverlay();
                newTab(HOME_URL, true);
                showTab(tabs.size() - 1);
            }
        });
        LinearLayout.LayoutParams half = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        half.setMargins(0, dp(4), dp(4), 0);
        newTabBtn.setLayoutParams(half);
        LinearLayout.LayoutParams half2 = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        half2.setMargins(dp(4), dp(4), 0, 0);
        privateBtn.setLayoutParams(half2);
        actions.addView(newTabBtn);
        actions.addView(privateBtn);
        sheet.addView(actions);
    }

    private void addTabTrayRow(LinearLayout list, int i) {
        final int index = i;
        Tab t = tabs.get(i);
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setBackground(rounded(index == currentIndex ? 0xFFE7F6EC : BG, 12));
        row.setPadding(dp(12), dp(10), dp(6), dp(10));
        LinearLayout.LayoutParams rowLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        rowLp.setMargins(0, 0, 0, dp(7));
        row.setLayoutParams(rowLp);

        LinearLayout labels = new LinearLayout(this);
        labels.setOrientation(LinearLayout.VERTICAL);
        TextView title = text((t.isPrivate ? "Private · " : "") + t.title,
                14, INK, true);
        title.setSingleLine(true);
        TextView url = text(t.isHome ? "Home" : t.url, 11.5f, MUTED, false);
        url.setSingleLine(true);
        labels.addView(title);
        labels.addView(url);
        row.addView(labels, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView close = iconButton("×", 20);
        close.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                closeTab(index);
                if (overlay.getVisibility() == View.VISIBLE) showTabTray();
            }
        });
        row.addView(close);
        row.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                hideOverlay();
                showTab(index);
            }
        });
        row.setOnLongClickListener(new View.OnLongClickListener() {
            @Override public boolean onLongClick(View v) {
                showGroupPicker(index);
                return true;
            }
        });
        list.addView(row);
    }

    private void showGroupPicker(final int index) {
        if (index < 0 || index >= tabs.size()) return;
        final Tab tab = tabs.get(index);
        final java.util.List<String> groups = new ArrayList<String>();
        for (Tab t : tabs) {
            if (t.group != null && t.group.length() > 0 && !groups.contains(t.group)) {
                groups.add(t.group);
            }
        }
        java.util.List<String> options = new ArrayList<String>();
        for (String g : groups) {
            options.add((g.equals(tab.group) ? "\u2713  " : "") + g);
        }
        options.add("New group\u2026");
        if (tab.group != null && tab.group.length() > 0) options.add("Remove from group");
        new AlertDialog.Builder(this)
                .setTitle("Tab group")
                .setItems(options.toArray(new String[0]),
                        new android.content.DialogInterface.OnClickListener() {
                    @Override public void onClick(android.content.DialogInterface d, int which) {
                        if (which < groups.size()) {
                            tab.group = groups.get(which);
                            saveTabs();
                            showTabTray();
                        } else if (which == groups.size()) {
                            showNewGroupDialog(index);
                        } else {
                            tab.group = "";
                            saveTabs();
                            showTabTray();
                        }
                    }
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void showNewGroupDialog(final int index) {
        final EditText input = new EditText(this);
        input.setHint("Group name, e.g. Study");
        input.setSingleLine(true);
        new AlertDialog.Builder(this)
                .setTitle("New tab group")
                .setView(input)
                .setPositiveButton("Create", new android.content.DialogInterface.OnClickListener() {
                    @Override public void onClick(android.content.DialogInterface d, int which) {
                        String name = input.getText().toString().trim();
                        if (name.length() == 0) {
                            Toast.makeText(MainActivity.this,
                                    "Group name is empty", Toast.LENGTH_SHORT).show();
                            return;
                        }
                        if (name.length() > 30) name = name.substring(0, 30);
                        if (index >= 0 && index < tabs.size()) {
                            tabs.get(index).group = name;
                            saveTabs();
                        }
                        showTabTray();
                    }
                })
                .setNegativeButton("Cancel", null)
                .show();
    }


    private void showMenu() {
        Tab t = currentTab();
        LinearLayout sheet = overlaySheet("FUR-B");
        ScrollView scroll = new ScrollView(this);
        LinearLayout list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        scroll.addView(list);
        sheet.addView(scroll, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(380)));

        addMenuRow(list, "New Tab", null, new Runnable() {
            @Override public void run() {
                newTab(HOME_URL, false);
                showTab(tabs.size() - 1);
            }
        });
        addMenuRow(list, "New Private Tab", "History is not saved", new Runnable() {
            @Override public void run() {
                newTab(HOME_URL, true);
                showTab(tabs.size() - 1);
            }
        });
        addMenuRow(list, isBookmarked(t == null ? "" : t.url)
                ? "Remove Bookmark" : "Add Bookmark", null, new Runnable() {
            @Override public void run() { toggleBookmark(); }
        });
        addMenuRow(list, "Reader Mode", "Clean article view, adjustable text", new Runnable() {
            @Override public void run() { showReaderMode(); }
        });
        addMenuRow(list, "Dark Web: " + (isExtensionEnabled("dark-web") ? "On" : "Off"),
                "Dark background for bright websites", new Runnable() {
            @Override public void run() {
                boolean next = !isExtensionEnabled("dark-web");
                setExtensionEnabled("dark-web", next);
                Tab cur = currentTab();
                if (cur != null && !cur.isHome) cur.webView.reload();
                Toast.makeText(MainActivity.this,
                        "Dark Web " + (next ? "on" : "off"), Toast.LENGTH_SHORT).show();
            }
        });
        addMenuRow(list, "Translate Page", "Bangla, English and more languages", new Runnable() {
            @Override public void run() { showTranslatePicker(); }
        });
        addMenuRow(list, "Add to Collection", "Save this page into a collection", new Runnable() {
            @Override public void run() { showAddToCollection(); }
        });
        addMenuRow(list, "Collections", collectionCount() + " collections saved on this device",
                new Runnable() {
            @Override public void run() { showCollections(); }
        });
        addMenuRow(list, "Privacy Dashboard",
                totalBlockedCount + " ads/trackers blocked in total",
                new Runnable() {
            @Override public void run() { showPrivacyDashboard(); }
        });
        addMenuRow(list, "AI Chat", "DuckDuckGo AI models - free, no account", new Runnable() {
            @Override public void run() { showAiChat(); }
        });
        addMenuRow(list, "Developer Tools", "Console, page source, page info", new Runnable() {
            @Override public void run() { showDevTools(); }
        });
        addMenuRow(list, "Voice Search", "Speak in Bangla or English", new Runnable() {
            @Override public void run() { startVoiceSearch(); }
        });
        addMenuRow(list, "Tab Search", tabs.size() + " open tabs", new Runnable() {
            @Override public void run() { showTabSearch(); }
        });
        addMenuRow(list, "Save Page Offline", "Read this page later without internet",
                new Runnable() {
            @Override public void run() { savePageOffline(); }
        });
        addMenuRow(list, "Saved Pages", offlinePageCount() + " pages saved on this device",
                new Runnable() {
            @Override public void run() { showSavedPages(); }
        });
        addMenuRow(list, "Screenshot", "Save and share a picture of this page",
                new Runnable() {
            @Override public void run() { takeScreenshot(); }
        });
        addMenuRow(list, "Home Wallpaper",
                wallpaperFile().exists() ? "Your photo is on - tap to change or remove"
                        : "Use your photo as the home background",
                new Runnable() {
            @Override public void run() { showWallpaperOptions(); }
        });
        addMenuRow(list, "Picture-in-Picture", "Shrink FUR-B to a floating window",
                new Runnable() {
            @Override public void run() { enterPip(); }
        });
        addMenuRow(list, splitWebView != null
                        && splitPane.getVisibility() == View.VISIBLE
                        ? "Close Split Screen" : "Split Screen",
                "Two pages at once - drag the divider to resize",
                new Runnable() {
            @Override public void run() { showSplitPicker(); }
        });
        addMenuRow(list, "Password Vault",
                vaultCount() + " logins - encrypted on this device only",
                new Runnable() {
            @Override public void run() { showVault(); }
        });
        addMenuRow(list, "Live Cricket",
                cricketMenuDetail(),
                new Runnable() {
            @Override public void run() { showCricket(); }
        });
        addMenuRow(list, "Price Watch",
                priceWatchCount() + " watched - checks when FUR-B opens",
                new Runnable() {
            @Override public void run() { showPriceWatch(); }
        });
        addMenuRow(list, "Tips & Gestures", "Swipe, pull, groups and more",
                new Runnable() {
            @Override public void run() { showOnboarding(false); }
        });
        addMenuRow(list, "Data Saver",
                prefs.getBoolean("data_saver", false) ? "On - images blocked" : "Off",
                new Runnable() {
            @Override public void run() {
                boolean next = !prefs.getBoolean("data_saver", false);
                prefs.edit().putBoolean("data_saver", next).apply();
                for (Tab t : tabs) {
                    t.webView.getSettings().setLoadsImagesAutomatically(!next);
                }
                Tab cur = currentTab();
                if (cur != null && !cur.isHome) cur.webView.reload();
                Toast.makeText(MainActivity.this,
                        next ? "Data Saver on" : "Data Saver off",
                        Toast.LENGTH_SHORT).show();
            }
        });
        addMenuRow(list, "Night Shield",
                prefs.getBoolean("night_shield", false) ? "On" : "Off - warm eye filter",
                new Runnable() {
            @Override public void run() {
                boolean next = !prefs.getBoolean("night_shield", false);
                prefs.edit().putBoolean("night_shield", next).apply();
                if (nightShield != null) {
                    nightShield.setVisibility(next ? View.VISIBLE : View.GONE);
                }
                Toast.makeText(MainActivity.this,
                        next ? "Night Shield on" : "Night Shield off",
                        Toast.LENGTH_SHORT).show();
            }
        });
        addMenuRow(list, "Theme", themeLabel() + " - tap to change", new Runnable() {
            @Override public void run() { showThemePicker(); }
        });
        addMenuRow(list, "Search Engine", searchEngineLabel() + " - tap to change", new Runnable() {
            @Override public void run() { showSearchEnginePicker(); }
        });
        addMenuRow(list, "Extensions", enabledExtensionCount() + " enabled - tap to manage", new Runnable() {
            @Override public void run() { showExtensions(); }
        });
        addMenuRow(list, "Bookmarks", null, new Runnable() {
            @Override public void run() { showSavedList(true); }
        });
        addMenuRow(list, "History", null, new Runnable() {
            @Override public void run() { showSavedList(false); }
        });
        addMenuRow(list, "Find in Page", null, new Runnable() {
            @Override public void run() { showFindDialog(); }
        });
        addMenuRow(list, "Share Page", null, new Runnable() {
            @Override public void run() { shareCurrentPage(); }
        });
        addMenuRow(list, "Desktop Site: " + (desktopMode ? "On" : "Off"), null, new Runnable() {
            @Override public void run() {
                desktopMode = !desktopMode;
                prefs.edit().putBoolean("desktop", desktopMode).apply();
                for (Tab tab : tabs) applyUserAgent(tab);
                Tab cur = currentTab();
                if (cur != null && !cur.isHome) cur.webView.reload();
                Toast.makeText(MainActivity.this,
                        "Desktop site " + (desktopMode ? "on" : "off"), Toast.LENGTH_SHORT).show();
            }
        });
        addMenuRow(list, "Downloads", null, new Runnable() {
            @Override public void run() {
                try {
                    startActivity(new Intent(DownloadManager.ACTION_VIEW_DOWNLOADS));
                } catch (Exception e) {
                    Toast.makeText(MainActivity.this, "Downloads are in your Downloads folder",
                            Toast.LENGTH_SHORT).show();
                }
            }
        });
        addMenuRow(list, "Settings",
                searchEngineLabel() + " - text size, shortcuts, privacy",
                new Runnable() {
            @Override public void run() { showSettings(); }
        });
        addMenuRow(list, "About FUR-B", "Version 2.6.0 - Fast. Private. Beautiful.",
                new Runnable() {
            @Override public void run() {
                new AlertDialog.Builder(MainActivity.this)
                        .setTitle("FUR-B")
                        .setMessage("Version 2.6.0 - Fast. Private. Beautiful.\n\n"
                                + "Tabs with groups, private tabs and split screen; "
                                + "floating search suggestions; Brave by default plus "
                                + "14 more search engines incl. SearXNG; custom JS/CSS "
                                + "extensions; reader mode, dark web, translate and "
                                + "collections; privacy dashboard and settings; voice "
                                + "search, AI chat, developer tools, password vault, "
                                + "live cricket, price watch, offline pages, screenshot, "
                                + "wallpaper and picture-in-picture.\n\n"
                                + "Everything stays on this device - no account, no "
                                + "server. Extensions install from .crx/.zip/.js/.css files, URL, "
                                + "gallery or your own code; their content scripts run on "
                                + "matching pages. Honest limit: background/service-worker "
                                + "parts of Chrome extensions cannot run in Android WebView, "
                                + "and price checks run when the app opens, not from a "
                                + "server in the background.")
                        .setPositiveButton("OK", null)
                        .show();
            }
        });
    }

    private void addMenuRow(LinearLayout list, String label, String detail,
                            final Runnable action) {
        TextView row = sheetRow(label, detail);
        row.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                hideOverlay();
                action.run();
            }
        });
        list.addView(row);
    }

    private void showSavedList(final boolean bookmarks) {
        final JSONArray items = loadSaved(bookmarks ? "bookmarks" : "history");
        LinearLayout sheet = overlaySheet(bookmarks ? "Bookmarks" : "History");
        if (items.length() == 0) {
            TextView empty = text(bookmarks
                    ? "No bookmarks yet. Tap the star to save a page."
                    : "No history yet.",
                    13.5f, MUTED, false);
            empty.setPadding(dp(4), dp(6), dp(4), dp(14));
            sheet.addView(empty);
            return;
        }
        ScrollView scroll = new ScrollView(this);
        LinearLayout list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        scroll.addView(list);
        sheet.addView(scroll, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(360)));

        for (int i = 0; i < items.length(); i++) {
            JSONObject item = items.optJSONObject(i);
            if (item == null) continue;
            final String title = item.optString("title", "Page");
            final String url = item.optString("url", "");
            if (url.length() == 0) continue;
            TextView row = sheetRow(title, url);
            row.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    hideOverlay();
                    loadInCurrentTab(url);
                }
            });
            final int itemIndex = i;
            row.setOnLongClickListener(new View.OnLongClickListener() {
                @Override public boolean onLongClick(View v) {
                    JSONArray next = new JSONArray();
                    for (int j = 0; j < items.length(); j++) {
                        if (j != itemIndex) next.put(items.opt(j));
                    }
                    saveSaved(bookmarks ? "bookmarks" : "history", next);
                    Toast.makeText(MainActivity.this, "Removed",
                            Toast.LENGTH_SHORT).show();
                    showSavedList(bookmarks);
                    return true;
                }
            });
            list.addView(row);
        }
        TextView hint = text("Long-press an item to remove it.", 11.5f, MUTED, false);
        hint.setPadding(dp(4), dp(4), dp(4), 0);
        sheet.addView(hint);
    }

    private void showFindDialog() {
        final Tab t = currentTab();
        if (t == null || t.isHome) {
            Toast.makeText(this, "Open a page first", Toast.LENGTH_SHORT).show();
            return;
        }
        final EditText input = new EditText(this);
        input.setHint("Find in page");
        input.setSingleLine(true);
        new AlertDialog.Builder(this)
                .setTitle("Find in Page")
                .setView(input)
                .setPositiveButton("Find", new android.content.DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(android.content.DialogInterface dialog, int which) {
                        String q = input.getText().toString().trim();
                        if (q.length() > 0) {
                            t.webView.findAllAsync(q);
                            t.webView.findNext(true);
                        }
                    }
                })
                .setNegativeButton("Close", new android.content.DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(android.content.DialogInterface dialog, int which) {
                        t.webView.clearMatches();
                    }
                })
                .show();
    }

    private void shareCurrentPage() {
        Tab t = currentTab();
        if (t == null || t.isHome) {
            Toast.makeText(this, "Open a page first", Toast.LENGTH_SHORT).show();
            return;
        }
        Intent share = new Intent(Intent.ACTION_SEND);
        share.setType("text/plain");
        share.putExtra(Intent.EXTRA_SUBJECT, t.title);
        share.putExtra(Intent.EXTRA_TEXT, t.title + "\n" + t.url);
        try {
            startActivity(Intent.createChooser(share, "Share page"));
        } catch (ActivityNotFoundException e) {
            Toast.makeText(this, "No app to share with", Toast.LENGTH_SHORT).show();
        }
    }


    // ---------- Part 3: Privacy Dashboard + Settings ----------

    private String upgradeHttps(String url) {
        if (url != null && url.startsWith("http://")
                && prefs.getBoolean("https_only", false)) {
            return "https://" + url.substring(7);
        }
        return url;
    }

    private void confirmAction(String title, String message, final Runnable action) {
        new AlertDialog.Builder(this)
                .setTitle(title)
                .setMessage(message)
                .setPositiveButton("Yes, clear", new android.content.DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(android.content.DialogInterface dialog, int which) {
                        action.run();
                    }
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void clearHistoryData() {
        prefs.edit().remove("history").apply();
        for (Tab t : tabs) t.webView.clearHistory();
    }

    private void clearCookiesAndSiteData() {
        try {
            CookieManager.getInstance().removeAllCookies(null);
            CookieManager.getInstance().flush();
            WebStorage.getInstance().deleteAllData();
            for (Tab t : tabs) t.webView.clearFormData();
        } catch (Exception ignored) { }
    }

    private void clearCacheData() {
        for (Tab t : tabs) t.webView.clearCache(true);
    }

    private void refreshHomeViews() {
        for (Tab t : tabs) {
            t.container.removeView(t.homeView);
            t.homeView = buildHomeView(t);
            t.container.addView(t.homeView, new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT));
            updateTabUi(t);
        }
    }

    private LinearLayout sheetList(LinearLayout sheet, int heightDp) {
        ScrollView scroll = new ScrollView(this);
        LinearLayout list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        scroll.addView(list);
        sheet.addView(scroll, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(heightDp)));
        return list;
    }

    private void sectionLabel(LinearLayout list, String label) {
        TextView t = text(label, 12, GREEN, true);
        t.setPadding(dp(4), dp(14), 0, dp(8));
        list.addView(t);
    }

    private String onOff(boolean on) { return on ? "On" : "Off"; }

    private void showPrivacyDashboard() {
        LinearLayout sheet = overlaySheet("Privacy Dashboard");
        LinearLayout list = sheetList(sheet, 470);

        // Hero: blocked counter.
        LinearLayout hero = new LinearLayout(this);
        hero.setOrientation(LinearLayout.VERTICAL);
        hero.setGravity(Gravity.CENTER);
        hero.setBackground(rounded(0xFFE7F6EC, 16));
        hero.setPadding(dp(16), dp(18), dp(16), dp(18));
        LinearLayout.LayoutParams heroLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        heroLp.setMargins(0, 0, 0, dp(7));
        hero.setLayoutParams(heroLp);
        TextView big = text(String.valueOf(totalBlockedCount), 34, GREEN, true);
        big.setGravity(Gravity.CENTER);
        hero.addView(big);
        TextView heroLabel = text("ads & trackers blocked in total\n"
                + blockedCount + " blocked this session  ·  "
                + BLOCKED_HOSTS.size() + " known ad/tracker hosts",
                12.5f, MUTED, false);
        heroLabel.setGravity(Gravity.CENTER);
        hero.addView(heroLabel);
        list.addView(hero);

        int privateTabs = 0;
        for (Tab t : tabs) if (t.isPrivate) privateTabs++;
        TextView stats = sheetRow("Your data on this device",
                loadSaved("history").length() + " history pages  ·  "
                + loadSaved("bookmarks").length() + " bookmarks  ·  "
                + collectionCount() + " collections\n"
                + tabs.size() + " open tabs (" + privateTabs + " private)  ·  "
                + enabledExtensionCount() + " extensions enabled");
        list.addView(stats);

        sectionLabel(list, "PROTECTION");
        addMenuRow(list, "Ad & Tracker Blocking: " + onOff(adBlockEnabled),
                "Blocks known ad and tracking hosts while pages load",
                new Runnable() {
            @Override public void run() {
                adBlockEnabled = !adBlockEnabled;
                prefs.edit().putBoolean("adblock", adBlockEnabled).apply();
                refreshHomeViews();
                showPrivacyDashboard();
            }
        });
        addMenuRow(list, "Block Third-Party Cookies: "
                        + onOff(prefs.getBoolean("block_3p_cookies", false)),
                "Stops other sites tracking you here. Embedded logins or comments may break.",
                new Runnable() {
            @Override public void run() {
                boolean next = !prefs.getBoolean("block_3p_cookies", false);
                prefs.edit().putBoolean("block_3p_cookies", next).apply();
                for (Tab t : tabs) {
                    try {
                        CookieManager.getInstance().setAcceptThirdPartyCookies(
                                t.webView, !t.isPrivate && !next);
                    } catch (Exception ignored) { }
                }
                showPrivacyDashboard();
            }
        });
        addMenuRow(list, "HTTPS-Only Mode: " + onOff(prefs.getBoolean("https_only", false)),
                "Upgrades http:// addresses to https:// automatically",
                new Runnable() {
            @Override public void run() {
                prefs.edit().putBoolean("https_only",
                        !prefs.getBoolean("https_only", false)).apply();
                showPrivacyDashboard();
            }
        });
        addMenuRow(list, "Clear Data on Exit: "
                        + onOff(prefs.getBoolean("clear_on_exit", false)),
                "Clears history, cookies and open tabs when FUR-B closes normally. "
                + "Android may skip this if the app is force-stopped.",
                new Runnable() {
            @Override public void run() {
                prefs.edit().putBoolean("clear_on_exit",
                        !prefs.getBoolean("clear_on_exit", false)).apply();
                showPrivacyDashboard();
            }
        });

        sectionLabel(list, "CLEAR DATA");
        addMenuRow(list, "Clear History", null, new Runnable() {
            @Override public void run() {
                confirmAction("Clear History?",
                        "All saved browsing history will be deleted. "
                        + "Bookmarks and collections stay.",
                        new Runnable() {
                    @Override public void run() {
                        clearHistoryData();
                        Toast.makeText(MainActivity.this, "History cleared",
                                Toast.LENGTH_SHORT).show();
                        showPrivacyDashboard();
                    }
                });
            }
        });
        addMenuRow(list, "Clear Cookies & Site Data",
                "You will be signed out of websites", new Runnable() {
            @Override public void run() {
                confirmAction("Clear Cookies & Site Data?",
                        "Cookies and website storage will be deleted and you "
                        + "will be signed out of websites.",
                        new Runnable() {
                    @Override public void run() {
                        clearCookiesAndSiteData();
                        Toast.makeText(MainActivity.this,
                                "Cookies & site data cleared", Toast.LENGTH_SHORT).show();
                        showPrivacyDashboard();
                    }
                });
            }
        });
        addMenuRow(list, "Clear Cache", "Frees space; pages may load slower once",
                new Runnable() {
            @Override public void run() {
                clearCacheData();
                Toast.makeText(MainActivity.this, "Cache cleared",
                        Toast.LENGTH_SHORT).show();
                showPrivacyDashboard();
            }
        });
        addMenuRow(list, "Clear All Browsing Data",
                "History, cookies, cache and open tabs. Bookmarks, collections, "
                + "extensions and settings stay.", new Runnable() {
            @Override public void run() {
                confirmAction("Clear All Browsing Data?",
                        "History, cookies, cache and open tabs will be cleared. "
                        + "Bookmarks, collections, extensions and settings stay.",
                        new Runnable() {
                    @Override public void run() {
                        clearHistoryData();
                        clearCookiesAndSiteData();
                        clearCacheData();
                        prefs.edit().remove("openTabs").apply();
                        while (tabs.size() > 1) closeTab(tabs.size() - 1);
                        loadInCurrentTab(HOME_URL);
                        Toast.makeText(MainActivity.this,
                                "Browsing data cleared", Toast.LENGTH_SHORT).show();
                        showPrivacyDashboard();
                    }
                });
            }
        });

        TextView note = text("Private tabs do not save history, and cookies are "
                + "refused while a private tab is open. Websites and your network "
                + "can still see your IP address - private mode is not a VPN.",
                11.5f, MUTED, false);
        note.setPadding(dp(4), dp(12), dp(4), dp(4));
        list.addView(note);
    }

    private void showSettings() {
        LinearLayout sheet = overlaySheet("Settings");
        LinearLayout list = sheetList(sheet, 470);

        sectionLabel(list, "SEARCH");
        addMenuRow(list, "Search Engine", searchEngineLabel() + " - tap to change",
                new Runnable() {
            @Override public void run() { showSearchEnginePicker(); }
        });

        sectionLabel(list, "APPEARANCE");
        addMenuRow(list, "Theme", themeLabel() + " - tap to change", new Runnable() {
            @Override public void run() { showThemePicker(); }
        });
        addMenuRow(list, "Text Size", prefs.getInt("text_zoom", 100) + "% - tap to change",
                new Runnable() {
            @Override public void run() { showTextSizePicker(); }
        });
        addMenuRow(list, "Homepage Shortcuts: "
                        + onOff(prefs.getBoolean("show_shortcuts", true)),
                "Speed-dial tiles on the home page", new Runnable() {
            @Override public void run() {
                prefs.edit().putBoolean("show_shortcuts",
                        !prefs.getBoolean("show_shortcuts", true)).apply();
                refreshHomeViews();
                showSettings();
            }
        });
        addMenuRow(list, "Night Shield: " + onOff(prefs.getBoolean("night_shield", false)),
                "Warm eye filter over pages", new Runnable() {
            @Override public void run() {
                boolean next = !prefs.getBoolean("night_shield", false);
                prefs.edit().putBoolean("night_shield", next).apply();
                if (nightShield != null) {
                    nightShield.setVisibility(next ? View.VISIBLE : View.GONE);
                }
                showSettings();
            }
        });

        sectionLabel(list, "BROWSING");
        addMenuRow(list, "Desktop Site: " + onOff(desktopMode), null, new Runnable() {
            @Override public void run() {
                desktopMode = !desktopMode;
                prefs.edit().putBoolean("desktop", desktopMode).apply();
                for (Tab tab : tabs) applyUserAgent(tab);
                Tab cur = currentTab();
                if (cur != null && !cur.isHome) cur.webView.reload();
                showSettings();
            }
        });
        addMenuRow(list, "Data Saver: " + onOff(prefs.getBoolean("data_saver", false)),
                "Blocks images to save mobile data", new Runnable() {
            @Override public void run() {
                boolean next = !prefs.getBoolean("data_saver", false);
                prefs.edit().putBoolean("data_saver", next).apply();
                for (Tab t : tabs) {
                    t.webView.getSettings().setLoadsImagesAutomatically(!next);
                }
                Tab cur = currentTab();
                if (cur != null && !cur.isHome) cur.webView.reload();
                showSettings();
            }
        });
        addMenuRow(list, "Swipe Address Bar for Tabs: "
                        + onOff(prefs.getBoolean("swipe_tabs", true)),
                "Swipe left or right on the address bar to switch tabs",
                new Runnable() {
            @Override public void run() {
                prefs.edit().putBoolean("swipe_tabs",
                        !prefs.getBoolean("swipe_tabs", true)).apply();
                showSettings();
            }
        });
        addMenuRow(list, "Pull to Refresh: "
                        + onOff(prefs.getBoolean("pull_refresh", true)),
                "Pull down at the top of a page to reload it", new Runnable() {
            @Override public void run() {
                prefs.edit().putBoolean("pull_refresh",
                        !prefs.getBoolean("pull_refresh", true)).apply();
                showSettings();
            }
        });
        addMenuRow(list, "Home Wallpaper",
                wallpaperFile().exists() ? "Your photo - tap to change or remove"
                        : "Use your photo as the home background", new Runnable() {
            @Override public void run() { showWallpaperOptions(); }
        });
        addMenuRow(list, "Restore Tabs on Startup: "
                        + onOff(prefs.getBoolean("restore_tabs", true)),
                "Reopen your tabs when FUR-B starts", new Runnable() {
            @Override public void run() {
                prefs.edit().putBoolean("restore_tabs",
                        !prefs.getBoolean("restore_tabs", true)).apply();
                showSettings();
            }
        });
        addMenuRow(list, "Downloads", "Open the system Downloads list", new Runnable() {
            @Override public void run() {
                try {
                    startActivity(new Intent(DownloadManager.ACTION_VIEW_DOWNLOADS));
                } catch (Exception e) {
                    Toast.makeText(MainActivity.this,
                            "Downloads are in your Downloads folder",
                            Toast.LENGTH_SHORT).show();
                }
            }
        });

        sectionLabel(list, "PRIVACY");
        addMenuRow(list, "Privacy Dashboard",
                totalBlockedCount + " ads/trackers blocked in total",
                new Runnable() {
            @Override public void run() { showPrivacyDashboard(); }
        });
        addMenuRow(list, "Ad & Tracker Blocking: " + onOff(adBlockEnabled), null,
                new Runnable() {
            @Override public void run() {
                adBlockEnabled = !adBlockEnabled;
                prefs.edit().putBoolean("adblock", adBlockEnabled).apply();
                refreshHomeViews();
                showSettings();
            }
        });
        addMenuRow(list, "Clear Data on Exit: "
                        + onOff(prefs.getBoolean("clear_on_exit", false)),
                "History, cookies and open tabs, when FUR-B closes normally",
                new Runnable() {
            @Override public void run() {
                prefs.edit().putBoolean("clear_on_exit",
                        !prefs.getBoolean("clear_on_exit", false)).apply();
                showSettings();
            }
        });

        sectionLabel(list, "ABOUT");
        TextView about = sheetRow("FUR-B 2.6.0",
                "Fast. Private. Beautiful. All settings and data stay on this device.");
        list.addView(about);
    }

    private void showTextSizePicker() {
        LinearLayout sheet = overlaySheet("Text Size");
        LinearLayout list = sheetList(sheet, 330);
        final int[] sizes = {85, 100, 115, 130, 150};
        final String[] labels = {"Small", "Normal", "Large", "Extra Large", "Huge"};
        int current = prefs.getInt("text_zoom", 100);
        for (int i = 0; i < sizes.length; i++) {
            final int size = sizes[i];
            addMenuRow(list, (size == current ? "●  " : "○  ") + labels[i],
                    size + "%", new Runnable() {
                @Override public void run() {
                    prefs.edit().putInt("text_zoom", size).apply();
                    for (Tab t : tabs) t.webView.getSettings().setTextZoom(size);
                    Toast.makeText(MainActivity.this,
                            "Text size " + size + "%", Toast.LENGTH_SHORT).show();
                    showSettings();
                }
            });
        }
        TextView note = text("Applies to web pages right away. Some sites "
                + "fix their own text size and may not change.",
                11.5f, MUTED, false);
        note.setPadding(dp(4), dp(8), dp(4), dp(4));
        list.addView(note);
    }

    // ---------- Part 2: Reader, Dark Web toggle, Translate, Collections ----------

    private boolean isExtensionEnabled(String id) {
        JSONArray items = loadExtensions();
        for (int i = 0; i < items.length(); i++) {
            JSONObject item = items.optJSONObject(i);
            if (item != null && id.equals(item.optString("id"))) {
                return item.optBoolean("enabled", false);
            }
        }
        return false;
    }

    private void setExtensionEnabled(String id, boolean enabled) {
        JSONArray items = loadExtensions();
        for (int i = 0; i < items.length(); i++) {
            JSONObject item = items.optJSONObject(i);
            if (item != null && id.equals(item.optString("id"))) {
                try { item.put("enabled", enabled); } catch (Exception ignored) { }
            }
        }
        saveSaved("extensions", items);
    }

    private void showReaderMode() {
        final Tab t = currentTab();
        if (t == null || t.isHome) {
            Toast.makeText(this, "Open an article page first", Toast.LENGTH_SHORT).show();
            return;
        }
        Toast.makeText(this, "Preparing Reader Mode...", Toast.LENGTH_SHORT).show();
        String js = "(function(){try{"
                + "var root=document.querySelector('article')||document.querySelector('main')||document.body;"
                + "var clone=root.cloneNode(true);"
                + "clone.querySelectorAll('script,style,nav,footer,header,aside,form,iframe,noscript,svg,button')"
                + ".forEach(function(e){e.remove()});"
                + "var parts=[];"
                + "clone.querySelectorAll('h1,h2,h3,p,li,blockquote,pre').forEach(function(e){"
                + "var tx=(e.innerText||e.textContent||'').replace(/\\s+/g,' ').trim();"
                + "var min=e.tagName.charAt(0)=='H'?3:40;"
                + "if(tx.length>=min&&parts.indexOf(tx)<0)parts.push(tx)});"
                + "var body=parts.join('\\n\\n');"
                + "if(body.length<200){body=(clone.innerText||clone.textContent||'')"
                + ".replace(/\\n{3,}/g,'\\n\\n').trim()}"
                + "return JSON.stringify({title:document.title||'',text:body,url:location.href});"
                + "}catch(e){return JSON.stringify({title:document.title||'',text:'',url:location.href})}})()";
        t.webView.evaluateJavascript(js, new ValueCallback<String>() {
            @Override public void onReceiveValue(String value) {
                try {
                    String json = new JSONArray("[" + value + "]").optString(0, "");
                    JSONObject data = new JSONObject(json);
                    String body = data.optString("text", "").trim();
                    if (body.length() < 200) {
                        Toast.makeText(MainActivity.this,
                                "Not enough readable text on this page for Reader Mode",
                                Toast.LENGTH_LONG).show();
                        return;
                    }
                    String title = data.optString("title", t.title);
                    if (title.trim().length() == 0) title = t.title;
                    showReader(title.trim(), body, data.optString("url", t.url));
                } catch (Exception e) {
                    Toast.makeText(MainActivity.this,
                            "Reader Mode could not read this page", Toast.LENGTH_LONG).show();
                }
            }
        });
    }

    private void showReader(final String title, final String body, final String url) {
        final boolean dark = prefs.getBoolean("reader_dark", false);
        final int size = Math.max(14, Math.min(24, prefs.getInt("reader_text_size", 17)));
        LinearLayout sheet = overlaySheet("Reader Mode");
        sheet.setBackground(rounded(dark ? 0xFF0D1117 : Color.WHITE, 20));

        TextView heading = text(title, 20, dark ? Color.WHITE : INK, true);
        heading.setPadding(dp(2), 0, dp(2), dp(4));
        sheet.addView(heading);
        TextView source = text(url, 11.5f, dark ? 0xFF9FB3C8 : MUTED, false);
        source.setSingleLine(true);
        source.setPadding(dp(2), 0, dp(2), dp(10));
        sheet.addView(source);

        LinearLayout controls = new LinearLayout(this);
        controls.setOrientation(LinearLayout.HORIZONTAL);
        String[] labels = {"A-", "A+", dark ? "Light" : "Dark", "Share", "Close"};
        for (int i = 0; i < labels.length; i++) {
            final int action = i;
            TextView button = sheetRow(labels[i], null);
            button.setGravity(Gravity.CENTER);
            button.setTextColor(dark ? Color.WHITE : INK);
            button.setBackground(rounded(dark ? 0xFF1B2635 : BG, 12));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            lp.setMargins(i == 0 ? 0 : dp(3), 0, i == labels.length - 1 ? 0 : dp(3), dp(8));
            button.setLayoutParams(lp);
            button.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    if (action == 0) {
                        prefs.edit().putInt("reader_text_size", Math.max(14, size - 1)).apply();
                        showReader(title, body, url);
                    } else if (action == 1) {
                        prefs.edit().putInt("reader_text_size", Math.min(24, size + 1)).apply();
                        showReader(title, body, url);
                    } else if (action == 2) {
                        prefs.edit().putBoolean("reader_dark", !dark).apply();
                        showReader(title, body, url);
                    } else if (action == 3) {
                        Intent share = new Intent(Intent.ACTION_SEND);
                        share.setType("text/plain");
                        share.putExtra(Intent.EXTRA_SUBJECT, title);
                        share.putExtra(Intent.EXTRA_TEXT, title + "\n" + url + "\n\n" + body);
                        try {
                            startActivity(Intent.createChooser(share, "Share article"));
                        } catch (ActivityNotFoundException e) {
                            Toast.makeText(MainActivity.this, "No app to share with",
                                    Toast.LENGTH_SHORT).show();
                        }
                    } else {
                        hideOverlay();
                    }
                }
            });
            controls.addView(button);
        }
        sheet.addView(controls);

        ScrollView scroll = new ScrollView(this);
        TextView article = text(body, size, dark ? 0xFFE6EDF3 : INK, false);
        article.setLineSpacing(dp(4), 1.25f);
        article.setTextIsSelectable(true);
        article.setPadding(dp(4), dp(4), dp(4), dp(20));
        scroll.addView(article);
        sheet.addView(scroll, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(430)));
    }

    private void showTranslatePicker() {
        final Tab t = currentTab();
        if (t == null || t.isHome || t.url == null || !t.url.startsWith("http")) {
            Toast.makeText(this, "Open a web page first", Toast.LENGTH_SHORT).show();
            return;
        }
        final String[][] languages = {
            {"Bangla", "bn"}, {"English", "en"}, {"Hindi", "hi"}, {"Urdu", "ur"},
            {"Arabic", "ar"}, {"Spanish", "es"}, {"French", "fr"}, {"German", "de"},
            {"Japanese", "ja"}, {"Korean", "ko"}, {"Chinese (Simplified)", "zh-CN"},
            {"Russian", "ru"}, {"Portuguese", "pt"}, {"Indonesian", "id"}, {"Turkish", "tr"}
        };
        LinearLayout sheet = overlaySheet("Translate Page");
        TextView note = text("Opens a translated copy in a new tab through Google Translate. "
                + "Your original tab stays unchanged. Some sites may block translation.",
                12, MUTED, false);
        note.setPadding(dp(2), 0, dp(2), dp(12));
        sheet.addView(note);
        ScrollView scroll = new ScrollView(this);
        LinearLayout list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        scroll.addView(list);
        sheet.addView(scroll, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(380)));
        for (int i = 0; i < languages.length; i++) {
            final String name = languages[i][0];
            final String code = languages[i][1];
            TextView row = sheetRow(name, null);
            row.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    String translated = translatedUrl(t.url, code);
                    if (translated == null) {
                        Toast.makeText(MainActivity.this,
                                "This page cannot be translated", Toast.LENGTH_SHORT).show();
                        return;
                    }
                    hideOverlay();
                    newTab(translated, t.isPrivate);
                    showTab(tabs.size() - 1);
                    Toast.makeText(MainActivity.this,
                            "Translating to " + name + "...", Toast.LENGTH_SHORT).show();
                }
            });
            list.addView(row);
        }
    }

    private String translatedUrl(String pageUrl, String languageCode) {
        try {
            Uri uri = Uri.parse(pageUrl);
            String host = uri.getHost();
            if (host == null || host.length() == 0) return null;
            String translatedHost = host.replace("-", "--").replace(".", "-")
                    + ".translate.goog";
            Uri.Builder builder = new Uri.Builder()
                    .scheme("https")
                    .authority(translatedHost)
                    .path(uri.getPath() == null || uri.getPath().length() == 0
                            ? "/" : uri.getPath());
            if (uri.getQuery() != null && uri.getQuery().length() > 0) {
                builder.encodedQuery(uri.getQuery());
            }
            builder.appendQueryParameter("_x_tr_sl", "auto");
            builder.appendQueryParameter("_x_tr_tl", languageCode);
            builder.appendQueryParameter("_x_tr_hl", "en");
            return builder.build().toString();
        } catch (Exception e) {
            return null;
        }
    }

    // Collections are stored only on this device (SharedPreferences).
    // Shape: [{id, name, created, items:[{title, url, added}]}]

    private JSONArray loadCollections() {
        return loadSaved("collections");
    }

    private int collectionCount() {
        return loadCollections().length();
    }

    private void showCollections() {
        final JSONArray collections = loadCollections();
        LinearLayout sheet = overlaySheet("Collections");
        TextView note = text("Save pages into named collections, kept on this device. "
                + "Tap a collection to open it. Long-press to delete it.",
                12, MUTED, false);
        note.setPadding(dp(2), 0, dp(2), dp(12));
        sheet.addView(note);

        TextView add = sheetRow("+  New Collection", null);
        add.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                showNewCollectionDialog(null);
            }
        });
        sheet.addView(add);

        if (collections.length() == 0) {
            TextView empty = text("No collections yet. Create one, then use "
                    + "Menu > Add to Collection on any page.",
                    13.5f, MUTED, false);
            empty.setPadding(dp(4), dp(8), dp(4), dp(14));
            sheet.addView(empty);
            return;
        }
        ScrollView scroll = new ScrollView(this);
        LinearLayout list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        scroll.addView(list);
        sheet.addView(scroll, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(340)));
        for (int i = 0; i < collections.length(); i++) {
            final int index = i;
            JSONObject collection = collections.optJSONObject(i);
            if (collection == null) continue;
            JSONArray items = collection.optJSONArray("items");
            int count = items == null ? 0 : items.length();
            TextView row = sheetRow(collection.optString("name", "Collection"),
                    count + (count == 1 ? " page" : " pages"));
            row.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) { showCollectionDetail(index); }
            });
            row.setOnLongClickListener(new View.OnLongClickListener() {
                @Override public boolean onLongClick(View v) {
                    confirmDeleteCollection(index);
                    return true;
                }
            });
            list.addView(row);
        }
    }

    private void showNewCollectionDialog(final String[] pageToAdd) {
        final EditText input = new EditText(this);
        input.setHint("Collection name, e.g. Study, News, Shopping");
        input.setSingleLine(true);
        new AlertDialog.Builder(this)
                .setTitle("New Collection")
                .setView(input)
                .setPositiveButton("Create",
                        new android.content.DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(android.content.DialogInterface dialog, int which) {
                        String name = input.getText().toString().trim();
                        if (name.length() == 0) {
                            Toast.makeText(MainActivity.this,
                                    "Give the collection a name", Toast.LENGTH_SHORT).show();
                            return;
                        }
                        try {
                            JSONArray collections = loadCollections();
                            JSONObject collection = new JSONObject();
                            collection.put("id", "col-" + System.currentTimeMillis());
                            collection.put("name", name);
                            collection.put("created", System.currentTimeMillis());
                            collection.put("items", new JSONArray());
                            collections.put(collection);
                            saveSaved("collections", collections);
                            int index = collections.length() - 1;
                            if (pageToAdd != null) {
                                addPageToCollection(index, pageToAdd[0], pageToAdd[1]);
                            } else {
                                Toast.makeText(MainActivity.this,
                                        "Collection created: " + name,
                                        Toast.LENGTH_SHORT).show();
                                showCollectionDetail(index);
                            }
                        } catch (Exception e) {
                            Toast.makeText(MainActivity.this,
                                    "Could not create collection", Toast.LENGTH_SHORT).show();
                        }
                    }
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void showAddToCollection() {
        Tab t = currentTab();
        if (t == null || t.isHome || t.url == null || !t.url.startsWith("http")) {
            Toast.makeText(this, "Open a web page first", Toast.LENGTH_SHORT).show();
            return;
        }
        if (t.isPrivate) {
            Toast.makeText(this, "Pages from private tabs are not saved to Collections",
                    Toast.LENGTH_LONG).show();
            return;
        }
        final String[] page = {t.title, t.url};
        final JSONArray collections = loadCollections();
        LinearLayout sheet = overlaySheet("Add to Collection");
        TextView current = text(t.title + "\n" + t.url, 12.5f, MUTED, false);
        current.setPadding(dp(2), 0, dp(2), dp(12));
        sheet.addView(current);
        TextView add = sheetRow("+  New Collection", "Create one and add this page");
        add.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { showNewCollectionDialog(page); }
        });
        sheet.addView(add);
        ScrollView scroll = new ScrollView(this);
        LinearLayout list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        scroll.addView(list);
        sheet.addView(scroll, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(300)));
        for (int i = 0; i < collections.length(); i++) {
            final int index = i;
            JSONObject collection = collections.optJSONObject(i);
            if (collection == null) continue;
            JSONArray items = collection.optJSONArray("items");
            int count = items == null ? 0 : items.length();
            TextView row = sheetRow(collection.optString("name", "Collection"),
                    count + (count == 1 ? " page" : " pages"));
            row.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    addPageToCollection(index, page[0], page[1]);
                }
            });
            list.addView(row);
        }
    }

    private void addPageToCollection(int index, String title, String url) {
        try {
            JSONArray collections = loadCollections();
            JSONObject collection = collections.optJSONObject(index);
            if (collection == null) return;
            JSONArray items = collection.optJSONArray("items");
            if (items == null) {
                items = new JSONArray();
                collection.put("items", items);
            }
            for (int i = 0; i < items.length(); i++) {
                JSONObject item = items.optJSONObject(i);
                if (item != null && url.equals(item.optString("url"))) {
                    Toast.makeText(this, "Already in " + collection.optString("name"),
                            Toast.LENGTH_SHORT).show();
                    showCollectionDetail(index);
                    return;
                }
            }
            JSONObject item = new JSONObject();
            item.put("title", title == null || title.trim().length() == 0 ? url : title.trim());
            item.put("url", url);
            item.put("added", System.currentTimeMillis());
            items.put(item);
            saveSaved("collections", collections);
            Toast.makeText(this, "Added to " + collection.optString("name"),
                    Toast.LENGTH_SHORT).show();
            showCollectionDetail(index);
        } catch (Exception e) {
            Toast.makeText(this, "Could not add page", Toast.LENGTH_SHORT).show();
        }
    }

    private void showCollectionDetail(final int index) {
        JSONArray collections = loadCollections();
        JSONObject collection = collections.optJSONObject(index);
        if (collection == null) {
            showCollections();
            return;
        }
        final String name = collection.optString("name", "Collection");
        JSONArray items = collection.optJSONArray("items");
        final int count = items == null ? 0 : items.length();
        LinearLayout sheet = overlaySheet(name);

        LinearLayout actions = new LinearLayout(this);
        actions.setOrientation(LinearLayout.HORIZONTAL);
        String[] labels = {"Add Page", "Open All", "Rename", "Delete"};
        for (int i = 0; i < labels.length; i++) {
            final int action = i;
            TextView button = sheetRow(labels[i], null);
            button.setGravity(Gravity.CENTER);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            lp.setMargins(i == 0 ? 0 : dp(3), 0, i == labels.length - 1 ? 0 : dp(3), dp(8));
            button.setLayoutParams(lp);
            button.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    if (action == 0) {
                        Tab t = currentTab();
                        if (t == null || t.isHome || t.url == null
                                || !t.url.startsWith("http")) {
                            Toast.makeText(MainActivity.this,
                                    "Open a web page first", Toast.LENGTH_SHORT).show();
                        } else if (t.isPrivate) {
                            Toast.makeText(MainActivity.this,
                                    "Pages from private tabs are not saved to Collections",
                                    Toast.LENGTH_LONG).show();
                        } else {
                            addPageToCollection(index, t.title, t.url);
                        }
                    } else if (action == 1) {
                        openAllInCollection(index);
                    } else if (action == 2) {
                        showRenameCollectionDialog(index, name);
                    } else {
                        confirmDeleteCollection(index);
                    }
                }
            });
            actions.addView(button);
        }
        sheet.addView(actions);

        if (count == 0) {
            TextView empty = text("No pages yet. Open a page, then tap Add Page here "
                    + "or Menu > Add to Collection.",
                    13.5f, MUTED, false);
            empty.setPadding(dp(4), dp(8), dp(4), dp(14));
            sheet.addView(empty);
            return;
        }
        ScrollView scroll = new ScrollView(this);
        LinearLayout list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        scroll.addView(list);
        sheet.addView(scroll, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(360)));
        for (int i = 0; i < count; i++) {
            final int itemIndex = i;
            JSONObject item = items.optJSONObject(i);
            if (item == null) continue;
            final String title = item.optString("title", "Page");
            final String url = item.optString("url", "");
            if (url.length() == 0) continue;
            TextView row = sheetRow(title, url);
            row.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    hideOverlay();
                    loadInCurrentTab(url);
                }
            });
            row.setOnLongClickListener(new View.OnLongClickListener() {
                @Override public boolean onLongClick(View v) {
                    removeFromCollection(index, itemIndex);
                    return true;
                }
            });
            list.addView(row);
        }
        TextView hint = text("Long-press a page to remove it from this collection.",
                11.5f, MUTED, false);
        hint.setPadding(dp(4), dp(4), dp(4), 0);
        sheet.addView(hint);
    }

    private void openAllInCollection(int index) {
        JSONArray collections = loadCollections();
        JSONObject collection = collections.optJSONObject(index);
        if (collection == null) return;
        JSONArray items = collection.optJSONArray("items");
        if (items == null || items.length() == 0) {
            Toast.makeText(this, "This collection is empty", Toast.LENGTH_SHORT).show();
            return;
        }
        int firstNewTab = tabs.size();
        int opened = 0;
        for (int i = 0; i < items.length(); i++) {
            JSONObject item = items.optJSONObject(i);
            if (item == null) continue;
            String url = item.optString("url", "");
            if (url.length() == 0) continue;
            newTab(url, false);
            opened++;
        }
        if (opened == 0) return;
        hideOverlay();
        showTab(firstNewTab);
        Toast.makeText(this, opened + " pages opened in new tabs",
                Toast.LENGTH_SHORT).show();
    }

    private void removeFromCollection(int index, int itemIndex) {
        try {
            JSONArray collections = loadCollections();
            JSONObject collection = collections.optJSONObject(index);
            if (collection == null) return;
            JSONArray items = collection.optJSONArray("items");
            if (items == null) return;
            JSONArray next = new JSONArray();
            for (int i = 0; i < items.length(); i++) {
                if (i != itemIndex) next.put(items.opt(i));
            }
            collection.put("items", next);
            saveSaved("collections", collections);
            Toast.makeText(this, "Removed from collection", Toast.LENGTH_SHORT).show();
            showCollectionDetail(index);
        } catch (Exception e) {
            Toast.makeText(this, "Could not remove page", Toast.LENGTH_SHORT).show();
        }
    }

    private void showRenameCollectionDialog(final int index, String currentName) {
        final EditText input = new EditText(this);
        input.setText(currentName);
        input.setSingleLine(true);
        input.setSelection(input.getText().length());
        new AlertDialog.Builder(this)
                .setTitle("Rename Collection")
                .setView(input)
                .setPositiveButton("Save",
                        new android.content.DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(android.content.DialogInterface dialog, int which) {
                        String name = input.getText().toString().trim();
                        if (name.length() == 0) {
                            Toast.makeText(MainActivity.this,
                                    "Give the collection a name", Toast.LENGTH_SHORT).show();
                            return;
                        }
                        try {
                            JSONArray collections = loadCollections();
                            JSONObject collection = collections.optJSONObject(index);
                            if (collection != null) {
                                collection.put("name", name);
                                saveSaved("collections", collections);
                            }
                            showCollectionDetail(index);
                        } catch (Exception e) {
                            Toast.makeText(MainActivity.this,
                                    "Could not rename collection", Toast.LENGTH_SHORT).show();
                        }
                    }
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void confirmDeleteCollection(final int index) {
        JSONArray collections = loadCollections();
        JSONObject collection = collections.optJSONObject(index);
        if (collection == null) return;
        String name = collection.optString("name", "Collection");
        new AlertDialog.Builder(this)
                .setTitle("Delete Collection")
                .setMessage("Delete \"" + name + "\" and its saved page list? "
                        + "The web pages themselves are not affected.")
                .setPositiveButton("Delete",
                        new android.content.DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(android.content.DialogInterface dialog, int which) {
                        JSONArray current = loadCollections();
                        JSONArray next = new JSONArray();
                        for (int i = 0; i < current.length(); i++) {
                            if (i != index) next.put(current.opt(i));
                        }
                        saveSaved("collections", next);
                        Toast.makeText(MainActivity.this,
                                "Collection deleted", Toast.LENGTH_SHORT).show();
                        showCollections();
                    }
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    // ---------- Bookmarks, history, tab restore ----------

    private JSONArray loadSaved(String key) {
        try {
            String raw = prefs.getString(key, "[]");
            return new JSONArray(raw);
        } catch (Exception e) {
            return new JSONArray();
        }
    }

    private void saveSaved(String key, JSONArray items) {
        prefs.edit().putString(key, items.toString()).apply();
    }

    private boolean isBookmarked(String url) {
        if (url == null || url.length() == 0 || HOME_URL.equals(url)) return false;
        JSONArray items = loadSaved("bookmarks");
        for (int i = 0; i < items.length(); i++) {
            JSONObject item = items.optJSONObject(i);
            if (item != null && url.equals(item.optString("url"))) return true;
        }
        return false;
    }

    private void toggleBookmark() {
        Tab t = currentTab();
        if (t == null || t.isHome || t.url == null || !t.url.startsWith("http")) {
            Toast.makeText(this, "Open a page first", Toast.LENGTH_SHORT).show();
            return;
        }
        if (isBookmarked(t.url)) {
            removeSaved("bookmarks", t.url);
            Toast.makeText(this, "Bookmark removed", Toast.LENGTH_SHORT).show();
        } else {
            JSONArray items = loadSaved("bookmarks");
            JSONObject item = new JSONObject();
            try {
                item.put("title", t.title);
                item.put("url", t.url);
            } catch (Exception ignored) { }
            JSONArray next = new JSONArray();
            next.put(item);
            for (int i = 0; i < items.length() && next.length() < 200; i++) {
                next.put(items.opt(i));
            }
            saveSaved("bookmarks", next);
            Toast.makeText(this, "Bookmark saved", Toast.LENGTH_SHORT).show();
        }
        updateChrome();
    }

    private void addHistory(String title, String url) {
        JSONArray items = loadSaved("history");
        JSONArray next = new JSONArray();
        JSONObject item = new JSONObject();
        try {
            item.put("title", title == null || title.length() == 0 ? url : title);
            item.put("url", url);
        } catch (Exception ignored) { }
        next.put(item);
        for (int i = 0; i < items.length() && next.length() < 200; i++) {
            JSONObject old = items.optJSONObject(i);
            if (old != null && !url.equals(old.optString("url"))) {
                next.put(old);
            }
        }
        saveSaved("history", next);
    }

    private void removeSaved(String key, String url) {
        JSONArray items = loadSaved(key);
        JSONArray next = new JSONArray();
        for (int i = 0; i < items.length(); i++) {
            JSONObject item = items.optJSONObject(i);
            if (item != null && !url.equals(item.optString("url"))) {
                next.put(item);
            }
        }
        saveSaved(key, next);
    }

    private void saveTabs() {
        try {
            JSONArray arr = new JSONArray();
            for (Tab t : tabs) {
                if (t.isPrivate) continue;
                JSONObject item = new JSONObject();
                item.put("url", t.isHome ? HOME_URL : t.url);
                item.put("group", t.group == null ? "" : t.group);
                arr.put(item);
            }
            prefs.edit()
                    .putString("openTabs", arr.toString())
                    .putInt("currentTab", currentIndex)
                    .apply();
        } catch (Exception ignored) { }
    }

    private boolean restoreTabs() {
        try {
            JSONArray arr = new JSONArray(prefs.getString("openTabs", "[]"));
            if (arr.length() == 0) return false;
            for (int i = 0; i < arr.length() && i < 20; i++) {
                JSONObject item = arr.optJSONObject(i);
                String url = item != null ? item.optString("url", HOME_URL)
                        : arr.optString(i, HOME_URL);
                Tab restored = newTab(url == null || url.length() == 0
                        ? HOME_URL : url, false);
                if (item != null) restored.group = item.optString("group", "");
            }
            currentIndex = Math.max(0, Math.min(
                    prefs.getInt("currentTab", 0), tabs.size() - 1));
            return !tabs.isEmpty();
        } catch (Exception e) {
            return false;
        }
    }

    @Override
    protected void onUserLeaveHint() {
        super.onUserLeaveHint();
        if (customFullscreenView != null) enterPip();
    }

    @Override
    public void onPictureInPictureModeChanged(boolean isInPictureInPictureMode) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode);
        int visibility = isInPictureInPictureMode ? View.GONE : View.VISIBLE;
        if (topBar != null) topBar.setVisibility(visibility);
        if (bottomBar != null) bottomBar.setVisibility(visibility);
        if (isInPictureInPictureMode) {
            hideOverlay();
            hideSuggestions();
        }
    }

    @Override
    protected void onPause() {
        saveTabs();
        prefs.edit().putInt("blocked_total", totalBlockedCount).apply();
        for (Tab t : tabs) {
            try { t.webView.onPause(); } catch (Exception ignored) { }
        }
        if (splitWebView != null) {
            try { splitWebView.onPause(); } catch (Exception ignored) { }
        }
        super.onPause();
    }

    @Override
    protected void onResume() {
        super.onResume();
        for (Tab t : tabs) {
            try { t.webView.onResume(); } catch (Exception ignored) { }
        }
        if (splitWebView != null) {
            try { splitWebView.onResume(); } catch (Exception ignored) { }
        }
        updateChrome();
    }

    @Override
    protected void onDestroy() {
        if (prefs != null && prefs.getBoolean("clear_on_exit", false)) {
            try {
                prefs.edit().remove("history").remove("openTabs")
                        .putInt("blocked_total", totalBlockedCount).commit();
                CookieManager.getInstance().removeAllCookies(null);
                CookieManager.getInstance().flush();
                WebStorage.getInstance().deleteAllData();
                for (Tab t : tabs) {
                    t.webView.clearCache(true);
                    t.webView.clearHistory();
                    t.webView.clearFormData();
                }
            } catch (Exception ignored) { }
        }
        for (Tab t : tabs) {
            try {
                t.webView.stopLoading();
                t.webView.destroy();
            } catch (Exception ignored) { }
        }
        tabs.clear();
        if (splitWebView != null) {
            try { splitWebView.stopLoading(); splitWebView.destroy(); }
            catch (Exception ignored) { }
            splitWebView = null;
        }
        super.onDestroy();
    }

    // ---------- Search suggestions (unique floating card UI) ----------
    // Design: a floating rounded card under the toolbar with a green
    // accent edge, grouped rows (direct address, history, bookmarks,
    // web suggestions), each row with its own icon chip. It deliberately
    // does not look like Chrome/Firefox suggestion dropdowns.

    private void hideSuggestions() {
        suggestionToken++;
        if (suggestionPanel != null) {
            suggestionPanel.setVisibility(View.GONE);
            suggestionPanel.removeAllViews();
        }
    }

    private void scheduleSuggestions(final String rawQuery) {
        final String query = rawQuery == null ? "" : rawQuery.trim();
        final int token = ++suggestionToken;
        uiHandler.postDelayed(new Runnable() {
            @Override public void run() {
                if (token != suggestionToken) return;
                showSuggestions(query, null);
                if (query.length() >= 2 && !query.contains("://")) {
                    fetchWebSuggestions(query, token);
                }
            }
        }, 220);
    }

    private void fetchWebSuggestions(final String query, final int token) {
        new Thread(new Runnable() {
            @Override public void run() {
                List<String> results = new ArrayList<String>();
                try {
                    String encoded = URLEncoder.encode(query, "UTF-8");
                    results = fetchSuggestionList(suggestionUrl(encoded), query);
                    if (results.isEmpty()) {
                        // Some engines block or have no public suggestion API
                        // (verified empty from Brave/Bing/Ecosia/Mojeek/Qwant
                        // test calls). Fall back to DuckDuckGo suggestions so
                        // every engine still shows suggestions; the search
                        // itself still goes to the chosen engine.
                        String fallback = "https://duckduckgo.com/ac/?q=" + encoded + "&type=list";
                        if (!fallback.equals(suggestionUrl(encoded))) {
                            results = fetchSuggestionList(fallback, query);
                        }
                    }
                } catch (Exception ignored) { }
                if (results.isEmpty()) return;
                final List<String> finalResults = results;
                uiHandler.post(new Runnable() {
                    @Override public void run() {
                        if (token == suggestionToken
                                && suggestionPanel.getVisibility() == View.VISIBLE) {
                            showSuggestions(query, finalResults);
                        }
                    }
                });
            }
        }).start();
    }

    private List<String> fetchSuggestionList(String requestUrl, String query) {
        List<String> results = new ArrayList<String>();
        HttpURLConnection conn = null;
        try {
            conn = (HttpURLConnection) new URL(requestUrl).openConnection();
            conn.setConnectTimeout(3500);
            conn.setReadTimeout(3500);
            conn.setRequestProperty("User-Agent", "FUR-B/1.3");
            BufferedReader reader = new BufferedReader(
                    new InputStreamReader(conn.getInputStream(), "UTF-8"));
            StringBuilder body = new StringBuilder();
            String line;
            while ((line = reader.readLine()) != null) body.append(line);
            reader.close();
            JSONArray root = new JSONArray(body.toString());
            if (root.length() > 1) {
                JSONArray items = root.optJSONArray(1);
                if (items != null) {
                    for (int i = 0; i < items.length() && results.size() < 6; i++) {
                        Object raw = items.opt(i);
                        String item = raw instanceof JSONArray
                                ? ((JSONArray) raw).optString(0, "")
                                : items.optString(i, "");
                        item = item.trim();
                        if (item.length() > 0 && !item.equalsIgnoreCase(query)) {
                            results.add(item);
                        }
                    }
                }
            }
        } catch (Exception ignored) {
            // Offline or blocked: history/bookmark suggestions still show.
        } finally {
            if (conn != null) conn.disconnect();
        }
        return results;
    }

    private void showSuggestions(String query, List<String> webSuggestions) {
        if (suggestionPanel == null) return;
        suggestionPanel.removeAllViews();

        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackground(roundedStroke(Color.WHITE, LINE, 20));
        card.setElevation(dp(8));
        card.setPadding(dp(8), dp(10), dp(8), dp(8));
        FrameLayout.LayoutParams cardLp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        cardLp.setMargins(dp(12), dp(8), dp(12), dp(12));
        suggestionPanel.addView(card, cardLp);

        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);
        header.setPadding(dp(8), 0, dp(8), dp(6));
        TextView accent = text("▎", 15, GREEN, true);
        TextView heading = text(query.length() == 0 ? "Recent and saved" : "Suggestions",
                12.5f, INK, true);
        TextView engine = text("  \u00b7  " + searchEngineLabel(), 11.5f, MUTED, false);
        header.addView(accent);
        header.addView(heading);
        header.addView(engine);
        card.addView(header);

        ScrollView scroll = new ScrollView(this);
        suggestionList = new LinearLayout(this);
        suggestionList.setOrientation(LinearLayout.VERTICAL);
        scroll.addView(suggestionList);
        card.addView(scroll, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(330)));

        int shown = 0;
        if (query.length() > 0) {
            boolean looksLikeHost = !query.contains(" ") && query.contains(".");
            addSuggestionRow("→", looksLikeHost ? "Open " + query : "Search for \"" + query + "\"",
                    looksLikeHost ? "https://" + query.replaceFirst("^https?://", "") : "Web search",
                    normalize(query));
            shown++;
        }

        JSONArray history = loadSaved("history");
        for (int i = 0; i < history.length() && shown < 9; i++) {
            JSONObject item = history.optJSONObject(i);
            if (item == null) continue;
            String title = item.optString("title", "");
            String url = item.optString("url", "");
            if (url.length() == 0) continue;
            if (query.length() > 0
                    && !title.toLowerCase().contains(query.toLowerCase())
                    && !url.toLowerCase().contains(query.toLowerCase())) continue;
            addSuggestionRow("◷", title.length() > 0 ? title : url, url, url);
            shown++;
        }

        JSONArray bookmarks = loadSaved("bookmarks");
        for (int i = 0; i < bookmarks.length() && shown < 10; i++) {
            JSONObject item = bookmarks.optJSONObject(i);
            if (item == null) continue;
            String title = item.optString("title", "");
            String url = item.optString("url", "");
            if (url.length() == 0) continue;
            if (query.length() > 0
                    && !title.toLowerCase().contains(query.toLowerCase())
                    && !url.toLowerCase().contains(query.toLowerCase())) continue;
            addSuggestionRow("★", title.length() > 0 ? title : url, url, url);
            shown++;
        }

        if (webSuggestions != null) {
            for (String suggestion : webSuggestions) {
                if (shown >= 11) break;
                addSuggestionRow("↗", suggestion, "Search suggestion", normalize(suggestion));
                shown++;
            }
        } else if (query.length() >= 2) {
            TextView loading = text("Loading web suggestions…", 12, MUTED, false);
            loading.setPadding(dp(12), dp(8), dp(12), dp(8));
            suggestionList.addView(loading);
        }

        if (shown == 0) {
            TextView empty = text("Start typing to search the web.", 12.5f, MUTED, false);
            empty.setPadding(dp(12), dp(8), dp(12), dp(10));
            suggestionList.addView(empty);
        }

        suggestionPanel.setVisibility(View.VISIBLE);
        card.setAlpha(0f);
        card.setTranslationY(dp(-8));
        card.animate().alpha(1f).translationY(0).setDuration(180).start();
    }

    private void addSuggestionRow(String icon, String title, String detail, final String targetUrl) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setBackground(rounded(BG, 14));
        row.setPadding(dp(10), dp(9), dp(12), dp(9));
        LinearLayout.LayoutParams rowLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        rowLp.setMargins(0, 0, 0, dp(6));
        row.setLayoutParams(rowLp);

        TextView chip = text(icon, 14, Color.WHITE, true);
        chip.setGravity(Gravity.CENTER);
        chip.setBackground(rounded(GREEN, 999));
        LinearLayout.LayoutParams chipLp = new LinearLayout.LayoutParams(dp(30), dp(30));
        chipLp.setMargins(0, 0, dp(10), 0);
        chip.setLayoutParams(chipLp);
        row.addView(chip);

        LinearLayout labels = new LinearLayout(this);
        labels.setOrientation(LinearLayout.VERTICAL);
        TextView titleView = text(title, 13.5f, INK, true);
        titleView.setSingleLine(true);
        TextView detailView = text(detail, 11, MUTED, false);
        detailView.setSingleLine(true);
        labels.addView(titleView);
        labels.addView(detailView);
        row.addView(labels, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        row.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                hideSuggestions();
                hideKeyboard();
                addressBar.clearFocus();
                loadInCurrentTab(targetUrl);
            }
        });
        suggestionList.addView(row);
    }

    // ---------- Extensions (built-in + custom JS/CSS) ----------
    // Honest limit: Chrome .crx extensions cannot run inside Android
    // WebView. FUR-B extensions are JavaScript/CSS that run on pages,
    // which is how userscript-style extensions work. Custom extensions
    // are added by the user with their own code and can be enabled,
    // disabled or deleted at any time.


    // Installed extension code is stored in app files, not in
    // SharedPreferences, so large real-world extensions (several MB of
    // minified JS) install and run without lagging the browser.
    private final java.util.Map<String, JSONObject> extensionCache =
            new java.util.HashMap<String, JSONObject>();

    private java.io.File extensionStoreFile(String id) {
        java.io.File dir = new java.io.File(getFilesDir(), "extensions");
        if (!dir.exists()) dir.mkdirs();
        return new java.io.File(dir, id.replaceAll("[^A-Za-z0-9._-]", "_") + ".json");
    }

    private JSONObject storeExtensionFull(JSONObject item) throws Exception {
        String id = item.optString("id", "custom-" + System.currentTimeMillis());
        java.io.File file = extensionStoreFile(id);
        java.io.FileOutputStream out = new java.io.FileOutputStream(file);
        out.write(item.toString().getBytes("UTF-8"));
        out.close();
        extensionCache.put(id, item);
        JSONObject meta = new JSONObject(item.toString());
        meta.remove("js");
        meta.remove("css");
        meta.remove("scripts");
        meta.remove("popup");
        meta.remove("options");
        meta.remove("resources");
        meta.remove("files");
        meta.remove("manifest");
        meta.remove("permissions");
        meta.put("stored", true);
        meta.put("hasPopup", item.optString("popup", "").length() > 0);
        meta.put("hasOptions", item.optString("options", "").length() > 0);
        return meta;
    }

    private JSONObject getFullExtension(JSONObject item) {
        if (item == null) return null;
        if (!item.optBoolean("stored", false)) return item;
        String id = item.optString("id", "");
        JSONObject cached = extensionCache.get(id);
        if (cached != null) return cached;
        try {
            java.io.File file = extensionStoreFile(id);
            java.io.FileInputStream in = new java.io.FileInputStream(file);
            java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
            byte[] buffer = new byte[32768];
            int read;
            while ((read = in.read(buffer)) != -1) out.write(buffer, 0, read);
            in.close();
            JSONObject full = new JSONObject(new String(out.toByteArray(), "UTF-8"));
            // Enabled state lives in the metadata, not the stored copy.
            full.put("enabled", item.optBoolean("enabled", false));
            extensionCache.put(id, full);
            return full;
        } catch (Exception e) {
            return item;
        }
    }

    private void deleteStoredExtension(JSONObject item) {
        if (item == null) return;
        String id = item.optString("id", "");
        extensionCache.remove(id);
        try {
            java.io.File file = extensionStoreFile(id);
            if (file.exists()) file.delete();
        } catch (Exception ignored) { }
    }

    private JSONArray loadExtensions() {
        JSONArray stored = loadSaved("extensions");
        if (stored.length() > 0) return stored;
        JSONArray seed = new JSONArray();
        try {
            seed.put(extensionJson("dark-web", "Dark Web",
                    "Dark background for bright websites", true, "",
                    "html{background:#0d1117!important}body{background:#0d1117!important;color:#e6edf3!important}"
                    + "a{color:#58a6ff!important}img,video{filter:brightness(.92)}"));
            seed.put(extensionJson("reader-boost", "Reader Boost",
                    "Bigger, cleaner article text", false, "",
                    "body{font-size:19px!important;line-height:1.75!important}"
                    + "p{margin-bottom:1.1em!important}"));
            seed.put(extensionJson("video-tools", "Video Tools",
                    "Adds speed and picture-in-picture buttons to videos", false,
                    "(function(){document.querySelectorAll('video').forEach(function(v){"
                    + "if(v.dataset.furb)return;v.dataset.furb='1';"
                    + "var b=document.createElement('button');b.textContent='FUR-B Video';"
                    + "b.style.cssText='position:fixed;right:12px;bottom:76px;z-index:999999;"
                    + "background:#0c1a14;color:#fff;border:0;border-radius:999px;padding:10px 14px;"
                    + "font:700 13px system-ui';"
                    + "b.onclick=function(){var speeds=[1,1.25,1.5,2,0.75];"
                    + "var i=speeds.indexOf(v.playbackRate);v.playbackRate=speeds[(i+1)%speeds.length];"
                    + "b.textContent='Speed '+v.playbackRate+'x';"
                    + "if(document.pictureInPictureEnabled&&v.requestPictureInPicture){}};"
                    + "document.body.appendChild(b);});})();", ""));
            seed.put(extensionJson("link-cleaner", "Link Cleaner",
                    "Highlights external links and removes tracking text", false,
                    "(function(){document.querySelectorAll('a[href]').forEach(function(a){"
                    + "try{var u=new URL(a.href);"
                    + "['utm_source','utm_medium','utm_campaign','fbclid','gclid'].forEach(function(k){u.searchParams.delete(k)});"
                    + "a.href=u.toString();"
                    + "if(u.hostname&&u.hostname!==location.hostname){a.style.outline='1px dashed #16a34a';a.style.outlineOffset='2px';}"
                    + "}catch(e){}});})();", ""));
        } catch (Exception ignored) { }
        saveSaved("extensions", seed);
        return seed;
    }

    private JSONObject extensionJson(String id, String name, String description,
                                     boolean enabled, String js, String css) throws Exception {
        JSONObject item = new JSONObject();
        item.put("id", id);
        item.put("name", name);
        item.put("description", description);
        item.put("enabled", enabled);
        item.put("custom", false);
        item.put("js", js == null ? "" : js);
        item.put("css", css == null ? "" : css);
        return item;
    }

    private int enabledExtensionCount() {
        JSONArray items = loadExtensions();
        int count = 0;
        for (int i = 0; i < items.length(); i++) {
            JSONObject item = items.optJSONObject(i);
            if (item != null && item.optBoolean("enabled", false)) count++;
        }
        return count;
    }

    private void runExtensions(Tab tab) {
        runExtensions(tab, "document_end");
    }

    private void runExtensions(Tab tab, String phase) {
        if (tab == null || tab.isHome) return;
        String url = tab.webView.getUrl();
        JSONArray items = loadExtensions();
        for (int i = 0; i < items.length(); i++) {
            JSONObject meta = items.optJSONObject(i);
            if (meta == null || !meta.optBoolean("enabled", false)) continue;
            JSONObject item = getFullExtension(meta);
            JSONArray scripts = item.optJSONArray("scripts");
            if (scripts == null || scripts.length() == 0) {
                scripts = new JSONArray();
                try {
                    JSONObject single = new JSONObject();
                    single.put("js", item.optString("js", ""));
                    single.put("css", item.optString("css", ""));
                    JSONArray m = item.optJSONArray("matches");
                    if (m != null) single.put("matches", m);
                    scripts.put(single);
                } catch (Exception ignored) { }
            }
            for (int j = 0; j < scripts.length(); j++) {
                JSONObject script = scripts.optJSONObject(j);
                if (script == null) continue;
                String runAt = script.optString("runAt", "document_end");
                boolean startPhase = "document_start".equals(runAt);
                if ("document_start".equals(phase) != startPhase) continue;
                if (!scriptMatchesUrl(script, url)) continue;
                injectExtensionScript(tab, item, script, j);
            }
        }
    }

    private boolean scriptMatchesUrl(JSONObject script, String url) {
        JSONArray matches = script.optJSONArray("matches");
        if (matches != null && matches.length() > 0) {
            boolean any = false;
            for (int i = 0; i < matches.length(); i++) {
                if (matchPatternMatches(matches.optString(i, ""), url)) any = true;
            }
            if (!any) return false;
        }
        JSONArray excludes = script.optJSONArray("excludeMatches");
        if (excludes != null) {
            for (int i = 0; i < excludes.length(); i++) {
                if (matchPatternMatches(excludes.optString(i, ""), url)) return false;
            }
        }
        return true;
    }

    private void injectExtensionScript(Tab tab, JSONObject item,
                                       JSONObject script, int scriptIndex) {
        String css = script.optString("css", "");
        String js = script.optString("js", "");
        if (css.length() == 0 && js.length() == 0) return;
        String extId = item.optString("id", "ext");
        StringBuilder code = new StringBuilder();
        code.append("(function(){try{")
            .append("window.__furbExt=window.__furbExt||{};")
            .append("var __id=").append(JSONObject.quote(extId + "#" + scriptIndex)).append(";")
            .append("if(window.__furbExt[__id])return;window.__furbExt[__id]=true;");
        JSONObject resources = item.optJSONObject("resources");
        if (resources != null && resources.length() > 0) {
            code.append("window.__furbResources=Object.assign(window.__furbResources||{},")
                .append(resources.toString()).append(");");
        }
        String manifestJson = item.optString("manifest", "");
        if (manifestJson.length() > 0) {
            code.append("window.__furbManifest=").append(manifestJson).append(";");
        }
        if (css.length() > 0) {
            code.append("var s=document.createElement('style');")
                .append("s.setAttribute('data-furb-extension',")
                .append(JSONObject.quote(extId)).append(");")
                .append("s.textContent=").append(JSONObject.quote(css)).append(";")
                .append("(document.head||document.documentElement).appendChild(s);");
        }
        if (js.length() > 0) {
            code.append(CHROME_SHIM).append("\n");
            // Content scripts run in an isolated scope in Chrome; wrap so
            // top-level names do not clash with the page or other extensions.
            code.append("(function(){\n").append(js).append("\n})();\n");
        }
        code.append("}catch(e){console.error('FUR-B extension error',e);}})();");
        try {
            tab.webView.evaluateJavascript(code.toString(), null);
        } catch (Exception ignored) { }
    }

    private void removeExtensionFromPage(Tab tab, String extId) {
        if (tab == null || tab.isHome) return;
        String code = "(function(){try{"
                + "document.querySelectorAll('style[data-furb-extension=\""
                + extId + "\"]').forEach(function(s){s.remove();});"
                + "if(window.__furbExt){Object.keys(window.__furbExt).forEach(function(k){"
                + "if(k.indexOf(" + JSONObject.quote(extId + "#") + ")===0)"
                + "delete window.__furbExt[k];});}"
                + "}catch(e){}})();";
        try {
            tab.webView.evaluateJavascript(code, null);
        } catch (Exception ignored) { }
    }

    private void showExtensions() {
        final JSONArray items = loadExtensions();
        LinearLayout sheet = overlaySheet("Extensions");
        TextView note = text("Install extensions like Chrome or Brave: upload a "
                + ".crx, .zip, .js or .css file, add from a URL, use the gallery, "
                + "or write your own code. Tap to enable or disable. "
                + "Tap an extension to open it and change its settings.",
                12, MUTED, false);
        note.setPadding(dp(2), 0, dp(2), dp(12));
        sheet.addView(note);

        TextView uploadButton = sheetRow("+  Upload Extension File",
                "Install a .crx / .zip / .js / .css file from your device");
        uploadButton.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                hideOverlay();
                pickExtensionFile();
            }
        });
        sheet.addView(uploadButton);

        TextView addButton = sheetRow("+  Add Custom Extension",
                "Add your own JavaScript / CSS extension");
        addButton.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                hideOverlay();
                showAddExtensionDialog();
            }
        });
        sheet.addView(addButton);

        TextView urlButton = sheetRow("+  Add Extension from URL",
                "Load JavaScript / CSS extension code from a link");
        urlButton.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                hideOverlay();
                showAddExtensionFromUrlDialog();
            }
        });
        sheet.addView(urlButton);

        TextView galleryButton = sheetRow("Extension Gallery",
                "One-tap sample extensions to add");
        galleryButton.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { showExtensionGallery(); }
        });
        sheet.addView(galleryButton);

        ScrollView scroll = new ScrollView(this);
        LinearLayout list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        scroll.addView(list);
        sheet.addView(scroll, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(300)));

        for (int i = 0; i < items.length(); i++) {
            final int index = i;
            JSONObject item = items.optJSONObject(i);
            if (item == null) continue;
            boolean enabled = item.optBoolean("enabled", false);
            boolean custom = item.optBoolean("custom", false);
            String label = (enabled ? "●  " : "○  ") + item.optString("name", "Extension")
                    + (custom ? "  (Custom)" : "");
            String detail = item.optString("description", "")
                    + (item.optString("version", "").length() > 0
                            ? " · v" + item.optString("version", "") : "")
                    + ((item.optString("popup", "").length() > 0
                            || item.optBoolean("hasPopup", false)) ? " · Popup" : "")
                    + (enabled ? " · On" : " · Off") + " · Tap to open ›";
            TextView row = sheetRow(label, detail);
            row.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    JSONObject current = items.optJSONObject(index);
                    if (current != null) openExtensionFull(current, "popup");
                }
            });
            row.setOnLongClickListener(new View.OnLongClickListener() {
                @Override public boolean onLongClick(View v) {
                    JSONObject current = items.optJSONObject(index);
                    if (current != null) showExtensionOptions(items, index, current);
                    return true;
                }
            });
            list.addView(row);
        }
    }



    private void showExtensionOptions(final JSONArray items, final int index,
                                      final JSONObject meta) {
        final JSONObject item = getFullExtension(meta);
        java.util.List<String> labels = new java.util.ArrayList<String>();
        final java.util.List<String> actions = new java.util.ArrayList<String>();
        if (item.optString("popup", "").length() > 0) {
            labels.add("Open popup");
            actions.add("popup");
        }
        if (item.optString("options", "").length() > 0) {
            labels.add("Open options");
            actions.add("options");
        }
        labels.add(item.optBoolean("enabled", false) ? "Disable" : "Enable");
        actions.add("toggle");
        labels.add("Details");
        actions.add("details");
        if (item.optBoolean("custom", false)) {
            labels.add("Delete extension");
            actions.add("delete");
        }
        new AlertDialog.Builder(this)
                .setTitle(item.optString("name", "Extension"))
                .setItems(labels.toArray(new String[0]),
                        new android.content.DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(android.content.DialogInterface dialog, int which) {
                        String action = actions.get(which);
                        if ("popup".equals(action)) {
                            openExtensionFull(meta, "popup");
                        } else if ("options".equals(action)) {
                            openExtensionFull(meta, "options");
                        } else if ("toggle".equals(action)) {
                            try {
                                meta.put("enabled", !meta.optBoolean("enabled", false));
                                item.put("enabled", meta.optBoolean("enabled", false));
                                saveSaved("extensions", items);
                                Tab tab = currentTab();
                                if (meta.optBoolean("enabled", false)) {
                                    runExtensions(tab, "document_start");
                                    runExtensions(tab);
                                } else {
                                    removeExtensionFromPage(tab,
                                            meta.optString("id", "ext"));
                                }
                            } catch (Exception ignored) { }
                            showExtensions();
                        } else if ("details".equals(action)) {
                            showExtensionDetails(item);
                        } else if ("delete".equals(action)) {
                            JSONArray next = new JSONArray();
                            for (int j = 0; j < items.length(); j++) {
                                if (j != index) next.put(items.opt(j));
                            }
                            saveSaved("extensions", next);
                            deleteStoredExtension(meta);
                            removeExtensionFromPage(currentTab(),
                                    meta.optString("id", "ext"));
                            Toast.makeText(MainActivity.this, "Extension deleted",
                                    Toast.LENGTH_SHORT).show();
                            showExtensions();
                        }
                    }
                })
                .show();
    }

    private void showExtensionDetails(JSONObject item) {
        StringBuilder message = new StringBuilder();
        message.append(item.optString("description", ""));
        if (item.optString("version", "").length() > 0) {
            message.append("\n\nVersion: ").append(item.optString("version", ""));
        }
        message.append("\nType: ").append(item.optBoolean("custom", false)
                ? "Custom (" + item.optString("source", "code") + ")" : "Built-in");
        message.append("\nStatus: ").append(item.optBoolean("enabled", false)
                ? "Enabled" : "Disabled");
        JSONArray scripts = item.optJSONArray("scripts");
        message.append("\nContent scripts: ")
                .append(scripts == null ? 1 : scripts.length());
        if (scripts != null) {
            for (int i = 0; i < scripts.length(); i++) {
                JSONObject script = scripts.optJSONObject(i);
                if (script == null) continue;
                JSONArray matches = script.optJSONArray("matches");
                message.append("\n• Runs on: ");
                if (matches == null || matches.length() == 0) {
                    message.append("all pages");
                } else {
                    for (int j = 0; j < matches.length(); j++) {
                        if (j > 0) message.append(", ");
                        message.append(matches.optString(j));
                    }
                }
                message.append(" (").append(script.optString("runAt", "document_end"))
                        .append(")");
            }
        }
        new AlertDialog.Builder(this)
                .setTitle(item.optString("name", "Extension"))
                .setMessage(message.toString())
                .setPositiveButton("OK", null)
                .show();
    }

    private WebView extensionPageWebView(final JSONObject item, String html) {
        return extensionPageWebView(item, html, "");
    }

    private WebView extensionPageWebView(final JSONObject item, String html,
                                         String pagePath) {
        WebView webView = new WebView(this);
        WebSettings settings = webView.getSettings();
        settings.setJavaScriptEnabled(true);
        settings.setDomStorageEnabled(true);
        settings.setDatabaseEnabled(true);
        settings.setMixedContentMode(WebSettings.MIXED_CONTENT_ALWAYS_ALLOW);
        settings.setAllowFileAccess(true);
        webView.setWebChromeClient(new WebChromeClient());
        webView.setWebViewClient(new WebViewClient() {
            @Override
            public WebResourceResponse shouldInterceptRequest(
                    WebView view, WebResourceRequest request) {
                try {
                    Uri uri = request.getUrl();
                    String host = uri.getHost();
                    if ("furb-extension.local".equals(host)
                            || (uri.getScheme() != null
                                    && uri.getScheme().startsWith("chrome-extension"))) {
                        String path = uri.getPath();
                        if (path != null && path.startsWith("/")) {
                            path = path.substring(1);
                        }
                        JSONObject files = item.optJSONObject("files");
                        String content = files == null || path == null
                                ? null : files.optString(path, null);
                        if (content == null && files != null && path != null) {
                            java.util.Iterator<String> keys = files.keys();
                            while (keys.hasNext()) {
                                String key = keys.next();
                                if (key.endsWith("/" + path)) {
                                    content = files.optString(key, null);
                                    break;
                                }
                            }
                        }
                        if (content != null) {
                            String pl = path.toLowerCase(java.util.Locale.US);
                            String mime = pl.endsWith(".css") ? "text/css"
                                    : pl.endsWith(".js") || pl.endsWith(".mjs")
                                            ? "text/javascript"
                                    : pl.endsWith(".json") || pl.endsWith(".map")
                                            ? "application/json"
                                    : pl.endsWith(".svg") ? "image/svg+xml"
                                    : pl.endsWith(".png") ? "image/png"
                                    : pl.endsWith(".jpg") || pl.endsWith(".jpeg")
                                            ? "image/jpeg"
                                    : pl.endsWith(".gif") ? "image/gif"
                                    : pl.endsWith(".webp") ? "image/webp"
                                    : pl.endsWith(".ico") ? "image/x-icon"
                                    : pl.endsWith(".woff2") ? "font/woff2"
                                    : pl.endsWith(".woff") ? "font/woff"
                                    : pl.endsWith(".ttf") ? "font/ttf"
                                    : pl.endsWith(".wasm") ? "application/wasm"
                                    : pl.endsWith(".html") || pl.endsWith(".htm")
                                            ? "text/html" : "text/plain";
                            byte[] body = content.startsWith("base64:")
                                    ? android.util.Base64.decode(
                                            content.substring(7),
                                            android.util.Base64.NO_WRAP)
                                    : content.getBytes("UTF-8");
                            return new WebResourceResponse(mime, "UTF-8",
                                    new java.io.ByteArrayInputStream(body));
                        }
                        return new WebResourceResponse("text/plain", "UTF-8",
                                new java.io.ByteArrayInputStream(new byte[0]));
                    }
                } catch (Exception ignored) { }
                return super.shouldInterceptRequest(view, request);
            }
        });
        StringBuilder page = new StringBuilder();
        JSONObject resources = item.optJSONObject("resources");
        page.append("<script>window.__furbResources=")
                .append(resources == null ? "{}" : resources.toString())
                .append(";");
        String manifestJson = item.optString("manifest", "");
        if (manifestJson.length() > 0) {
            page.append("window.__furbManifest=").append(manifestJson).append(";");
        }
        page.append("</script><script>").append(CHROME_SHIM).append("</script>");
        page.append("<script>(function(){window.__furbErrors=[];"
                + "window.addEventListener('error',function(e){"
                + "window.__furbErrors.push(String(e.message||e.type||'error'));});"
                + "window.addEventListener('unhandledrejection',function(e){"
                + "window.__furbErrors.push(String(e.reason||'rejection'));});"
                + "setTimeout(function(){try{"
                + "var text=(document.body?document.body.innerText:'')||'';"
                + "if(text.trim().length===0){var d=document.createElement('div');"
                + "d.style.cssText='font:14px system-ui;padding:24px;color:#111;"
                + "background:#fff;line-height:1.6';"
                + "d.textContent='This extension page did not load. '"
                + "+(window.__furbErrors.length?('Error: '+window.__furbErrors[0])"
                + ":'It may need its background service, which Android WebView "
                + "cannot run.');document.body.appendChild(d);}}catch(e){}},3500);"
                + "})();</script>");
        String full = html;
        JSONObject storedFiles = item.optJSONObject("files");
        if (storedFiles != null && pagePath != null && pagePath.length() > 0) {
            String original = storedFiles.optString(pagePath, "");
            if (original.length() > 0 && !original.startsWith("base64:")) {
                full = original;
            }
        }
        int headEnd = full.toLowerCase(java.util.Locale.US).indexOf("</head>");
        if (headEnd >= 0) {
            full = full.substring(0, headEnd) + page.toString()
                    + full.substring(headEnd);
        } else {
            full = page.toString() + full;
        }
        String baseUrl = "https://furb-extension.local/"
                + (pagePath == null ? "" : pagePath);
        webView.loadDataWithBaseURL(baseUrl, full, "text/html", "UTF-8", null);
        return webView;
    }

    private void openExtensionPage(JSONObject item, String html, String title) {
        openExtensionFull(item, "popup".equals(title) ? "popup" : "options");
    }

    // Extensions open full-screen, like a Chrome popup/options page,
    // with a header for settings and close. Not a small sheet.
    private void openExtensionFull(final JSONObject meta, String kind) {
        final JSONObject item = getFullExtension(meta);
        String popup = item.optString("popup", "");
        String options = item.optString("options", "");
        boolean useOptions = "options".equals(kind) && options.length() > 0;
        if (!useOptions && popup.length() == 0 && options.length() > 0) {
            useOptions = true;
        }
        if (popup.length() == 0 && options.length() == 0) {
            openExtensionHome(meta);
            return;
        }
        overlay.removeAllViews();
        overlay.setBackgroundColor(Color.WHITE);
        overlay.setVisibility(View.VISIBLE);
        overlay.setOnClickListener(null);
        LinearLayout page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        page.setBackgroundColor(Color.WHITE);

        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);
        header.setBackgroundColor(CHROME_BG);
        header.setPadding(dp(14), dp(10), dp(8), dp(10));
        TextView title = text(item.optString("name", "Extension")
                + (useOptions ? " · Settings" : ""), 16, Color.WHITE, true);
        header.addView(title, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        if (!useOptions && options.length() > 0) {
            TextView settingsButton = text("⚙", 20, Color.WHITE, true);
            settingsButton.setPadding(dp(12), dp(4), dp(12), dp(4));
            settingsButton.setContentDescription("Extension settings");
            settingsButton.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    openExtensionFull(meta, "options");
                }
            });
            header.addView(settingsButton);
        }
        TextView manageButton = text("☰", 18, Color.WHITE, true);
        manageButton.setPadding(dp(12), dp(4), dp(12), dp(4));
        manageButton.setContentDescription("Manage extension");
        manageButton.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { openExtensionHome(meta); }
        });
        header.addView(manageButton);
        TextView closeButton = text("✕", 18, Color.WHITE, true);
        closeButton.setPadding(dp(12), dp(4), dp(12), dp(4));
        closeButton.setContentDescription("Close");
        closeButton.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { hideOverlay(); }
        });
        header.addView(closeButton);
        page.addView(header);

        WebView webView = extensionPageWebView(item,
                useOptions ? options : popup,
                useOptions ? item.optString("optionsPath", "")
                        : item.optString("popupPath", ""));
        page.addView(webView, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        overlay.addView(page, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT));
    }

    // Toolbar puzzle button: tap an extension icon to open it, exactly
    // like the Chrome/Brave toolbar.
    private void showExtensionLauncher() {
        JSONArray items = loadExtensions();
        LinearLayout sheet = overlaySheet("Extensions");
        TextView note = text("Tap an extension to open it.",
                12, MUTED, false);
        note.setPadding(dp(2), 0, dp(2), dp(12));
        sheet.addView(note);
        ScrollView scroll = new ScrollView(this);
        LinearLayout list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        scroll.addView(list);
        sheet.addView(scroll, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(320)));
        int shown = 0;
        for (int i = 0; i < items.length(); i++) {
            JSONObject item = items.optJSONObject(i);
            if (item == null || !item.optBoolean("enabled", false)) continue;
            shown++;
            final JSONObject meta = item;
            String detail = item.optString("description", "");
            TextView row = sheetRow("🧩  " + item.optString("name", "Extension"),
                    detail.length() > 0 ? detail : "Tap to open");
            row.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    openExtensionFull(meta, "popup");
                }
            });
            list.addView(row);
        }
        if (shown == 0) {
            TextView empty = text("No extensions are enabled yet.",
                    13, MUTED, false);
            empty.setPadding(dp(2), 0, dp(2), dp(12));
            list.addView(empty);
        }
        TextView manage = sheetRow("Manage extensions",
                "Install, enable, disable or delete");
        manage.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { showExtensions(); }
        });
        sheet.addView(manage);
    }

    // Tapping an extension enters it, like Chrome/Brave: its popup or
    // settings page opens right away, with enable/disable below.
    private void openExtensionHome(final JSONObject meta) {
        final JSONObject item = getFullExtension(meta);
        LinearLayout sheet = overlaySheet(item.optString("name", "Extension"));
        String popup = item.optString("popup", "");
        String options = item.optString("options", "");
        if (popup.length() > 0) {
            sheet.addView(extensionPageWebView(item, popup,
                            item.optString("popupPath", "")),
                    new LinearLayout.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT, dp(340)));
        } else if (options.length() > 0) {
            sheet.addView(extensionPageWebView(item, options,
                            item.optString("optionsPath", "")),
                    new LinearLayout.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT, dp(340)));
        } else {
            TextView note = text("This extension has no settings page. "
                    + "It works automatically on the pages it matches.\n\n"
                    + item.optString("description", ""),
                    13, MUTED, false);
            note.setPadding(dp(2), 0, dp(2), dp(12));
            sheet.addView(note);
        }
        if (popup.length() > 0 && options.length() > 0) {
            TextView optionsRow = sheetRow("Extension settings",
                    "Open the options page");
            optionsRow.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    openExtensionPage(item, item.optString("options", ""),
                            item.optString("name", "Extension") + " settings");
                }
            });
            sheet.addView(optionsRow);
        }
        final boolean enabled = meta.optBoolean("enabled", false);
        TextView toggleRow = sheetRow(enabled ? "●  Enabled" : "○  Disabled",
                enabled ? "Tap to turn this extension off"
                        : "Tap to turn this extension on");
        toggleRow.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                try {
                    JSONArray items = loadExtensions();
                    for (int i = 0; i < items.length(); i++) {
                        JSONObject current = items.optJSONObject(i);
                        if (current != null && current.optString("id", "")
                                .equals(meta.optString("id", ""))) {
                            current.put("enabled", !enabled);
                            meta.put("enabled", !enabled);
                            item.put("enabled", !enabled);
                        }
                    }
                    saveSaved("extensions", items);
                    Tab tab = currentTab();
                    if (!enabled) {
                        runExtensions(tab, "document_start");
                        runExtensions(tab);
                    } else {
                        removeExtensionFromPage(tab, meta.optString("id", "ext"));
                    }
                    Toast.makeText(MainActivity.this,
                            meta.optString("name", "Extension")
                                    + (!enabled ? " enabled" : " disabled"),
                            Toast.LENGTH_SHORT).show();
                } catch (Exception ignored) { }
                openExtensionHome(meta);
            }
        });
        sheet.addView(toggleRow);
        TextView detailsRow = sheetRow("Details",
                "Version, pages it runs on, and more");
        detailsRow.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { showExtensionDetails(item); }
        });
        sheet.addView(detailsRow);
        if (meta.optBoolean("custom", false)) {
            TextView deleteRow = sheetRow("Delete extension",
                    "Remove it from FUR-B");
            deleteRow.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    JSONArray items = loadExtensions();
                    JSONArray next = new JSONArray();
                    for (int i = 0; i < items.length(); i++) {
                        JSONObject current = items.optJSONObject(i);
                        if (current != null && current.optString("id", "")
                                .equals(meta.optString("id", ""))) {
                            continue;
                        }
                        next.put(items.opt(i));
                    }
                    saveSaved("extensions", next);
                    deleteStoredExtension(meta);
                    removeExtensionFromPage(currentTab(),
                            meta.optString("id", "ext"));
                    Toast.makeText(MainActivity.this, "Extension deleted",
                            Toast.LENGTH_SHORT).show();
                    showExtensions();
                }
            });
            sheet.addView(deleteRow);
        }
        TextView backRow = sheetRow("‹  All extensions", null);
        backRow.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { showExtensions(); }
        });
        sheet.addView(backRow);
    }

    // chrome.* compatibility shim so uploaded Chrome/Brave extension content
    // scripts that use storage/runtime do not crash on the page.
    private static final String CHROME_SHIM =
            "(function(){if(window.__furbChromeShim)return;window.__furbChromeShim=true;\nfunction ev(){return{addListener:function(){}"
            + ",removeListener:function(){},hasListener:function(){return false;}};}\nfunction storeArea(){return{\n get:function(k,"
            + "cb){var o={};try{\n  if(typeof k==='string'){var v=localStorage.getItem('furb-ext-'+k);if(v!==null)o[k]=JSON.parse(v);"
            + "}\n  else if(Array.isArray(k)){k.forEach(function(x){var v=localStorage.getItem('furb-ext-'+x);if(v!==null)o[x]=JSON.parse(v);"
            + "});}\n  else if(k&&typeof k==='object'){Object.keys(k).forEach(function(x){var v=localStorage.getItem('furb-ext-'+x);"
            + "o[x]=v!==null?JSON.parse(v):k[x];});}\n  else if(k===null){for(var i=0;i<localStorage.length;i++){var key=localStorage.key(i);"
            + "\n   if(key&&key.indexOf('furb-ext-')===0){try{o[key.slice(9)]=JSON.parse(localStorage.getItem(key));}catch(e){}"
            + "}}}\n }catch(e){} if(cb)cb(o); return Promise.resolve(o);},\n set:function(o,cb){var changes={};try{Object.keys(o||{}"
            + ").forEach(function(x){\n   var old=localStorage.getItem('furb-ext-'+x);\n   changes[x]={oldValue:old!==null?JSON.parse(old):undefined,"
            + "newValue:o[x]};\n   localStorage.setItem('furb-ext-'+x,JSON.stringify(o[x]));});}catch(e){}\n  try{(window.__furbStorageListeners||[]).forEach(function(f){f(changes,"
            + "'local');});}catch(e){}\n  if(cb)cb(); return Promise.resolve();},\n remove:function(k,cb){try{(Array.isArray(k)?k:[k]).forEach(function(x){localStorage.removeItem('furb-ext-'+x);"
            + "});}catch(e){}\n  if(cb)cb(); return Promise.resolve();},\n clear:function(cb){try{var keys=[];for(var i=0;i<localStorage.length;"
            + "i++){var key=localStorage.key(i);\n   if(key&&key.indexOf('furb-ext-')===0)keys.push(key);}keys.forEach(function(x){localStorage.removeItem(x);"
            + "});}catch(e){}\n  if(cb)cb(); return Promise.resolve();},\n getBytesInUse:function(k,cb){if(cb)cb(0);return Promise.resolve(0);"
            + "}\n};}\nvar local=storeArea(), sync=storeArea(), session=storeArea();\nfunction port(){return{name:'',postMessage:function(){}"
            + ",disconnect:function(){},\n onMessage:ev(),onDisconnect:ev()};}\nvar api={\n storage:{local:local,sync:sync,session:session,"
            + "managed:local,\n  onChanged:{addListener:function(f){window.__furbStorageListeners=window.__furbStorageListeners||[];"
            + "\n   window.__furbStorageListeners.push(f);},removeListener:function(){}}},\n runtime:{id:'furb-extension',lastError:undefined,"
            + "\n  getURL:function(path){try{var r=window.__furbResources||{};\n   if(r[path])return r[path];\n   var clean=String(path||'').replace(/^\\//,"
            + "'');\n   if(r[clean])return r[clean];}catch(e){}\n   return 'data:text/plain,';},\n  getManifest:function(){return window.__furbManifest||{}"
            + ";},\n  sendMessage:function(){var cb=arguments[arguments.length-1];\n   if(typeof cb==='function')cb(undefined);"
            + " return Promise.resolve(undefined);},\n  connect:function(){return port();},\n  onMessage:ev(),onConnect:ev(),onInstalled:ev(),"
            + "onStartup:ev(),\n  getPlatformInfo:function(cb){var info={os:'android',arch:'arm',nacl_arch:'arm'};\n   if(cb)cb(info);"
            + " return Promise.resolve(info);},\n  reload:function(){location.reload();},\n  openOptionsPage:function(){return Promise.resolve();"
            + "}},\n i18n:{getMessage:function(){return '';},getUILanguage:function(){return navigator.language||'en';}},\n extension:{getURL:function(path){return api.runtime.getURL(path);"
            + "},\n  getViews:function(){return[];},isAllowedIncognitoAccess:function(cb){if(cb)cb(false);}},\n tabs:{query:function(q,"
            + "cb){var tabs=[{id:1,active:true,url:location.href,title:document.title}];\n   if(cb)cb(tabs); return Promise.resolve(tabs);"
            + "},\n  getCurrent:function(cb){var t={id:1,active:true,url:location.href,title:document.title};\n   if(cb)cb(t); return Promise.resolve(t);"
            + "},\n  sendMessage:function(){return Promise.resolve(undefined);},\n  create:function(o,cb){if(o&&o.url)window.open(o.url,"
            + "'_blank'); if(cb)cb({id:2});\n   return Promise.resolve({id:2});},\n  update:function(){return Promise.resolve({}"
            + ");},\n  onUpdated:ev(),onActivated:ev(),onCreated:ev(),onRemoved:ev()},\n windows:{getCurrent:function(cb){var w={id:1,"
            + "focused:true};if(cb)cb(w);return Promise.resolve(w);},\n  onFocusChanged:ev()},\n action:{setBadgeText:function(){return Promise.resolve();"
            + "},\n  setBadgeBackgroundColor:function(){return Promise.resolve();},\n  setTitle:function(){return Promise.resolve();"
            + "},onClicked:ev()},\n scripting:{executeScript:function(){return Promise.resolve([]);},\n  insertCSS:function(){return Promise.resolve();"
            + "},\n  removeCSS:function(){return Promise.resolve();}},\n alarms:{create:function(){},clear:function(cb){if(cb)cb(true);"
            + "return Promise.resolve(true);},\n  get:function(n,cb){if(cb)cb(undefined);return Promise.resolve(undefined);},onAlarm:ev()}"
            + ",\n notifications:{create:function(){return Promise.resolve('');},clear:function(){return Promise.resolve(true);"
            + "},\n  onClicked:ev()},\n contextMenus:{create:function(){},removeAll:function(cb){if(cb)cb();},onClicked:ev()},\n cookies:{getAll:function(q,"
            + "cb){if(cb)cb([]);return Promise.resolve([]);},\n  get:function(q,cb){if(cb)cb(null);return Promise.resolve(null);"
            + "},onChanged:ev()},\n history:{search:function(q,cb){if(cb)cb([]);return Promise.resolve([]);}},\n bookmarks:{getTree:function(cb){if(cb)cb([]);"
            + "return Promise.resolve([]);}},\n downloads:{download:function(o,cb){if(o&&o.url)window.open(o.url,'_blank');\n  if(cb)cb(1);"
            + "return Promise.resolve(1);},onChanged:ev()},\n webNavigation:{onCompleted:ev(),onHistoryStateUpdated:ev()},\n permissions:{contains:function(q,"
            + "cb){if(cb)cb(true);return Promise.resolve(true);},\n  request:function(q,cb){if(cb)cb(true);return Promise.resolve(true);"
            + "}}\n};\napi.browserAction=api.action; api.pageAction=api.action;\ntry{if(!window.chrome)window.chrome=api;\n else{['storage',"
            + "'runtime','i18n','tabs','action','scripting'].forEach(function(k){\n  if(!window.chrome[k])window.chrome[k]=api[k];"
            + "});}}catch(e){}\ntry{if(!window.browser)window.browser=api;}catch(e){}\n})();";

    private boolean extensionMatchesUrl(JSONObject item, String url) {
        JSONArray matches = item.optJSONArray("matches");
        if (matches == null || matches.length() == 0) return true;
        if (url == null) return false;
        for (int i = 0; i < matches.length(); i++) {
            if (matchPatternMatches(matches.optString(i, ""), url)) return true;
        }
        return false;
    }

    private boolean matchPatternMatches(String pattern, String url) {
        if (pattern == null || pattern.length() == 0) return false;
        if ("<all_urls>".equals(pattern)) return true;
        if (url == null) return false;
        // Chrome rule: *://*.example.com/* also matches example.com itself.
        int schemeEnd = pattern.indexOf("://*.");
        if (schemeEnd >= 0) {
            String bare = pattern.substring(0, schemeEnd + 3)
                    + pattern.substring(schemeEnd + 5);
            if (matchPatternMatches(bare, url)) return true;
        }
        try {
            String regex = "^";
            for (int i = 0; i < pattern.length(); i++) {
                char c = pattern.charAt(i);
                if (c == '*') regex += ".*";
                else if (".+?^$()[]{}|\\".indexOf(c) >= 0) regex += "\\" + c;
                else regex += c;
            }
            regex += "$";
            return url.matches(regex);
        } catch (Exception e) {
            return false;
        }
    }

    // ---------- Install extension from an uploaded file ----------
    // Like Chrome/Brave "load unpacked" / .crx install: the user picks
    // a .crx, .zip (with manifest.json), .js or .css file. Content
    // scripts from the manifest run on their matching pages.
    private void pickExtensionFile() {
        try {
            Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
            intent.addCategory(Intent.CATEGORY_OPENABLE);
            intent.setType("*/*");
            intent.putExtra(Intent.EXTRA_MIME_TYPES, new String[]{
                    "application/zip", "application/x-zip-compressed",
                    "application/x-chrome-extension", "text/javascript",
                    "application/javascript", "text/css", "*/*"});
            startActivityForResult(
                    Intent.createChooser(intent, "Choose extension file"),
                    EXTENSION_FILE_REQUEST);
        } catch (Exception e) {
            Toast.makeText(this, "No file picker available",
                    Toast.LENGTH_SHORT).show();
        }
    }

    private String displayNameFor(Uri uri) {
        String name = null;
        try {
            android.database.Cursor cursor = getContentResolver().query(
                    uri, null, null, null, null);
            if (cursor != null) {
                int idx = cursor.getColumnIndex(
                        android.provider.OpenableColumns.DISPLAY_NAME);
                if (idx >= 0 && cursor.moveToFirst()) name = cursor.getString(idx);
                cursor.close();
            }
        } catch (Exception ignored) { }
        if (name == null || name.length() == 0) name = "extension";
        return name;
    }

    private void installExtensionFromFile(final Uri uri) {
        final String fileName = displayNameFor(uri);
        Toast.makeText(this, "Reading " + fileName + "…",
                Toast.LENGTH_SHORT).show();
        new Thread(new Runnable() {
            @Override public void run() {
                String error = null;
                JSONObject parsed = null;
                try {
                    byte[] data = readAllBytes(uri, 50 * 1024 * 1024);
                    parsed = parseExtensionFile(fileName, data);
                    if (parsed == null) {
                        error = "No content script found in this file. "
                                + "Background-only extensions cannot run in FUR-B.";
                    }
                } catch (Exception e) {
                    error = "Could not read this extension file: "
                            + (e.getMessage() == null ? "unknown error" : e.getMessage());
                }
                final JSONObject result = parsed;
                final String failure = error;
                runOnUiThread(new Runnable() {
                    @Override public void run() {
                        if (result == null) {
                            Toast.makeText(MainActivity.this, failure,
                                    Toast.LENGTH_LONG).show();
                            return;
                        }
                        confirmInstallExtension(result, fileName);
                    }
                });
            }
        }).start();
    }

    private byte[] readAllBytes(Uri uri, int maxBytes) throws Exception {
        java.io.InputStream in = getContentResolver().openInputStream(uri);
        if (in == null) throw new Exception("file could not be opened");
        java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
        byte[] buffer = new byte[16384];
        int read;
        while ((read = in.read(buffer)) != -1) {
            out.write(buffer, 0, read);
            if (out.size() > maxBytes) {
                in.close();
                throw new Exception("file is larger than 50 MB");
            }
        }
        in.close();
        return out.toByteArray();
    }

    private JSONObject parseExtensionFile(String fileName, byte[] data)
            throws Exception {
        String lower = fileName.toLowerCase(java.util.Locale.US);
        boolean isCrx = data.length > 4 && data[0] == 'C' && data[1] == 'r'
                && data[2] == '2' && data[3] == '4';
        boolean isZip = data.length > 2 && data[0] == 'P' && data[1] == 'K';
        if (isCrx || isZip || lower.endsWith(".crx") || lower.endsWith(".zip")) {
            int offset = 0;
            if (isCrx) {
                int version = littleEndianInt(data, 4);
                if (version == 3) {
                    offset = 12 + littleEndianInt(data, 8);
                } else if (version == 2) {
                    offset = 16 + littleEndianInt(data, 8)
                            + littleEndianInt(data, 12);
                }
                if (offset < 0 || offset >= data.length) {
                    throw new Exception("invalid .crx file");
                }
            }
            return parseExtensionZip(fileName, data, offset);
        }
        String text = new String(data, "UTF-8");
        if (text.length() > 20000000) throw new Exception("code is larger than 20 MB");
        if (text.contains("==UserScript==")) {
            return parseUserscript(fileName, text);
        }
        String name = fileName.replaceAll("\\.(js|css|txt)$", "")
                .replaceAll("[-_]+", " ").trim();
        if (name.length() == 0) name = "Custom Extension";
        JSONObject item = extensionJson("custom-" + System.currentTimeMillis(),
                name, "Installed from file: " + fileName, true,
                lower.endsWith(".css") ? "" : text,
                lower.endsWith(".css") ? text : "");
        item.put("custom", true);
        item.put("source", "file");
        return item;
    }


    private JSONObject parseUserscript(String fileName, String text)
            throws Exception {
        String name = "";
        String description = "";
        String version = "";
        String runAt = "document_end";
        JSONArray matches = new JSONArray();
        String[] lines = text.split("\n");
        for (String rawLine : lines) {
            String line = rawLine.trim();
            if (line.contains("==/UserScript==")) break;
            if (!line.startsWith("//")) continue;
            String body = line.substring(2).trim();
            if (!body.startsWith("@")) continue;
            int space = body.indexOf(' ');
            if (space < 0) continue;
            String key = body.substring(1, space).trim();
            String value = body.substring(space + 1).trim();
            if ("name".equals(key) && name.length() == 0) name = value;
            else if ("description".equals(key)) description = value;
            else if ("version".equals(key)) version = value;
            else if ("match".equals(key) || "include".equals(key)) {
                matches.put(value.contains("://") ? value : "*://" + value);
            } else if ("run-at".equals(key)) {
                runAt = value.replace('-', '_');
            }
        }
        if (name.length() == 0) name = fileName.replaceAll("\\.user\\.js$", "");
        JSONObject item = extensionJson("custom-" + System.currentTimeMillis(),
                name, description.length() > 0 ? description
                        : "Userscript installed from file: " + fileName,
                true, text, "");
        item.put("custom", true);
        item.put("source", "userscript");
        item.put("version", version);
        JSONArray scripts = new JSONArray();
        JSONObject script = new JSONObject();
        script.put("js", text);
        script.put("css", "");
        script.put("runAt", runAt);
        if (matches.length() > 0) script.put("matches", matches);
        scripts.put(script);
        item.put("scripts", scripts);
        return item;
    }

    private int littleEndianInt(byte[] data, int at) {
        if (at + 4 > data.length) return 0;
        return (data[at] & 0xFF) | ((data[at + 1] & 0xFF) << 8)
                | ((data[at + 2] & 0xFF) << 16) | ((data[at + 3] & 0xFF) << 24);
    }


    private byte[] readZipEntryBytes(java.util.zip.ZipInputStream zip, int maxBytes)
            throws Exception {
        java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
        byte[] buffer = new byte[32768];
        int read;
        while ((read = zip.read(buffer)) != -1) {
            out.write(buffer, 0, read);
            if (out.size() > maxBytes) {
                throw new Exception("one extension file is larger than "
                        + (maxBytes / 1000000) + " MB");
            }
        }
        return out.toByteArray();
    }

    private String readZipEntryText(java.util.zip.ZipInputStream zip, int maxBytes)
            throws Exception {
        return new String(readZipEntryBytes(zip, maxBytes), "UTF-8");
    }

    private void addNeededPaths(java.util.Set<String> needed, JSONArray paths) {
        if (paths == null) return;
        for (int i = 0; i < paths.length(); i++) {
            String path = paths.optString(i, "").replace('\\', '/');
            while (path.startsWith("./")) path = path.substring(2);
            if (path.length() > 0) needed.add(path);
        }
    }

    private void addNeededPage(java.util.Set<String> needed,
                               java.util.List<String> neededDirs, String pagePath) {
        if (pagePath == null || pagePath.length() == 0) return;
        String path = pagePath.replace('\\', '/');
        while (path.startsWith("./")) path = path.substring(2);
        needed.add(path);
        int slash = path.lastIndexOf('/');
        if (slash >= 0) neededDirs.add(path.substring(0, slash + 1));
    }

    private JSONObject parseExtensionZip(String fileName, byte[] data, int offset)
            throws Exception {
        // Pass 1: find manifest.json only, so huge packages are not all
        // loaded into memory.
        String manifestPath = null;
        String manifestText = null;
        java.util.zip.ZipInputStream scan = new java.util.zip.ZipInputStream(
                new java.io.ByteArrayInputStream(data, offset, data.length - offset));
        java.util.zip.ZipEntry scanEntry;
        while ((scanEntry = scan.getNextEntry()) != null) {
            String path = scanEntry.getName().replace('\\', '/');
            while (path.startsWith("./")) path = path.substring(2);
            if (path.equals("manifest.json") || path.endsWith("/manifest.json")) {
                if (manifestPath == null || path.length() < manifestPath.length()) {
                    manifestPath = path;
                    manifestText = readZipEntryText(scan, 2000000);
                }
            }
        }
        scan.close();

        String base = "";
        JSONObject manifest = null;
        java.util.Set<String> needed = new java.util.HashSet<String>();
        java.util.List<String> neededDirs = new java.util.ArrayList<String>();
        if (manifestPath != null && manifestText != null) {
            base = manifestPath.substring(0,
                    manifestPath.length() - "manifest.json".length());
            manifest = new JSONObject(manifestText);
            JSONArray scripts = manifest.optJSONArray("content_scripts");
            if (scripts != null) {
                for (int i = 0; i < scripts.length(); i++) {
                    JSONObject script = scripts.optJSONObject(i);
                    if (script == null) continue;
                    addNeededPaths(needed, script.optJSONArray("js"));
                    addNeededPaths(needed, script.optJSONArray("css"));
                }
            }
            String popupPath = "";
            JSONObject action = manifest.optJSONObject("action");
            if (action == null) action = manifest.optJSONObject("browser_action");
            if (action == null) action = manifest.optJSONObject("page_action");
            if (action != null) popupPath = action.optString("default_popup", "");
            String optionsPath = manifest.optString("options_page", "");
            JSONObject optionsUi = manifest.optJSONObject("options_ui");
            if (optionsPath.length() == 0 && optionsUi != null) {
                optionsPath = optionsUi.optString("page", "");
            }
            addNeededPage(needed, neededDirs, popupPath);
            addNeededPage(needed, neededDirs, optionsPath);
            JSONArray webResources = manifest.optJSONArray("web_accessible_resources");
            if (webResources != null) {
                for (int i = 0; i < webResources.length(); i++) {
                    JSONObject group = webResources.optJSONObject(i);
                    if (group != null) addNeededPaths(needed, group.optJSONArray("resources"));
                    else {
                        String res = webResources.optString(i, "");
                        if (res.length() > 0 && !res.contains("*")) needed.add(res);
                    }
                }
            }
        }

        // Pass 2: keep every package file. Popup/settings pages built
        // with modern tools load their own assets (JS chunks, CSS,
        // fonts, images, wasm) at runtime; missing any of them leaves
        // a blank page, which is exactly what must not happen.
        java.util.Map<String, String> files =
                new java.util.HashMap<String, String>();
        if (manifestPath != null) files.put(manifestPath, manifestText);
        java.util.zip.ZipInputStream zip = new java.util.zip.ZipInputStream(
                new java.io.ByteArrayInputStream(data, offset, data.length - offset));
        java.util.zip.ZipEntry entry;
        long total = 0;
        while ((entry = zip.getNextEntry()) != null) {
            String path = entry.getName().replace('\\', '/');
            while (path.startsWith("./")) path = path.substring(2);
            String pl = path.toLowerCase(java.util.Locale.US);
            if (entry.isDirectory() || files.containsKey(path)) continue;
            boolean textFile = pl.endsWith(".js") || pl.endsWith(".css")
                    || pl.endsWith(".json") || pl.endsWith(".html")
                    || pl.endsWith(".htm") || pl.endsWith(".svg")
                    || pl.endsWith(".txt") || pl.endsWith(".xml")
                    || pl.endsWith(".map");
            byte[] bytes = readZipEntryBytes(zip, 20000000);
            total += bytes.length;
            if (total > 40000000) {
                throw new Exception("extension package is larger than 40 MB");
            }
            if (textFile) {
                files.put(path, new String(bytes, "UTF-8"));
            } else {
                files.put(path, "base64:" + android.util.Base64.encodeToString(
                        bytes, android.util.Base64.NO_WRAP));
            }
        }
        zip.close();
        if (files.isEmpty()) return null;

        StringBuilder js = new StringBuilder();
        StringBuilder css = new StringBuilder();
        JSONArray matches = new JSONArray();
        JSONArray scriptsArray = new JSONArray();
        if (manifest != null) {
            JSONArray scripts = manifest.optJSONArray("content_scripts");
            if (scripts != null) {
                for (int i = 0; i < scripts.length(); i++) {
                    JSONObject script = scripts.optJSONObject(i);
                    if (script == null) continue;
                    StringBuilder entryJs = new StringBuilder();
                    StringBuilder entryCss = new StringBuilder();
                    appendExtensionFiles(files, base, script.optJSONArray("js"), entryJs);
                    appendExtensionFiles(files, base, script.optJSONArray("css"), entryCss);
                    if (entryJs.length() == 0 && entryCss.length() == 0) continue;
                    JSONObject scriptEntry = new JSONObject();
                    scriptEntry.put("js", entryJs.toString());
                    scriptEntry.put("css", entryCss.toString());
                    String runAt = script.optString("run_at", "document_idle");
                    scriptEntry.put("runAt", "document_start".equals(runAt)
                            ? "document_start" : "document_end");
                    JSONArray m = script.optJSONArray("matches");
                    if (m != null && m.length() > 0) {
                        scriptEntry.put("matches", m);
                        for (int j = 0; j < m.length(); j++) matches.put(m.optString(j));
                    }
                    JSONArray excludes = script.optJSONArray("exclude_matches");
                    if (excludes != null && excludes.length() > 0) {
                        scriptEntry.put("excludeMatches", excludes);
                    }
                    scriptsArray.put(scriptEntry);
                    js.append(entryJs);
                    css.append(entryCss);
                }
            }
        }
        if (js.length() == 0 && css.length() == 0) {
            // No manifest content scripts: use page scripts, skipping
            // background/popup/options code that cannot run on pages.
            for (java.util.Map.Entry<String, String> e : files.entrySet()) {
                String pl = e.getKey().toLowerCase(java.util.Locale.US);
                if (pl.contains("background") || pl.contains("service_worker")
                        || pl.contains("service-worker") || pl.contains("popup")
                        || pl.contains("options") || pl.contains("devtools")) {
                    continue;
                }
                if (e.getValue().startsWith("base64:")) continue;
                if (pl.endsWith(".js")) js.append(e.getValue()).append("\n");
                else if (pl.endsWith(".css")) css.append(e.getValue()).append("\n");
            }
            if (js.length() > 0 || css.length() > 0) {
                JSONObject fallbackEntry = new JSONObject();
                fallbackEntry.put("js", js.toString());
                fallbackEntry.put("css", css.toString());
                fallbackEntry.put("runAt", "document_end");
                scriptsArray.put(fallbackEntry);
            }
        }
        if (js.length() == 0 && css.length() == 0) return null;

        String name = manifest == null ? "" : manifest.optString("name", "");
        String description = manifest == null ? ""
                : manifest.optString("description", "");
        String version = manifest == null ? ""
                : manifest.optString("version", "");
        name = resolveExtensionMessage(files, base, name);
        description = resolveExtensionMessage(files, base, description);
        if (name.length() == 0) {
            name = fileName.replaceAll("\\.(crx|zip)$", "")
                    .replaceAll("[-_]+", " ").trim();
        }
        if (name.length() == 0) name = "Custom Extension";
        if (description.length() == 0) {
            description = "Installed from file: " + fileName;
        }
        JSONObject item = extensionJson("custom-" + System.currentTimeMillis(),
                name, description, true, js.toString(), css.toString());
        item.put("custom", true);
        item.put("source", "file");
        item.put("version", version);
        if (matches.length() > 0) item.put("matches", matches);
        if (scriptsArray.length() > 0) item.put("scripts", scriptsArray);
        if (manifest != null) {
            item.put("manifest", manifest.toString());
            String popupPath = "";
            JSONObject action = manifest.optJSONObject("action");
            if (action == null) action = manifest.optJSONObject("browser_action");
            if (action == null) action = manifest.optJSONObject("page_action");
            if (action != null) popupPath = action.optString("default_popup", "");
            String popupHtml = inlineExtensionPage(files, base, popupPath);
            if (popupHtml.length() > 0) {
                item.put("popup", popupHtml);
                item.put("popupPath", popupPath);
            }
            String optionsPath = manifest.optString("options_page", "");
            JSONObject optionsUi = manifest.optJSONObject("options_ui");
            if (optionsPath.length() == 0 && optionsUi != null) {
                optionsPath = optionsUi.optString("page", "");
            }
            String optionsHtml = inlineExtensionPage(files, base, optionsPath);
            if (optionsHtml.length() > 0) {
                item.put("options", optionsHtml);
                item.put("optionsPath", optionsPath);
            }
            // Keep the package files so popup/options pages can load
            // their own scripts, styles and data exactly as in Chrome.
            JSONObject storedFiles = new JSONObject();
            long storedBytes = 0;
            for (java.util.Map.Entry<String, String> e : files.entrySet()) {
                String rel = e.getKey().startsWith(base)
                        ? e.getKey().substring(base.length()) : e.getKey();
                storedBytes += e.getValue().length();
                if (storedBytes > 40000000) break;
                storedFiles.put(rel, e.getValue());
            }
            if (storedFiles.length() > 0) item.put("files", storedFiles);
            JSONObject resources = new JSONObject();
            int resourceBytes = 0;
            for (java.util.Map.Entry<String, String> e : files.entrySet()) {
                String path = e.getKey();
                String rel = path.startsWith(base) ? path.substring(base.length()) : path;
                String pl = rel.toLowerCase(java.util.Locale.US);
                if (e.getValue().startsWith("base64:")) continue;
                if (!(pl.endsWith(".html") || pl.endsWith(".css")
                        || pl.endsWith(".js") || pl.endsWith(".json")
                        || pl.endsWith(".svg") || pl.endsWith(".txt"))) continue;
                if (e.getValue().length() > 1000000) continue;
                resourceBytes += e.getValue().length();
                if (resourceBytes > 3000000) break;
                String mime = pl.endsWith(".css") ? "text/css"
                        : pl.endsWith(".js") ? "text/javascript"
                        : pl.endsWith(".json") ? "application/json"
                        : pl.endsWith(".svg") ? "image/svg+xml" : "text/html";
                resources.put(rel, "data:" + mime + ";charset=utf-8,"
                        + android.net.Uri.encode(e.getValue()));
            }
            if (resources.length() > 0) item.put("resources", resources);
        }
        JSONArray permissions = new JSONArray();
        if (manifest != null) {
            JSONArray perms = manifest.optJSONArray("permissions");
            if (perms != null) {
                for (int i = 0; i < perms.length(); i++) {
                    permissions.put(perms.optString(i));
                }
            }
            JSONArray hosts = manifest.optJSONArray("host_permissions");
            if (hosts != null) {
                for (int i = 0; i < hosts.length(); i++) {
                    permissions.put(hosts.optString(i));
                }
            }
        }
        item.put("permissions", permissions);
        return item;
    }


    private String inlineExtensionPage(java.util.Map<String, String> files,
                                       String base, String pagePath) {
        if (pagePath == null || pagePath.length() == 0) return "";
        String path = pagePath.replace('\\', '/');
        while (path.startsWith("./")) path = path.substring(2);
        String html = files.get(base + path);
        if (html == null) html = files.get(path);
        if (html == null) {
            for (java.util.Map.Entry<String, String> e : files.entrySet()) {
                if (e.getKey().endsWith("/" + path)) { html = e.getValue(); break; }
            }
        }
        if (html == null || html.length() > 2000000) return "";
        String pageDir = path.contains("/")
                ? path.substring(0, path.lastIndexOf('/') + 1) : "";
        // Inline linked stylesheets and scripts from the same package so
        // the popup/options page works without a chrome-extension:// host.
        java.util.regex.Pattern linkPattern = java.util.regex.Pattern.compile(
                "<link[^>]*href=[\"']([^\"']+\\.css)[\"'][^>]*>",
                java.util.regex.Pattern.CASE_INSENSITIVE);
        java.util.regex.Matcher linkMatcher = linkPattern.matcher(html);
        StringBuffer linked = new StringBuffer();
        while (linkMatcher.find()) {
            String css = extensionFileContent(files, base, pageDir, linkMatcher.group(1));
            linkMatcher.appendReplacement(linked,
                    java.util.regex.Matcher.quoteReplacement(
                            css == null ? "" : "<style>" + css + "</style>"));
        }
        linkMatcher.appendTail(linked);
        html = linked.toString();
        java.util.regex.Pattern scriptPattern = java.util.regex.Pattern.compile(
                "<script[^>]*src=[\"']([^\"']+)[\"'][^>]*>\\s*</script>",
                java.util.regex.Pattern.CASE_INSENSITIVE);
        java.util.regex.Matcher scriptMatcher = scriptPattern.matcher(html);
        StringBuffer scripted = new StringBuffer();
        while (scriptMatcher.find()) {
            String js = extensionFileContent(files, base, pageDir, scriptMatcher.group(1));
            scriptMatcher.appendReplacement(scripted,
                    java.util.regex.Matcher.quoteReplacement(
                            js == null ? "" : "<script>" + js + "</" + "script>"));
        }
        scriptMatcher.appendTail(scripted);
        return scripted.toString();
    }

    private String extensionFileContent(java.util.Map<String, String> files,
                                        String base, String pageDir, String ref) {
        if (ref == null) return null;
        String clean = ref.replace('\\', '/');
        while (clean.startsWith("./")) clean = clean.substring(2);
        if (clean.startsWith("/")) clean = clean.substring(1);
        String[] candidates = {base + pageDir + clean, base + clean, clean,
                pageDir + clean};
        for (String candidate : candidates) {
            String content = files.get(candidate);
            if (content != null) return content;
        }
        for (java.util.Map.Entry<String, String> e : files.entrySet()) {
            if (e.getKey().endsWith("/" + clean)) return e.getValue();
        }
        return null;
    }

    private void appendExtensionFiles(java.util.Map<String, String> files,
                                      String base, JSONArray names,
                                      StringBuilder out) {
        if (names == null) return;
        for (int i = 0; i < names.length(); i++) {
            String name = names.optString(i, "").replace('\\', '/');
            while (name.startsWith("./")) name = name.substring(2);
            String content = files.get(base + name);
            if (content == null) content = files.get(name);
            if (content == null) {
                for (java.util.Map.Entry<String, String> e : files.entrySet()) {
                    if (e.getKey().endsWith("/" + name)
                            || e.getKey().equals(name)) {
                        content = e.getValue();
                        break;
                    }
                }
            }
            if (content != null) out.append(content).append("\n");
        }
    }

    private String resolveExtensionMessage(java.util.Map<String, String> files,
                                           String base, String value) {
        if (value == null) return "";
        if (!value.startsWith("__MSG_") || !value.endsWith("__")) return value;
        String key = value.substring(6, value.length() - 2);
        String[] locales = {"en", "en_US", "en_GB"};
        for (String locale : locales) {
            String content = files.get(base + "_locales/" + locale + "/messages.json");
            if (content == null) {
                content = files.get("_locales/" + locale + "/messages.json");
            }
            if (content == null) continue;
            try {
                JSONObject messages = new JSONObject(content);
                JSONObject message = messages.optJSONObject(key);
                if (message != null) {
                    String text = message.optString("message", "");
                    if (text.length() > 0) return text;
                }
            } catch (Exception ignored) { }
        }
        return key.replaceAll("([a-z])([A-Z])", "$1 $2");
    }

    private void confirmInstallExtension(final JSONObject item, String fileName) {
        StringBuilder message = new StringBuilder();
        message.append(item.optString("description", ""));
        String version = item.optString("version", "");
        if (version.length() > 0) message.append("\nVersion: ").append(version);
        message.append("\nFile: ").append(fileName);
        JSONArray permissions = item.optJSONArray("permissions");
        if (permissions != null && permissions.length() > 0) {
            message.append("\n\nPermissions it asks for:");
            for (int i = 0; i < permissions.length() && i < 12; i++) {
                message.append("\n• ").append(permissions.optString(i));
            }
        }
        message.append("\n\nOnly install extensions from sources you trust. "
                + "Its content scripts will run on matching pages.");
        JSONArray existing = loadExtensions();
        boolean updating = false;
        for (int i = 0; i < existing.length(); i++) {
            JSONObject current = existing.optJSONObject(i);
            if (current != null && current.optBoolean("custom", false)
                    && current.optString("name", "").equals(item.optString("name", ""))) {
                updating = true;
            }
        }
        new AlertDialog.Builder(this)
                .setTitle((updating ? "Update extension: " : "Install extension: ")
                        + item.optString("name", "Extension"))
                .setMessage(message.toString())
                .setPositiveButton(updating ? "Update" : "Install",
                        new android.content.DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(android.content.DialogInterface dialog, int which) {
                        try {
                            JSONArray items = loadExtensions();
                            JSONArray next = new JSONArray();
                            for (int i = 0; i < items.length(); i++) {
                                JSONObject current = items.optJSONObject(i);
                                if (current != null
                                        && current.optBoolean("custom", false)
                                        && current.optString("name", "").equals(
                                                item.optString("name", ""))) {
                                    deleteStoredExtension(current);
                                    continue;
                                }
                                next.put(items.opt(i));
                            }
                            item.remove("permissions");
                            JSONObject meta = storeExtensionFull(item);
                            next.put(meta);
                            saveSaved("extensions", next);
                            Toast.makeText(MainActivity.this,
                                    "Extension installed and enabled: "
                                            + item.optString("name", ""),
                                    Toast.LENGTH_SHORT).show();
                            Tab tab = currentTab();
                            if (tab != null && !tab.isHome) {
                                runExtensions(tab, "document_start");
                                runExtensions(tab);
                            }
                            openExtensionFull(meta, "popup");
                        } catch (Exception e) {
                            Toast.makeText(MainActivity.this,
                                    "Could not install extension: "
                                            + e.getMessage(),
                                    Toast.LENGTH_LONG).show();
                        }
                    }
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void showAddExtensionDialog() {
        LinearLayout form = new LinearLayout(this);
        form.setOrientation(LinearLayout.VERTICAL);
        form.setPadding(dp(20), dp(8), dp(20), dp(4));

        final EditText nameInput = dialogField(form, "Extension name", false);
        final EditText descInput = dialogField(form, "Short description", false);
        final EditText jsInput = dialogField(form,
                "JavaScript code (runs on every page)", true);
        final EditText cssInput = dialogField(form,
                "CSS code (optional)", true);

        new AlertDialog.Builder(this)
                .setTitle("Add Custom Extension")
                .setView(form)
                .setPositiveButton("Add Extension",
                        new android.content.DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(android.content.DialogInterface dialog, int which) {
                        String name = nameInput.getText().toString().trim();
                        String js = jsInput.getText().toString().trim();
                        String css = cssInput.getText().toString().trim();
                        if (name.length() == 0 || (js.length() == 0 && css.length() == 0)) {
                            Toast.makeText(MainActivity.this,
                                    "Give the extension a name and JavaScript or CSS code",
                                    Toast.LENGTH_LONG).show();
                            return;
                        }
                        try {
                            JSONArray items = loadExtensions();
                            JSONObject item = extensionJson(
                                    "custom-" + System.currentTimeMillis(), name,
                                    descInput.getText().toString().trim(), true, js, css);
                            item.put("custom", true);
                            items.put(item);
                            saveSaved("extensions", items);
                            Toast.makeText(MainActivity.this,
                                    "Extension added and enabled: " + name,
                                    Toast.LENGTH_SHORT).show();
                            Tab tab = currentTab();
                            if (tab != null && !tab.isHome) tab.webView.reload();
                        } catch (Exception e) {
                            Toast.makeText(MainActivity.this,
                                    "Could not save extension", Toast.LENGTH_SHORT).show();
                        }
                    }
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private EditText dialogField(LinearLayout form, String hint, boolean multiline) {
        EditText input = new EditText(this);
        input.setHint(hint);
        input.setTextSize(13.5f);
        input.setTextColor(INK);
        input.setHintTextColor(MUTED);
        input.setBackground(roundedStroke(BG, LINE, 12));
        input.setPadding(dp(12), dp(10), dp(12), dp(10));
        if (multiline) {
            input.setMinLines(3);
            input.setGravity(Gravity.TOP);
            input.setInputType(InputType.TYPE_CLASS_TEXT
                    | InputType.TYPE_TEXT_FLAG_MULTI_LINE
                    | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        } else {
            input.setSingleLine(true);
        }
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.setMargins(0, 0, 0, dp(10));
        input.setLayoutParams(lp);
        form.addView(input);
        return input;
    }

    // ---------- Search engines, including SearXNG ----------
    // SearXNG is a free, private metasearch engine. There is no single
    // official SearXNG server: anyone can run an instance. FUR-B ships
    // with public instances that were tested for search suggestions
    // (autocompleter) and lets the user add their own instance URL.
    // Public instances can be slow or go offline; a custom instance is
    // the most reliable option.

    private String searchEngine() {
        return prefs.getString("search_engine", "brave");
    }

    private String searxngInstance() {
        String instance = prefs.getString("searxng_instance", DEFAULT_SEARXNG);
        if (instance == null || instance.trim().length() == 0) return DEFAULT_SEARXNG;
        instance = instance.trim();
        while (instance.endsWith("/")) instance = instance.substring(0, instance.length() - 1);
        return instance;
    }

    private String searchEngineLabel() {
        String engine = searchEngine();
        if ("duckduckgo".equals(engine)) return "DuckDuckGo";
        if ("brave".equals(engine)) return "Brave Search";
        if ("bing".equals(engine)) return "Bing";
        if ("ecosia".equals(engine)) return "Ecosia";
        if ("mojeek".equals(engine)) return "Mojeek";
        if ("qwant".equals(engine)) return "Qwant";
        if ("startpage".equals(engine)) return "Startpage";
        if ("yandex".equals(engine)) return "Yandex";
        if ("baidu".equals(engine)) return "Baidu";
        if ("yahoo".equals(engine)) return "Yahoo Search";
        if ("perplexity".equals(engine)) return "Perplexity AI";
        if ("youtube".equals(engine)) return "YouTube";
        if ("searxng".equals(engine)) {
            String host = searxngInstance().replaceFirst("^https?://", "");
            return "SearXNG (" + host + ")";
        }
        return "Google";
    }

    private String searchBaseUrl() {
        String engine = searchEngine();
        if ("duckduckgo".equals(engine)) return "https://duckduckgo.com/?q=";
        if ("brave".equals(engine)) return "https://search.brave.com/search?q=";
        if ("bing".equals(engine)) return "https://www.bing.com/search?q=";
        if ("ecosia".equals(engine)) return "https://www.ecosia.org/search?q=";
        if ("mojeek".equals(engine)) return "https://www.mojeek.com/search?q=";
        if ("qwant".equals(engine)) return "https://www.qwant.com/?q=";
        if ("startpage".equals(engine)) return "https://www.startpage.com/sp/search?query=";
        if ("yandex".equals(engine)) return "https://yandex.com/search/?text=";
        if ("baidu".equals(engine)) return "https://www.baidu.com/s?wd=";
        if ("yahoo".equals(engine)) return "https://search.yahoo.com/search?p=";
        if ("perplexity".equals(engine)) return "https://www.perplexity.ai/search?q=";
        if ("youtube".equals(engine)) return "https://www.youtube.com/results?search_query=";
        if ("searxng".equals(engine)) return searxngInstance() + "/search?q=";
        return SEARCH_URL;
    }

    private String suggestionUrl(String encodedQuery) {
        String engine = searchEngine();
        if ("searxng".equals(engine)) {
            return searxngInstance() + "/autocompleter?q=" + encodedQuery;
        }
        if ("brave".equals(engine)) {
            return "https://search.brave.com/api/suggest?q=" + encodedQuery;
        }
        if ("bing".equals(engine) || "yahoo".equals(engine)) {
            return "https://api.bing.com/osjson.aspx?query=" + encodedQuery;
        }
        if ("ecosia".equals(engine)) {
            return "https://ac.ecosia.org/?q=" + encodedQuery;
        }
        if ("youtube".equals(engine)) {
            return "https://suggestqueries.google.com/complete/search?client=firefox&ds=yt&q="
                    + encodedQuery;
        }
        if (!"google".equals(engine)) {
            // Engines without a public suggestion API use DuckDuckGo
            // suggestions; the search itself still goes to the chosen engine.
            return "https://duckduckgo.com/ac/?q=" + encodedQuery + "&type=list";
        }
        return "https://suggestqueries.google.com/complete/search?client=firefox&q="
                + encodedQuery;
    }

    private void setSearchEngine(String engine, String instance) {
        SharedPreferences.Editor editor = prefs.edit();
        editor.putString("search_engine", engine);
        if (instance != null) editor.putString("searxng_instance", instance);
        editor.apply();
        Toast.makeText(this, "Search engine: " + searchEngineLabel(),
                Toast.LENGTH_SHORT).show();
    }

    private void showSearchEnginePicker() {
        LinearLayout sheet = overlaySheet("Search Engine");
        TextView note = text("SearXNG is a private metasearch engine with no "
                + "tracking. Public instances can be slow or go offline; "
                + "you can also add your own SearXNG instance.",
                12, MUTED, false);
        note.setPadding(dp(2), 0, dp(2), dp(12));
        sheet.addView(note);

        String current = searchEngine();
        ScrollView scroll = new ScrollView(this);
        LinearLayout list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        scroll.addView(list);
        sheet.addView(scroll, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(380)));

        addEngineRow(list, "Google", "google", null, "google".equals(current));
        addEngineRow(list, "DuckDuckGo - Private", "duckduckgo", null, "duckduckgo".equals(current));
        addEngineRow(list, "SearXNG - searx.be", "searxng", "https://searx.be",
                "searxng".equals(current) && searxngInstance().contains("searx.be"));
        addEngineRow(list, "SearXNG - priv.au", "searxng", "https://priv.au",
                "searxng".equals(current) && searxngInstance().contains("priv.au"));
        addEngineRow(list, "SearXNG - search.rhscz.eu", "searxng",
                "https://search.rhscz.eu",
                "searxng".equals(current) && searxngInstance().contains("rhscz"));
        addEngineRow(list, "Brave Search - Private", "brave", null, "brave".equals(current));
        addEngineRow(list, "Bing", "bing", null, "bing".equals(current));
        addEngineRow(list, "Ecosia - Plants trees", "ecosia", null, "ecosia".equals(current));
        addEngineRow(list, "Mojeek - Independent", "mojeek", null, "mojeek".equals(current));
        addEngineRow(list, "Qwant - Private", "qwant", null, "qwant".equals(current));
        addEngineRow(list, "Startpage - Private", "startpage", null, "startpage".equals(current));
        addEngineRow(list, "Perplexity AI - AI answers", "perplexity", null, "perplexity".equals(current));
        addEngineRow(list, "YouTube - Video search", "youtube", null, "youtube".equals(current));
        addEngineRow(list, "Yandex", "yandex", null, "yandex".equals(current));
        addEngineRow(list, "Baidu", "baidu", null, "baidu".equals(current));
        addEngineRow(list, "Yahoo Search", "yahoo", null, "yahoo".equals(current));

        TextView custom = sheetRow("+  Custom SearXNG Instance",
                "Add your own instance URL, for example https://search.example.com");
        custom.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                hideOverlay();
                showCustomSearxngDialog();
            }
        });
        list.addView(custom);
    }

    private void addEngineRow(LinearLayout sheet, String label,
                              final String engine, final String instance, boolean selected) {
        TextView row = sheetRow((selected ? "●  " : "○  ") + label,
                selected ? "Currently selected" : "Tap to use this search engine");
        row.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                setSearchEngine(engine, instance);
                showSearchEnginePicker();
            }
        });
        sheet.addView(row);
    }

    private void showCustomSearxngDialog() {
        LinearLayout form = new LinearLayout(this);
        form.setOrientation(LinearLayout.VERTICAL);
        form.setPadding(dp(20), dp(8), dp(20), dp(4));
        final EditText input = dialogField(form,
                "https://your-searxng-instance.example", false);
        input.setText(searxngInstance());
        input.setSelection(input.getText().length());

        new AlertDialog.Builder(this)
                .setTitle("Custom SearXNG Instance")
                .setMessage("Search and suggestions will use this instance. "
                        + "It must support /search and /autocompleter.")
                .setView(form)
                .setPositiveButton("Use Instance",
                        new android.content.DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(android.content.DialogInterface dialog, int which) {
                        String value = input.getText().toString().trim();
                        if (!value.startsWith("http://") && !value.startsWith("https://")) {
                            value = "https://" + value;
                        }
                        if (value.length() < 12 || !value.contains(".")) {
                            Toast.makeText(MainActivity.this,
                                    "Enter a valid instance URL", Toast.LENGTH_LONG).show();
                            return;
                        }
                        setSearchEngine("searxng", value);
                    }
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    // ---------- Themes 7 / 8 / 9, one at a time ----------
    // Design 7 Pulse, Design 8 River Flow, Design 9 Orbit.
    // User chose all three, one at a time: each is a full theme,
    // switchable in Menu > Theme, with an auto-rotate option that
    // shows a different theme on each app launch.

    private String themeName() {
        String theme = prefs == null ? "pulse" : prefs.getString("theme", "pulse");
        if (!"river".equals(theme) && !"orbit".equals(theme)) return "pulse";
        return theme;
    }

    private String themeLabel() {
        String theme = themeName();
        if ("river".equals(theme)) return "Design 8 - River Flow";
        if ("orbit".equals(theme)) return "Design 9 - Orbit";
        return "Design 7 - Pulse";
    }

    private android.graphics.drawable.Drawable themeWallpaper() {
        try {
            String name = "theme_" + themeName();
            int id = getResources().getIdentifier(name, "drawable",
                    getPackageName());
            if (id != 0) return getResources().getDrawable(id, null);
        } catch (Exception ignored) { }
        return null;
    }

    private String themeSymbol() {
        String theme = themeName();
        if ("river".equals(theme)) return "≈";
        if ("orbit".equals(theme)) return "◎";
        return "∿";
    }

    private String themeDecoration() {
        String theme = themeName();
        if ("river".equals(theme)) return "〜  〜  〜  〜  〜";
        if ("orbit".equals(theme)) return "·  ◎  ·  ○  ·  ◎  ·";
        return "─∿─∿─∿─∿─∿─";
    }

    private void applyThemeColors() {
        String theme = themeName();
        if ("river".equals(theme)) {
            GREEN = 0xFF10B981;
            CYAN = 0xFF06B6D4;
            DARK = 0xFF06231F;
            BG = 0xFFEFF8F5;
            LINE = 0xFFCDE8DF;
            HOME_TEXT = 0xFFFFFFFF;
            HOME_MUTED = 0xFFA7F3D0;
            TILE_BG = 0xFF0B3B34;
            TILE_TEXT = 0xFFFFFFFF;
            CHROME_BG = 0xFF06231F;
            HOME_TOP = 0xFF0A3D36;
            HOME_BOTTOM = 0xFF041A17;
        } else if ("orbit".equals(theme)) {
            GREEN = 0xFF22D3EE;
            CYAN = 0xFF818CF8;
            DARK = 0xFF050816;
            BG = 0xFFEEF1FB;
            LINE = 0xFFD6DDF2;
            HOME_TEXT = 0xFFFFFFFF;
            HOME_MUTED = 0xFFBFDBFE;
            TILE_BG = 0xFF111827;
            TILE_TEXT = 0xFFFFFFFF;
            CHROME_BG = 0xFF050816;
            HOME_TOP = 0xFF0B1026;
            HOME_BOTTOM = 0xFF02040A;
        } else {
            // Pulse (default)
            GREEN = 0xFF22C55E;
            CYAN = 0xFF0891B2;
            DARK = 0xFF050D09;
            BG = 0xFFEFF7F1;
            LINE = 0xFFCFE7D6;
            HOME_TEXT = 0xFFFFFFFF;
            HOME_MUTED = 0xFFB7E4C7;
            TILE_BG = 0xFF12291C;
            TILE_TEXT = 0xFFFFFFFF;
            CHROME_BG = 0xFF050D09;
            HOME_TOP = 0xFF07150D;
            HOME_BOTTOM = 0xFF020604;
        }
        INK = 0xFF101828;
        MUTED = 0xFF667085;
    }

    private void showThemePicker() {
        LinearLayout sheet = overlaySheet("Theme");
        TextView note = text("Three unique FUR-B designs, one at a time. "
                + "Pick one, or turn on auto-rotate to see a different "
                + "theme on each launch.", 12, MUTED, false);
        note.setPadding(dp(2), 0, dp(2), dp(12));
        sheet.addView(note);

        addThemeRow(sheet, "Design 7 - Pulse",
                "The browser that feels alive", "pulse");
        addThemeRow(sheet, "Design 8 - River Flow",
                "Browse with the flow", "river");
        addThemeRow(sheet, "Design 9 - Orbit",
                "Your tabs, in orbit", "orbit");

        boolean auto = prefs.getBoolean("theme_auto_rotate", true);
        TextView autoRow = sheetRow(
                (auto ? "●  " : "○  ") + "Auto-rotate themes",
                auto ? "On - a different theme each launch"
                        : "Off - tap to rotate 7, 8, 9 each launch");
        autoRow.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                boolean next = !prefs.getBoolean("theme_auto_rotate", true);
                prefs.edit().putBoolean("theme_auto_rotate", next).apply();
                Toast.makeText(MainActivity.this,
                        next ? "Auto-rotate on: 7, 8, 9 one at a time"
                                : "Auto-rotate off",
                        Toast.LENGTH_SHORT).show();
                showThemePicker();
            }
        });
        sheet.addView(autoRow);
    }

    private void addThemeRow(LinearLayout sheet, String label,
                             String detail, final String theme) {
        boolean selected = theme.equals(themeName());
        TextView row = sheetRow((selected ? "●  " : "○  ") + label,
                detail + (selected ? " · Current" : ""));
        row.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                prefs.edit().putString("theme", theme).apply();
                Toast.makeText(MainActivity.this,
                        "Theme: " + label, Toast.LENGTH_SHORT).show();
                recreate();
            }
        });
        sheet.addView(row);
    }

    // ---------- Extension gallery + add from URL ----------

    private void showExtensionGallery() {
        LinearLayout sheet = overlaySheet("Extension Gallery");
        TextView note = text("Tap a sample to add it as a custom extension. "
                + "You can edit its code later by deleting and re-adding, "
                + "or write your own with Add Custom Extension.",
                12, MUTED, false);
        note.setPadding(dp(2), 0, dp(2), dp(12));
        sheet.addView(note);

        addGalleryRow(sheet, "Auto Dark",
                "Dark background for every website", "",
                "html,body{background:#0d1117!important;color:#e6edf3!important}"
                + "a{color:#58a6ff!important}");
        addGalleryRow(sheet, "Big Text",
                "Larger, easier-to-read text", "",
                "body{font-size:20px!important;line-height:1.8!important}");
        addGalleryRow(sheet, "Remove Popups",
                "Hides common popup and overlay boxes",
                "(function(){document.querySelectorAll("
                + "'[class*=popup],[class*=modal],[id*=popup],[class*=overlay]')"
                + ".forEach(function(e){e.style.display='none'});"
                + "document.body.style.overflow='auto';})();", "");
        addGalleryRow(sheet, "Highlight Links",
                "Makes every link easy to see", "",
                "a{background:#fef08a!important;color:#111!important;"
                + "padding:0 3px;border-radius:4px}");
        addGalleryRow(sheet, "Clean Page",
                "Hides sidebars, banners and sticky bars", "",
                "aside,[class*=sidebar],[class*=banner],[class*=sticky]"
                + "{display:none!important}main,article{max-width:760px!important;"
                + "margin:auto!important}");
    }

    private void addGalleryRow(LinearLayout sheet, final String name,
                               final String description,
                               final String js, final String css) {
        TextView row = sheetRow("+  " + name, description);
        row.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                try {
                    JSONArray items = loadExtensions();
                    for (int i = 0; i < items.length(); i++) {
                        JSONObject existing = items.optJSONObject(i);
                        if (existing != null
                                && name.equals(existing.optString("name"))) {
                            Toast.makeText(MainActivity.this,
                                    name + " is already added",
                                    Toast.LENGTH_SHORT).show();
                            showExtensions();
                            return;
                        }
                    }
                    JSONObject item = extensionJson(
                            "custom-" + System.currentTimeMillis(),
                            name, description, true, js, css);
                    item.put("custom", true);
                    items.put(item);
                    saveSaved("extensions", items);
                    Toast.makeText(MainActivity.this,
                            "Extension added: " + name, Toast.LENGTH_SHORT).show();
                    Tab tab = currentTab();
                    if (tab != null && !tab.isHome) tab.webView.reload();
                } catch (Exception ignored) { }
                showExtensions();
            }
        });
        sheet.addView(row);
    }

    private void showAddExtensionFromUrlDialog() {
        LinearLayout form = new LinearLayout(this);
        form.setOrientation(LinearLayout.VERTICAL);
        form.setPadding(dp(20), dp(8), dp(20), dp(4));
        final EditText nameInput = dialogField(form, "Extension name", false);
        final EditText urlInput = dialogField(form,
                "https://example.com/extension.js", false);

        new AlertDialog.Builder(this)
                .setTitle("Add Extension from URL")
                .setMessage("The link should point to JavaScript or CSS code. "
                        + "Only add code from sources you trust: extensions "
                        + "run on every page you open.")
                .setView(form)
                .setPositiveButton("Download and Add",
                        new android.content.DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(android.content.DialogInterface dialog, int which) {
                        final String name = nameInput.getText().toString().trim();
                        final String url = urlInput.getText().toString().trim();
                        if (name.length() == 0 || !url.startsWith("http")) {
                            Toast.makeText(MainActivity.this,
                                    "Give a name and a valid URL",
                                    Toast.LENGTH_LONG).show();
                            return;
                        }
                        Toast.makeText(MainActivity.this,
                                "Downloading extension…", Toast.LENGTH_SHORT).show();
                        new Thread(new Runnable() {
                            @Override public void run() {
                                String code = "";
                                HttpURLConnection conn = null;
                                try {
                                    conn = (HttpURLConnection) new URL(url).openConnection();
                                    conn.setConnectTimeout(6000);
                                    conn.setReadTimeout(6000);
                                    conn.setRequestProperty("User-Agent", "FUR-B/1.5");
                                    BufferedReader reader = new BufferedReader(
                                            new InputStreamReader(
                                                    conn.getInputStream(), "UTF-8"));
                                    StringBuilder body = new StringBuilder();
                                    String line;
                                    while ((line = reader.readLine()) != null) {
                                        body.append(line).append("\n");
                                        if (body.length() > 200000) break;
                                    }
                                    reader.close();
                                    code = body.toString().trim();
                                } catch (Exception ignored) { }
                                finally {
                                    if (conn != null) conn.disconnect();
                                }
                                final String finalCode = code;
                                uiHandler.post(new Runnable() {
                                    @Override public void run() {
                                        if (finalCode.length() == 0) {
                                            Toast.makeText(MainActivity.this,
                                                    "Could not download extension code",
                                                    Toast.LENGTH_LONG).show();
                                            return;
                                        }
                                        try {
                                            boolean isCss = url.toLowerCase()
                                                    .contains(".css");
                                            JSONArray items = loadExtensions();
                                            JSONObject item = extensionJson(
                                                    "custom-" + System.currentTimeMillis(),
                                                    name, "From " + url, true,
                                                    isCss ? "" : finalCode,
                                                    isCss ? finalCode : "");
                                            item.put("custom", true);
                                            items.put(item);
                                            saveSaved("extensions", items);
                                            Toast.makeText(MainActivity.this,
                                                    "Extension added: " + name,
                                                    Toast.LENGTH_SHORT).show();
                                            Tab tab = currentTab();
                                            if (tab != null && !tab.isHome) {
                                                tab.webView.reload();
                                            }
                                        } catch (Exception ignored) { }
                                    }
                                });
                            }
                        }).start();
                    }
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    // ---------- Voice search + Tab search ----------

    private void startVoiceSearch() {
        try {
            Intent intent = new Intent(
                    android.speech.RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
            intent.putExtra(android.speech.RecognizerIntent.EXTRA_LANGUAGE_MODEL,
                    android.speech.RecognizerIntent.LANGUAGE_MODEL_WEB_SEARCH);
            intent.putExtra(android.speech.RecognizerIntent.EXTRA_PROMPT,
                    "Speak to search");
            startActivityForResult(intent, VOICE_SEARCH_REQUEST);
        } catch (Exception e) {
            Toast.makeText(this,
                    "Voice search is not available on this device",
                    Toast.LENGTH_LONG).show();
        }
    }

    private void showTabSearch() {
        LinearLayout sheet = overlaySheet("Tab Search");
        final EditText input = new EditText(this);
        input.setHint("Search open tabs");
        input.setSingleLine(true);
        input.setTextSize(14);
        input.setTextColor(INK);
        input.setHintTextColor(MUTED);
        input.setBackground(roundedStroke(BG, LINE, 999));
        input.setPadding(dp(16), dp(11), dp(16), dp(11));
        sheet.addView(input);

        ScrollView scroll = new ScrollView(this);
        final LinearLayout list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        list.setPadding(0, dp(10), 0, 0);
        scroll.addView(list);
        sheet.addView(scroll, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(320)));

        final Runnable render = new Runnable() {
            @Override public void run() {
                list.removeAllViews();
                String query = input.getText().toString().trim().toLowerCase();
                int shown = 0;
                for (int i = 0; i < tabs.size(); i++) {
                    final int index = i;
                    Tab tab = tabs.get(i);
                    String title = tab.isHome ? "Home" : tab.title;
                    String url = tab.isHome ? "FUR-B home" : tab.url;
                    String group = tab.group == null ? "" : tab.group;
                    if (query.length() > 0
                            && !title.toLowerCase().contains(query)
                            && !url.toLowerCase().contains(query)
                            && !group.toLowerCase().contains(query)) continue;
                    TextView row = sheetRow(
                            (index == currentIndex ? "\u25cf  " : "\u25cb  ")
                                    + (tab.isPrivate ? "Private \u00b7 " : "") + title,
                            (group.length() > 0 ? group + " \u00b7 " : "") + url);
                    row.setOnClickListener(new View.OnClickListener() {
                        @Override public void onClick(View v) {
                            hideOverlay();
                            showTab(index);
                        }
                    });
                    list.addView(row);
                    shown++;
                }
                if (shown == 0) {
                    TextView empty = text("No matching tabs.", 12.5f, MUTED, false);
                    empty.setPadding(dp(4), dp(8), dp(4), dp(8));
                    list.addView(empty);
                }
            }
        };
        input.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence c, int a, int b, int d) { }
            @Override public void onTextChanged(CharSequence c, int a, int b, int d) {
                render.run();
            }
            @Override public void afterTextChanged(Editable e) { }
        });
        render.run();
    }


    // ---------- Part 4: onboarding, offline pages, screenshot,
    // wallpaper, picture-in-picture ----------

    private void showOnboarding(boolean firstRun) {
        LinearLayout sheet = overlaySheet(firstRun ? "Welcome to FUR-B" : "Tips & Gestures");
        LinearLayout list = sheetList(sheet, 430);
        String[][] tips = {
            {"Swipe the address bar", "Swipe left or right on the address bar or bottom toolbar to switch tabs."},
            {"Pull to refresh", "At the top of a page, pull down and release to reload it."},
            {"Tab groups", "Open Tabs and long-press any tab to put it in a group, like Study or News."},
            {"Search suggestions", "Start typing and FUR-B shows history, bookmarks and web suggestions in a floating card."},
            {"Extensions", "Menu > Extensions: built-in tools plus your own JS/CSS extensions, from code or a URL."},
            {"Privacy", "Menu > Privacy Dashboard shows blocked ads/trackers and clear-data controls. Private tabs save no history."},
            {"Themes", "Pulse, River Flow and Orbit rotate each launch. Change them any time in Menu > Theme."},
            {"Save & share", "Save pages offline, take screenshots, set a home wallpaper and use picture-in-picture from the menu."}
        };
        for (String[] tip : tips) {
            list.addView(sheetRow(tip[0], tip[1]));
        }
        TextView done = sheetRow(firstRun ? "Get Started" : "Close", null);
        done.setGravity(Gravity.CENTER);
        done.setTextColor(Color.WHITE);
        done.setBackground(rounded(GREEN, 12));
        done.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { hideOverlay(); }
        });
        sheet.addView(done);
    }

    private JSONArray loadOfflinePages() {
        try {
            return new JSONArray(prefs.getString("offline_pages", "[]"));
        } catch (Exception e) {
            return new JSONArray();
        }
    }

    private int offlinePageCount() {
        return loadOfflinePages().length();
    }

    private void savePageOffline() {
        final Tab t = currentTab();
        if (t == null || t.isHome) {
            Toast.makeText(this, "Open a web page first, then save it offline",
                    Toast.LENGTH_LONG).show();
            return;
        }
        if (t.isPrivate) {
            Toast.makeText(this,
                    "Private pages are not saved. Open it in a normal tab to save offline.",
                    Toast.LENGTH_LONG).show();
            return;
        }
        try {
            File dir = new File(getFilesDir(), "offline");
            if (!dir.exists()) dir.mkdirs();
            String safe = t.title.replaceAll("[^A-Za-z0-9 _-]", "").trim();
            if (safe.length() == 0) safe = "page";
            if (safe.length() > 40) safe = safe.substring(0, 40);
            final File file = new File(dir,
                    safe + "-" + System.currentTimeMillis() + ".mht");
            final String title = t.title;
            final String url = t.url;
            Toast.makeText(this, "Saving page offline...", Toast.LENGTH_SHORT).show();
            t.webView.saveWebArchive(file.getAbsolutePath(), false,
                    new ValueCallback<String>() {
                @Override public void onReceiveValue(String savedPath) {
                    if (savedPath == null) {
                        Toast.makeText(MainActivity.this,
                                "Could not save this page offline",
                                Toast.LENGTH_LONG).show();
                        return;
                    }
                    try {
                        JSONArray pages = loadOfflinePages();
                        JSONObject item = new JSONObject();
                        item.put("title", title);
                        item.put("url", url);
                        item.put("file", file.getAbsolutePath());
                        item.put("time", System.currentTimeMillis());
                        pages.put(item);
                        prefs.edit().putString("offline_pages", pages.toString()).apply();
                    } catch (Exception ignored) { }
                    Toast.makeText(MainActivity.this,
                            "Saved offline. Find it in Menu > Saved Pages.",
                            Toast.LENGTH_LONG).show();
                }
            });
        } catch (Exception e) {
            Toast.makeText(this, "Could not save this page offline",
                    Toast.LENGTH_LONG).show();
        }
    }

    private void showSavedPages() {
        final JSONArray pages = loadOfflinePages();
        LinearLayout sheet = overlaySheet("Saved Pages");
        if (pages.length() == 0) {
            TextView empty = text("No saved pages yet. Open a page and use "
                    + "Menu > Save Page Offline to read it without internet.",
                    13, MUTED, false);
            empty.setPadding(dp(4), dp(6), dp(4), dp(10));
            sheet.addView(empty);
            return;
        }
        LinearLayout list = sheetList(sheet, 420);
        for (int i = pages.length() - 1; i >= 0; i--) {
            final int index = i;
            JSONObject item = pages.optJSONObject(i);
            if (item == null) continue;
            final String title = item.optString("title", "Saved page");
            final String filePath = item.optString("file", "");
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setBackground(rounded(BG, 12));
            row.setPadding(dp(12), dp(10), dp(6), dp(10));
            LinearLayout.LayoutParams rowLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT);
            rowLp.setMargins(0, 0, 0, dp(7));
            row.setLayoutParams(rowLp);
            LinearLayout labels = new LinearLayout(this);
            labels.setOrientation(LinearLayout.VERTICAL);
            TextView titleView = text(title, 14, INK, true);
            titleView.setSingleLine(true);
            TextView detail = text("Offline copy of " + item.optString("url", ""),
                    11.5f, MUTED, false);
            detail.setSingleLine(true);
            labels.addView(titleView);
            labels.addView(detail);
            row.addView(labels, new LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            TextView delete = iconButton("\u00d7", 20);
            delete.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    try {
                        new File(filePath).delete();
                        JSONArray next = new JSONArray();
                        for (int j = 0; j < pages.length(); j++) {
                            if (j != index) next.put(pages.get(j));
                        }
                        prefs.edit().putString("offline_pages", next.toString()).apply();
                    } catch (Exception ignored) { }
                    showSavedPages();
                }
            });
            row.addView(delete);
            row.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    File file = new File(filePath);
                    if (!file.exists()) {
                        Toast.makeText(MainActivity.this,
                                "This saved copy is missing. Save the page again.",
                                Toast.LENGTH_LONG).show();
                        return;
                    }
                    hideOverlay();
                    Tab t = currentTab();
                    if (t == null) return;
                    t.isHome = false;
                    t.title = title;
                    t.url = Uri.fromFile(file).toString();
                    updateTabUi(t);
                    t.webView.loadUrl(t.url);
                    updateChrome();
                }
            });
            list.addView(row);
        }
        TextView note = text("Saved pages stay on this device only. "
                + "Some sites save without all images or video.",
                11.5f, MUTED, false);
        note.setPadding(dp(4), dp(8), dp(4), dp(4));
        list.addView(note);
    }

    private void takeScreenshot() {
        uiHandler.postDelayed(new Runnable() {
            @Override public void run() {
                try {
                    if (root.getWidth() == 0 || root.getHeight() == 0) return;
                    Bitmap bitmap = Bitmap.createBitmap(root.getWidth(),
                            root.getHeight(), Bitmap.Config.ARGB_8888);
                    Canvas canvas = new Canvas(bitmap);
                    root.draw(canvas);
                    String name = "FUR-B-" + System.currentTimeMillis() + ".png";
                    Uri savedUri = null;
                    if (Build.VERSION.SDK_INT >= 29) {
                        ContentValues values = new ContentValues();
                        values.put(MediaStore.Images.Media.DISPLAY_NAME, name);
                        values.put(MediaStore.Images.Media.MIME_TYPE, "image/png");
                        values.put(MediaStore.Images.Media.RELATIVE_PATH,
                                Environment.DIRECTORY_PICTURES + "/FUR-B");
                        values.put(MediaStore.Images.Media.IS_PENDING, 1);
                        savedUri = getContentResolver().insert(
                                MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values);
                        if (savedUri != null) {
                            OutputStream out = getContentResolver()
                                    .openOutputStream(savedUri);
                            bitmap.compress(Bitmap.CompressFormat.PNG, 100, out);
                            out.close();
                            values.clear();
                            values.put(MediaStore.Images.Media.IS_PENDING, 0);
                            getContentResolver().update(savedUri, values, null, null);
                        }
                    } else {
                        File dir = new File(getExternalFilesDir(
                                Environment.DIRECTORY_PICTURES), "FUR-B");
                        if (!dir.exists()) dir.mkdirs();
                        File file = new File(dir, name);
                        FileOutputStream out = new FileOutputStream(file);
                        bitmap.compress(Bitmap.CompressFormat.PNG, 100, out);
                        out.close();
                    }
                    bitmap.recycle();
                    Toast.makeText(MainActivity.this,
                            "Screenshot saved to Pictures/FUR-B",
                            Toast.LENGTH_LONG).show();
                    if (savedUri != null) {
                        Intent share = new Intent(Intent.ACTION_SEND);
                        share.setType("image/png");
                        share.putExtra(Intent.EXTRA_STREAM, savedUri);
                        share.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                        try {
                            startActivity(Intent.createChooser(share, "Share screenshot"));
                        } catch (Exception ignored) { }
                    }
                } catch (Exception e) {
                    Toast.makeText(MainActivity.this,
                            "Could not take a screenshot", Toast.LENGTH_LONG).show();
                }
            }
        }, 280);
    }

    private File wallpaperFile() {
        return new File(getFilesDir(), "wallpaper.jpg");
    }

    private Bitmap loadWallpaperBitmap() {
        if (wallpaperBitmap != null) return wallpaperBitmap;
        File file = wallpaperFile();
        if (!file.exists()) return null;
        try {
            wallpaperBitmap = BitmapFactory.decodeFile(file.getAbsolutePath());
        } catch (Exception e) {
            wallpaperBitmap = null;
        }
        return wallpaperBitmap;
    }

    private void showWallpaperOptions() {
        if (!wallpaperFile().exists()) {
            pickWallpaper();
            return;
        }
        new AlertDialog.Builder(this)
                .setTitle("Home Wallpaper")
                .setItems(new String[]{"Change photo", "Remove wallpaper"},
                        new android.content.DialogInterface.OnClickListener() {
                    @Override public void onClick(android.content.DialogInterface d, int which) {
                        if (which == 0) {
                            pickWallpaper();
                        } else {
                            wallpaperFile().delete();
                            wallpaperBitmap = null;
                            refreshHomeViews();
                            Toast.makeText(MainActivity.this,
                                    "Wallpaper removed", Toast.LENGTH_SHORT).show();
                        }
                    }
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void pickWallpaper() {
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType("image/*");
        try {
            startActivityForResult(intent, WALLPAPER_REQUEST);
        } catch (Exception e) {
            Toast.makeText(this, "No photo picker available on this device",
                    Toast.LENGTH_LONG).show();
        }
    }

    private void saveWallpaper(Uri uri) {
        new Thread(new Runnable() {
            @Override public void run() {
                boolean ok = false;
                try {
                    InputStream in = getContentResolver().openInputStream(uri);
                    BitmapFactory.Options bounds = new BitmapFactory.Options();
                    bounds.inJustDecodeBounds = true;
                    BitmapFactory.decodeStream(in, null, bounds);
                    in.close();
                    int sample = 1;
                    while (bounds.outWidth / sample > 1440
                            || bounds.outHeight / sample > 2560) {
                        sample *= 2;
                    }
                    BitmapFactory.Options options = new BitmapFactory.Options();
                    options.inSampleSize = sample;
                    in = getContentResolver().openInputStream(uri);
                    Bitmap bitmap = BitmapFactory.decodeStream(in, null, options);
                    in.close();
                    if (bitmap != null) {
                        FileOutputStream out = new FileOutputStream(wallpaperFile());
                        bitmap.compress(Bitmap.CompressFormat.JPEG, 88, out);
                        out.close();
                        bitmap.recycle();
                        ok = true;
                    }
                } catch (Exception ignored) { }
                final boolean success = ok;
                uiHandler.post(new Runnable() {
                    @Override public void run() {
                        if (success) {
                            wallpaperBitmap = null;
                            refreshHomeViews();
                            Toast.makeText(MainActivity.this,
                                    "Wallpaper set on the home page",
                                    Toast.LENGTH_LONG).show();
                        } else {
                            Toast.makeText(MainActivity.this,
                                    "Could not use that photo as wallpaper",
                                    Toast.LENGTH_LONG).show();
                        }
                    }
                });
            }
        }).start();
    }

    private void enterPip() {
        if (Build.VERSION.SDK_INT < 26) {
            Toast.makeText(this,
                    "Picture-in-Picture needs Android 8 or newer",
                    Toast.LENGTH_LONG).show();
            return;
        }
        try {
            PictureInPictureParams params = new PictureInPictureParams.Builder()
                    .setAspectRatio(new Rational(16, 9))
                    .build();
            enterPictureInPictureMode(params);
        } catch (Exception e) {
            Toast.makeText(this,
                    "Picture-in-Picture is not available right now",
                    Toast.LENGTH_LONG).show();
        }
    }

    // ---------- AI Chat (DuckDuckGo AI) + Developer Tools ----------

    private void showAiChat() {
        hideOverlay();
        LinearLayout panel = new LinearLayout(this);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setBackground(rounded(Color.WHITE, 22));
        panel.setElevation(dp(10));

        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);
        header.setPadding(dp(16), dp(12), dp(10), dp(8));
        TextView title = text("AI Chat", 16, INK, true);
        TextView subtitle = text("  DuckDuckGo AI models", 11.5f, MUTED, false);
        TextView close = text("✕", 17, INK, true);
        close.setGravity(Gravity.CENTER);
        close.setPadding(dp(10), dp(4), dp(10), dp(4));
        header.addView(title);
        header.addView(subtitle, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        header.addView(close);
        panel.addView(header);

        TextView note = text("Free AI models by DuckDuckGo. "
                + "Pick a model inside the chat. No FUR-B account needed.",
                11.5f, MUTED, false);
        note.setPadding(dp(16), 0, dp(16), dp(8));
        panel.addView(note);

        WebView aiView = new WebView(this);
        WebSettings settings = aiView.getSettings();
        settings.setJavaScriptEnabled(true);
        settings.setDomStorageEnabled(true);
        settings.setLoadWithOverviewMode(true);
        settings.setUseWideViewPort(true);
        aiView.setWebViewClient(new WebViewClient());
        aiView.loadUrl("https://duck.ai/");
        panel.addView(aiView, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(520)));

        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.setMargins(dp(10), dp(10), dp(10), dp(10));
        overlay.removeAllViews();
        overlay.setBackgroundColor(0x66000000);
        overlay.addView(panel, lp);
        overlay.setVisibility(View.VISIBLE);
        panel.setAlpha(0f);
        panel.setTranslationY(dp(16));
        panel.animate().alpha(1f).translationY(0).setDuration(200).start();

        close.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                aiView.stopLoading();
                aiView.destroy();
                hideOverlay();
            }
        });
        overlay.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                aiView.stopLoading();
                aiView.destroy();
                hideOverlay();
            }
        });
        panel.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { }
        });
    }

    private void showDevTools() {
        final Tab tab = currentTab();
        LinearLayout sheet = overlaySheet("Developer Tools");
        String info = tab == null || tab.isHome
                ? "Open a web page to use developer tools."
                : tab.title + "\n" + tab.url;
        TextView infoView = text(info, 12, MUTED, false);
        infoView.setPadding(dp(2), 0, dp(2), dp(12));
        sheet.addView(infoView);

        TextView sourceRow = sheetRow("View Page Source",
                "Open view-source for this page");
        sourceRow.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                if (tab == null || tab.isHome) {
                    Toast.makeText(MainActivity.this,
                            "Open a page first", Toast.LENGTH_SHORT).show();
                    return;
                }
                hideOverlay();
                newTab("view-source:" + tab.url, tab.isPrivate);
                showTab(tabs.size() - 1);
            }
        });
        sheet.addView(sourceRow);

        TextView cacheRow = sheetRow("Clear Cache",
                "Clear cached files for all tabs");
        cacheRow.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                for (Tab t : tabs) t.webView.clearCache(true);
                Toast.makeText(MainActivity.this,
                        "Cache cleared", Toast.LENGTH_SHORT).show();
                hideOverlay();
            }
        });
        sheet.addView(cacheRow);

        TextView consoleLabel = text("JavaScript Console", 13, INK, true);
        consoleLabel.setPadding(dp(2), dp(14), 0, dp(8));
        sheet.addView(consoleLabel);

        final EditText consoleInput = new EditText(this);
        consoleInput.setHint("document.title");
        consoleInput.setTextSize(13);
        consoleInput.setTextColor(INK);
        consoleInput.setHintTextColor(MUTED);
        consoleInput.setBackground(roundedStroke(BG, LINE, 12));
        consoleInput.setPadding(dp(12), dp(10), dp(12), dp(10));
        consoleInput.setInputType(InputType.TYPE_CLASS_TEXT
                | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        sheet.addView(consoleInput);

        final TextView consoleOutput = text("", 12, MUTED, false);
        consoleOutput.setPadding(dp(2), dp(10), dp(2), dp(4));
        sheet.addView(consoleOutput);

        TextView runRow = sheetRow("Run", "Run JavaScript on the current page");
        runRow.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                if (tab == null || tab.isHome) {
                    consoleOutput.setText("Open a web page first.");
                    return;
                }
                String code = consoleInput.getText().toString().trim();
                if (code.length() == 0) code = "document.title";
                consoleOutput.setText("Running…");
                tab.webView.evaluateJavascript(
                        "(function(){try{return String(eval("
                                + JSONObject.quote(code)
                                + "))}catch(e){return 'Error: '+e.message}})()",
                        new android.webkit.ValueCallback<String>() {
                            @Override public void onReceiveValue(String value) {
                                consoleOutput.setText(value == null ? "null" : value);
                            }
                        });
            }
        });
        sheet.addView(runRow);
    }

    // ---------- Split Screen ----------
    // A second page in a resizable bottom pane, above the current tab.
    // Drag the divider to resize. The split page has its own back,
    // forward, reload and address; it can be promoted to a full tab.

    private void showSplitPicker() {
        if (splitWebView != null && splitPane.getVisibility() == View.VISIBLE) {
            closeSplit();
            Toast.makeText(this, "Split Screen closed", Toast.LENGTH_SHORT).show();
            return;
        }
        LinearLayout sheet = overlaySheet("Split Screen");
        TextView note = text("Open a second page below the current tab. "
                + "Drag the divider to resize it. Split pages are not "
                + "added to history.", 12, MUTED, false);
        note.setPadding(dp(2), 0, dp(2), dp(12));
        sheet.addView(note);
        LinearLayout list = sheetList(sheet, 360);
        Tab cur = currentTab();
        if (cur != null && !cur.isHome && cur.url != null
                && cur.url.startsWith("http")) {
            final String url = cur.url;
            addMenuRow(list, "This Page Again", cur.title, new Runnable() {
                @Override public void run() { openSplit(url); }
            });
        }
        for (int i = 0; i < tabs.size(); i++) {
            if (i == currentIndex) continue;
            Tab t = tabs.get(i);
            if (t.isHome || t.url == null || !t.url.startsWith("http")) continue;
            final String url = t.url;
            addMenuRow(list, t.title, url, new Runnable() {
                @Override public void run() { openSplit(url); }
            });
        }
        addMenuRow(list, "Enter Address or Search", null, new Runnable() {
            @Override public void run() { showSplitAddressDialog(""); }
        });
    }

    private void showSplitAddressDialog(String prefill) {
        LinearLayout form = new LinearLayout(this);
        form.setOrientation(LinearLayout.VERTICAL);
        form.setPadding(dp(20), dp(8), dp(20), dp(4));
        final EditText input = dialogField(form, "Search or enter address", false);
        input.setText(prefill);
        new AlertDialog.Builder(this)
                .setTitle("Split Screen")
                .setView(form)
                .setPositiveButton("Open", new android.content.DialogInterface.OnClickListener() {
                    @Override public void onClick(android.content.DialogInterface d, int w) {
                        String value = input.getText().toString().trim();
                        if (value.length() == 0) return;
                        String url = normalize(value);
                        if (splitWebView != null
                                && splitPane.getVisibility() == View.VISIBLE) {
                            splitWebView.loadUrl(upgradeHttps(url));
                        } else {
                            openSplit(url);
                        }
                    }
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private TextView splitHeaderButton(String label, String description) {
        TextView t = text(label, 17, Color.WHITE, true);
        t.setGravity(Gravity.CENTER);
        t.setContentDescription(description);
        t.setPadding(dp(9), dp(7), dp(9), dp(7));
        return t;
    }

    private void openSplit(String url) {
        hideOverlay();
        if (splitWebView != null) {
            splitPane.setVisibility(View.VISIBLE);
            splitWebView.loadUrl(upgradeHttps(url));
            splitFocused = true;
            return;
        }
        Tab cur = currentTab();
        boolean priv = cur != null && cur.isPrivate;
        try {
            CookieManager.getInstance().setAcceptCookie(!priv);
        } catch (Exception ignored) { }

        splitPane.removeAllViews();
        // Drag divider.
        TextView handle = text("━", 12, MUTED, true);
        handle.setGravity(Gravity.CENTER);
        handle.setBackgroundColor(CHROME_BG);
        handle.setPadding(0, dp(3), 0, dp(1));
        handle.setContentDescription("Drag to resize split screen");
        handle.setOnTouchListener(new View.OnTouchListener() {
            private float startY;
            private int startHeight;
            @Override public boolean onTouch(View v, MotionEvent e) {
                if (e.getAction() == MotionEvent.ACTION_DOWN) {
                    startY = e.getRawY();
                    startHeight = splitPane.getHeight();
                    return true;
                }
                if (e.getAction() == MotionEvent.ACTION_MOVE) {
                    int max = stageView.getHeight() - dp(150);
                    int height = startHeight + (int) (startY - e.getRawY());
                    height = Math.max(dp(190), Math.min(height, Math.max(dp(190), max)));
                    FrameLayout.LayoutParams lp =
                            (FrameLayout.LayoutParams) splitPane.getLayoutParams();
                    lp.height = height;
                    splitPane.setLayoutParams(lp);
                    return true;
                }
                return e.getAction() == MotionEvent.ACTION_UP;
            }
        });
        splitPane.addView(handle, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);
        header.setBackgroundColor(priv ? PRIVATE_BG : CHROME_BG);
        header.setPadding(dp(4), dp(2), dp(4), dp(5));
        TextView back = splitHeaderButton("‹", "Split back");
        TextView forward = splitHeaderButton("›", "Split forward");
        TextView reload = splitHeaderButton("⟳", "Split reload");
        splitTitle = text("Split Screen", 12.5f, Color.WHITE, true);
        splitTitle.setSingleLine(false);
        splitTitle.setMaxLines(2);
        splitTitle.setPadding(dp(6), 0, dp(6), 0);
        TextView promote = splitHeaderButton("↗", "Open split page in a tab");
        TextView close = splitHeaderButton("✕", "Close split screen");
        header.addView(back);
        header.addView(forward);
        header.addView(reload);
        header.addView(splitTitle, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        header.addView(promote);
        header.addView(close);
        splitPane.addView(header, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        splitWebView = new WebView(this);
        WebSettings s = splitWebView.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setDatabaseEnabled(true);
        s.setAllowFileAccess(true);
        s.setAllowContentAccess(true);
        s.setLoadWithOverviewMode(true);
        s.setUseWideViewPort(true);
        s.setSupportZoom(true);
        s.setBuiltInZoomControls(true);
        s.setDisplayZoomControls(false);
        s.setLoadsImagesAutomatically(!prefs.getBoolean("data_saver", false));
        s.setTextZoom(prefs.getInt("text_zoom", 100));
        s.setMixedContentMode(WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE);
        if (Build.VERSION.SDK_INT >= 26) s.setSafeBrowsingEnabled(true);
        String ua = WebSettings.getDefaultUserAgent(this);
        s.setUserAgentString(desktopMode
                ? "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 "
                        + "(KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36 FUR-B/1.0"
                : ua + " FUR-B/1.0");
        try {
            CookieManager.getInstance().setAcceptThirdPartyCookies(splitWebView,
                    !priv && !prefs.getBoolean("block_3p_cookies", false));
        } catch (Exception ignored) { }
        splitWebView.setOnTouchListener(new View.OnTouchListener() {
            @Override public boolean onTouch(View v, MotionEvent e) {
                if (e.getAction() == MotionEvent.ACTION_DOWN) splitFocused = true;
                return false;
            }
        });
        splitWebView.setDownloadListener(new DownloadListener() {
            @Override public void onDownloadStart(String u, String agent,
                    String disposition, String mime, long length) {
                startDownload(u, agent, disposition, mime);
            }
        });
        splitWebView.setWebViewClient(new WebViewClient() {
            @Override public boolean shouldOverrideUrlLoading(WebView view,
                    WebResourceRequest request) {
                return splitHandleNavigation(request.getUrl());
            }
            @SuppressWarnings("deprecation")
            @Override public boolean shouldOverrideUrlLoading(WebView view, String u) {
                return splitHandleNavigation(Uri.parse(u));
            }
            @Override public WebResourceResponse shouldInterceptRequest(WebView view,
                    WebResourceRequest request) {
                if (adBlockEnabled && isBlockedHost(request.getUrl().getHost())) {
                    blockedCount++;
                    totalBlockedCount++;
                    return new WebResourceResponse("text/plain", "utf-8",
                            new ByteArrayInputStream(new byte[0]));
                }
                return super.shouldInterceptRequest(view, request);
            }
            @Override public void onPageFinished(WebView view, String u) {
                if (splitTitle != null) {
                    String title = view.getTitle();
                    splitTitle.setText((title == null || title.trim().length() == 0
                            ? "Split Screen" : title.trim()) + "\n" + u);
                }
            }
        });
        splitWebView.setWebChromeClient(new WebChromeClient() {
            @Override public boolean onShowFileChooser(WebView view,
                    ValueCallback<Uri[]> callback, FileChooserParams params) {
                filePathCallback = callback;
                Intent intent = new Intent(Intent.ACTION_GET_CONTENT);
                intent.addCategory(Intent.CATEGORY_OPENABLE);
                intent.setType("*/*");
                try {
                    startActivityForResult(Intent.createChooser(intent, "Choose a file"),
                            FILE_CHOOSER_REQUEST);
                } catch (ActivityNotFoundException e) {
                    filePathCallback = null;
                    Toast.makeText(MainActivity.this, "No file picker available",
                            Toast.LENGTH_SHORT).show();
                    return false;
                }
                return true;
            }
            @Override public void onShowCustomView(View view, CustomViewCallback callback) {
                showFullscreen(view, callback);
            }
            @Override public void onHideCustomView() { hideFullscreen(); }
        });
        splitPane.addView(splitWebView, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        back.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                splitFocused = true;
                if (splitWebView != null && splitWebView.canGoBack()) {
                    splitWebView.goBack();
                }
            }
        });
        forward.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                splitFocused = true;
                if (splitWebView != null && splitWebView.canGoForward()) {
                    splitWebView.goForward();
                }
            }
        });
        reload.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                if (splitWebView != null) splitWebView.reload();
            }
        });
        splitTitle.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                String current = splitWebView == null ? "" : splitWebView.getUrl();
                showSplitAddressDialog(current == null ? "" : current);
            }
        });
        promote.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                if (splitWebView == null || splitWebView.getUrl() == null) return;
                String u = splitWebView.getUrl();
                Tab cur2 = currentTab();
                closeSplit();
                newTab(u, cur2 != null && cur2.isPrivate);
                showTab(tabs.size() - 1);
            }
        });
        close.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { closeSplit(); }
        });

        FrameLayout.LayoutParams lp =
                (FrameLayout.LayoutParams) splitPane.getLayoutParams();
        int stageHeight = stageView.getHeight();
        lp.height = stageHeight > 0 ? Math.max(dp(260), stageHeight / 2) : dp(340);
        splitPane.setLayoutParams(lp);
        splitPane.setVisibility(View.VISIBLE);
        splitFocused = true;
        splitWebView.loadUrl(upgradeHttps(url));
    }

    private boolean splitHandleNavigation(Uri uri) {
        if (uri == null) return false;
        String scheme = uri.getScheme() == null ? "" : uri.getScheme().toLowerCase();
        if (scheme.equals("http") && prefs.getBoolean("https_only", false)) {
            if (splitWebView != null) {
                splitWebView.loadUrl("https" + uri.toString().substring(4));
            }
            return true;
        }
        if (scheme.equals("http") || scheme.equals("https") || scheme.equals("about")
                || scheme.equals("data") || scheme.equals("blob")
                || scheme.equals("file")) {
            return false;
        }
        try {
            Intent intent = scheme.equals("intent")
                    ? Intent.parseUri(uri.toString(), Intent.URI_INTENT_SCHEME)
                    : new Intent(Intent.ACTION_VIEW, uri);
            startActivity(intent);
        } catch (Exception e) {
            Toast.makeText(this, "No app can open this link", Toast.LENGTH_SHORT).show();
        }
        return true;
    }

    private void closeSplit() {
        splitFocused = false;
        if (splitPane != null) {
            splitPane.setVisibility(View.GONE);
            splitPane.removeAllViews();
        }
        if (splitWebView != null) {
            try {
                splitWebView.stopLoading();
                splitWebView.loadUrl("about:blank");
                splitWebView.clearHistory();
                splitWebView.destroy();
            } catch (Exception ignored) { }
            splitWebView = null;
        }
        splitTitle = null;
        Tab cur = currentTab();
        try {
            CookieManager.getInstance().setAcceptCookie(cur == null || !cur.isPrivate);
        } catch (Exception ignored) { }
    }

    // ---------- Password Vault ----------
    // Logins are encrypted with an AES-256-GCM key held in the Android
    // Keystore and stored only in this app's private storage. There is
    // no account, no sync and no server. Honest limit: anyone who can
    // unlock this phone and open FUR-B can open the vault, so keep a
    // strong device lock. Uninstalling or clearing app data deletes it.

    private JSONArray loadVault() { return loadSaved("vault_items"); }

    private int vaultCount() { return loadVault().length(); }

    private SecretKey vaultKey() throws Exception {
        KeyStore keyStore = KeyStore.getInstance("AndroidKeyStore");
        keyStore.load(null);
        if (keyStore.containsAlias("furb_vault_key")) {
            return ((KeyStore.SecretKeyEntry) keyStore.getEntry(
                    "furb_vault_key", null)).getSecretKey();
        }
        KeyGenerator generator = KeyGenerator.getInstance(
                KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore");
        generator.init(new KeyGenParameterSpec.Builder("furb_vault_key",
                KeyProperties.PURPOSE_ENCRYPT | KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build());
        return generator.generateKey();
    }

    private String[] vaultEncrypt(String plain) throws Exception {
        Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(Cipher.ENCRYPT_MODE, vaultKey());
        byte[] iv = cipher.getIV();
        byte[] encrypted = cipher.doFinal(plain.getBytes("UTF-8"));
        return new String[]{
                Base64.encodeToString(iv, Base64.NO_WRAP),
                Base64.encodeToString(encrypted, Base64.NO_WRAP)};
    }

    private String vaultDecrypt(String ivBase64, String cipherBase64) throws Exception {
        Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(Cipher.DECRYPT_MODE, vaultKey(), new GCMParameterSpec(128,
                Base64.decode(ivBase64, Base64.NO_WRAP)));
        return new String(cipher.doFinal(
                Base64.decode(cipherBase64, Base64.NO_WRAP)), "UTF-8");
    }

    private String vaultPassword(JSONObject item) {
        try {
            return vaultDecrypt(item.optString("iv"), item.optString("cipher"));
        } catch (Exception e) {
            return null;
        }
    }

    private void showVault() {
        LinearLayout sheet = overlaySheet("Password Vault");
        TextView note = text("Encrypted on this device only (Android Keystore). "
                + "No sync, no server. Anyone who can unlock this phone can "
                + "open the vault - keep a strong device lock.", 12, MUTED, false);
        note.setPadding(dp(2), 0, dp(2), dp(12));
        sheet.addView(note);
        LinearLayout list = sheetList(sheet, 420);
        addMenuRow(list, "+  Add Login", null, new Runnable() {
            @Override public void run() {
                Tab t = currentTab();
                String site = t != null && !t.isHome ? hostOf(t.url) : "";
                showVaultEdit(null, site, "", "");
            }
        });
        addMenuRow(list, "Save Login From This Page",
                "Reads the username and password typed on this page",
                new Runnable() {
            @Override public void run() { saveLoginFromPage(); }
        });
        JSONArray items = loadVault();
        if (items.length() == 0) {
            TextView empty = text("No logins saved yet.", 13, MUTED, false);
            empty.setPadding(dp(4), dp(14), dp(4), dp(4));
            list.addView(empty);
        }
        for (int i = 0; i < items.length(); i++) {
            JSONObject item = items.optJSONObject(i);
            if (item == null) continue;
            final String id = item.optString("id");
            addMenuRow(list, item.optString("site", "Login"),
                    item.optString("username", ""), new Runnable() {
                @Override public void run() { showVaultItem(id, false); }
            });
        }
    }

    private JSONObject vaultItemById(String id) {
        JSONArray items = loadVault();
        for (int i = 0; i < items.length(); i++) {
            JSONObject item = items.optJSONObject(i);
            if (item != null && id.equals(item.optString("id"))) return item;
        }
        return null;
    }

    private void showVaultItem(final String id, final boolean reveal) {
        final JSONObject item = vaultItemById(id);
        if (item == null) { showVault(); return; }
        final String password = vaultPassword(item);
        LinearLayout sheet = overlaySheet(item.optString("site", "Login"));
        TextView detail = text("Username: " + item.optString("username", "")
                + "\nPassword: " + (password == null ? "(could not decrypt)"
                        : reveal ? password : "••••••••"),
                13.5f, INK, false);
        detail.setPadding(dp(2), 0, dp(2), dp(12));
        sheet.addView(detail);
        LinearLayout list = sheetList(sheet, 380);
        addMenuRow(list, "Fill On This Page",
                "Fills the login form on the current tab", new Runnable() {
            @Override public void run() { fillLogin(item); }
        });
        addMenuRow(list, reveal ? "Hide Password" : "Show Password", null,
                new Runnable() {
            @Override public void run() { showVaultItem(id, !reveal); }
        });
        addMenuRow(list, "Copy Username", null, new Runnable() {
            @Override public void run() {
                copyToClipboard("username", item.optString("username", ""), false);
            }
        });
        addMenuRow(list, "Copy Password", "Clipboard is cleared after 60 seconds",
                new Runnable() {
            @Override public void run() {
                if (password != null) copyToClipboard("password", password, true);
            }
        });
        addMenuRow(list, "Edit", null, new Runnable() {
            @Override public void run() {
                showVaultEdit(id, item.optString("site", ""),
                        item.optString("username", ""),
                        password == null ? "" : password);
            }
        });
        addMenuRow(list, "Delete", null, new Runnable() {
            @Override public void run() {
                new AlertDialog.Builder(MainActivity.this)
                        .setTitle("Delete login?")
                        .setMessage(item.optString("site", ""))
                        .setPositiveButton("Delete",
                                new android.content.DialogInterface.OnClickListener() {
                            @Override public void onClick(
                                    android.content.DialogInterface d, int w) {
                                JSONArray items = loadVault();
                                JSONArray kept = new JSONArray();
                                for (int i = 0; i < items.length(); i++) {
                                    JSONObject other = items.optJSONObject(i);
                                    if (other != null
                                            && !id.equals(other.optString("id"))) {
                                        kept.put(other);
                                    }
                                }
                                saveSaved("vault_items", kept);
                                Toast.makeText(MainActivity.this,
                                        "Login deleted", Toast.LENGTH_SHORT).show();
                                showVault();
                            }
                        })
                        .setNegativeButton("Cancel", null)
                        .show();
            }
        });
        addMenuRow(list, "Back to Vault", null, new Runnable() {
            @Override public void run() { showVault(); }
        });
    }

    private String generatePassword() {
        String chars = "ABCDEFGHJKLMNPQRSTUVWXYZabcdefghijkmnpqrstuvwxyz"
                + "23456789!@#$%&*?";
        SecureRandom random = new SecureRandom();
        StringBuilder out = new StringBuilder();
        for (int i = 0; i < 16; i++) {
            out.append(chars.charAt(random.nextInt(chars.length())));
        }
        return out.toString();
    }

    private void showVaultEdit(final String editId, String site,
                               String username, String password) {
        LinearLayout form = new LinearLayout(this);
        form.setOrientation(LinearLayout.VERTICAL);
        form.setPadding(dp(20), dp(8), dp(20), dp(4));
        final EditText siteInput = dialogField(form, "Site (e.g. facebook.com)", false);
        siteInput.setText(site);
        final EditText userInput = dialogField(form, "Username or email", false);
        userInput.setText(username);
        final EditText passInput = dialogField(form, "Password", false);
        passInput.setText(password);
        passInput.setInputType(InputType.TYPE_CLASS_TEXT
                | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        LinearLayout actions = new LinearLayout(this);
        actions.setOrientation(LinearLayout.HORIZONTAL);
        TextView generate = sheetRow("Generate Strong", null);
        generate.setGravity(Gravity.CENTER);
        generate.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) {
                passInput.setText(generatePassword());
                passInput.setInputType(InputType.TYPE_CLASS_TEXT
                        | InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD);
            }
        });
        TextView showHide = sheetRow("Show / Hide", null);
        showHide.setGravity(Gravity.CENTER);
        showHide.setOnClickListener(new View.OnClickListener() {
            private boolean shown = false;
            @Override public void onClick(View v) {
                shown = !shown;
                passInput.setInputType(InputType.TYPE_CLASS_TEXT
                        | (shown ? InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD
                                : InputType.TYPE_TEXT_VARIATION_PASSWORD));
                passInput.setSelection(passInput.getText().length());
            }
        });
        LinearLayout.LayoutParams half = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        half.setMargins(0, 0, dp(4), 0);
        generate.setLayoutParams(half);
        LinearLayout.LayoutParams half2 = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        half2.setMargins(dp(4), 0, 0, 0);
        showHide.setLayoutParams(half2);
        actions.addView(generate);
        actions.addView(showHide);
        form.addView(actions);

        new AlertDialog.Builder(this)
                .setTitle(editId == null ? "Add Login" : "Edit Login")
                .setView(form)
                .setPositiveButton("Save", new android.content.DialogInterface.OnClickListener() {
                    @Override public void onClick(android.content.DialogInterface d, int w) {
                        String siteValue = siteInput.getText().toString().trim();
                        String userValue = userInput.getText().toString().trim();
                        String passValue = passInput.getText().toString();
                        if (siteValue.length() == 0 || passValue.length() == 0) {
                            Toast.makeText(MainActivity.this,
                                    "Site and password are needed",
                                    Toast.LENGTH_LONG).show();
                            return;
                        }
                        try {
                            String[] encrypted = vaultEncrypt(passValue);
                            JSONArray items = loadVault();
                            JSONObject item = null;
                            if (editId != null) {
                                for (int i = 0; i < items.length(); i++) {
                                    JSONObject other = items.optJSONObject(i);
                                    if (other != null
                                            && editId.equals(other.optString("id"))) {
                                        item = other;
                                    }
                                }
                            }
                            if (item == null) {
                                item = new JSONObject();
                                item.put("id", "v" + System.currentTimeMillis());
                                items.put(item);
                            }
                            item.put("site", siteValue);
                            item.put("username", userValue);
                            item.put("iv", encrypted[0]);
                            item.put("cipher", encrypted[1]);
                            item.put("updated", System.currentTimeMillis());
                            saveSaved("vault_items", items);
                            Toast.makeText(MainActivity.this,
                                    "Login saved in vault", Toast.LENGTH_SHORT).show();
                            showVault();
                        } catch (Exception e) {
                            Toast.makeText(MainActivity.this,
                                    "Could not encrypt login on this device",
                                    Toast.LENGTH_LONG).show();
                        }
                    }
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void saveLoginFromPage() {
        final Tab tab = currentTab();
        if (tab == null || tab.isHome) {
            Toast.makeText(this, "Open the login page first, type your login, "
                    + "then save it here", Toast.LENGTH_LONG).show();
            return;
        }
        String js = "(function(){var p=document.querySelector('input[type=\"password\"]');"
                + "if(!p)return JSON.stringify({u:'',p:''});"
                + "var u=null;var inputs=document.querySelectorAll('input');"
                + "for(var i=0;i<inputs.length;i++){if(inputs[i]===p)break;"
                + "var t=(inputs[i].type||'text').toLowerCase();"
                + "if(t==='text'||t==='email'||t==='tel'||t==='number')u=inputs[i];}"
                + "return JSON.stringify({u:u?u.value:'',p:p.value||''});})()";
        tab.webView.evaluateJavascript(js, new ValueCallback<String>() {
            @Override public void onReceiveValue(String value) {
                try {
                    JSONObject found = new JSONObject(unquoteJs(value));
                    String user = found.optString("u", "");
                    String pass = found.optString("p", "");
                    if (pass.length() == 0) {
                        Toast.makeText(MainActivity.this,
                                "No typed password found on this page",
                                Toast.LENGTH_LONG).show();
                        return;
                    }
                    showVaultEdit(null, hostOf(tab.url), user, pass);
                } catch (Exception e) {
                    Toast.makeText(MainActivity.this,
                            "Could not read the login form on this page",
                            Toast.LENGTH_LONG).show();
                }
            }
        });
    }

    private void fillLogin(final JSONObject item) {
        final Tab tab = currentTab();
        if (tab == null || tab.isHome) {
            Toast.makeText(this, "Open the login page first", Toast.LENGTH_LONG).show();
            return;
        }
        final String password = vaultPassword(item);
        if (password == null) {
            Toast.makeText(this, "Could not decrypt this login",
                    Toast.LENGTH_LONG).show();
            return;
        }
        String site = item.optString("site", "");
        String savedHost = hostOf(site.contains("://") ? site : "https://" + site);
        String pageHost = hostOf(tab.url);
        boolean matches = savedHost.length() > 0 && pageHost.length() > 0
                && (pageHost.equals(savedHost) || pageHost.endsWith("." + savedHost)
                        || savedHost.endsWith("." + pageHost));
        if (!matches) {
            new AlertDialog.Builder(this)
                    .setTitle("Different site")
                    .setMessage("This login was saved for " + site
                            + " but the current page is " + pageHost
                            + ". Fill it anyway?")
                    .setPositiveButton("Fill Anyway",
                            new android.content.DialogInterface.OnClickListener() {
                        @Override public void onClick(
                                android.content.DialogInterface d, int w) {
                            fillLoginNow(tab, item, password);
                        }
                    })
                    .setNegativeButton("Cancel", null)
                    .show();
            return;
        }
        fillLoginNow(tab, item, password);
    }

    private void fillLoginNow(Tab tab, JSONObject item, String password) {
        hideOverlay();
        String js = "(function(){var p=document.querySelector('input[type=\"password\"]');"
                + "if(!p)return 'no-password';"
                + "var u=null;var inputs=document.querySelectorAll('input');"
                + "for(var i=0;i<inputs.length;i++){if(inputs[i]===p)break;"
                + "var t=(inputs[i].type||'text').toLowerCase();"
                + "if(t==='text'||t==='email'||t==='tel'||t==='number')u=inputs[i];}"
                + "function set(el,v){if(!el)return;el.focus();el.value=v;"
                + "el.dispatchEvent(new Event('input',{bubbles:true}));"
                + "el.dispatchEvent(new Event('change',{bubbles:true}));}"
                + "set(u," + JSONObject.quote(item.optString("username", "")) + ");"
                + "set(p," + JSONObject.quote(password) + ");"
                + "return 'filled';})()";
        tab.webView.evaluateJavascript(js, new ValueCallback<String>() {
            @Override public void onReceiveValue(String value) {
                String result = unquoteJs(value);
                Toast.makeText(MainActivity.this,
                        "filled".equals(result) ? "Login filled"
                                : "No password field found on this page",
                        Toast.LENGTH_SHORT).show();
            }
        });
    }

    // ---------- Live Cricket ----------
    // Real scores/matches from the free ESPNcricinfo live-scores RSS
    // feed. No scores are invented: if the feed cannot be reached, the
    // card says so. Bangladesh matches are pinned first.

    private JSONArray cricketCache() { return loadSaved("cricket_cache"); }

    private String cricketHeadline() {
        JSONArray items = cricketCache();
        for (int i = 0; i < items.length(); i++) {
            JSONObject item = items.optJSONObject(i);
            if (item != null && item.optString("title").contains("Bangladesh")) {
                return item.optString("title");
            }
        }
        if (items.length() > 0) {
            JSONObject first = items.optJSONObject(0);
            if (first != null) return first.optString("title");
        }
        return "";
    }

    private String cricketMenuDetail() {
        JSONArray items = cricketCache();
        if (items.length() == 0) return "Today's matches and live scores";
        return items.length() + " matches listed - " + cricketHeadline();
    }

    private String cricketHomeDetail() {
        JSONArray items = cricketCache();
        if (items.length() == 0) return "Tap to see today's matches and scores.";
        return items.length() + " matches listed · " + cricketHeadline()
                + "\nTap for scores.";
    }

    private JSONArray parseCricketFeed(String xml) {
        JSONArray bangladesh = new JSONArray();
        JSONArray others = new JSONArray();
        try {
            Pattern itemPattern = Pattern.compile(
                    "<item>(.*?)</item>", Pattern.DOTALL);
            Pattern titlePattern = Pattern.compile(
                    "<title>(.*?)</title>", Pattern.DOTALL);
            Pattern linkPattern = Pattern.compile(
                    "<link>(.*?)</link>", Pattern.DOTALL);
            Pattern descPattern = Pattern.compile(
                    "<description>(.*?)</description>", Pattern.DOTALL);
            Matcher items = itemPattern.matcher(xml);
            while (items.find()) {
                String block = items.group(1);
                Matcher tm = titlePattern.matcher(block);
                if (!tm.find()) continue;
                String title = cleanXmlText(tm.group(1));
                if (title.length() == 0) continue;
                String link = "";
                Matcher lm = linkPattern.matcher(block);
                if (lm.find()) link = cleanXmlText(lm.group(1));
                String desc = "";
                Matcher dm = descPattern.matcher(block);
                if (dm.find()) desc = cleanXmlText(dm.group(1));
                JSONObject item = new JSONObject();
                item.put("title", title);
                item.put("link", link);
                item.put("desc", desc);
                if (title.contains("Bangladesh")) bangladesh.put(item);
                else others.put(item);
            }
        } catch (Exception ignored) { }
        JSONArray all = new JSONArray();
        for (int i = 0; i < bangladesh.length(); i++) {
            all.put(bangladesh.optJSONObject(i));
        }
        for (int i = 0; i < others.length(); i++) {
            all.put(others.optJSONObject(i));
        }
        return all;
    }

    private String cleanXmlText(String raw) {
        if (raw == null) return "";
        return raw.replace("<![CDATA[", "").replace("]]>", "")
                .replace("&amp;", "&").replace("&lt;", "<")
                .replace("&gt;", ">").replace("&quot;", "\"")
                .replace("&#39;", "'").trim();
    }

    private void refreshCricketCache(boolean force) {
        long age = System.currentTimeMillis()
                - prefs.getLong("cricket_cache_time", 0);
        if (!force && age < 10 * 60 * 1000 && cricketCache().length() > 0) return;
        new Thread(new Runnable() {
            @Override public void run() {
                String xml = fetchText(
                        "https://www.espncricinfo.com/rss/livescores.xml", 300000);
                if (xml == null) return;
                final JSONArray items = parseCricketFeed(xml);
                if (items.length() == 0) return;
                prefs.edit().putString("cricket_cache", items.toString())
                        .putLong("cricket_cache_time", System.currentTimeMillis())
                        .apply();
                uiHandler.post(new Runnable() {
                    @Override public void run() {
                        if (!cricketHomeRefreshed) {
                            cricketHomeRefreshed = true;
                            refreshHomeViews();
                        }
                    }
                });
            }
        }).start();
    }

    private void showCricket() {
        LinearLayout sheet = overlaySheet("Live Cricket");
        TextView note = text("Matches and scores from the ESPNcricinfo "
                + "live-scores feed. Tap a match to open it. "
                + "Bangladesh matches are shown first.", 12, MUTED, false);
        note.setPadding(dp(2), 0, dp(2), dp(12));
        sheet.addView(note);
        final LinearLayout list = sheetList(sheet, 430);
        addMenuRow(list, "⟳  Refresh Scores", null, new Runnable() {
            @Override public void run() { showCricket(); }
        });
        final TextView status = text("Loading live matches…", 13, MUTED, false);
        status.setPadding(dp(4), dp(10), dp(4), dp(4));
        list.addView(status);
        new Thread(new Runnable() {
            @Override public void run() {
                String xml = fetchText(
                        "https://www.espncricinfo.com/rss/livescores.xml", 300000);
                final JSONArray items = xml == null
                        ? new JSONArray() : parseCricketFeed(xml);
                final boolean failed = xml == null;
                if (items.length() > 0) {
                    prefs.edit().putString("cricket_cache", items.toString())
                            .putLong("cricket_cache_time",
                                    System.currentTimeMillis())
                            .apply();
                }
                uiHandler.post(new Runnable() {
                    @Override public void run() {
                        if (!list.isAttachedToWindow()) return;
                        JSONArray show = items.length() > 0 ? items : cricketCache();
                        if (show.length() == 0) {
                            status.setText(failed
                                    ? "Could not reach the live scores feed. "
                                            + "Check your connection and refresh."
                                    : "No matches are listed right now.");
                            return;
                        }
                        status.setText(failed
                                ? "Showing last saved matches - feed unreachable."
                                : show.length() + " matches listed.");
                        for (int i = 0; i < show.length(); i++) {
                            JSONObject item = show.optJSONObject(i);
                            if (item == null) continue;
                            final String link = item.optString("link", "");
                            String title = item.optString("title", "Match");
                            String desc = item.optString("desc", "");
                            if (title.contains("Bangladesh")) {
                                title = "\uD83C\uDDE7\uD83C\uDDE9  " + title;
                            }
                            addMenuRow(list, title,
                                    desc.length() > 0 && !desc.equals(
                                            item.optString("title"))
                                            ? desc : "Tap to open match page",
                                    new Runnable() {
                                @Override public void run() {
                                    if (link.startsWith("http")) {
                                        newTab(link, false);
                                        showTab(tabs.size() - 1);
                                    } else {
                                        Toast.makeText(MainActivity.this,
                                                "No match link in the feed",
                                                Toast.LENGTH_SHORT).show();
                                    }
                                }
                            });
                        }
                    }
                });
            }
        }).start();
    }

    // ---------- Price Watch ----------
    // Watch a product page and get told when its price drops to your
    // target. Honest limit: there is no server, so FUR-B checks when
    // the app opens and when you tap Check Now - it cannot alert you
    // while the app stays closed. Prices are read from the page's own
    // price data where available; some pages may confuse the reader.

    private JSONArray loadPriceWatch() { return loadSaved("price_watch"); }

    private int priceWatchCount() { return loadPriceWatch().length(); }

    private String formatPrice(double value) {
        if (value == Math.floor(value)) {
            return String.format(Locale.US, "%,.0f", value);
        }
        return String.format(Locale.US, "%,.2f", value);
    }

    private void showPriceWatch() {
        LinearLayout sheet = overlaySheet("Price Watch");
        TextView note = text("FUR-B checks watched pages when the app opens "
                + "and when you tap Check Now. There is no server, so it "
                + "cannot alert you while the app stays closed.",
                12, MUTED, false);
        note.setPadding(dp(2), 0, dp(2), dp(12));
        sheet.addView(note);
        LinearLayout list = sheetList(sheet, 430);
        addMenuRow(list, "+  Watch This Page",
                "Read the price on the current page", new Runnable() {
            @Override public void run() { watchCurrentPage(); }
        });
        addMenuRow(list, "⟳  Check Prices Now", null, new Runnable() {
            @Override public void run() { checkPriceWatches(true); }
        });
        JSONArray items = loadPriceWatch();
        if (items.length() == 0) {
            TextView empty = text("Nothing watched yet. Open a product page, "
                    + "then tap Watch This Page.", 13, MUTED, false);
            empty.setPadding(dp(4), dp(14), dp(4), dp(4));
            list.addView(empty);
        }
        for (int i = 0; i < items.length(); i++) {
            JSONObject item = items.optJSONObject(i);
            if (item == null) continue;
            final String id = item.optString("id");
            final String url = item.optString("url", "");
            String currency = item.optString("currency", "");
            double last = item.optDouble("lastPrice", 0);
            double target = item.optDouble("target", 0);
            String status = item.optString("status", "");
            String detail = "Now " + currency + formatPrice(last)
                    + " · Target " + currency + formatPrice(target)
                    + (status.length() > 0 ? "\n" + status : "")
                    + "\nTap to open · Long-press to remove";
            TextView row = sheetRow(item.optString("title", url), detail);
            row.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    hideOverlay();
                    newTab(url, false);
                    showTab(tabs.size() - 1);
                }
            });
            row.setOnLongClickListener(new View.OnLongClickListener() {
                @Override public boolean onLongClick(View v) {
                    new AlertDialog.Builder(MainActivity.this)
                            .setTitle("Stop watching?")
                            .setPositiveButton("Remove",
                                    new android.content.DialogInterface.OnClickListener() {
                                @Override public void onClick(
                                        android.content.DialogInterface d, int w) {
                                    JSONArray all = loadPriceWatch();
                                    JSONArray kept = new JSONArray();
                                    for (int j = 0; j < all.length(); j++) {
                                        JSONObject other = all.optJSONObject(j);
                                        if (other != null
                                                && !id.equals(other.optString("id"))) {
                                            kept.put(other);
                                        }
                                    }
                                    saveSaved("price_watch", kept);
                                    showPriceWatch();
                                }
                            })
                            .setNegativeButton("Cancel", null)
                            .show();
                    return true;
                }
            });
            list.addView(row);
        }
    }

    private void watchCurrentPage() {
        final Tab tab = currentTab();
        if (tab == null || tab.isHome || tab.url == null
                || !tab.url.startsWith("http")) {
            Toast.makeText(this, "Open a product page first",
                    Toast.LENGTH_LONG).show();
            return;
        }
        if (tab.isPrivate) {
            Toast.makeText(this, "Price Watch does not save private pages",
                    Toast.LENGTH_LONG).show();
            return;
        }
        String js = "(function(){"
                + "function meta(s){var e=document.querySelector(s);"
                + "return e?(e.getAttribute('content')||''):'';}"
                + "var p=meta('meta[property=\"product:price:amount\"]')"
                + "||meta('meta[itemprop=\"price\"]')"
                + "||meta('meta[property=\"og:price:amount\"]');"
                + "var c=meta('meta[property=\"product:price:currency\"]')"
                + "||meta('meta[itemprop=\"priceCurrency\"]')||'';"
                + "if(!p){var sc=document.querySelectorAll("
                + "'script[type=\"application/ld+json\"]');"
                + "for(var i=0;i<sc.length;i++){"
                + "var m=sc[i].textContent.match(/\"price\"\\s*:\\s*\"?([0-9][0-9,]*\\.?[0-9]*)\"?/);"
                + "if(m){p=m[1];"
                + "var cm=sc[i].textContent.match(/\"priceCurrency\"\\s*:\\s*\"([^\"]+)\"/);"
                + "if(cm)c=cm[1];break;}}}"
                + "if(!p){var els=document.querySelectorAll("
                + "'[itemprop=\"price\"],.price,[class*=\"price\"],[id*=\"price\"]');"
                + "for(var j=0;j<els.length;j++){"
                + "var t=(els[j].getAttribute('content')||els[j].textContent||'').trim();"
                + "var mm=t.match(/(\\u09F3|Tk\\.?|BDT|\\$|\\u20AC|\\u00A3|\\u20B9|Rs\\.?)\\s*([0-9][0-9,]*\\.?[0-9]*)"
                + "|([0-9][0-9,]*\\.?[0-9]*)\\s*(\\u09F3|Tk\\.?|BDT|\\$|\\u20AC|\\u00A3|\\u20B9)/);"
                + "if(mm){c=mm[1]||mm[4]||c;p=mm[2]||mm[3];break;}}}"
                + "return JSON.stringify({price:p||'',currency:c||'',"
                + "title:document.title||''});})()";
        tab.webView.evaluateJavascript(js, new ValueCallback<String>() {
            @Override public void onReceiveValue(String value) {
                String price = "";
                String currency = "";
                String title = tab.title;
                try {
                    JSONObject found = new JSONObject(unquoteJs(value));
                    price = found.optString("price", "");
                    currency = found.optString("currency", "");
                    if (found.optString("title", "").length() > 0) {
                        title = found.optString("title");
                    }
                } catch (Exception ignored) { }
                showWatchDialog(title, tab.url, currency, price);
            }
        });
    }

    private void showWatchDialog(final String title, final String url,
                                 String currency, String currentPrice) {
        LinearLayout form = new LinearLayout(this);
        form.setOrientation(LinearLayout.VERTICAL);
        form.setPadding(dp(20), dp(8), dp(20), dp(4));
        final EditText nameInput = dialogField(form, "Product name", false);
        nameInput.setText(title);
        final EditText currencyInput = dialogField(form,
                "Currency (e.g. ৳, $, BDT)", false);
        currencyInput.setText(currency);
        final EditText currentInput = dialogField(form, "Current price", false);
        currentInput.setText(currentPrice.replace(",", ""));
        currentInput.setInputType(InputType.TYPE_CLASS_NUMBER
                | InputType.TYPE_NUMBER_FLAG_DECIMAL);
        final EditText targetInput = dialogField(form,
                "Alert me at or below", false);
        targetInput.setInputType(InputType.TYPE_CLASS_NUMBER
                | InputType.TYPE_NUMBER_FLAG_DECIMAL);
        double current = parsePrice(currentPrice);
        if (current > 0) {
            targetInput.setText(formatPrice(current * 0.9).replace(",", ""));
        }
        new AlertDialog.Builder(this)
                .setTitle("Watch This Price")
                .setMessage(current > 0
                        ? "Price found on this page. Set your target."
                        : "No price was found on this page automatically. "
                                + "Type the current price yourself.")
                .setView(form)
                .setPositiveButton("Watch",
                        new android.content.DialogInterface.OnClickListener() {
                    @Override public void onClick(
                            android.content.DialogInterface d, int w) {
                        double now = parsePrice(currentInput.getText().toString());
                        double target = parsePrice(targetInput.getText().toString());
                        if (now <= 0 || target <= 0) {
                            Toast.makeText(MainActivity.this,
                                    "Enter the current price and a target",
                                    Toast.LENGTH_LONG).show();
                            return;
                        }
                        try {
                            JSONArray items = loadPriceWatch();
                            JSONObject item = new JSONObject();
                            item.put("id", "p" + System.currentTimeMillis());
                            item.put("title", nameInput.getText().toString().trim());
                            item.put("url", url);
                            item.put("currency",
                                    currencyInput.getText().toString().trim());
                            item.put("lastPrice", now);
                            item.put("target", target);
                            item.put("lastCheck", System.currentTimeMillis());
                            item.put("status", now <= target
                                    ? "Already at or below your target"
                                    : "Watching");
                            item.put("notifiedPrice", 0);
                            items.put(item);
                            saveSaved("price_watch", items);
                            requestNotificationPermission();
                            Toast.makeText(MainActivity.this,
                                    "Watching this price", Toast.LENGTH_SHORT).show();
                            showPriceWatch();
                        } catch (Exception ignored) { }
                    }
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private double parsePrice(String raw) {
        if (raw == null) return 0;
        try {
            return Double.parseDouble(raw.replace(",", "").trim());
        } catch (Exception e) {
            return 0;
        }
    }

    private JSONObject extractPriceFromHtml(String html) {
        if (html == null) return null;
        String[] metaPatterns = {
                "(?i)product:price:amount\"[^>]*content=\"([0-9][0-9,.]*)\"",
                "(?i)content=\"([0-9][0-9,.]*)\"[^>]*product:price:amount\"",
                "(?i)itemprop=\"price\"[^>]*content=\"([0-9][0-9,.]*)\"",
                "\"price\"\\s*:\\s*\"?([0-9][0-9,]*\\.?[0-9]*)\"?"
        };
        for (String pattern : metaPatterns) {
            Matcher m = Pattern.compile(pattern).matcher(html);
            if (m.find()) {
                double price = parsePrice(m.group(1));
                if (price > 0) {
                    JSONObject out = new JSONObject();
                    try {
                        out.put("price", price);
                        Matcher cm = Pattern.compile(
                                "\"priceCurrency\"\\s*:\\s*\"([^\"]+)\"").matcher(html);
                        out.put("currency", cm.find() ? cm.group(1) : "");
                    } catch (Exception ignored) { }
                    return out;
                }
            }
        }
        String textOnly = html.replaceAll("(?is)<script.*?</script>", " ")
                .replaceAll("(?is)<style.*?</style>", " ")
                .replaceAll("<[^>]+>", " ");
        Matcher m = Pattern.compile(
                "(\\u09F3|Tk\\.?|BDT|\\$|\\u20AC|\\u00A3|\\u20B9|Rs\\.?)\\s*"
                        + "([0-9][0-9,]*\\.?[0-9]*)"
                        + "|([0-9][0-9,]*\\.?[0-9]*)\\s*"
                        + "(\\u09F3|Tk\\.?|BDT|\\$|\\u20AC|\\u00A3|\\u20B9)")
                .matcher(textOnly);
        while (m.find()) {
            double price = parsePrice(m.group(2) != null ? m.group(2) : m.group(3));
            if (price > 0) {
                JSONObject out = new JSONObject();
                try {
                    out.put("price", price);
                    out.put("currency",
                            m.group(1) != null ? m.group(1) : m.group(4));
                } catch (Exception ignored) { }
                return out;
            }
        }
        return null;
    }

    private void checkPriceWatches(final boolean manual) {
        final JSONArray items = loadPriceWatch();
        if (items.length() == 0) {
            if (manual) {
                Toast.makeText(this, "Nothing watched yet",
                        Toast.LENGTH_SHORT).show();
            }
            return;
        }
        if (!manual) {
            long newest = 0;
            for (int i = 0; i < items.length(); i++) {
                JSONObject item = items.optJSONObject(i);
                if (item != null) {
                    newest = Math.max(newest, item.optLong("lastCheck", 0));
                }
            }
            if (System.currentTimeMillis() - newest < 30 * 60 * 1000) return;
        }
        if (manual) {
            Toast.makeText(this, "Checking prices…", Toast.LENGTH_SHORT).show();
        }
        new Thread(new Runnable() {
            @Override public void run() {
                int drops = 0;
                int checked = 0;
                for (int i = 0; i < items.length(); i++) {
                    JSONObject item = items.optJSONObject(i);
                    if (item == null) continue;
                    String html = fetchText(item.optString("url", ""), 1500000);
                    JSONObject found = extractPriceFromHtml(html);
                    try {
                        item.put("lastCheck", System.currentTimeMillis());
                        if (found == null) {
                            item.put("status",
                                    "Could not read a price last check");
                        } else {
                            checked++;
                            double price = found.optDouble("price", 0);
                            double target = item.optDouble("target", 0);
                            item.put("lastPrice", price);
                            if (item.optString("currency", "").length() == 0
                                    && found.optString("currency", "").length() > 0) {
                                item.put("currency", found.optString("currency"));
                            }
                            if (price <= target) {
                                item.put("status",
                                        "At or below your target!");
                                double notified = item.optDouble("notifiedPrice", 0);
                                if (notified == 0 || price < notified) {
                                    item.put("notifiedPrice", price);
                                    drops++;
                                    final JSONObject dropItem = item;
                                    final double dropPrice = price;
                                    uiHandler.post(new Runnable() {
                                        @Override public void run() {
                                            notifyPriceDrop(dropItem, dropPrice);
                                        }
                                    });
                                }
                            } else {
                                item.put("status", "Watching");
                                item.put("notifiedPrice", 0);
                            }
                        }
                    } catch (Exception ignored) { }
                }
                saveSaved("price_watch", items);
                final int finalDrops = drops;
                final int finalChecked = checked;
                uiHandler.post(new Runnable() {
                    @Override public void run() {
                        if (manual) {
                            Toast.makeText(MainActivity.this,
                                    finalDrops > 0
                                            ? finalDrops + " price drop(s) found!"
                                            : "Checked " + finalChecked
                                                    + " page(s) - no drop yet",
                                    Toast.LENGTH_LONG).show();
                            if (overlay.getVisibility() == View.VISIBLE) {
                                showPriceWatch();
                            }
                        }
                    }
                });
            }
        }).start();
    }

    private void requestNotificationPermission() {
        if (Build.VERSION.SDK_INT >= 33
                && checkSelfPermission("android.permission.POST_NOTIFICATIONS")
                        != PackageManager.PERMISSION_GRANTED) {
            try {
                requestPermissions(
                        new String[]{"android.permission.POST_NOTIFICATIONS"},
                        NOTIFICATION_REQUEST);
            } catch (Exception ignored) { }
        }
    }

    private void notifyPriceDrop(JSONObject item, double price) {
        String currency = item.optString("currency", "");
        String message = item.optString("title", "Watched item")
                + " is now " + currency + formatPrice(price)
                + " (target " + currency
                + formatPrice(item.optDouble("target", 0)) + ")";
        Toast.makeText(this, "Price drop: " + message, Toast.LENGTH_LONG).show();
        try {
            NotificationManager manager =
                    (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
            if (manager == null) return;
            if (Build.VERSION.SDK_INT >= 26) {
                manager.createNotificationChannel(new NotificationChannel(
                        "price_watch", "Price Watch",
                        NotificationManager.IMPORTANCE_DEFAULT));
            }
            Intent intent = new Intent(Intent.ACTION_VIEW,
                    Uri.parse(item.optString("url", "")));
            intent.setClass(this, MainActivity.class);
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK
                    | Intent.FLAG_ACTIVITY_CLEAR_TOP);
            PendingIntent pending = PendingIntent.getActivity(this,
                    (int) (System.currentTimeMillis() % 100000), intent,
                    PendingIntent.FLAG_UPDATE_CURRENT
                            | PendingIntent.FLAG_IMMUTABLE);
            android.app.Notification.Builder builder =
                    Build.VERSION.SDK_INT >= 26
                            ? new android.app.Notification.Builder(this, "price_watch")
                            : new android.app.Notification.Builder(this);
            builder.setSmallIcon(android.R.drawable.ic_dialog_info)
                    .setContentTitle("FUR-B Price Drop")
                    .setContentText(message)
                    .setStyle(new android.app.Notification.BigTextStyle()
                            .bigText(message))
                    .setContentIntent(pending)
                    .setAutoCancel(true);
            manager.notify((int) (System.currentTimeMillis() % 100000),
                    builder.build());
        } catch (Exception ignored) { }
    }

    // ---------- Shared helpers ----------

    private String hostOf(String url) {
        if (url == null) return "";
        try {
            String host = Uri.parse(url).getHost();
            return host == null ? "" : host.toLowerCase();
        } catch (Exception e) {
            return "";
        }
    }

    private void copyToClipboard(String label, final String value,
                                 boolean clearLater) {
        try {
            ClipboardManager clipboard =
                    (ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
            if (clipboard == null) return;
            clipboard.setPrimaryClip(ClipData.newPlainText(label, value));
            Toast.makeText(this, "Copied " + label, Toast.LENGTH_SHORT).show();
            if (clearLater) {
                uiHandler.postDelayed(new Runnable() {
                    @Override public void run() {
                        try {
                            ClipboardManager cm = (ClipboardManager)
                                    getSystemService(CLIPBOARD_SERVICE);
                            if (cm != null && cm.hasPrimaryClip()
                                    && cm.getPrimaryClip().getItemCount() > 0
                                    && value.equals(String.valueOf(cm
                                            .getPrimaryClip().getItemAt(0)
                                            .getText()))) {
                                cm.setPrimaryClip(
                                        ClipData.newPlainText("", ""));
                            }
                        } catch (Exception ignored) { }
                    }
                }, 60000);
            }
        } catch (Exception ignored) { }
    }

    private String unquoteJs(String value) {
        if (value == null || "null".equals(value)) return "";
        try {
            return new JSONArray("[" + value + "]").optString(0, "");
        } catch (Exception e) {
            return value;
        }
    }

    // Background-thread only. Returns null on any failure.
    private String fetchText(String url, int maxChars) {
        HttpURLConnection conn = null;
        try {
            conn = (HttpURLConnection) new URL(url).openConnection();
            conn.setConnectTimeout(8000);
            conn.setReadTimeout(8000);
            conn.setInstanceFollowRedirects(true);
            conn.setRequestProperty("User-Agent",
                    "Mozilla/5.0 (Linux; Android) FUR-B/2.0");
            conn.setRequestProperty("Accept", "text/html,application/xml,*/*");
            if (conn.getResponseCode() >= 400) return null;
            BufferedReader reader = new BufferedReader(new InputStreamReader(
                    conn.getInputStream(), "UTF-8"));
            StringBuilder body = new StringBuilder();
            char[] buffer = new char[8192];
            int read;
            while ((read = reader.read(buffer)) > 0) {
                body.append(buffer, 0, read);
                if (body.length() > maxChars) break;
            }
            reader.close();
            return body.toString();
        } catch (Exception e) {
            return null;
        } finally {
            if (conn != null) conn.disconnect();
        }
    }

}
