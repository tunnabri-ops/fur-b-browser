package com.furb.browser;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.DownloadManager;
import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.Typeface;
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
import android.view.KeyEvent;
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
    private int blockedCount = 0;
    private FrameLayout suggestionPanel;
    private LinearLayout suggestionList;
    private final Handler uiHandler = new Handler(Looper.getMainLooper());
    private int suggestionToken = 0;
    private View nightShield;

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
        desktopMode = prefs.getBoolean("desktop", false);

        buildChrome();

        String intentUrl = urlFromIntent(getIntent());
        if (intentUrl != null) {
            newTab(intentUrl, false);
        } else if (!restoreTabs()) {
            newTab(HOME_URL, false);
        }
        showTab(currentIndex);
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

        TextView logo = text("FUR-B", 15, INK, true);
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
        content = new FrameLayout(this);
        stage.addView(content, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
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
        menuButton.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { showMenu(); }
        });

        bottomBar.addView(backButton);
        bottomBar.addView(forwardButton);
        bottomBar.addView(homeButton);
        bottomBar.addView(tabCountButton);
        bottomBar.addView(menuButton);
        root.addView(bottomBar, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        setContentView(root);
    }

    private TextView bottomButton(String label, String description) {
        TextView t = text(label, 20, INK, true);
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
        currentIndex = Math.max(0, Math.min(index, tabs.size() - 1));
        for (int i = 0; i < tabs.size(); i++) {
            tabs.get(i).container.setVisibility(i == currentIndex ? View.VISIBLE : View.GONE);
        }
        Tab t = currentTab();
        t.container.setAlpha(0f);
        t.container.animate().alpha(1f).setDuration(180).start();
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
        int fg = priv ? Color.WHITE : INK;
        backButton.setTextColor(t.webView.canGoBack() || !t.isHome ? fg : MUTED);
        forwardButton.setTextColor(t.webView.canGoForward() ? fg : MUTED);
        for (int i = 0; i < bottomBar.getChildCount(); i++) {
            View child = bottomBar.getChildAt(i);
            if (child instanceof TextView && child != backButton && child != forwardButton) {
                ((TextView) child).setTextColor(fg);
            }
        }
        starButton.setText(isBookmarked(t.url) ? "★" : "☆");
        starButton.setTextColor(priv ? Color.WHITE : (isBookmarked(t.url) ? GREEN : INK));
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
        s.setAllowFileAccess(false);
        s.setAllowContentAccess(true);
        s.setLoadWithOverviewMode(true);
        s.setUseWideViewPort(true);
        s.setSupportZoom(true);
        s.setBuiltInZoomControls(true);
        s.setDisplayZoomControls(false);
        s.setMediaPlaybackRequiresUserGesture(false);
        s.setLoadsImagesAutomatically(!prefs.getBoolean("data_saver", false));
        s.setSupportMultipleWindows(true);
        s.setJavaScriptCanOpenWindowsAutomatically(true);
        s.setMixedContentMode(WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE);
        if (Build.VERSION.SDK_INT >= 26) s.setSafeBrowsingEnabled(true);
        applyUserAgent(tab);

        CookieManager.getInstance().setAcceptCookie(!tab.isPrivate);
        CookieManager.getInstance().setAcceptThirdPartyCookies(wv, !tab.isPrivate);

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
                    return new WebResourceResponse("text/plain", "utf-8",
                            new ByteArrayInputStream(new byte[0]));
                }
                return super.shouldInterceptRequest(view, request);
            }

            @Override
            public void onPageStarted(WebView view, String url, Bitmap favicon) {
                tab.url = url;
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
        if (scheme.equals("http") || scheme.equals("https") || scheme.equals("about")
                || scheme.equals("data") || scheme.equals("blob")) {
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
        if (tab.isPrivate) {
            scroll.setBackgroundColor(PRIVATE_BG);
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

        TextView note = text(adBlockEnabled
                ? "Ad and tracker blocking is on."
                : "Ad blocking is off. Turn it on in the menu.",
                12, tab.isPrivate ? 0xFFCFC7E8 : MUTED, false);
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
        ScrollView scroll = new ScrollView(this);
        LinearLayout list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        scroll.addView(list);
        sheet.addView(scroll, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(320)));

        for (int i = 0; i < tabs.size(); i++) {
            final int index = i;
            Tab t = tabs.get(i);
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setBackground(rounded(i == currentIndex ? 0xFFE7F6EC : BG, 12));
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
            list.addView(row);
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
        addMenuRow(list, "Ad Blocking: " + (adBlockEnabled ? "On" : "Off"),
                blockedCount > 0 ? blockedCount + " requests blocked this session" : null,
                new Runnable() {
            @Override public void run() {
                adBlockEnabled = !adBlockEnabled;
                prefs.edit().putBoolean("adblock", adBlockEnabled).apply();
                Toast.makeText(MainActivity.this,
                        "Ad blocking " + (adBlockEnabled ? "on" : "off"), Toast.LENGTH_SHORT).show();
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
        addMenuRow(list, "Clear History", null, new Runnable() {
            @Override public void run() {
                prefs.edit().remove("history").apply();
                Toast.makeText(MainActivity.this, "History cleared", Toast.LENGTH_SHORT).show();
            }
        });
        addMenuRow(list, "About FUR-B", "Version 1.7.0 - Fast. Private. Beautiful.",
                new Runnable() {
            @Override public void run() {
                new AlertDialog.Builder(MainActivity.this)
                        .setTitle("FUR-B")
                        .setMessage("Version 1.7.0\n\nA clean, fast browser with tabs, "
                                + "private browsing, bookmarks, history, downloads "
                                + "and built-in ad blocking.")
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
            row.setOnLongClickListener(new View.OnLongClickListener() {
                @Override public boolean onLongClick(View v) {
                    removeSaved(bookmarks ? "bookmarks" : "history", url);
                    Toast.makeText(MainActivity.this, "Removed", Toast.LENGTH_SHORT).show();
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
                arr.put(t.isHome ? HOME_URL : t.url);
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
                String url = arr.optString(i, HOME_URL);
                newTab(url == null || url.length() == 0 ? HOME_URL : url, false);
            }
            currentIndex = Math.max(0, Math.min(
                    prefs.getInt("currentTab", 0), tabs.size() - 1));
            return !tabs.isEmpty();
        } catch (Exception e) {
            return false;
        }
    }

    @Override
    protected void onPause() {
        saveTabs();
        for (Tab t : tabs) {
            try { t.webView.onPause(); } catch (Exception ignored) { }
        }
        super.onPause();
    }

    @Override
    protected void onResume() {
        super.onResume();
        for (Tab t : tabs) {
            try { t.webView.onResume(); } catch (Exception ignored) { }
        }
        updateChrome();
    }

    @Override
    protected void onDestroy() {
        for (Tab t : tabs) {
            try {
                t.webView.stopLoading();
                t.webView.destroy();
            } catch (Exception ignored) { }
        }
        tabs.clear();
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
        if (tab == null || tab.isHome) return;
        JSONArray items = loadExtensions();
        for (int i = 0; i < items.length(); i++) {
            JSONObject item = items.optJSONObject(i);
            if (item == null || !item.optBoolean("enabled", false)) continue;
            String css = item.optString("css", "");
            String js = item.optString("js", "");
            StringBuilder code = new StringBuilder();
            code.append("(function(){try{")
                .append("window.__furbExt=window.__furbExt||{};")
                .append("var __id=").append(JSONObject.quote(item.optString("id", "ext"))).append(";")
                .append("if(window.__furbExt[__id])return;window.__furbExt[__id]=true;");
            if (css.length() > 0) {
                code.append("var s=document.createElement('style');")
                    .append("s.setAttribute('data-furb-extension','")
                    .append(item.optString("id", "ext")).append("');")
                    .append("s.textContent=").append(JSONObject.quote(css)).append(";")
                    .append("(document.head||document.documentElement).appendChild(s);");
            }
            if (js.length() > 0) {
                code.append(js).append("\n");
            }
            code.append("}catch(e){}})();");
            try {
                tab.webView.evaluateJavascript(code.toString(), null);
            } catch (Exception ignored) { }
        }
    }

    private void showExtensions() {
        final JSONArray items = loadExtensions();
        LinearLayout sheet = overlaySheet("Extensions");
        TextView note = text("Built-in and custom extensions run on web pages. "
                + "Chrome .crx files cannot run in Android WebView, so FUR-B "
                + "extensions use JavaScript and CSS. Tap to enable or disable. "
                + "Long-press a custom extension to delete it.",
                12, MUTED, false);
        note.setPadding(dp(2), 0, dp(2), dp(12));
        sheet.addView(note);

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
                    + (enabled ? " · On" : " · Off");
            TextView row = sheetRow(label, detail);
            row.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    try {
                        JSONObject current = items.optJSONObject(index);
                        if (current != null) {
                            current.put("enabled", !current.optBoolean("enabled", false));
                            saveSaved("extensions", items);
                            Toast.makeText(MainActivity.this,
                                    current.optString("name") + (current.optBoolean("enabled")
                                            ? " enabled" : " disabled"),
                                    Toast.LENGTH_SHORT).show();
                            Tab tab = currentTab();
                            if (tab != null && !tab.isHome) tab.webView.reload();
                        }
                    } catch (Exception ignored) { }
                    showExtensions();
                }
            });
            row.setOnLongClickListener(new View.OnLongClickListener() {
                @Override public boolean onLongClick(View v) {
                    JSONObject current = items.optJSONObject(index);
                    if (current != null && current.optBoolean("custom", false)) {
                        JSONArray next = new JSONArray();
                        for (int j = 0; j < items.length(); j++) {
                            if (j != index) next.put(items.opt(j));
                        }
                        saveSaved("extensions", next);
                        Toast.makeText(MainActivity.this, "Extension deleted",
                                Toast.LENGTH_SHORT).show();
                        showExtensions();
                        return true;
                    }
                    Toast.makeText(MainActivity.this,
                            "Built-in extensions can be turned off, not deleted",
                            Toast.LENGTH_SHORT).show();
                    return true;
                }
            });
            list.addView(row);
        }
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
            BG = 0xFF06231F;
            LINE = 0xFF134E4A;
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
            BG = 0xFF050816;
            LINE = 0xFF1E293B;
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
            BG = 0xFF050D09;
            LINE = 0xFF14532D;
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
                    if (query.length() > 0
                            && !title.toLowerCase().contains(query)
                            && !url.toLowerCase().contains(query)) continue;
                    TextView row = sheetRow(
                            (index == currentIndex ? "●  " : "○  ")
                                    + (tab.isPrivate ? "Private · " : "") + title,
                            url);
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

}
