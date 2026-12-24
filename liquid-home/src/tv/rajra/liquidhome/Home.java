package tv.rajra.liquidhome;

import android.app.Activity;
import android.animation.ValueAnimator;
import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.content.ActivityNotFoundException;
import android.content.BroadcastReceiver;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.BitmapShader;
import android.graphics.LightingColorFilter;
import android.graphics.Matrix;
import android.graphics.Shader;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Rect;
import android.graphics.Typeface;
import android.graphics.Canvas;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.GradientDrawable;
import android.os.Handler;
import android.os.Looper;
import android.util.LruCache;
import android.view.animation.LinearInterpolator;
import android.view.animation.PathInterpolator;
import android.os.Bundle;
import android.net.Uri;
import android.provider.Settings;
import android.provider.OpenableColumns;
import android.text.Editable;
import android.text.SpannableString;
import android.text.Spanned;
import android.text.style.ForegroundColorSpan;
import android.text.TextWatcher;
import android.text.format.DateFormat;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewTreeObserver;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;
import android.app.AlertDialog;
import android.text.InputType;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.ByteArrayOutputStream;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Calendar;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Standalone, offline Apple TV-inspired home screen for Fire OS 6. */
public final class Home extends Activity {
    static volatile boolean returnToHomeFromKeeper;
    private static final int MATCH = ViewGroup.LayoutParams.MATCH_PARENT;
    private static final int WRAP = ViewGroup.LayoutParams.WRAP_CONTENT;
    private static final String PREFS = "liquid-home";
    private static final String DISPLAY_NAME_KEY = "display_name";
    private static final String NAME_SETUP_COMPLETE = "name_setup_complete";

    private static final String ANIMATION_PROFILE_KEY = "animation_profile_classic";
    private static final String MAIN_ROW_KEY = "main_row_packages";
    private static final String ALL_APPS_ORDER_KEY = "all_apps_order";
    private static final String[] STREAMING_PRIORITY = {
        "com.netflix.ninja", "com.amazon.firetv.youtube", "in.startv.hotstar",
        "com.amazon.amazonvideo.livingroom", "com.amazon.avod", "com.disney.disneyplus", "com.zee5.amazon",
        "com.sonyliv", "com.apple.atve.amazon.appletv", "com.nuvio.tv", "com.stremio.one"
    };
    private static final String[] STYLES = {"Smoked Glass", "Colour on Focus", "Clear Glass"};
    private static final int[] DEFAULT_GLASS = {45, 50, 75};
    private int iconStyle, transparency;
    private int accent = 0xff86caff, glassBase, luminous;
    private static final String BUILTIN = "builtin";
    private static final String NO_WALLPAPER = "__none__";
    private static final String BUILTIN_WALLPAPER_DELETED_KEY = "builtin_wallpaper_deleted";
    private static final String LEGACY_BUILTIN_WALLPAPER = "doom.jpg";
    private static final int REQUEST_ADD_WALLPAPER = 7301;
    private static final int REQUEST_UNINSTALL_APP = 7303;
    private static final int HOME_APPS_COLUMNS = 6;
    private static final float HOME_TILE_ASPECT_RATIO = 1.695f;
    private static final float HOME_HERO_COMPACT_SCALE = .68f;
    private static final float HOME_HERO_COMPACT_ALPHA = .64f;
    private static final float HOME_GREETING_COMPACT_ALPHA = .10f;
    private static final int REQUEST_TMDB_TOKEN = 7302;
    private static final ExecutorService SEARCH_EXECUTOR = Executors.newSingleThreadExecutor();
    private static final ExecutorService WALLPAPER_BLUR_EXECUTOR = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "liquid-wallpaper-blur"); t.setDaemon(true); return t;
    });
    private static final ExecutorService WALLPAPER_IMAGE_EXECUTOR = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "liquid-wallpaper-image"); t.setDaemon(true); return t;
    });
    private static final ExecutorService WALLPAPER_THUMB_EXECUTOR = Executors.newFixedThreadPool(2,r -> {
        Thread t = new Thread(r, "liquid-wallpaper-thumbnails"); t.setDaemon(true); return t;
    });
    private static final LruCache<String, Bitmap> WALLPAPER_THUMB_CACHE = new LruCache<String, Bitmap>(4096) {
        @Override protected int sizeOf(String key, Bitmap bitmap) { return Math.max(1, bitmap.getByteCount() / 1024); }
    };
    private static final int[] APP_GLOWS = {0xFFEC4E4E, 0xFF43A5FF, 0xFF38D49A, 0xFFB16CFF, 0xFFFF8A42, 0xFF8B7BFF, 0xFFFFD056, 0xFF4CCFC7, 0xFFFF6DAA};
    private static final String[] APP_ORDER = {
        "com.netflix.ninja", "com.amazon.firebat", "com.amazon.firetv.youtube",
        "in.startv.hotstar", "com.nuvio.tv", "com.apple.atve.amazon.appletv",
        "com.stremio.one", "com.esaba.downloader", "com.zee5.amazon"
    };
    private static final HashSet<String> EXCLUDED_ALL_APP_PACKAGES = new HashSet<>(Arrays.asList(
        "com.amazon.gamehub", "com.amazon.minitv.android.app", "com.amazon.bueller.photos",
        "com.amazon.ftv.downloader", "com.amazon.imdb.tv.android.app", "com.imdb.livingroom.firetv",
        "com.amazon.cloud9", "com.amazon.bueller.music", "com.amazon.tv.livetv",
        "com.android.documentsui", "com.amazon.ftv.screensaver",
        "com.amazon.ssm", "com.amazon.shoptv.firetv.client", "com.amazon.hedwig"
    ));
    private static final HashSet<String> EXCLUDED_ALL_APP_LABELS = new HashSet<>(Arrays.asList(
        "amazon game center", "game center", "kids", "amazon kids", "amazon minitv", "minitv",
        "amazon photos", "photos", "downloads", "download manager", "fire tv profile ui", "profile ui",
        "files", "screen saver",
        "imdb", "imdb tv", "kftv launcher", "music & more", "silk", "silk browser",
        "what should i watch", "what should i watch?", "settings", "fire tv settings", "amazon home",
        "device settings", "system settings", "android settings"
    ));

    private final List<AppItem> apps = new ArrayList<>();
    private final List<AppItem> homeAllApps = new ArrayList<>();
    private final List<AppItem> favorites = new ArrayList<>();
    private final List<AppItem> eligibleMainRowApps = new ArrayList<>();
    private final HashSet<String> userExcludedAppPackages = new HashSet<>();
    private final List<GlassCard> navButtons = new ArrayList<>();
    private final List<String> navTargets = new ArrayList<>();
    private SharedPreferences prefs;
    private FrameLayout root;
    private ImageView wallpaperView;
    private View wallpaperTransitionShade;
    private String wallpaperRenderKey;
    private String wallpaperLoadingKey;
    private int wallpaperImageGeneration;
    private volatile int galleryPreviewGeneration;
    private Runnable galleryPreviewPending;
    private ImageView galleryPreviewFront, galleryPreviewBack;
    private View galleryInitialFocus;
    private String galleryPreviewKey;
    private TextView galleryName, galleryStatus;
    private AmbientGlowView ambientGlow;
    private LinearLayout floatingNav;
    private HomeScrollView homeScroll;
    private View homeHeroView;
    private TextView homeClockView;
    private CinematicGreetingView homeGreetingView;
    private boolean homeHasPaused;
    private float homeHeroCollapseFraction;
    private View homeFavoriteStrip;
    private boolean homeChromeAutoHide;
    private final Runnable homeClockTick = new Runnable() {
        @Override public void run() { updateHomeClock(); }
    };
    private final List<GlassCard> homeFavoriteCards = new ArrayList<>();
    private final List<FrameLayout> homeFavoriteCells = new ArrayList<>();
    private final List<GlassCard> homeAllAppCards = new ArrayList<>();
    private View homeAllAppsTitle;
    private FrameLayout homeAllAppsSection;
    private ImageView homeAllAppsBlur;
    private LinearLayout homeAllAppsGrid;
    private FrameLayout homeAllAppsGridHost;
    private LinearLayout allAppsPreviewInFlight;
    private static final int ALL_APPS_CASCADE_ROWS = 3;
    private static final long ALL_APPS_CASCADE_DELAY_MS = 60L;
    private float allAppsCascadeProgress;
    private static final float ALL_APPS_WALLPAPER_SHADE = .40f;
    private static final float ALL_APPS_WALLPAPER_ZOOM = 1.16f;
    private boolean homeAllAppsExpanded;
    private boolean homeAllAppsTransitionTargetExpanded;
    // ---- Motion design system: one set of durations and curves used by every animation ----
    private static final long MOTION_FOCUS_IN_MS = 140L, MOTION_FOCUS_OUT_MS = 110L;   // tile / button focus
    private static final long MOTION_APP_TILE_FOCUS_IN_MS = 90L, MOTION_APP_TILE_FOCUS_OUT_MS = 70L;
    private static final long SPOTLIGHT_MS = 165L;
    private static final long NAV_SPOTLIGHT_MS = 280L;
    private static final float COUNTERFLOW_LIFT_DP = 10f;
    private static final float COUNTERFLOW_DIP_DP = 5f;
    private static final float COUNTERFLOW_DIP_PEAK = .55f;
    private static final float ORBIT_ANGLE_PER_COLUMN = 12f;
    private static final float ORBIT_MAX_ANGLE = 30f;
    private static final float ORBIT_LIFT_DP = 7f;
    private static final float ORBIT_DROP_PER_COLUMN_DP = 3f;
    private static final float ORBIT_MAX_DROP_DP = 12f;
    // D-pad auto-repeat must not outrun the visible spotlight transition.
    private static final long SPOTLIGHT_REPEAT_MS = 140L;
    private static final long SPOTLIGHT_REPEAT_STEP_MS = 165L;
    private long lastSpotlightHorizontalStep = -1L;
    private boolean spotlightRepeatDispatch;
    private static final float SPOTLIGHT_SCALE = 1.12f;
    private static final float SPOTLIGHT_DIM_SCALE = .96f;
    private static final float SPOTLIGHT_DIM_AMOUNT = .40f;
    private static final long MOTION_VIEWPORT_MS = 340L;                               // Home <-> All Apps (both ways)
    private static final long MOTION_GLOW_MS = 160L, MOTION_NAV_MS = 200L, MOTION_PAGE_MS = 200L;
    /** Decelerating entrance: responsive start, soft landing (focus in, page enter). */
    private static final android.view.animation.Interpolator EASE_OUT = new PathInterpolator(.2f, 0f, .2f, 1f);
    /** Smooth acceleration and deceleration for movement (viewport, glow, nav). */
    private static final android.view.animation.Interpolator EASE_MOVE = new PathInterpolator(.4f, 0f, .2f, 1f);
    // Cinematic hero fade uses the same reversible viewport easing as the scroll.
    private static final long GREETING_FOCUS_MS = 1000L;
    private ValueAnimator homeViewportAnimator;
    private int homeAllAppsTargetScroll;
    private int lastFavoriteFocus;
    private boolean homeNavKeyHandled;
    private ValueAnimator navAnimator;
    private int navExpandedSize, navCompactSize;
    private boolean navCompact;
    private LinearLayout pageHost;
    private EditText searchField;
    private ViewTreeObserver.OnGlobalLayoutListener imeLayoutListener;
    private boolean searchImeVisible;
    private boolean searchKeyboardSuppressed;
    private boolean searchKeyboardOpenRequested;
    private boolean searchBackHandled;
    private boolean homeBackHandled;
    private boolean movingMainRowApp;
    private boolean consumeMoveBackUp;
    private int movingMainRowIndex = -1;
    private List<AppItem> mainRowOrderBeforeMove;
    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private final int[] screenLocationScratch = new int[2];
    private WallpaperTransferServer wallpaperTransferServer;
    private AlertDialog wallpaperTransferDialog;
    private TextView wallpaperTransferStatus;
    private int searchGeneration;
    private LinearLayout searchResultsHost;
    private List<TmdbClient.Item> currentSearchResults = new ArrayList<>();
    private boolean searchDetailOpen;
    private int searchDetailGeneration;
    private Runnable searchPending;
    private Runnable searchDetailBackAction;
    private int searchRestoreId = -1;
    private String currentQuery = "";
    private String page = "home";
    private BroadcastReceiver packageChangeReceiver;
    private String pendingUninstallPackage;
    private String pendingUninstallPage;
    private int pendingUninstallFocusIndex = -1;
    private boolean pendingUninstallFromMainRow;
    private final Runnable refreshInstalledApps = () -> {
        loadApps();
        if ("home".equals(page) || "apps".equals(page)) showPage(page);
    };

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        prefs = getSharedPreferences(PREFS, MODE_PRIVATE);
        iconStyle = Math.max(0, Math.min(2, prefs.getInt("icon_style", 0)));
        readTransparency();
        if (!prefs.contains(DISPLAY_NAME_KEY)) {
            String configuredName = getString(R.string.configured_display_name);
            if (configuredName != null && !configuredName.trim().isEmpty()) {
                prefs.edit().putString(DISPLAY_NAME_KEY, configuredName.trim()).putBoolean(NAME_SETUP_COMPLETE, true).apply();
            }
        }
        loadApps();
        buildShell();
        mainHandler.postDelayed(this::warmBrowse,1800);
        showPage(getIntent().getStringExtra("page"));
        registerPackageChangeReceiver();
        if (!prefs.getBoolean(NAME_SETUP_COMPLETE, false) && !prefs.contains(DISPLAY_NAME_KEY)) {
            root.post(() -> promptForGreetingName(true));
        }
        Keeper.start(this);
    }

    @Override protected void onResume() {
        super.onResume();
        boolean returning = homeHasPaused;
        homeHasPaused = false;
        resumeSlides(returning);
        // Keep the existing view tree intact while the OS uninstall confirmation is open.
        // The activity result refreshes it and restores focus when the system flow returns.
        if (pendingUninstallPackage != null) return;
        if (returnToHomeFromKeeper) {
            returnToHomeFromKeeper = false;
            if (!"home".equals(page)) showPage("home");
            else if (homeScroll != null && homeScroll.getScrollY() > 0) returnToFavorites();
        }
        if (returning && "home".equals(page) && !homeAllAppsExpanded && homeViewportAnimator == null) {
            playHomeGreeting();
        }
    }

    @Override protected void onPause() {
        homeHasPaused = true;
        awayAt=nowSlide();mainHandler.removeCallbacks(slideTick);finishSlide();
        if (homeGreetingView != null) homeGreetingView.finishFocusReveal();
        super.onPause();
    }

    @Override protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        String requested = intent.getStringExtra("page");
        if (requested == null) requested = "home";
        if ("home".equals(requested) && "home".equals(page) && pageHost != null) {
            // Home Keeper can bring the existing task forward repeatedly. Preserve the
            // populated view tree and only collapse All Apps when necessary.
            if (homeScroll != null && homeScroll.getScrollY() > 0) returnToFavorites();
        } else {
            showPage(requested);
        }
        Keeper.start(this);
    }

    @Override protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == REQUEST_UNINSTALL_APP) {
            finishUninstallFlow(resultCode);
            return;
        }
        if (requestCode == REQUEST_TMDB_TOKEN) {
            if (resultCode == RESULT_OK && data != null && data.getData() != null) importTmdbToken(data.getData());
            return;
        }
        if (requestCode != REQUEST_ADD_WALLPAPER || resultCode != RESULT_OK || data == null || data.getData() == null) return;
        importWallpaper(data.getData());
    }

    @Override public void onBackPressed() {
        if ("search".equals(page) && (searchKeyboardOpenRequested || isSearchKeyboardVisible())) {
            dismissSearchKeyboard();
            return;
        }
        if ("search".equals(page) && searchDetailOpen) {
            searchDetailOpen = false;
            if (searchDetailBackAction != null) searchDetailBackAction.run();
            else renderSearchResults(currentSearchResults, currentQuery, searchResultsHost);
            return;
        }
        if ("search".equals(page) && searchField!=null && searchField.length()>0) {
            searchField.setText(""); searchField.requestFocus(); return;
        }
        if ("search".equals(page) && discLive) {discLive=false; showPage("search"); return;}
        if ("background".equals(page)) {
            showPage("settings");
            pageHost.post(()->{if("settings".equals(page)){if(backgroundAction!=null)backgroundAction.requestFocus();photoSettings(0);}});
        }
        else if ("search-detail".equals(page)) showPage("search");
        else if (!"home".equals(page)) showPage("home");
        else showPage("home");
    }

    @Override public boolean dispatchKeyEvent(KeyEvent event) {
        lastInput=nowSlide();if(photoFade!=null)finishSlide();
        if (consumeMoveBackUp && event.getKeyCode() == KeyEvent.KEYCODE_BACK) {
            if (event.getAction() == KeyEvent.ACTION_UP) consumeMoveBackUp = false;
            return true;
        }
        if ("home".equals(page) && movingMainRowApp) {
            int key = event.getKeyCode();
            if (key == KeyEvent.KEYCODE_BACK) {
                if (event.getAction() == KeyEvent.ACTION_DOWN) { cancelMainRowMove(); consumeMoveBackUp = true; }
                if (event.getAction() == KeyEvent.ACTION_UP && consumeMoveBackUp) { consumeMoveBackUp = false; }
                return true;
            }
            if (event.getAction() == KeyEvent.ACTION_DOWN) {
                if (key == KeyEvent.KEYCODE_DPAD_LEFT) { moveMainRowSelection(-1); return true; }
                if (key == KeyEvent.KEYCODE_DPAD_RIGHT) { moveMainRowSelection(1); return true; }
                if (key == KeyEvent.KEYCODE_DPAD_CENTER || key == KeyEvent.KEYCODE_ENTER) { confirmMainRowMove(); return true; }
                if (key == KeyEvent.KEYCODE_MENU || key == KeyEvent.KEYCODE_DPAD_UP || key == KeyEvent.KEYCODE_DPAD_DOWN) return true;
            }
            if (key == KeyEvent.KEYCODE_DPAD_LEFT || key == KeyEvent.KEYCODE_DPAD_RIGHT
                    || key == KeyEvent.KEYCODE_DPAD_CENTER || key == KeyEvent.KEYCODE_ENTER || key == KeyEvent.KEYCODE_MENU) return true;
        }
        if ("home".equals(page) && event.getKeyCode() == KeyEvent.KEYCODE_MENU) {
            if (event.getAction() == KeyEvent.ACTION_DOWN) {
                int index = indexOfCard(homeFavoriteCards, getCurrentFocus());
                if (index >= 0) showMainRowRemoteMenu(index);
                else {
                    int allAppsIndex = indexOfCard(homeAllAppCards, getCurrentFocus());
                    if (allAppsIndex >= 0) showAllAppsRemoteMenu(allAppsIndex);
                }
            }
            return true;
        }
        if (event.getKeyCode() == KeyEvent.KEYCODE_BACK && "home".equals(page) && homeScroll != null) {
            if (event.getAction() == KeyEvent.ACTION_DOWN && homeBackHandled) return true;
            if (event.getAction() == KeyEvent.ACTION_DOWN && homeScroll.getScrollY() > 0) {
                homeBackHandled = true;
                if (homeViewportAnimator == null || homeAllAppsTransitionTargetExpanded) returnToFavorites();
                return true;
            }
            if (event.getAction() == KeyEvent.ACTION_UP && homeBackHandled) { homeBackHandled = false; return true; }
        }
        if ("home".equals(page) && (event.getKeyCode() == KeyEvent.KEYCODE_DPAD_DOWN || event.getKeyCode() == KeyEvent.KEYCODE_DPAD_UP)) {
            int key = event.getKeyCode();
            if (event.getAction() == KeyEvent.ACTION_UP && homeNavKeyHandled) { homeNavKeyHandled = false; return true; }
            if (event.getAction() == KeyEvent.ACTION_DOWN && homeNavKeyHandled) return true;
            if (event.getAction() == KeyEvent.ACTION_DOWN) {
                View focus = getCurrentFocus();
                int favoriteIndex = indexOfCard(homeFavoriteCards, focus);
                int allAppsIndex = indexOfCard(homeAllAppCards, focus);
                boolean inAllApps = allAppsIndex >= 0;
                if (homeViewportAnimator != null && key == KeyEvent.KEYCODE_DPAD_DOWN && !homeAllAppsTransitionTargetExpanded) {
                    if (favoriteIndex >= 0) lastFavoriteFocus = favoriteIndex;
                    homeNavKeyHandled = true; animateHomeViewport(true); return true;
                }
                if (homeViewportAnimator != null && key == KeyEvent.KEYCODE_DPAD_UP && homeAllAppsTransitionTargetExpanded) {
                    rememberFavoriteColumnFromAllApps();
                    homeNavKeyHandled = true; animateHomeViewport(false); return true;
                }
                if (homeViewportAnimator != null) { homeNavKeyHandled = true; return true; }
                if (key == KeyEvent.KEYCODE_DPAD_DOWN && favoriteIndex >= 0 && !homeAllAppCards.isEmpty()) {
                    lastFavoriteFocus = favoriteIndex; homeNavKeyHandled = true; animateHomeViewport(true); return true;
                }
                if (key == KeyEvent.KEYCODE_DPAD_UP && allAppsIndex >= 0) {
                    homeNavKeyHandled = true;
                    if (allAppsIndex < HOME_APPS_COLUMNS) {
                        rememberFavoriteColumnFromAllApps();
                        animateHomeViewport(false);
                    } else {
                        homeAllAppCards.get(allAppsIndex - HOME_APPS_COLUMNS).requestFocus();
                    }
                    return true;
                }
                if (key == KeyEvent.KEYCODE_DPAD_DOWN && allAppsIndex >= 0) {
                    homeNavKeyHandled = true;
                    int nextRowStart = (allAppsIndex / HOME_APPS_COLUMNS + 1) * HOME_APPS_COLUMNS;
                    if (nextRowStart < homeAllAppCards.size()) {
                        int nextRowCount = Math.min(HOME_APPS_COLUMNS, homeAllAppCards.size() - nextRowStart);
                        int currentColumn = allAppsIndex % HOME_APPS_COLUMNS;
                        int below = nextRowStart + Math.min(currentColumn, nextRowCount - 1);
                        homeAllAppCards.get(below).requestFocus();
                    }
                    return true;
                }
            }
        }
        if (event.getKeyCode() == KeyEvent.KEYCODE_BACK && "search".equals(page)) {
            if (event.getAction() == KeyEvent.ACTION_DOWN && (searchKeyboardOpenRequested || isSearchKeyboardVisible())) {
                searchBackHandled = true;
                dismissSearchKeyboard();
                return true;
            }
            if (event.getAction() == KeyEvent.ACTION_UP && searchBackHandled) {
                searchBackHandled = false;
                return true;
            }
        }
        // Keep ordinary taps immediate. During a hold, accept only one native
        // repeat per visible transition; discard surplus repeats, never queue them.
        // Main-row move mode has already been handled above.
        int key = event.getKeyCode();
        if (event.getAction() == KeyEvent.ACTION_DOWN
                && (key == KeyEvent.KEYCODE_DPAD_LEFT || key == KeyEvent.KEYCODE_DPAD_RIGHT)) {
            GlassCard before = focusedSpotlightCard();
            if (before != null) {
                boolean repeat = event.getRepeatCount() > 0;
                long now = android.os.SystemClock.uptimeMillis();
                if (repeat && (before.isSpotlightEntering()
                        || (lastSpotlightHorizontalStep >= 0L
                        && now - lastSpotlightHorizontalStep < SPOTLIGHT_REPEAT_STEP_MS))) {
                    return true;
                }
                boolean previousRepeatDispatch = spotlightRepeatDispatch;
                spotlightRepeatDispatch = repeat;
                try {
                    return super.dispatchKeyEvent(event);
                } finally {
                    spotlightRepeatDispatch = previousRepeatDispatch;
                    if (getCurrentFocus() != before && focusedSpotlightCard() != before)
                        lastSpotlightHorizontalStep = android.os.SystemClock.uptimeMillis();
                }
            }
        }
        return super.dispatchKeyEvent(event);
    }

    private GlassCard focusedSpotlightCard() {
        View current = getCurrentFocus();
        while (current != null) {
            if (current instanceof GlassCard) {
                GlassCard card = (GlassCard) current;
                if (card.spotlightEnabled && spotlightGroup(card) != null) return card;
            }
            android.view.ViewParent parent = current.getParent();
            current = parent instanceof View ? (View) parent : null;
        }
        return null;
    }

    private void showMainRowRemoteMenu(int index) {
        if (index < 0 || index >= favorites.size()) return;
        AppItem selected = favorites.get(index);
        new AlertDialog.Builder(this).setTitle(selected.label)
                .setItems(new String[] {"Move Apps", "Uninstall", "Remove from Main Row", "Cancel"}, (dialog, choice) -> {
                    if (choice == 0) beginMainRowMove(index);
                    else if (choice == 1) uninstallApp(selected, true, index);
                    else if (choice == 2) removeMainRowApp(selected.pkg);
                }).show();
    }

    private void showAllAppsRemoteMenu(int index) {
        if (index < 0 || index >= homeAllApps.size()) return;
        AppItem selected = homeAllApps.get(index);
        new AlertDialog.Builder(this).setTitle(selected.label)
                .setItems(new String[] {"Move to Main Row", "Uninstall", "Cancel"}, (dialog, choice) -> {
                    if (choice == 0) moveAllAppToMainRow(index, selected.pkg);
                    else if (choice == 1) uninstallApp(selected, false, index);
                    else if (index < homeAllAppCards.size()) homeAllAppCards.get(index).requestFocus();
                }).show();
    }

    private void uninstallApp(AppItem item, boolean fromMainRow, int focusIndex) {
        if (item == null) return;
        Intent uninstall = new Intent(Intent.ACTION_UNINSTALL_PACKAGE, Uri.fromParts("package", item.pkg, null));
        uninstall.putExtra(Intent.EXTRA_RETURN_RESULT, true);
        if (uninstall.resolveActivity(getPackageManager()) == null) {
            Toast.makeText(this, "Uninstall is unavailable for " + item.label, Toast.LENGTH_SHORT).show();
            return;
        }
        pendingUninstallPackage = item.pkg;
        pendingUninstallPage = page;
        pendingUninstallFromMainRow = fromMainRow;
        pendingUninstallFocusIndex = focusIndex;
        try { startActivityForResult(uninstall, REQUEST_UNINSTALL_APP); }
        catch (ActivityNotFoundException | SecurityException e) {
            clearPendingUninstall();
            Toast.makeText(this, "Could not uninstall " + item.label, Toast.LENGTH_SHORT).show();
        }
    }

    private void finishUninstallFlow(int resultCode) {
        String packageName = pendingUninstallPackage;
        String returnPage = pendingUninstallPage;
        int focusIndex = pendingUninstallFocusIndex;
        boolean fromMainRow = pendingUninstallFromMainRow;
        clearPendingUninstall();
        if (packageName == null) return;

        boolean removed = !isPackageInstalled(packageName);
        loadApps();
        String destination = ("apps".equals(returnPage) || "home".equals(returnPage)) ? returnPage : "home";
        showPage(destination);
        final boolean focusMain = fromMainRow;
        final int preferredIndex = Math.max(0, focusIndex);
        pageHost.post(() -> restoreUninstallFocus(focusMain, preferredIndex));
        if (removed) {
            Toast.makeText(this, "App uninstalled", Toast.LENGTH_SHORT).show();
        } else if (resultCode != RESULT_OK) {
            Toast.makeText(this, "Uninstall cancelled", Toast.LENGTH_SHORT).show();
        } else {
            Toast.makeText(this, "Could not uninstall app", Toast.LENGTH_SHORT).show();
        }
    }

    private void restoreUninstallFocus(boolean fromMainRow, int preferredIndex) {
        List<? extends View> cards = fromMainRow ? homeFavoriteCards : homeAllAppCards;
        if (cards.isEmpty()) return;
        int index = Math.min(preferredIndex, cards.size() - 1);
        cards.get(index).requestFocus();
    }

    private void clearPendingUninstall() {
        pendingUninstallPackage = null;
        pendingUninstallPage = null;
        pendingUninstallFocusIndex = -1;
        pendingUninstallFromMainRow = false;
    }

    private boolean isPackageInstalled(String packageName) {
        try { getPackageManager().getApplicationInfo(packageName, 0); return true; }
        catch (PackageManager.NameNotFoundException e) { return false; }
    }

    private void moveAllAppToMainRow(int allAppsIndex, String packageName) {
        if (allAppsIndex < 0 || allAppsIndex >= homeAllApps.size() || favorites.size() != HOME_APPS_COLUMNS) return;
        AppItem selected = homeAllApps.get(allAppsIndex);
        if (!selected.pkg.equals(packageName) || indexOfFavoritePackage(packageName) >= 0) return;

        int replacementIndex = HOME_APPS_COLUMNS - 1;
        AppItem displaced = favorites.set(replacementIndex, selected);
        homeAllApps.remove(allAppsIndex);
        homeAllApps.add(displaced);

        List<String> mainOrder = new ArrayList<>();
        for (AppItem item : favorites) if (!mainOrder.contains(item.pkg)) mainOrder.add(item.pkg);
        if (mainOrder.size() != HOME_APPS_COLUMNS) return;
        prefs.edit().putString(MAIN_ROW_KEY, joinPackages(mainOrder))
                .putString(ALL_APPS_ORDER_KEY, packageOrder(homeAllApps)).apply();

        loadApps();
        showPage("home");
        pageHost.post(() -> {
            if (homeFavoriteCards.size() == HOME_APPS_COLUMNS) homeFavoriteCards.get(replacementIndex).requestFocus();
        });
        Toast.makeText(this, selected.label + " moved to Main Row; " + displaced.label + " moved to All Apps", Toast.LENGTH_SHORT).show();
    }

    private String packageOrder(List<AppItem> items) {
        List<String> packages = new ArrayList<>();
        for (AppItem item : items) if (!packages.contains(item.pkg)) packages.add(item.pkg);
        return joinPackages(packages);
    }

    private void beginMainRowMove(int index) {
        if (index < 0 || index >= homeFavoriteCards.size()) return;
        mainRowOrderBeforeMove = new ArrayList<>(favorites);
        movingMainRowIndex = index;
        movingMainRowApp = true;
        showMainRowMoveBadge();
        homeFavoriteCards.get(index).requestFocus();
        Toast.makeText(this, "Move Apps: use LEFT/RIGHT, SELECT to save, BACK to cancel", Toast.LENGTH_LONG).show();
    }

    private void moveMainRowSelection(int delta) {
        int target = movingMainRowIndex + delta;
        if (target < 0 || target >= favorites.size()) return;
        Collections.swap(favorites, movingMainRowIndex, target);
        Collections.swap(homeFavoriteCards, movingMainRowIndex, target);
        Collections.swap(homeFavoriteCells, movingMainRowIndex, target);
        GlassCard selected = homeFavoriteCards.get(target);
        FrameLayout cell = homeFavoriteCells.get(target);
        LinearLayout strip = (LinearLayout) cell.getParent();
        strip.removeView(cell); strip.addView(cell, target);
        movingMainRowIndex = target;
        bindMainRowHorizontalFocus();
        selected.requestFocus();
        updateSpotlightGroup(homeFavoriteCards, selected);
        showMainRowMoveBadge();
        cell.announceForAccessibility("Position " + (target + 1) + " of " + favorites.size());
    }

    private void showMainRowMoveBadge() {
        for (int i = 0; i < homeFavoriteCards.size(); i++) {
            TextView badge = (TextView) homeFavoriteCards.get(i).findViewWithTag("main-row-position");
            if (badge == null) continue;
            if (i == movingMainRowIndex) {
                badge.setText((i + 1) + " / " + favorites.size()); badge.setVisibility(View.VISIBLE);
            } else badge.setVisibility(View.GONE);
        }
    }

    /** The main row keeps its dimmed, compact state whenever focus leaves it. */
    private List<GlassCard> spotlightGroup(GlassCard card) {
        if (navButtons.contains(card)) return navButtons;
        if ("home".equals(page)) {
            if (homeFavoriteCards.contains(card)) return homeFavoriteCards;
            if (homeAllAppCards.contains(card)) return homeAllAppCards;
        }
        return null;
    }

    private void updateSpotlightGroup(List<GlassCard> group, GlassCard selected) {
        if (group == null || (selected != null && !group.contains(selected))) return;
        boolean allApps = group == homeAllAppCards;
        if (allApps) {
            // Raise the focused row above adjacent rows without moving any tiles.
            for (GlassCard card : group) {
                View cell = spotlightCell(card, group);
                if (cell != null && cell.getParent() instanceof View)
                    ((View) cell.getParent()).setTranslationZ(0f);
            }
        }
        final int selectedIndex = selected == null ? -1 : group.indexOf(selected);
        if(selected!=null && selected.roundedTileArt!=null && selected.spotlightTarget!=1){
            int direction=0;
            for(int prev=0;prev<group.size();prev++){
                if(group.get(prev).spotlightTarget!=1)continue;
                int delta=selectedIndex-prev;
                if(allApps && Math.abs(delta)==HOME_APPS_COLUMNS)direction=delta>0?2:-2;
                else if(Math.abs(delta)==1 && (!allApps || prev/HOME_APPS_COLUMNS==selectedIndex/HOME_APPS_COLUMNS))
                    direction=delta;
                break;
            }
            selected.roundedTileArt.sweepDirection=direction;
        }
        final boolean orbitGroup = group == homeFavoriteCards || allApps;
        for (int i = 0; i < group.size(); i++) {
            GlassCard card = group.get(i);
            boolean isSelected = card == selected;
            View cell = spotlightCell(card, group);
            if (cell != null) {
                cell.setTranslationZ(isSelected ? dp(8) : 0f);
                if (allApps && isSelected && cell.getParent() instanceof View)
                    ((View) cell.getParent()).setTranslationZ(dp(8));
            }
            int state = isSelected ? 1 : (selected != null || group == homeFavoriteCards) ? -1 : 0;
            if (isClassicAnimationProfile()) {
                boolean activeOrbitRow = orbitGroup && selectedIndex >= 0
                        && (!allApps || i / HOME_APPS_COLUMNS == selectedIndex / HOME_APPS_COLUMNS);
                int distance = activeOrbitRow ? i - selectedIndex : 0;
                float rotation = activeOrbitRow ? Math.max(-ORBIT_MAX_ANGLE,
                        Math.min(ORBIT_MAX_ANGLE, -distance * ORBIT_ANGLE_PER_COLUMN)) : 0f;
                float lift = activeOrbitRow ? dpF(isSelected ? -ORBIT_LIFT_DP
                        : Math.min(ORBIT_MAX_DROP_DP, Math.abs(distance) * ORBIT_DROP_PER_COLUMN_DP)) : 0f;
                card.animateOrbitSpotlight(state, orbitGroup ? cell : null, rotation, lift);
            } else {
                if (cell != null) cell.setRotationY(0f);
                card.animateSpotlight(state, orbitGroup ? cell : null);
            }
        }
    }

    private View spotlightCell(GlassCard card, List<GlassCard> group) {
        // Top icons are directly inside their halo wrapper; app tiles have
        // a tile slot, a label column and then their fixed grid cell.
        View current = card;
        int levels = group == navButtons ? 1 : 3;
        for (int i = 0; i < levels; i++) {
            if (!(current.getParent() instanceof View)) return null;
            current = (View) current.getParent();
        }
        return current;
    }

    private void bindMainRowHorizontalFocus() {
        int count = homeFavoriteCards.size();
        if (count == 0) return;
        for (int i = 0; i < count; i++) {
            GlassCard card = homeFavoriteCards.get(i);
            card.setNextFocusLeftId(homeFavoriteCards.get(Math.max(0, i - 1)).getId());
            card.setNextFocusRightId(homeFavoriteCards.get(Math.min(count - 1, i + 1)).getId());
        }
    }

    private void confirmMainRowMove() {
        List<String> order = new ArrayList<>();
        for (AppItem item : favorites) if (!order.contains(item.pkg)) order.add(item.pkg);
        prefs.edit().putString(MAIN_ROW_KEY, joinPackages(order)).apply();
        movingMainRowApp = false; movingMainRowIndex = -1; mainRowOrderBeforeMove = null;
        showMainRowMoveBadge();
        Toast.makeText(this, "Main Row order saved", Toast.LENGTH_SHORT).show();
    }

    private void cancelMainRowMove() {
        String keepFocusedPackage = movingMainRowIndex >= 0 && movingMainRowIndex < favorites.size()
                ? favorites.get(movingMainRowIndex).pkg : null;
        if (mainRowOrderBeforeMove != null) { favorites.clear(); favorites.addAll(mainRowOrderBeforeMove); }
        movingMainRowApp = false; movingMainRowIndex = -1; mainRowOrderBeforeMove = null;
        showPage("home");
        if (keepFocusedPackage != null) root.post(() -> requestMainRowFocus(keepFocusedPackage));
    }

    private void requestMainRowFocus(String pkg) {
        for (int i = 0; i < favorites.size() && i < homeFavoriteCards.size(); i++)
            if (favorites.get(i).pkg.equals(pkg)) { homeFavoriteCards.get(i).requestFocus(); return; }
    }

    private void removeMainRowApp(String pkg) {
        List<String> order = splitPackages(prefs.getString(MAIN_ROW_KEY, ""));
        order.remove(pkg);
        for (AppItem candidate : eligibleMainRowApps) {
            if (order.size() >= HOME_APPS_COLUMNS) break;
            if (!candidate.pkg.equals(pkg) && !order.contains(candidate.pkg)) order.add(candidate.pkg);
        }
        if (order.size() > HOME_APPS_COLUMNS) order = new ArrayList<>(order.subList(0, HOME_APPS_COLUMNS));
        prefs.edit().putString(MAIN_ROW_KEY, joinPackages(order)).apply();
        loadApps(); showPage("home");
    }

    @Override protected void onDestroy() {
        stopWallpaperTransfer();
        wallpaperImageGeneration++;
        wallpaperLoadingKey = null;
        clearGalleryPreview();
        if (packageChangeReceiver != null) {
            unregisterReceiver(packageChangeReceiver);
            packageChangeReceiver = null;
        }
        mainHandler.removeCallbacks(refreshInstalledApps);
        if (imeLayoutListener != null && root != null) {
            ViewTreeObserver observer = root.getViewTreeObserver();
            if (observer.isAlive()) observer.removeOnGlobalLayoutListener(imeLayoutListener);
        }
        mainHandler.removeCallbacks(slideTick);finishSlide();
        super.onDestroy();
    }

    private void registerPackageChangeReceiver() {
        packageChangeReceiver = new BroadcastReceiver() {
            @Override public void onReceive(Context context, Intent intent) {
                Uri changed = intent.getData();
                if (changed != null && getPackageName().equals(changed.getSchemeSpecificPart())) return;
                if (pendingUninstallPackage != null && changed != null
                        && pendingUninstallPackage.equals(changed.getSchemeSpecificPart())) return;
                mainHandler.removeCallbacks(refreshInstalledApps);
                mainHandler.post(refreshInstalledApps);
            }
        };
        IntentFilter filter = new IntentFilter();
        filter.addAction(Intent.ACTION_PACKAGE_ADDED);
        filter.addAction(Intent.ACTION_PACKAGE_REMOVED);
        filter.addAction(Intent.ACTION_PACKAGE_CHANGED);
        filter.addDataScheme("package");
        registerReceiver(packageChangeReceiver, filter);
    }

    private void loadApps() {
        roundedTileCache.evictAll();
        apps.clear(); homeAllApps.clear(); favorites.clear();
        userExcludedAppPackages.clear();
        userExcludedAppPackages.addAll(splitPackages(getString(R.string.user_app_visibility_exclusions)));
        PackageManager pm = getPackageManager();
        LinkedHashMap<String, Intent> launchables = new LinkedHashMap<>();
        Intent leanback = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LEANBACK_LAUNCHER);
        for (android.content.pm.ResolveInfo info : pm.queryIntentActivities(leanback, 0)) {
            if (info.activityInfo == null || info.activityInfo.packageName.equals(getPackageName())) continue;
            launchables.put(info.activityInfo.packageName, leanback.cloneFilter().setClassName(
                    info.activityInfo.packageName, info.activityInfo.name));
        }
        Intent launcher = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);
        for (android.content.pm.ResolveInfo info : pm.queryIntentActivities(launcher, 0)) {
            if (info.activityInfo == null || info.activityInfo.packageName.equals(getPackageName())) continue;
            launchables.putIfAbsent(info.activityInfo.packageName, launcher.cloneFilter().setClassName(
                    info.activityInfo.packageName, info.activityInfo.name));
        }
        for (String pkg : APP_ORDER) {
            if (EXCLUDED_ALL_APP_PACKAGES.contains(pkg)) { launchables.remove(pkg); continue; }
            Intent intent = launchables.remove(pkg);
            if (intent == null && "com.amazon.firebat".equals(pkg)) intent = appIntent(pkg);
            AppItem item = intent == null ? null : app(pkg, intent);
            if (item != null && !isExcludedAllApp(item)) apps.add(item);
        }
        List<String> remainder = new ArrayList<>(launchables.keySet());
        Collections.sort(remainder, (a, b) -> labelFor(a).compareToIgnoreCase(labelFor(b)));
        for (String pkg : remainder) {
            if (EXCLUDED_ALL_APP_PACKAGES.contains(pkg) || isExcludedAppLabel(labelFor(pkg))) continue;
            Intent launch = launchables.get(pkg);
            if ("com.amazon.venezia".equals(pkg)) {
                Intent amazonStore = appIntent(pkg);
                if (amazonStore != null && amazonStore.resolveActivity(pm) != null) launch = amazonStore;
            }
            AppItem item = app(pkg, launch);
            if (item != null && !isExcludedAllApp(item)) apps.add(item);
        }
        eligibleMainRowApps.clear();
        for (AppItem item : apps) if (isEligibleMainRowApp(item)) eligibleMainRowApps.add(item);
        sortMainRowCandidates(eligibleMainRowApps);
        if (!prefs.contains(MAIN_ROW_KEY)) {
            List<String> detected = new ArrayList<>();
            for (AppItem item : eligibleMainRowApps) {
                if (detected.size() >= HOME_APPS_COLUMNS) break;
                detected.add(item.pkg);
            }
            prefs.edit().putString(MAIN_ROW_KEY, joinPackages(detected)).apply();
        }
        List<String> selectedPackages = splitPackages(prefs.getString(MAIN_ROW_KEY, ""));
        for (String pkg : selectedPackages) {
            if (favorites.size() >= HOME_APPS_COLUMNS) break;
            for (AppItem item : eligibleMainRowApps) if (pkg.equals(item.pkg)) { favorites.add(item); break; }
        }
        for (AppItem item : eligibleMainRowApps) {
            if (favorites.size() >= HOME_APPS_COLUMNS) break;
            if (indexOfFavoritePackage(item.pkg) < 0) favorites.add(item);
        }
        List<String> visibleFavoritePackages = new ArrayList<>();
        for (AppItem item : favorites) visibleFavoritePackages.add(item.pkg);
        if (!visibleFavoritePackages.equals(selectedPackages))
            prefs.edit().putString(MAIN_ROW_KEY, joinPackages(visibleFavoritePackages)).apply();
        HashSet<String> favoritePackages = new HashSet<>(visibleFavoritePackages);
        for (AppItem item : apps) {
            if (!favoritePackages.contains(item.pkg) && !isExcludedAllApp(item)) homeAllApps.add(item);
        }
        applyPersistedAllAppsOrder();
    }

    private int indexOfFavoritePackage(String pkg) {
        for (int i = 0; i < favorites.size(); i++) if (favorites.get(i).pkg.equals(pkg)) return i;
        return -1;
    }

    private boolean isEligibleMainRowApp(AppItem item) {
        // Every supported launchable in All Apps can occupy a Main Row slot.
        return item != null && !isExcludedAllApp(item);
    }

    private boolean isPriorityStreamingPackage(String pkg) {
        for (String candidate : STREAMING_PRIORITY) if (candidate.equals(pkg)) return true;
        return false;
    }

    private void sortMainRowCandidates(List<AppItem> candidates) {
        Collections.sort(candidates, (a, b) -> {
            int ar = priorityRank(a.pkg), br = priorityRank(b.pkg);
            return ar != br ? Integer.compare(ar, br) : a.label.compareToIgnoreCase(b.label);
        });
    }

    private int priorityRank(String pkg) {
        for (int i = 0; i < STREAMING_PRIORITY.length; i++) if (STREAMING_PRIORITY[i].equals(pkg)) return i;
        return STREAMING_PRIORITY.length;
    }

    private String joinPackages(List<String> packages) { return android.text.TextUtils.join("\n", packages); }
    private List<String> splitPackages(String value) {
        List<String> packages = new ArrayList<>();
        if (value == null || value.isEmpty()) return packages;
        for (String pkg : value.split("\\n")) if (!pkg.trim().isEmpty() && !packages.contains(pkg.trim())) packages.add(pkg.trim());
        return packages;
    }

    private boolean isExcludedAllApp(AppItem item) {
        return item == null || EXCLUDED_ALL_APP_PACKAGES.contains(item.pkg)
            || userExcludedAppPackages.contains(item.pkg) || isExcludedAppLabel(item.label);
    }

    private boolean isExcludedAppLabel(String label) {
        String normalized = label == null ? "" : label.trim().replaceAll("\\s+", " ").toLowerCase(Locale.ROOT);
        return EXCLUDED_ALL_APP_LABELS.contains(normalized);
    }

    private void applyPersistedAllAppsOrder() {
        List<String> savedOrder = splitPackages(prefs.getString(ALL_APPS_ORDER_KEY, ""));
        if (savedOrder.isEmpty()) return;
        List<AppItem> ordered = new ArrayList<>();
        HashSet<String> included = new HashSet<>();
        for (String pkg : savedOrder) {
            for (AppItem item : homeAllApps) {
                if (item.pkg.equals(pkg) && included.add(pkg)) { ordered.add(item); break; }
            }
        }
        for (AppItem item : homeAllApps) if (included.add(item.pkg)) ordered.add(item);
        homeAllApps.clear(); homeAllApps.addAll(ordered);
    }

    private String labelFor(String pkg) {
        try { return getPackageManager().getApplicationLabel(getPackageManager().getApplicationInfo(pkg, 0)).toString(); }
        catch (PackageManager.NameNotFoundException e) { return pkg; }
    }

    private Intent appIntent(String pkg) {
        if ("com.amazon.venezia".equals(pkg)) {
            Intent findStore = new Intent("com.amazon.venezia.ade.FIND_LAUNCH").setPackage(pkg);
            if (findStore.resolveActivity(getPackageManager()) != null) return findStore;
            // Amazon's documented Appstore deep link uses s= for its search page.
            Intent storeSearch = new Intent(Intent.ACTION_VIEW, Uri.parse("amzn://apps/android?s="))
                    .setPackage(pkg);
            if (storeSearch.resolveActivity(getPackageManager()) != null) return storeSearch;
            String[] searchActions = {Intent.ACTION_SEARCH, "com.amazon.venezia.action.SEARCH", "com.amazon.venezia.SEARCH"};
            for (String action : searchActions) {
                Intent search = new Intent(action).setPackage(pkg);
                search.putExtra("query", "");
                search.putExtra("android.app.SearchManager.QUERY", "");
                if (search.resolveActivity(getPackageManager()) != null) return search;
            }
            return new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
                    .setComponent(new ComponentName(pkg, "com.amazon.venezia.grid.AppsGridLauncherActivity"));
        }
        Intent launch = getPackageManager().getLaunchIntentForPackage(pkg);
        if (launch == null && "com.amazon.firebat".equals(pkg)) launch = new Intent(Intent.ACTION_MAIN)
                .addCategory(Intent.CATEGORY_LEANBACK_LAUNCHER)
                .setComponent(new ComponentName(pkg, "com.amazon.pyrocore.IgnitionActivity"));
        return launch;
    }

    private AppItem app(String pkg) {
        return app(pkg, appIntent(pkg));
    }

    private AppItem app(String pkg, Intent launch) {
        PackageManager pm = getPackageManager();
        if (launch == null || launch.resolveActivity(pm) == null) return null;
        try {
            ApplicationInfo info = pm.getApplicationInfo(pkg, 0);
            String label = "com.amazon.firebat".equals(pkg) ? "Prime Video" : pm.getApplicationLabel(info).toString();
            Drawable banner = null;
            try { banner = pm.getActivityBanner(launch); } catch (RuntimeException | PackageManager.NameNotFoundException ignored) { }
            if (banner == null) { try { banner = pm.getApplicationBanner(pkg); } catch (RuntimeException ignored) { } }
            Drawable icon = pm.getApplicationIcon(info);
            // Ask the app's own resources for its highest-density artwork instead of the device-density copy,
            // so icons and banners stay sharp when they fill a tile.
            try {
                android.content.res.Resources res = pm.getResourcesForApplication(pkg);
                int iconRes = 0, bannerRes = 0;
                try {
                    android.content.pm.ActivityInfo ai = pm.getActivityInfo(launch.getComponent(), 0);
                    iconRes = ai.icon; bannerRes = ai.banner;
                } catch (RuntimeException | PackageManager.NameNotFoundException ignored) { }
                if (iconRes == 0) iconRes = info.icon;
                if (bannerRes == 0) bannerRes = info.banner;
                if (bannerRes != 0) {
                    Drawable hiBanner = res.getDrawableForDensity(bannerRes, android.util.DisplayMetrics.DENSITY_XXHIGH, null);
                    if (hiBanner != null) banner = hiBanner;
                }
                if (iconRes != 0) {
                    Drawable hiIcon = res.getDrawableForDensity(iconRes, android.util.DisplayMetrics.DENSITY_XXHIGH, null);
                    if (hiIcon != null) icon = hiIcon;
                }
            } catch (RuntimeException | PackageManager.NameNotFoundException ignored) { }
            return new AppItem(pkg, label, launch, icon, banner);
        } catch (PackageManager.NameNotFoundException e) {
            return null;
        }
    }

    private void buildShell() {
        root = new FrameLayout(this);
        wallpaperView = new ImageView(this);
        wallpaperView.setScaleType(ImageView.ScaleType.CENTER_CROP);
        wallpaperView.setLayerType(View.LAYER_TYPE_HARDWARE, null);
        root.addView(wallpaperView, new FrameLayout.LayoutParams(MATCH, MATCH));


        wallpaperTransitionShade = new View(this);
        wallpaperTransitionShade.setBackgroundColor(Color.BLACK);
        wallpaperTransitionShade.setAlpha(0f);
        root.addView(wallpaperTransitionShade, new FrameLayout.LayoutParams(MATCH, MATCH));
        LinearLayout shell = new LinearLayout(this);
        shell.setOrientation(LinearLayout.VERTICAL);
        shell.setClipChildren(false); shell.setClipToPadding(false);
        root.addView(shell, new FrameLayout.LayoutParams(MATCH, MATCH));

        pageHost = new LinearLayout(this); pageHost.setOrientation(LinearLayout.VERTICAL);
        pageHost.setClipChildren(false); pageHost.setClipToPadding(false);
        shell.addView(pageHost, new LinearLayout.LayoutParams(MATCH, MATCH));

        navExpandedSize = dp(44); navCompactSize = dp(40);
        floatingNav = new LinearLayout(this) {
            @Override public boolean hasOverlappingRendering() { return false; }
        };
        floatingNav.setGravity(Gravity.CENTER_VERTICAL);
        floatingNav.setFocusable(false);
        disablePlatformFocusHighlight(floatingNav);
        floatingNav.setClipChildren(false); floatingNav.setClipToPadding(false);
        floatingNav.setPadding(0, dp(8), 0, dp(8));
        addFloatingButton("Search", "search", NavGlyph.SEARCH);
        addFloatingButton("Wi-Fi", "wifi", NavGlyph.WIFI);
        addFloatingButton("Bluetooth Devices", "bluetooth", NavGlyph.BLUETOOTH);
        addFloatingButton("Settings", "settings", NavGlyph.SETTINGS);
        addFloatingButton("Fire TV Settings", "fire-settings", NavGlyph.FIRE_SETTINGS);
        FrameLayout.LayoutParams navLp = new FrameLayout.LayoutParams(WRAP, navExpandedSize + dp(16), Gravity.TOP | Gravity.RIGHT);
        navLp.topMargin = dp(22); navLp.rightMargin = dp(30);
        root.addView(floatingNav, navLp);
        setContentView(root); setWallpaper();
        imeLayoutListener = () -> {
            Rect visibleFrame = new Rect(); getWindow().getDecorView().getWindowVisibleDisplayFrame(visibleFrame);
            int screenHeight = getResources().getDisplayMetrics().heightPixels;
            boolean wasVisible = searchImeVisible;
            searchImeVisible = screenHeight - visibleFrame.bottom > dp(150);
            if ("search".equals(page) && wasVisible && !searchImeVisible) {
                searchKeyboardOpenRequested = false;
                searchKeyboardSuppressed = true;
                if (searchField != null) {
                    searchField.setShowSoftInputOnFocus(false);
                    searchField.requestFocus();
                }
            }
        };
        root.getViewTreeObserver().addOnGlobalLayoutListener(imeLayoutListener);
    }

    private void disablePlatformFocusHighlight(View view) {
        if (android.os.Build.VERSION.SDK_INT >= 26) {
            try { View.class.getMethod("setDefaultFocusHighlightEnabled", boolean.class).invoke(view, false); }
            catch (Exception ignored) { }
        }
    }

    private void addFloatingButton(String label, String target, int glyph) {
        GlassCard button = glass(22); button.setFloatingStyle(true);
        button.setSpotlightEnabled(true);
        button.setAmbientColor(0); button.setContentDescription(label);
        NavGlyphView icon = new NavGlyphView(this, glyph);
        button.addView(icon, new FrameLayout.LayoutParams(dp(19), dp(19), Gravity.CENTER));
        button.setOnClickListener(v -> {
            if ("fire-settings".equals(target)) openFireSettings();
            else if ("wifi".equals(target)) openSystemSettings(new String[] { Settings.ACTION_WIFI_SETTINGS, Settings.ACTION_WIRELESS_SETTINGS }, new String[] { "wifi", "network" });
            else if ("bluetooth".equals(target)) openRemoteBluetoothSettings();
            else showPage(target);
        });
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(navExpandedSize, navExpandedSize);
        lp.leftMargin = dp(10); lp.rightMargin = dp(3);
        FrameLayout slot = new FrameLayout(this);
        slot.setClipChildren(false); slot.setClipToPadding(false);
        slot.setFocusable(false);
        // Keep top controls at their original size. Focus is an in-circle
        // highlight, not a large tile halo or a rectangular platform highlight.
        slot.setClickable(false);
        slot.setBackground(null);
        slot.setForeground(null);
        disablePlatformFocusHighlight(slot);
        slot.addView(button, new FrameLayout.LayoutParams(MATCH, MATCH, Gravity.CENTER));
        floatingNav.addView(slot, lp); navButtons.add(button); navTargets.add(target);
        // Start dimmed, even before the first focus event.
        button.applySpotlight(1f, .68f, 0f);
    }

    private void showPage(String requested) {
        if (requested == null || !Arrays.asList("home", "apps", "search", "settings", "background").contains(requested)) requested = "home";
        if (!"home".equals(requested)) applyWallpaperMotion(0f);
        if (!"search".equals(requested)) {
            discLive=false;
            searchGeneration++;
            searchDetailGeneration++;
            if(searchPending!=null) mainHandler.removeCallbacks(searchPending);
        }
        if (!"search".equals(requested)) hideSearchKeyboard();
        else { searchKeyboardSuppressed = false; searchKeyboardOpenRequested = false; }
        getWindow().setSoftInputMode(android.view.WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
        if (homeClockTick != null) mainHandler.removeCallbacks(homeClockTick);
        homeClockView = null;
        if (homeGreetingView != null) homeGreetingView.finishFocusReveal();
        homeGreetingView = null;
        homeHeroView = null;
        final boolean pageChanged = !requested.equals(page);
        final boolean enterHome = "home".equals(requested) && (pageChanged || pageHost.getChildCount() == 0);
        clearGalleryPreview();
        releaseShelf();
        themedPanels.clear();themeMeter=null;backgroundAction=null;
        page = requested; updateSettingsBlur();pageHost.removeAllViews(); searchField = null;
        if (indexOfCard(navButtons, getCurrentFocus()) < 0) updateSpotlightGroup(navButtons, null);
        if (floatingNav != null) {
            floatingNav.animate().cancel();
            floatingNav.setVisibility(View.VISIBLE); floatingNav.setAlpha(1f);
        }
        applyNavScale(0f);
        for (int i = 0; i < navButtons.size(); i++) {
            navButtons.get(i).setActive(("settings".equals(page) || "background".equals(page)) && "settings".equals(navTargets.get(i)));
        }
        switch (page) {
            case "apps": buildApps(); break;
            case "search": buildSearch(); break;
            case "settings": buildSettings(); break;
            case "background": buildBackgrounds(); break;
            default: buildHome(); break;
        }
        pageHost.animate().cancel();
        if (pageChanged) { // rebuilds of the same page (e.g. after picking a colour) must not replay the entrance
            pageHost.setAlpha(0f); pageHost.setTranslationY(dp(10));
            pageHost.animate().alpha(1f).translationY(0f).setDuration(MOTION_PAGE_MS).setInterpolator(EASE_OUT).start();
        } else { pageHost.setAlpha(1f); pageHost.setTranslationY(0f); }
        if (enterHome) playHomeGreeting();
        pageHost.post(() -> {
            View v = "search".equals(page) && searchField != null ? searchField
                    : "home".equals(page) && !homeFavoriteCards.isEmpty() ? homeFavoriteCards.get(0)
                    : "background".equals(page) && galleryInitialFocus != null ? galleryInitialFocus : firstFocusable(pageHost);
            if (v != null) v.requestFocus();
            // Only show the TV keyboard when the search field is selected with OK.
        });
    }

    private View firstFocusable(View v) {
        if (v.isFocusable() && v.getVisibility() == View.VISIBLE) return v;
        if (v instanceof ViewGroup) for (int i = 0; i < ((ViewGroup)v).getChildCount(); i++) {
            View found = firstFocusable(((ViewGroup)v).getChildAt(i)); if (found != null) return found;
        }
        return null;
    }

    private void buildHome() {
        homeFavoriteCards.clear(); homeFavoriteCells.clear(); homeAllAppCards.clear(); lastFavoriteFocus = 0;
        homeHeroCollapseFraction = 0f;
        homeFavoriteStrip = null;
        homeChromeAutoHide = homeAllApps.size() > HOME_APPS_COLUMNS * 2;
        if (floatingNav != null) { floatingNav.setVisibility(View.VISIBLE); floatingNav.setAlpha(1f); }
        if (homeViewportAnimator != null) { ValueAnimator old = homeViewportAnimator; homeViewportAnimator = null; old.cancel(); }
        homeAllAppsExpanded = false; homeAllAppsBlur = null;
        homeAllAppsGrid = null; homeAllAppsGridHost = null; allAppsPreviewInFlight = null;
        allAppsCascadeProgress = 0f;
        homeAllAppsTargetScroll = 0;
        applyWallpaperMotion(0f);
        homeScroll = new HomeScrollView(this);
        homeScroll.setFillViewport(true); homeScroll.setVerticalScrollBarEnabled(false);
        homeScroll.setClipChildren(false); homeScroll.setClipToPadding(false);
        homeScroll.setOverScrollMode(View.OVER_SCROLL_NEVER); homeScroll.setFocusable(false); homeScroll.setFocusableInTouchMode(false);
        LinearLayout content = new LinearLayout(this); content.setOrientation(LinearLayout.VERTICAL);
        content.setClipChildren(false); content.setClipToPadding(false);
        LinearLayout hero = new LinearLayout(this); hero.setOrientation(LinearLayout.VERTICAL);
        homeHeroView = hero;
        hero.setPivotX(0f); hero.setPivotY(0f);
        hero.setClipChildren(false); hero.setClipToPadding(false);
        hero.setLayerType(View.LAYER_TYPE_HARDWARE, null); // alpha + scale of text-with-shadow without re-rendering every frame
        homeClockView = text("", 42, 0xFFF6F8FF, Typeface.create("sans-serif-light", 0));
        // Tabular numerals keep the clock visually steady as minutes change.
        homeClockView.setFontFeatureSettings("'tnum'");
        homeClockView.setLetterSpacing(-.025f);
        homeClockView.setShadowLayer(dp(6), 0, dp(2), 0x88000000);
        homeGreetingView = new CinematicGreetingView(this);
        homeGreetingView.setText(greetingText());
        homeGreetingView.setTextSize(22);
        homeGreetingView.setTextColor(0xD9F6F8FF);
        homeGreetingView.setTypeface(Typeface.create("sans-serif-light", 0));
        homeGreetingView.setIncludeFontPadding(false);
        TextView title = homeGreetingView;
        title.setShadowLayer(dp(5), 0, dp(2), 0x77000000);
        hero.addView(homeClockView);
        LinearLayout.LayoutParams greetingLp = new LinearLayout.LayoutParams(WRAP, WRAP);
        greetingLp.topMargin = dp(5); hero.addView(title, greetingLp);
        hero.setPadding(dp(44), dp(34), dp(24), 0);
        content.addView(hero, new LinearLayout.LayoutParams(MATCH, WRAP));
        updateHomeClock();

        LinearLayout strip = new LinearLayout(this) {
            @Override public boolean hasOverlappingRendering() { return false; }
        };
        strip.setGravity(Gravity.CENTER_HORIZONTAL);
        homeFavoriteStrip = strip;
        strip.setClipChildren(false); strip.setClipToPadding(false); strip.setPadding(dp(34), dp(8), dp(34), dp(8));
        int homeTileWidth = homeAppTileWidthPixels();
        int[] favoriteTileHeights = new int[favorites.size()];
        int favoriteRowTileHeight = 0;
        for (int i = 0; i < favorites.size(); i++) {
            favoriteTileHeights[i] = appTileHeightPixels(favorites.get(i), homeTileWidth);
            favoriteRowTileHeight = Math.max(favoriteRowTileHeight, favoriteTileHeights[i]);
        }
        for (int i = 0; i < favorites.size(); i++) {
            AppItem item = favorites.get(i);
            int tileHeight = favoriteTileHeights[i];
            GlassCard c = appCard(item, homeTileWidth, tileHeight);
            c.setSpotlightEnabled(true);
            // Start compact even before the first D-pad focus is assigned.
            c.spotlightTarget = -1;
            c.applySpotlight(SPOTLIGHT_DIM_SCALE, SPOTLIGHT_DIM_AMOUNT, 0f);
            c.setId(View.generateViewId());
            homeFavoriteCards.add(c);
            FrameLayout cell = new FrameLayout(this); cell.setClipChildren(false); cell.setClipToPadding(false);
            cell.addView(labeledTile(c, item, tileHeight, favoriteRowTileHeight), new FrameLayout.LayoutParams(homeTileWidth,
                    favoriteRowTileHeight + tileLabelBlock(), Gravity.CENTER));
            LinearLayout.LayoutParams cellLp = new LinearLayout.LayoutParams(0,
                    favoriteRowTileHeight + tileLabelBlock(), 1f); cellLp.leftMargin = dp(6); cellLp.rightMargin = dp(6);
            strip.addView(cell, cellLp);
            homeFavoriteCells.add(cell);
        }
        bindMainRowHorizontalFocus();
        bindNavToScroll(homeScroll);
        LinearLayout.LayoutParams rowLp = new LinearLayout.LayoutParams(MATCH,
                favoriteRowTileHeight + tileLabelBlock() + dp(16)); rowLp.topMargin = dp(206) + dp(23); rowLp.bottomMargin = -dp(23);
        content.addView(strip, rowLp);

        homeAllAppsSection = new FrameLayout(this) {
            @Override public boolean hasOverlappingRendering() { return false; } // alpha without a per-frame offscreen layer
        };
        homeAllAppsSection.setClipChildren(false); homeAllAppsSection.setClipToPadding(false);
        LinearLayout allAppsContent = new LinearLayout(this); allAppsContent.setOrientation(LinearLayout.VERTICAL);
        allAppsContent.setClipChildren(false); allAppsContent.setClipToPadding(false);
        TextView allTitle = text("All Apps", 22, 0xFFF4F7FF, Typeface.create("sans-serif-light", 0));
        allTitle.setId(View.generateViewId());
        homeAllAppsTitle = allTitle;
        allTitle.setPadding(dp(44), dp(10), dp(24), dp(8));
        LinearLayout.LayoutParams titleLp = new LinearLayout.LayoutParams(MATCH, WRAP); titleLp.topMargin = dp(5);
        allAppsContent.addView(allTitle, titleLp);
        // Alpha must propagate to children: an offscreen alpha layer is bounded
        // by this layout and clips tiles lifted/scaled outside it during scrolling.
        LinearLayout grid = new LinearLayout(this) {
            @Override public boolean hasOverlappingRendering() { return false; }
        }; grid.setOrientation(LinearLayout.VERTICAL);
        grid.setPadding(dp(34), 0, dp(34), dp(28)); grid.setClipChildren(false); grid.setClipToPadding(false);
        int countPerRow = HOME_APPS_COLUMNS;
        for (int start = 0; start < homeAllApps.size(); start += countPerRow) {
            // Keep orbit/counterflow artwork outside the row visible even when
            // the cascade fades this row between alpha 0 and 1.
            LinearLayout row = new LinearLayout(this) {
                @Override public boolean hasOverlappingRendering() { return false; }
            }; row.setClipChildren(false); row.setClipToPadding(false);
            int rowTileHeight = 0;
            for (int col = 0; col < countPerRow && start + col < homeAllApps.size(); col++)
                rowTileHeight = Math.max(rowTileHeight, appTileHeightPixels(homeAllApps.get(start + col), homeTileWidth));
            LinearLayout.LayoutParams rp = new LinearLayout.LayoutParams(MATCH, rowTileHeight + tileLabelBlock()); if (start > 0) rp.topMargin = dp(8);
            for (int col = 0; col < countPerRow; col++) {
                int ix = start + col;
                if (ix < homeAllApps.size()) {
                    AppItem item = homeAllApps.get(ix);
                    int tileHeight = appTileHeightPixels(item, homeTileWidth);
                    GlassCard card = appCard(item, homeTileWidth, tileHeight);
                    card.setSpotlightEnabled(true); card.setId(View.generateViewId());
                    card.setFocusable(false); card.setFocusableInTouchMode(false);
                    homeAllAppCards.add(card);
                    FrameLayout cell = new FrameLayout(this); cell.setClipChildren(false); cell.setClipToPadding(false);
                    cell.addView(labeledTile(card, item, tileHeight, rowTileHeight), new FrameLayout.LayoutParams(homeTileWidth,
                            rowTileHeight + tileLabelBlock(), Gravity.CENTER));
                    LinearLayout.LayoutParams cp = new LinearLayout.LayoutParams(0, MATCH, 1f);
                    cp.leftMargin = dp(6); cp.rightMargin = dp(6); row.addView(cell, cp);
                } else {
                    // Preserve the same gutters as real cards, so partial final rows
                    // keep the exact column centers used by every full row.
                    FrameLayout spacer = new FrameLayout(this);
                    LinearLayout.LayoutParams spacerLp = new LinearLayout.LayoutParams(0, MATCH, 1f);
                    spacerLp.leftMargin = dp(6); spacerLp.rightMargin = dp(6);
                    row.addView(spacer, spacerLp);
                }
            }
            grid.addView(row, rp);
        }
        if (!homeFavoriteCards.isEmpty() && !homeAllAppCards.isEmpty()) {
            for (int i = 0; i < homeFavoriteCards.size(); i++) {
                int targetIndex = Math.min(i, homeAllAppCards.size() - 1);
                homeFavoriteCards.get(i).setNextFocusDownId(homeAllAppCards.get(targetIndex).getId());
            }
            for (int i = 0; i < homeAllAppCards.size(); i++) {
                GlassCard card = homeAllAppCards.get(i);
                int rowStart = (i / HOME_APPS_COLUMNS) * HOME_APPS_COLUMNS;
                int rowEnd = Math.min(rowStart + HOME_APPS_COLUMNS - 1, homeAllAppCards.size() - 1);
                card.setNextFocusLeftId(homeAllAppCards.get(Math.max(rowStart, i - 1)).getId());
                int rightIndex = i < rowEnd ? i + 1
                        : rowEnd + 1 < homeAllAppCards.size() ? rowEnd + 1
                        : rowStart > 0 ? rowStart - 1 : rowStart;
                card.setNextFocusRightId(homeAllAppCards.get(rightIndex).getId());
                int favoriteIndex = Math.min(i % HOME_APPS_COLUMNS, homeFavoriteCards.size() - 1);
                int upIndex = i < HOME_APPS_COLUMNS ? -1
                        : Math.min(i - HOME_APPS_COLUMNS, homeAllAppCards.size() - 1);
                card.setNextFocusUpId(upIndex >= 0
                        ? homeAllAppCards.get(upIndex).getId()
                        : homeFavoriteCards.get(favoriteIndex).getId());
            }
        }
        // A separate preview layer keeps the heading sharp and avoids drawing
        // sharp artwork through its own translucent blurred copy.
        homeAllAppsGrid = grid;
        homeAllAppsGridHost = new FrameLayout(this);
        homeAllAppsGridHost.setClipChildren(false); homeAllAppsGridHost.setClipToPadding(false);
        homeAllAppsGridHost.addView(grid, new FrameLayout.LayoutParams(MATCH, WRAP));
        allAppsContent.addView(homeAllAppsGridHost, new LinearLayout.LayoutParams(MATCH, WRAP));
        homeAllAppsSection.addView(allAppsContent, new FrameLayout.LayoutParams(MATCH, WRAP));
        homeAllAppsSection.setAlpha(1f);
        updateAllAppsPreview(0f);
        LinearLayout.LayoutParams allSectionLp = new LinearLayout.LayoutParams(MATCH, WRAP);
        content.addView(homeAllAppsSection, allSectionLp);
        homeScroll.addView(content, new ScrollView.LayoutParams(MATCH, WRAP));
        pageHost.addView(homeScroll, new LinearLayout.LayoutParams(MATCH, MATCH));
        scheduleAllAppsBlur(homeAllAppsSection, 0);
    }

    private int homeAppTileWidthPixels() {
        int screenWidth = getResources().getDisplayMetrics().widthPixels;
        int nonTileSpace = dp(34) * 2 + HOME_APPS_COLUMNS * dp(12);
        return Math.min(dp(172), Math.max(1, (screenWidth - nonTileSpace) / HOME_APPS_COLUMNS));
    }

    private int appTileHeightPixels(AppItem item, int tileWidth) {
        // Match the reference's landscape card ratio at the responsive six-column
        // width. Every Main Row and All Apps card gets this same computed height.
        return Math.max(1, Math.round(tileWidth / HOME_TILE_ASPECT_RATIO));
    }

    private void playHomeGreeting() {
        if (!"home".equals(page) || homeGreetingView == null || homeAllAppsExpanded
                || homeViewportAnimator != null || homeHasPaused) return;
        homeGreetingView.requestFocusReveal();
    }

    /** One-shot greeting-only blur/fade. Fire OS 6 has no RenderEffect: prepare two
     * tiny text bitmaps once per reveal, then composite them with alpha only. */
    private final class CinematicGreetingView extends TextView {
        private final Paint revealPaint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        private Bitmap sharp, soft;
        private int blurOffsetX, blurOffsetY;
        private float revealProgress = 1f;
        private ValueAnimator revealAnimator;
        private boolean revealPending;

        CinematicGreetingView(Context context) { super(context); }

        void requestFocusReveal() {
            if (revealPending || revealAnimator != null) return;
            revealPending = true;
            invalidate();
        }

        void finishFocusReveal() {
            revealPending = false;
            ValueAnimator old = revealAnimator;
            revealAnimator = null;
            if (old != null) old.cancel();
            revealProgress = 1f;
            // Let the renderer release these safely after the last display list.
            sharp = null; soft = null;
            invalidate();
        }

        private void startFocusReveal() {
            revealPending = false;
            int w = getWidth(), h = getHeight();
            if (w <= 0 || h <= 0 || getLayout() == null || w > 2048 || h > 256) return;
            try {
                sharp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
                sharp.setDensity(getResources().getDisplayMetrics().densityDpi);
                // Capture only the TextView content, including its existing font and shadow.
                super.onDraw(new Canvas(sharp));
                Paint blur = new Paint(Paint.ANTI_ALIAS_FLAG);
                blur.setMaskFilter(new android.graphics.BlurMaskFilter(Math.max(1f, dpF(5f)),
                        android.graphics.BlurMaskFilter.Blur.NORMAL));
                int[] offset = new int[2];
                soft = sharp.extractAlpha(blur, offset);
                soft.setDensity(sharp.getDensity());
                blurOffsetX = offset[0]; blurOffsetY = offset[1];
            } catch (RuntimeException | OutOfMemoryError failure) {
                sharp = null; soft = null; return;
            }
            revealProgress = 0f;
            final ValueAnimator a = ValueAnimator.ofFloat(0f, 1f);
            revealAnimator = a;
            a.setDuration(GREETING_FOCUS_MS);
            a.setInterpolator(EASE_OUT);
            a.addUpdateListener(v -> { revealProgress = (Float) v.getAnimatedValue(); invalidate(); });
            a.addListener(new AnimatorListenerAdapter() {
                @Override public void onAnimationEnd(Animator animation) {
                    if (revealAnimator == a) finishFocusReveal();
                }
            });
            a.start();
        }

        @Override protected void onDraw(Canvas canvas) {
            if (revealPending) startFocusReveal();
            if (sharp == null || soft == null || revealAnimator == null) {
                super.onDraw(canvas); return;
            }
            float t = revealProgress;
            int save = canvas.save();
            canvas.translate(0f, dpF(3f) * (1f - t));
            // Soft mask fades away as the original sharp text fades in.
            revealPaint.setColor(getCurrentTextColor());
            revealPaint.setAlpha(Math.round(255f * (1f - t) * Math.min(1f, t * 3f)));
            canvas.drawBitmap(soft, blurOffsetX, blurOffsetY, revealPaint);
            revealPaint.setColor(Color.WHITE);
            revealPaint.setAlpha(Math.round(255f * t * t));
            canvas.drawBitmap(sharp, 0f, 0f, revealPaint);
            canvas.restoreToCount(save);
        }

        @Override protected void onDetachedFromWindow() {
            finishFocusReveal();
            super.onDetachedFromWindow();
        }
    }

    private void updateHomeClock() {
        if (homeClockView == null || !"home".equals(page)) return;
        Calendar now = Calendar.getInstance();
        homeClockView.setText(DateFormat.getTimeFormat(this).format(now.getTime()));
        long delay = 60000L - (now.getTimeInMillis() % 60000L);
        mainHandler.removeCallbacks(homeClockTick);
        mainHandler.postDelayed(homeClockTick, Math.max(1000L, delay));
    }

    private boolean viewportMotionBusy() {
        return homeViewportAnimator != null || (homeScroll != null && homeScroll.isGliding());
    }

    private void animateHomeViewport(boolean expand) {
        if (homeScroll == null || homeAllAppCards.isEmpty() || homeAllAppsSection == null) return;
        if (homeViewportAnimator != null) {
            ValueAnimator old = homeViewportAnimator;
            homeViewportAnimator = null;
            homeScroll.setSuppressFocusAutoScroll(false);
            old.cancel();
        }
        homeAllAppsTargetScroll = Math.max(0, homeAllAppsSection.getTop() - dp(4));
        final int start = homeScroll.getScrollY();
        final int end = expand ? homeAllAppsTargetScroll : 0;
        homeAllAppsTransitionTargetExpanded = expand;
        if (expand && homeGreetingView != null) homeGreetingView.finishFocusReveal();
        homeScroll.setSuppressFocusAutoScroll(true);
        if (homeChromeAutoHide && !expand && floatingNav != null) {
            floatingNav.setVisibility(View.VISIBLE);
        }
        if (expand) {
            for (GlassCard card : homeAllAppCards) { card.setFocusable(true); card.setFocusableInTouchMode(true); }
            if (!homeAllAppCards.isEmpty()) {
                homeAllAppCards.get(Math.min(lastFavoriteFocus, homeAllAppCards.size() - 1)).requestFocus();
            }
        } else if (!homeFavoriteCards.isEmpty()) {
            homeFavoriteCards.get(Math.max(0, Math.min(lastFavoriteFocus, homeFavoriteCards.size() - 1))).requestFocus();
        }
        // One viewport timer for the cinematic scale, fade and scroll. Other motion stays unchanged.
        ValueAnimator animator = ValueAnimator.ofFloat(0f, 1f);
        homeViewportAnimator = animator;
        final float startFraction = homeAllAppsTargetScroll <= 0 ? 0f
                : Math.max(0f, Math.min(1f, start / (float) homeAllAppsTargetScroll));
        final float endFraction = expand ? 1f : 0f;
        final float cascadeStart = allAppsCascadeProgress;
        float travelShare = Math.abs(endFraction - startFraction);
        final long duration = Math.round(MOTION_VIEWPORT_MS * Math.max(.75f, Math.min(1f, travelShare)));
        animator.setDuration(duration);
        animator.setInterpolator(new LinearInterpolator());
        final View fadeHero = homeHeroView;
        final View fadeGreeting = homeGreetingView;
        final float heroStartScale = fadeHero == null ? 1f : fadeHero.getScaleX();
        final float heroStartAlpha = fadeHero == null ? 1f : fadeHero.getAlpha();
        final float greetingStartAlpha = fadeGreeting == null ? 1f : fadeGreeting.getAlpha();
        final float heroEndScale = 1f - (1f - HOME_HERO_COMPACT_SCALE) * endFraction;
        final float heroEndAlpha = homeHeroAlpha(endFraction);
        final float greetingEndAlpha = homeGreetingAlpha(endFraction);
        animateHomeChrome(expand, endFraction, duration);
        animateWallpaperMotion(expand, duration);
        final View glowAnchor = getCurrentFocus();
        final boolean glowFollows = ambientGlow != null && (homeFavoriteCards.contains(glowAnchor) || homeAllAppCards.contains(glowAnchor));
        animator.addUpdateListener(a -> {
            float raw = (Float) a.getAnimatedValue();
            float eased = EASE_MOVE.getInterpolation(raw);
            float fraction = startFraction + (endFraction - startFraction) * eased;
            if (fadeHero != null) {
                float scale = heroStartScale + (heroEndScale - heroStartScale) * eased;
                fadeHero.setScaleX(scale); fadeHero.setScaleY(scale);
                fadeHero.setAlpha(heroStartAlpha + (heroEndAlpha - heroStartAlpha) * eased);
            }
            if (fadeGreeting != null) {
                fadeGreeting.setAlpha(greetingStartAlpha + (greetingEndAlpha - greetingStartAlpha) * eased);
            }
            int y = Math.round(homeAllAppsTargetScroll * fraction);
            homeScroll.scrollTo(0, y);
            homeHeroCollapseFraction = fraction;
            updateHomeHeroForScroll(homeScroll.getScrollY());
            if (homeFavoriteStrip != null) homeFavoriteStrip.setAlpha(homeChromeAutoHide ? 1f - fraction : 1f);
            updateAllAppsPreview(fraction);
            applyAllAppsCascade(cascadeStart + (endFraction - cascadeStart) * raw);
            if (glowFollows) ambientGlow.follow(glowAnchor);
        });
        animator.addListener(new AnimatorListenerAdapter() {
            @Override public void onAnimationEnd(Animator animation) {
                if (homeViewportAnimator != animator) return;
                homeViewportAnimator = null;
                homeScroll.finishFocusTransition();
                if (glowFollows) ambientGlow.settle(glowAnchor);
                homeAllAppsExpanded = expand;
                homeHeroCollapseFraction = expand ? 1f : 0f;
                updateAllAppsPreview(homeHeroCollapseFraction);
                applyAllAppsCascade(endFraction);
                if (!expand && homeAllAppsBlur == null) scheduleAllAppsBlur(homeAllAppsSection, 0);
                updateHomeHeroForScroll(homeScroll.getScrollY());
                if (homeFavoriteStrip != null) homeFavoriteStrip.setAlpha(homeChromeAutoHide && expand ? 0f : 1f);
                if (floatingNav != null) {
                    floatingNav.setAlpha(1f);
                    floatingNav.setVisibility(View.VISIBLE);
                }
                if (!expand) {
                    for (GlassCard card : homeAllAppCards) { card.setFocusable(false); card.setFocusableInTouchMode(false); }
                    playHomeGreeting();
                }
            }
        });
        animator.start();
    }

    private void revealAllApps() { animateHomeViewport(true); }
    private void returnToFavorites() { animateHomeViewport(false); }

    private void animateHomeChrome(boolean expand, float targetFraction, long duration) {
        float chromeAlpha = 1f; // individual top icons own their spotlight opacity
        if (floatingNav != null) {
            float navScale = 1f - (1f - navCompactSize / (float) navExpandedSize) * targetFraction;
            setFloatingNavPivot();
            floatingNav.animate().cancel();
            floatingNav.animate().scaleX(navScale).scaleY(navScale).alpha(chromeAlpha)
                    .setDuration(duration).setInterpolator(EASE_MOVE).start();
        }
    }

    private void animateWallpaperMotion(boolean expand, long duration) {
        // Cinematic Zoom + Dim: only native scale and opacity, no live blur.
        if (wallpaperView != null) {
            float scale = expand ? ALL_APPS_WALLPAPER_ZOOM : 1f;
            wallpaperView.animate().cancel();
            wallpaperView.animate().scaleX(scale).scaleY(scale)
                    .setDuration(duration).setInterpolator(EASE_MOVE).start();
        }
        if (wallpaperTransitionShade != null) {
            wallpaperTransitionShade.animate().cancel();
            wallpaperTransitionShade.animate().alpha(expand ? ALL_APPS_WALLPAPER_SHADE : 0f)
                    .setDuration(duration).setInterpolator(EASE_MOVE).start();
        }
    }

    private int indexOfCard(List<GlassCard> cards, View focused) {
        View candidate = focused;
        while (candidate != null) {
            int index = cards.indexOf(candidate);
            if (index >= 0) return index;
            android.view.ViewParent parent = candidate.getParent();
            candidate = parent instanceof View ? (View) parent : null;
        }
        return -1;
    }

    private void rememberFavoriteColumnFromAllApps() {
        if (homeFavoriteCards.isEmpty()) return;
        int index = indexOfCard(homeAllAppCards, getCurrentFocus());
        if (index >= 0) lastFavoriteFocus = Math.min(index % HOME_APPS_COLUMNS, homeFavoriteCards.size() - 1);
    }

    /** A single cached, bounded bitmap; only opacity changes during navigation. */
    private void scheduleAllAppsBlur(final FrameLayout section, final int attempt) {
        if (section == null || homeAllAppsGrid == null || homeAllAppsBlur != null) return;
        final LinearLayout grid = homeAllAppsGrid;
        section.postDelayed(() -> {
            if (!"home".equals(page) || section != homeAllAppsSection || grid != homeAllAppsGrid
                    || homeAllAppsBlur != null || allAppsPreviewInFlight == grid) return;
            if (homeAllAppsExpanded || homeAllAppsTransitionTargetExpanded && homeViewportAnimator != null) return;
            if (!grid.isAttachedToWindow() || grid.getWidth() <= 0 || grid.getHeight() <= 0
                    || homeViewportAnimator != null) {
                if (attempt < 12) scheduleAllAppsBlur(section, attempt + 1);
                return;
            }
            createAllAppsBlurPreview(grid, homeAllAppsGridHost);
        }, attempt == 0 ? 100 : 120);
    }

    /** Three separable box passes approximate Gaussian blur in O(width * height). */
    private void boxBlur(Bitmap bmp, int r) {
        int w = bmp.getWidth(), h = bmp.getHeight();
        int[] px = new int[w * h], tmp = new int[w * h];
        bmp.getPixels(px, 0, w, 0, 0, w, h);
        for (int pass = 0; pass < 3; pass++) {
            blurPass(px, tmp, w, h, r, false);
            blurPass(tmp, px, w, h, r, true);
        }
        bmp.setPixels(px, 0, w, 0, 0, w, h);
    }

    private static void blurPass(int[] src, int[] dst, int w, int h, int r, boolean vertical) {
        int lines = vertical ? w : h, length = vertical ? h : w;
        int stride = vertical ? w : 1, n = 2 * r + 1;
        for (int line = 0; line < lines; line++) {
            int base = vertical ? line : line * w;
            int a = 0, red = 0, green = 0, blue = 0;
            for (int k = -r; k <= r; k++) {
                int c = src[base + Math.min(length - 1, Math.max(0, k)) * stride];
                a += c >>> 24; red += (c >>> 16) & 255; green += (c >>> 8) & 255; blue += c & 255;
            }
            for (int i = 0; i < length; i++) {
                dst[base + i * stride] = ((a / n) << 24) | ((red / n) << 16) | ((green / n) << 8) | (blue / n);
                int leave = src[base + Math.max(0, i - r) * stride];
                int enter = src[base + Math.min(length - 1, i + r + 1) * stride];
                a += (enter >>> 24) - (leave >>> 24);
                red += ((enter >>> 16) & 255) - ((leave >>> 16) & 255);
                green += ((enter >>> 8) & 255) - ((leave >>> 8) & 255);
                blue += (enter & 255) - (leave & 255);
            }
        }
    }

    /** A muted, feathered preview of the first two rows, not a blurred full-height grid.
     * Keeping a fixed sampling density avoids the previous smearing when many apps are installed. */
    private void createAllAppsBlurPreview(final LinearLayout grid, final FrameLayout host) {
        if (host == null || homeAllAppCards.isEmpty() || grid.getChildCount() == 0) return;
        final int previewHeight = Math.min(grid.getHeight(),
                grid.getChildAt(Math.min(1, grid.getChildCount() - 1)).getBottom() + dp(12));
        if (previewHeight <= 0 || grid.getWidth() <= 0) return;
        final Bitmap low;
        final int blurRadius, featherTop, featherBottom, featherSide;
        try {
            float sampleScale = Math.min(.5f, Math.min(640f / grid.getWidth(), 256f / previewHeight));
            int width = Math.max(1, Math.round(grid.getWidth() * sampleScale));
            int height = Math.max(1, Math.round(previewHeight * sampleScale));
            low = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888);
            Canvas canvas = new Canvas(low);
            canvas.scale(width / (float) grid.getWidth(), height / (float) previewHeight);
            // Draw only the bounded preview region once; never blur while scrolling.
            canvas.clipRect(0, 0, grid.getWidth(), previewHeight);
            try { grid.draw(canvas); }
            catch (RuntimeException | OutOfMemoryError e) { low.recycle(); return; }
            blurRadius = Math.max(1, Math.round(dp(4.5f) * sampleScale));
            featherTop = Math.max(2, Math.round(dp(26) * sampleScale));
            featherBottom = Math.max(2, Math.round(dp(24) * sampleScale));
            featherSide = Math.max(2, Math.round(dp(14) * sampleScale));
        } catch (RuntimeException | OutOfMemoryError e) { return; }
        allAppsPreviewInFlight = grid;
        WALLPAPER_BLUR_EXECUTOR.execute(() -> {
            boolean success = false;
            try {
                softenAllAppsPreview(low, blurRadius, featherTop, featherBottom, featherSide);
                success = true;
            } catch (RuntimeException | OutOfMemoryError ignored) { }
            final boolean ready = success;
            mainHandler.post(() -> {
                if (allAppsPreviewInFlight == grid) allAppsPreviewInFlight = null;
                if (!ready || isFinishing() || isDestroyed() || !"home".equals(page)
                        || grid != homeAllAppsGrid || host != homeAllAppsGridHost || !host.isAttachedToWindow()) {
                    low.recycle(); return;
                }
                ImageView overlay = new ImageView(this);
                overlay.setScaleType(ImageView.ScaleType.FIT_XY);
                overlay.setImageBitmap(low);
                if (overlay.getDrawable() instanceof BitmapDrawable)
                    ((BitmapDrawable) overlay.getDrawable()).setFilterBitmap(true);
                overlay.setAlpha(0f);
                overlay.setFocusable(false); overlay.setClickable(false);
                overlay.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
                host.addView(overlay, new FrameLayout.LayoutParams(MATCH, previewHeight, Gravity.TOP));
                homeAllAppsBlur = overlay;
                updateAllAppsPreview(homeHeroCollapseFraction);
            });
        });
    }

    private static float previewSmoothstep(float value) {
        float t = Math.max(0f, Math.min(1f, value));
        return t * t * (3f - 2f * t);
    }

    /** Blur premultiplied colors, then bake in a soft opacity mask and muted tone.
     * All of this is done once on the worker, so navigation only animates opacity. */
    private static void softenAllAppsPreview(Bitmap bmp, int radius, int top, int bottom, int side) {
        int w = bmp.getWidth(), h = bmp.getHeight();
        int[] pixels = new int[w * h], scratch = new int[w * h];
        bmp.getPixels(pixels, 0, w, 0, 0, w, h);
        for (int i = 0; i < pixels.length; i++) {
            int c = pixels[i], a = c >>> 24;
            pixels[i] = (a << 24) | (((((c >>> 16) & 255) * a + 127) / 255) << 16)
                    | (((((c >>> 8) & 255) * a + 127) / 255) << 8) | (((c & 255) * a + 127) / 255);
        }
        for (int pass = 0; pass < 3; pass++) {
            blurPass(pixels, scratch, w, h, radius, false);
            blurPass(scratch, pixels, w, h, radius, true);
        }
        float[] edge = new float[w];
        for (int x = 0; x < w; x++) edge[x] = previewSmoothstep(Math.min(x, w - 1 - x) / (float) side);
        for (int y = 0; y < h; y++) {
            float feather = previewSmoothstep(y / (float) top)
                    * previewSmoothstep((h - 1 - y) / (float) bottom);
            for (int x = 0; x < w; x++) {
                int i = y * w + x, c = pixels[i], a = c >>> 24;
                if (a == 0) { pixels[i] = 0; continue; }
                float r = Math.min(255f, ((c >>> 16) & 255) * 255f / a);
                float g = Math.min(255f, ((c >>> 8) & 255) * 255f / a);
                float b = Math.min(255f, (c & 255) * 255f / a);
                float luma = .2126f * r + .7152f * g + .0722f * b;
                // Preserve the app colors but tame white glare and saturated streaks.
                int red = Math.round((luma + (r - luma) * .72f) * .76f);
                int green = Math.round((luma + (g - luma) * .72f) * .76f);
                int blue = Math.round((luma + (b - luma) * .72f) * .76f);
                int alpha = Math.round(a * feather * edge[x]);
                pixels[i] = Color.argb(alpha, red, green, blue);
            }
        }
        bmp.setPixels(pixels, 0, w, 0, 0, w, h);
    }

    /** First visible rows rise and fade in succession on the existing viewport timer.
     * Reverse the same timeline on UP; no delayed callbacks or extra animators. */
    private void applyAllAppsCascade(float progress) {
        allAppsCascadeProgress = Math.max(0f, Math.min(1f, progress));
        if (homeAllAppsGrid == null) return;
        int count = Math.min(ALL_APPS_CASCADE_ROWS, homeAllAppsGrid.getChildCount());
        float elapsed = allAppsCascadeProgress * MOTION_VIEWPORT_MS;
        float rowDuration = MOTION_VIEWPORT_MS - Math.max(0, count - 1) * ALL_APPS_CASCADE_DELAY_MS;
        for (int i = 0; i < count; i++) {
            View row = homeAllAppsGrid.getChildAt(i);
            // Restore neutral properties at rest: the hidden grid is also the
            // source for the cached collapsed-home blur snapshot.
            if (allAppsCascadeProgress <= 0f || allAppsCascadeProgress >= 1f) {
                row.setAlpha(1f);
                row.setTranslationY(0f);
                continue;
            }
            float local = Math.max(0f, Math.min(1f,
                    (elapsed - i * ALL_APPS_CASCADE_DELAY_MS) / rowDuration));
            float reveal = EASE_OUT.getInterpolation(local);
            row.setAlpha(reveal);
            row.setTranslationY(dpF(24f) * (1f - reveal));
        }
    }

    private void updateAllAppsPreview(float fraction) {
        float f = Math.max(0f, Math.min(1f, fraction));
        if (homeAllAppsTitle != null) homeAllAppsTitle.setAlpha(.78f + .22f * f);
        if (homeAllAppsGrid == null) return;
        // Reveal the real artwork early in the scroll, with no sharp flash while
        // the cached preview is being prepared. Expanded mode has no blur overlay.
        float reveal = previewSmoothstep(f / .85f);
        homeAllAppsGrid.setAlpha(reveal);
        if (homeAllAppsBlur == null) return;
        homeAllAppsBlur.setAlpha(.60f * (1f - reveal));
        int visibility = reveal >= 1f ? View.INVISIBLE : View.VISIBLE;
        if (homeAllAppsBlur.getVisibility() != visibility) homeAllAppsBlur.setVisibility(visibility);
    }

    private void buildApps() {
        LinearLayout column = pageColumn(); column.addView(pageTitle("Apps", "Your streaming apps, together."));
        LinearLayout grid = new LinearLayout(this); grid.setOrientation(LinearLayout.VERTICAL);
        grid.setClipChildren(false); grid.setClipToPadding(false);
        ArrayList<GlassCard> appGridCards = new ArrayList<>();
        for (int start = 0; start < apps.size(); start += 4) {
            LinearLayout row = new LinearLayout(this); row.setClipChildren(false); row.setClipToPadding(false);
            LinearLayout.LayoutParams rowLp = new LinearLayout.LayoutParams(MATCH, dp(104) + tileLabelBlock()); if (start > 0) rowLp.topMargin = dp(8);
            for (int col = 0; col < 4; col++) {
                int index = start + col;
                if (index < apps.size()) {
                    GlassCard card = appCard(apps.get(index), 0, dp(104));
                    card.setAppTile(false); // neon app outline is reserved for Home favourites and All Apps
                    card.setId(View.generateViewId()); appGridCards.add(card);
                    LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, MATCH, 1);
                    lp.leftMargin = dp(7); lp.rightMargin = dp(7); row.addView(labeledTile(card, apps.get(index), dp(104)), lp);
                } else {
                    View spacer = new View(this);
                    LinearLayout.LayoutParams spacerLp = new LinearLayout.LayoutParams(0, MATCH, 1);
                    spacerLp.leftMargin = dp(7); spacerLp.rightMargin = dp(7); row.addView(spacer, spacerLp);
                }
            }
            grid.addView(row, rowLp);
        }
        for (int i = 0; i < appGridCards.size(); i++) {
            GlassCard card = appGridCards.get(i);
            int rowStart = (i / 4) * 4;
            int rowEnd = Math.min(rowStart + 3, appGridCards.size() - 1);
            card.setNextFocusLeftId(appGridCards.get(Math.max(rowStart, i - 1)).getId());
            card.setNextFocusRightId(appGridCards.get(Math.min(rowEnd, i + 1)).getId());
        }
        ScrollView scroll = new ScrollView(this); scroll.setVerticalScrollBarEnabled(false);
        scroll.setClipChildren(false); scroll.setClipToPadding(false); scroll.setPadding(0, dp(10), 0, 0);
        bindNavToScroll(scroll);
        scroll.addView(grid, new ScrollView.LayoutParams(MATCH, WRAP));
        LinearLayout.LayoutParams scrollLp = new LinearLayout.LayoutParams(MATCH, 0, 1); scrollLp.topMargin = dp(10);
        column.addView(scroll, scrollLp); pageHost.addView(column, new LinearLayout.LayoutParams(MATCH, MATCH));
    }

    // Liquid Home discovery preview v1. India streaming catalogue.
    private static final String[][] DISC_OPTIONS = {
        {"7 days", "30 days"},
        {"All types", "Movies", "Series"},
        {"All platforms", "Netflix", "Prime Video", "ZEE5", "Apple TV", "JioHotstar", "Sony LIV"},
        {"All languages", "English", "Hindi", "Marathi", "Tamil", "Telugu"}
    };
    private static final String[] DISC_LABELS = {"Period", "Content", "Platform", "Language"};
    private final int[] discChoice = {0,0,0,0};
    private final TextView[] discFilters = new TextView[4];
    private boolean discLive;
    private boolean titleSearchActive;
    private android.widget.PopupWindow discoveryFilterPopup;
    // Poster shelf uses the focused title as its heading.
    private static final String[] LANGS={"","en","hi","mr","ta","te"};
    private static final class DiscTitle {
        String name,key,story,poster,back,language,year,originalName,originalLanguage;
        final String[] logos=new String[7];
        int type,mask,id,apiRank;
        boolean recentRelease,availabilityChecked=true;
        DiscTitle(org.json.JSONObject o,int t,int m,boolean recent){
            type=t;mask=m;recentRelease=recent;
            id=o.optInt("id");key="lh_hidden_"+t+"_"+id;
            name=o.optString(t==1?"title":"name","");
            originalName=o.optString(t==1?"original_title":"original_name",name);
            originalLanguage=o.optString("original_language","");
            story=o.optString("overview","");
            poster=o.optString("poster_path","");back=o.optString("backdrop_path","");
            String date=o.optString(t==1?"release_date":"first_air_date","");
            year=date.length()>=4?date.substring(0,4):"";
            language=new Locale(o.optString("original_language","")).getDisplayLanguage(Locale.ENGLISH);
        }
        String platforms(){
            String s="";
            for(int i=1;i<=6;i++)if((mask&(1<<i))!=0)s+=(s.isEmpty()?"":" / ")+DISC_OPTIONS[2][i];
            return s;
        }
        String availability(){
            if(mask!=0)return platforms();
            return availabilityChecked?"No supported service listed in India":"Availability not confirmed";
        }
        String info(){return availability()+"  \u00b7  "+year+"  \u00b7  "+(type==1?"Movie":"Series")+"  \u00b7  "+language;}
    }
    private static int service(String name){
        String s=name.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]","");
        if(s.startsWith("netflix"))return 1;
        if(s.contains("primevideo"))return 2;
        if(s.equals("zee5"))return 3;
        if(s.startsWith("appletv"))return 4;
        if(s.contains("hotstar"))return 5;
        if(s.equals("sonyliv"))return 6;
        return 0;
    }
    private static org.json.JSONObject apiShelf(String token,String path)throws Exception{
        java.net.HttpURLConnection c=(java.net.HttpURLConnection)new java.net.URL("https://api.themoviedb.org/3/"+path).openConnection();
        c.setInstanceFollowRedirects(false);c.setConnectTimeout(6000);c.setReadTimeout(9000);
        c.setRequestProperty("Authorization","Bearer "+token);
        try{
            int status=c.getResponseCode();
            if(status!=200)throw new java.io.IOException("TMDB HTTP "+status);
            try(java.io.BufferedReader r=new java.io.BufferedReader(new java.io.InputStreamReader(c.getInputStream(),"UTF-8"))){
                StringBuilder b=new StringBuilder();String l;
                while((l=r.readLine())!=null)b.append(l);
                return new org.json.JSONObject(b.toString());
            }
        }finally{c.disconnect();}
    }
    private volatile int shelfRequest;
    private static final ExecutorService FEEDS=java.util.concurrent.Executors.newFixedThreadPool(3);
    private List<DiscTitle> cachedTitles;
    private String cachedFilter="";
    private long cachedAt;
    // A title match is independent of its current regional streaming availability.
    private static final ExecutorService TITLE_PROVIDERS=java.util.concurrent.Executors.newFixedThreadPool(4);
    private static final class TitleAvailability {
        int mask;
        final String[] logos=new String[7];
    }
    private static String titleQueryKey(String value){
        return value.toLowerCase(Locale.ROOT).replaceAll("[^\\p{L}\\p{N}]+"," ").trim();
    }
    private static int titleRelevance(DiscTitle d,String query){
        String name=titleQueryKey(d.name),original=titleQueryKey(d.originalName);
        if(name.equals(query)||name.equals("the "+query)||original.equals(query)||original.equals("the "+query))return 0;
        if(name.startsWith(query+" ")||name.startsWith("the "+query+" ")||original.startsWith(query+" "))return 1;
        return 2;
    }
    private TitleAvailability findTitleProviders(String token,DiscTitle d,int request)throws Exception{
        if(request!=shelfRequest||Thread.currentThread().isInterrupted())return null;
        String kind=d.type==1?"movie":"tv";
        org.json.JSONObject response=apiShelf(token,kind+"/"+d.id+"/watch/providers");
        org.json.JSONObject results=response.optJSONObject("results");
        if(results==null)throw new java.io.IOException("Invalid provider response");
        TitleAvailability info=new TitleAvailability();
        org.json.JSONObject india=results.optJSONObject("IN");
        if(india!=null){
            for(String mode:new String[]{"flatrate","free","ads"}){
                org.json.JSONArray available=india.optJSONArray(mode);
                if(available==null)continue;
                for(int j=0;j<available.length();j++){
                    org.json.JSONObject provider=available.getJSONObject(j);
                    int p=service(provider.optString("provider_name"));
                    if(p>0){
                        info.mask|=1<<p;
                        info.logos[p]=provider.optString("logo_path","");
                    }
                }
            }
        }
        return info;
    }
    private List<DiscTitle> fetchTitleSearch(String token,String q,int request)throws Exception{
        List<DiscTitle> titles=new ArrayList<>();
        java.util.HashSet<String> seen=new java.util.HashSet<>();
        String encoded=java.net.URLEncoder.encode(q,"UTF-8");
        Exception searchError=null;
        int successful=0;
        // Query both catalogues, including original-language titles and older releases.
        for(int t=1;t<=2;t++){
            if(request!=shelfRequest)return new ArrayList<>();
            String kind=t==1?"movie":"tv";
            try{
                org.json.JSONArray results=apiShelf(token,"search/"+kind+"?include_adult=false&query="+encoded).getJSONArray("results");
                successful++;
                for(int i=0;i<results.length();i++){
                    DiscTitle d=new DiscTitle(results.getJSONObject(i),t,0,false);
                    if(d.id<=0||d.name.trim().isEmpty()||!seen.add(d.key))continue;
                    d.availabilityChecked=false;d.apiRank=i;
                    titles.add(d);
                }
            }catch(Exception error){searchError=error;}
        }
        if(successful==0){
            if(searchError!=null)throw searchError;
            throw new java.io.IOException("Title search failed");
        }
        if(request!=shelfRequest)return new ArrayList<>();
        final String needle=titleQueryKey(q);
        Collections.sort(titles,(a,b)->{
            int cmp=Integer.compare(titleRelevance(a,needle),titleRelevance(b,needle));
            if(cmp!=0)return cmp;
            return Integer.compare(a.apiRank,b.apiRank);
        });
        // Availability lookup is bounded and best effort. Every matching title is retained,
        // including titles with no provider record.
        List<DiscTitle> checked=new ArrayList<>(titles.subList(0,Math.min(24,titles.size())));
        List<java.util.concurrent.Callable<TitleAvailability>> tasks=new ArrayList<>();
        for(DiscTitle d:checked)tasks.add(()->findTitleProviders(token,d,request));
        if(!tasks.isEmpty()){
            List<java.util.concurrent.Future<TitleAvailability>> results=TITLE_PROVIDERS.invokeAll(tasks,8,java.util.concurrent.TimeUnit.SECONDS);
            for(int i=0;i<results.size();i++){
                if(request!=shelfRequest)return new ArrayList<>();
                try{
                    TitleAvailability info=results.get(i).get();
                    if(info!=null){
                        DiscTitle d=checked.get(i);d.mask=info.mask;d.availabilityChecked=true;
                        System.arraycopy(info.logos,0,d.logos,0,7);
                    }
                }catch(java.util.concurrent.ExecutionException|java.util.concurrent.CancellationException ignored){
                    // Keep the title. An unsuccessful provider lookup is not a failed search.
                }
            }
        }
        Collections.sort(titles,(a,b)->{
            int cmp=Integer.compare(titleRelevance(a,needle),titleRelevance(b,needle));
            if(cmp!=0)return cmp;
            cmp=Boolean.compare(b.mask!=0,a.mask!=0);
            return cmp!=0?cmp:Integer.compare(a.apiRank,b.apiRank);
        });
        return titles;
    }
    private static final ExecutorService BROWSE_POOL=Executors.newFixedThreadPool(4);
    private final LruCache<String,List<DiscTitle>> browsed=new LruCache<>(6);
    private final LruCache<String,Long> browseTime=new LruCache<>(6);
    private final HashSet<String> warming=new HashSet<>();
    private void loadBrowse(String key,String token,int[] filters){
        if(!warming.add(key))return;
        FEEDS.execute(()->{
            List<DiscTitle> data=null;
            try{data=fetchShelf(token,"",filters,-1);}catch(Exception ignored){}
            final List<DiscTitle> ready=data;
            mainHandler.post(()->{
                warming.remove(key);
                if(isFinishing()||isDestroyed())return;
                if(ready!=null){browsed.put(key,ready);browseTime.put(key,nowSlide());}
                if(!"search".equals(page)||discLive||searchField==null||searchField.length()!=0||
                    !Arrays.equals(filters,discChoice)||searchResultsHost==null||!key.equals(waitingBrowse))return;
                waitingBrowse=null;
                LinearLayout host=searchResultsHost;host.removeAllViews();
                if(ready!=null)displayShelf(host,"",ready);
                else{
                    addAction(host,"Retry","Unable to load recommendations",">",()->renderSearch(host,""));
                    addAction(host,"Change TMDB token","API Read Access Token",">",this::promptForTmdbToken);
                }
            });
        });
    }
    private String waitingBrowse;
    private void warmBrowse(){
        if(isFinishing()||isDestroyed()||homeHasPaused||!"home".equals(page))return;
        int[] f=new int[4];
        for(int i=0;i<4;i++)f[i]=Math.max(0,Math.min(DISC_OPTIONS[i].length-1,prefs.getInt("discovery_filter_"+i,0)));
        String key="browse:"+Arrays.toString(f);
        String token=TmdbKeyStore.load(this);
        if(token!=null&&!token.isEmpty()&&browsed.get(key)==null)loadBrowse(key,token,f);
    }
    private List<DiscTitle> fetchShelf(String token,String q,int[] f,int request)throws Exception{
        if(!q.isEmpty())return fetchTitleSearch(token,q,request);
        java.util.LinkedHashMap<String,DiscTitle> map=new java.util.LinkedHashMap<>();
        java.util.Calendar cal=java.util.Calendar.getInstance(java.util.TimeZone.getTimeZone("Asia/Kolkata"));
        java.text.SimpleDateFormat fmt=new java.text.SimpleDateFormat("yyyy-MM-dd",Locale.US);
        fmt.setTimeZone(cal.getTimeZone());
        String end=fmt.format(cal.getTime());
        cal.add(java.util.Calendar.DATE,-(f[0]==0?6:29));
        String start=fmt.format(cal.getTime());
        List<java.util.concurrent.Callable<List<DiscTitle>>> jobs=new ArrayList<>();
        for(int t=1;t<=2;t++){
            if(f[1]!=0&&f[1]!=t)continue;
            String kind=t==1?"movie":"tv";
            org.json.JSONArray providers=apiShelf(token,"watch/providers/"+kind+"?watch_region=IN").getJSONArray("results");
            String[] ids={"","","","","","",""};String[] logos=new String[7];
            for(int j=0;j<providers.length();j++){
                org.json.JSONObject x=providers.getJSONObject(j);
                int p=service(x.optString("provider_name"));
                if(p>0){
                    ids[p]+=(ids[p].isEmpty()?"":"%7C")+x.getInt("provider_id");
                    if(logos[p]==null||!logos[p].startsWith("/"))logos[p]=x.optString("logo_path","");
                }
            }
            for(int p=1;p<=6;p++){
                if(ids[p].isEmpty()||(f[2]!=0&&f[2]!=p))continue;
                String base="discover/"+kind+"?watch_region=IN&with_watch_providers="+ids[p]+"&with_watch_monetization_types=flatrate%7Cfree%7Cads&sort_by=popularity.desc&include_adult=false";
                if(f[3]!=0)base+="&with_original_language="+LANGS[f[3]];
                String date=t==1?"primary_release_date":"first_air_date";
                for(int pass=0;pass<2;pass++){

                    String path=base+"&"+date+".lte="+end+(pass==0?"&"+date+".gte="+start:"");
                    final int kindId=t,provider=p;final boolean fresh=pass==0;
                    jobs.add(()->{
                        List<DiscTitle> batch=new ArrayList<>();
                        org.json.JSONArray hits=apiShelf(token,path).getJSONArray("results");
                        for(int i=0;i<Math.min(hits.length(),f[2]==0?3:8);i++){
                            DiscTitle d=new DiscTitle(hits.getJSONObject(i),kindId,1<<provider,fresh);
                            d.logos[provider]=logos[provider];batch.add(d);
                        }
                        return batch;
                    });
                }
            }
        }
        int ok=0;
        for(java.util.concurrent.Future<List<DiscTitle>> result:BROWSE_POOL.invokeAll(jobs,22,java.util.concurrent.TimeUnit.SECONDS)){
            try{
                List<DiscTitle> batch=result.get();ok++;
                for(DiscTitle d:batch){
                    DiscTitle old=map.get(d.key);
                    if(old==null)map.put(d.key,d);
                    else{
                        old.mask|=d.mask;old.recentRelease|=d.recentRelease;
                        for(int p=1;p<=6;p++)if(d.logos[p]!=null)old.logos[p]=d.logos[p];
                    }
                }
            }catch(java.util.concurrent.ExecutionException|java.util.concurrent.CancellationException ignored){}
        }
        if(ok==0&&!jobs.isEmpty())throw new java.io.IOException();
        List<DiscTitle> out=new ArrayList<>(map.values());
        Collections.sort(out,(a,b)->Boolean.compare(b.recentRelease,a.recentRelease));
        return out;
    }
    private void renderDiscovery(LinearLayout host,String q){
        posterRows.clear();shelfName=null;shelfInfo=null;shelfStory=null;shelfScene=null;
        syncDiscoveryFilters(!q.isEmpty());
        int g=searchGeneration;shelfRequest=g;
        String token=TmdbKeyStore.load(this);
        if(token==null||token.isEmpty()){
            addAction(host,"Set up TMDB","Add your API Read Access Token to load movies and series",">",this::promptForTmdbToken);
            addTmdbCreditsFooter(host);return;
        }
        // A nonempty query always searches all years, types, languages and supported services.
        int[] filters=q.isEmpty()?discChoice.clone():new int[4];
        String key=q.isEmpty()?"browse:"+Arrays.toString(filters):"title:"+q.toLowerCase(Locale.ROOT);
        waitingBrowse=null;
        if(q.isEmpty()){
            List<DiscTitle> data=browsed.get(key);Long time=browseTime.get(key);
            if(data!=null)displayShelf(host,q,data);
            else{waitingBrowse=key;addSearchPrompt(host,"Loading recommendations…");}
            if(data==null||time==null||nowSlide()-time>900000)loadBrowse(key,token,filters);
            return;
        }
        if(key.equals(cachedFilter)&&cachedTitles!=null&&android.os.SystemClock.elapsedRealtime()-cachedAt<900000){
            displayShelf(host,q,cachedTitles);return;
        }
        addSearchPrompt(host,q.isEmpty()?"Checking streaming availability in India...":"Searching across streaming platforms...");
        searchPending=()->FEEDS.execute(()->{
            try{
                List<DiscTitle> list=fetchShelf(token,q,filters,g);
                mainHandler.post(()->{
                    if(g!=searchGeneration||isFinishing())return;
                    cachedTitles=list;cachedFilter=key;cachedAt=android.os.SystemClock.elapsedRealtime();
                    host.removeAllViews();displayShelf(host,q,list);
                });
            }catch(Exception ex){
                mainHandler.post(()->{
                    if(g!=searchGeneration||isFinishing())return;
                    host.removeAllViews();
                    addAction(host,"Retry","Could not load TMDB. Check internet and token.",">",()->renderSearch(host,q));
                    addAction(host,"Change TMDB token","API Read Access Token",">",this::promptForTmdbToken);
                    addTmdbCreditsFooter(host);
                });
            }
        });
        mainHandler.postDelayed(searchPending,q.isEmpty()?10:550);
    }

    private TextView shelfName, shelfInfo, shelfStory;
    private ImageView shelfScene;
    private final List<List<View>> posterRows = new ArrayList<>();
    private final TextView[][] shelfOptions = new TextView[4][];

    private int shelfWidth() { return getResources().getDisplayMetrics().widthPixels; }
    private int su(float n) { return Math.max(1,Math.round(n*shelfWidth()/960f)); }
    private TextView shelfText(String s,float size,int ink,Typeface face) {
        TextView t=text(s,size,ink,face);
        t.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX,size*shelfWidth()/960f);
        t.setEllipsize(android.text.TextUtils.TruncateAt.END);
        return t;
    }
    private void releaseShelf() {
        titleSearchActive=false;
        if(discoveryFilterPopup!=null){discoveryFilterPopup.dismiss();discoveryFilterPopup=null;}
        posterRows.clear();
        Arrays.fill(shelfOptions,null);
        shelfRequest++;
        Arrays.fill(discFilters,null);
        shelfName=null; shelfInfo=null; shelfStory=null; shelfScene=null;
    }
    private void addRule(LinearLayout to,boolean vertical) {
        View line=new View(this);
        line.setBackgroundColor(vertical?0x52ffffff:0x2bffffff);
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(vertical?1:MATCH,vertical?su(19):1);
        if(vertical) lp.setMargins(su(6),0,su(6),0);
        to.addView(line,lp);
    }
    private View.OnKeyListener headerDown(){
        return (v,k,e)->{
            if(k==KeyEvent.KEYCODE_DPAD_DOWN && e.getAction()==KeyEvent.ACTION_DOWN && !posterRows.isEmpty()){
                hideSearchKeyboard();
                return posterRows.get(0).get(0).requestFocus();
            }
            return false;
        };
    }
    private void syncDiscoveryFilters(boolean searching){
        titleSearchActive=searching;
        if(searching&&discoveryFilterPopup!=null){
            discoveryFilterPopup.dismiss();discoveryFilterPopup=null;
        }
        for(int group=0;group<shelfOptions.length;group++){
            TextView[] options=shelfOptions[group];
            if(options==null||options.length==0)continue;
            int count=group==0?options.length:1;
            for(int i=0;i<count;i++){
                TextView option=options[i];
                if(option==null)continue;
                option.setEnabled(!searching);
                option.setFocusable(!searching);
                option.setClickable(!searching);
                option.setAlpha(searching?.35f:1f);
                tintOption(option,group==0&&discChoice[group]==i);
            }
        }
    }
    private void focusDiscoveryHeader(int group){
        if(titleSearchActive||discFilters[group]==null||!discFilters[group].isEnabled()){
            if(searchField!=null)searchField.requestFocus();
        }else discFilters[group].requestFocus();
    }
    private void tintOption(TextView t,boolean selected) {
        boolean on=t.hasFocus();
        GradientDrawable d=round(on?0xfff3f4f7:selected?0xff30343c:0x10ffffff,su(18));

        t.setTextColor(on?0xff101116:0xfff0f1f4);t.setBackground(d);
    }
    private void makeOptions(LinearLayout line,int group,float weight) {
        LinearLayout band=new LinearLayout(this);band.setGravity(Gravity.CENTER_VERTICAL);
        line.addView(band,new LinearLayout.LayoutParams(0,MATCH,weight));
        String[] labels=DISC_OPTIONS[group];
        shelfOptions[group]=new TextView[labels.length];
        if(group!=0){
            TextView button=shelfText(labels[discChoice[group]]+"  \u25be",12.5f,Color.WHITE,Typeface.DEFAULT_BOLD);
            button.setGravity(Gravity.CENTER);button.setSingleLine(true);button.setFocusable(true);
            button.setContentDescription(DISC_LABELS[group]+", "+labels[discChoice[group]]);
            button.setOnFocusChangeListener((v,on)->tintOption(button,false));
            disablePlatformFocusHighlight(button);
            tintOption(button,false);button.setOnKeyListener(headerDown());
            button.setOnClickListener(v->{
                if(titleSearchActive)return;
                hideSearchKeyboard();
                int pad=su(9),rh=su(40),mw=su(213);
                FrameLayout panel=new FrameLayout(this);
                panel.setBackground(new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                    new int[]{0xfc292c34,0xfc14161d}));
                ((GradientDrawable)panel.getBackground()).setCornerRadius(su(19));
                panel.setClipToOutline(true);
                View highlight=new View(this);
                highlight.setBackground(round(0x35ffffff,su(12)));
                FrameLayout.LayoutParams hp=new FrameLayout.LayoutParams(MATCH,rh);
                hp.leftMargin=hp.rightMargin=pad;hp.topMargin=pad;
                panel.addView(highlight,hp);
                highlight.setTranslationY(rh*discChoice[group]);
                LinearLayout menu=new LinearLayout(this);menu.setOrientation(LinearLayout.VERTICAL);
                menu.setPadding(pad,pad,pad,pad);panel.addView(menu,new FrameLayout.LayoutParams(MATCH,WRAP));
                android.widget.PopupWindow pop=new android.widget.PopupWindow(panel,mw,rh*labels.length+2*pad,true);
                discoveryFilterPopup=pop;
                pop.setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(Color.TRANSPARENT));
                pop.setOutsideTouchable(true);pop.setElevation(su(14));pop.setAnimationStyle(0);
                android.view.animation.DecelerateInterpolator ease=new android.view.animation.DecelerateInterpolator(1.6f);
                for(int j=0;j<labels.length;j++){
                    final int idx=j;
                    TextView row=shelfText(labels[j],15,Color.WHITE,Typeface.create("sans-serif-medium",0));
                    row.setGravity(Gravity.CENTER_VERTICAL|Gravity.LEFT);row.setFocusable(true);
                    row.setBackground(null);disablePlatformFocusHighlight(row);row.setSingleLine(true);
                    row.setPadding(su(14),0,su(13),0);row.setAlpha(.76f);
                    if(j==discChoice[group]){
                        android.graphics.drawable.Drawable mark=new android.graphics.drawable.Drawable(){
                            final Paint ink=new Paint(Paint.ANTI_ALIAS_FLAG);
                            public void draw(Canvas c){
                                ink.setColor(luminous);ink.setStrokeWidth(su(2));ink.setStrokeCap(Paint.Cap.ROUND);
                                float w=getBounds().width(),h=getBounds().height();
                                c.drawLine(w*.12f,h*.52f,w*.39f,h*.78f,ink);
                                c.drawLine(w*.39f,h*.78f,w*.9f,h*.22f,ink);
                            }
                            public void setAlpha(int n){ink.setAlpha(n);}
                            public void setColorFilter(android.graphics.ColorFilter f){ink.setColorFilter(f);}
                            public int getOpacity(){return android.graphics.PixelFormat.TRANSLUCENT;}
                        };
                        mark.setBounds(0,0,su(15),su(15));row.setCompoundDrawables(null,null,mark,null);
                        row.setContentDescription(labels[j]+", selected");
                    }
                    row.setOnFocusChangeListener((w,on)->{
                        if(on)highlight.animate().translationY(rh*idx).setDuration(165).setInterpolator(ease).start();
                        row.animate().alpha(on?1f:.76f).translationX(on?su(3):0).setDuration(140).setInterpolator(ease).start();
                    });
                    row.setOnClickListener(w->{
                        if(titleSearchActive){pop.dismiss();return;}
                        discChoice[group]=idx;prefs.edit().putInt("discovery_filter_"+group,idx).apply();
                        button.setText(labels[idx]+"  \u25be");
                        button.setContentDescription(DISC_LABELS[group]+", "+labels[idx]);
                        pop.dismiss();renderSearch(searchResultsHost,searchField.getText().toString());
                    });
                    menu.addView(row,new LinearLayout.LayoutParams(MATCH,rh));
                }
                pop.setOnDismissListener(()->{
                    if(discoveryFilterPopup==pop)discoveryFilterPopup=null;
                    if(titleSearchActive){if(searchField!=null)searchField.requestFocus();}
                    else button.requestFocus();
                });
                panel.setPivotX(mw*.5f);panel.setPivotY(0);panel.setScaleX(.94f);panel.setScaleY(.91f);panel.setAlpha(0f);
                pop.showAsDropDown(button,(button.getWidth()-mw)/2,su(6));
                panel.animate().alpha(1f).scaleX(1).scaleY(1).setInterpolator(ease).setDuration(190).start();
                menu.getChildAt(discChoice[group]).requestFocus();
            });
            Arrays.fill(shelfOptions[group],button);discFilters[group]=button;
            band.addView(button,new LinearLayout.LayoutParams(MATCH,su(33)));
            return;
        }
        for(int i=0;i<labels.length;i++){
            final int opt=i;
            TextView chip=shelfText(labels[i],12.5f,Color.WHITE,Typeface.DEFAULT_BOLD);
            chip.setSingleLine(true);chip.setGravity(Gravity.CENTER);chip.setFocusable(true);
            chip.setContentDescription(DISC_LABELS[group]+", "+labels[i]);
            chip.setOnFocusChangeListener((v,on)->tintOption(chip,discChoice[group]==opt));
            chip.setOnClickListener(v->{
                if(titleSearchActive)return;
                discChoice[group]=opt;prefs.edit().putInt("discovery_filter_"+group,opt).apply();
                for(int j=0;j<labels.length;j++)tintOption(shelfOptions[group][j],j==opt);
                if(searchField.length()==0)renderSearch(searchResultsHost,"");
                chip.requestFocus();
            });
            chip.setOnKeyListener(headerDown());tintOption(chip,i==discChoice[group]);
            shelfOptions[group][i]=chip;
            band.addView(chip,new LinearLayout.LayoutParams(0,su(33),1));
        }
        discFilters[group]=shelfOptions[group][0];
    }
    private void addDiscoveryControls(LinearLayout column) {
        floatingNav.setVisibility(View.GONE);
        column.setPadding(su(25),su(7),su(25),0);
        column.setBackgroundColor(0xff08090c);
        LinearLayout line=new LinearLayout(this);line.setGravity(Gravity.CENTER_VERTICAL);
        searchField.setHint("Search titles");searchField.setGravity(Gravity.CENTER_VERTICAL);
        searchField.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX,su(14));
        searchField.setPadding(su(12),0,su(8),0);
        searchField.setBackground(round(0x25ffffff,su(18)));
        searchField.setOnFocusChangeListener((v,on)->{
            GradientDrawable bg=round(on?0x39ffffff:0x20ffffff,su(18));
            if(on)bg.setStroke(su(2),Color.WHITE);
            v.setBackground(bg);
            if(!on&&searchKeyboardOpenRequested)hideSearchKeyboard();
        });
        line.addView(searchField,new LinearLayout.LayoutParams(0,su(35),23f));
        addRule(line,true);makeOptions(line,0,20f);
        addRule(line,true);makeOptions(line,1,13f);
        addRule(line,true);makeOptions(line,2,16f);
        addRule(line,true);makeOptions(line,3,16f);
        addRule(line,true);
        TextView live=shelfText("TMDB",11.5f,Color.WHITE,Typeface.DEFAULT_BOLD);
        live.setFocusable(true);live.setGravity(Gravity.CENTER);
        live.setContentDescription("Open TMDB catalogue and token settings");
        live.setOnClickListener(v->{discLive=true;showPage("search");});
        live.setOnFocusChangeListener((v,on)->tintOption(live,false));
        live.setOnKeyListener(headerDown());tintOption(live,false);
        line.addView(live,new LinearLayout.LayoutParams(0,su(33),7f));
        column.addView(line,new LinearLayout.LayoutParams(MATCH,su(43)));
        addRule(column,false);
    }
    private static final ExecutorService POSTER_ART=java.util.concurrent.Executors.newFixedThreadPool(3);
    private static final ExecutorService HERO_ART=java.util.concurrent.Executors.newSingleThreadExecutor();
    private final android.util.LruCache<String,Bitmap> discoveryArt=new android.util.LruCache<String,Bitmap>(20*1024*1024){
        @Override protected int sizeOf(String key,Bitmap image){return image.getByteCount();}
    };
    private void discoveryImage(ImageView view,String path,boolean priority){
        view.setTag(path);
        if(path==null||!path.startsWith("/"))return;
        Bitmap b=discoveryArt.get(path);
        if(b!=null){view.setImageBitmap(b);return;}
        java.lang.ref.WeakReference<ImageView> ref=new java.lang.ref.WeakReference<>(view);
        (priority?HERO_ART:POSTER_ART).execute(()->{
            try{
                ImageView target=ref.get();
                if(target==null||!path.equals(target.getTag()))return;
                Bitmap bitmap=discoveryArt.get(path);
                if(bitmap==null){bitmap=TmdbClient.image(path);if(bitmap!=null)discoveryArt.put(path,bitmap);}
                final Bitmap ready=bitmap;
                mainHandler.post(()->{
                    ImageView dest=ref.get();
                    if(dest!=null&&ready!=null&&path.equals(dest.getTag())){
                        dest.setImageBitmap(ready);
                        if(priority){dest.setAlpha(0.55f);dest.animate().alpha(1f).setDuration(180).start();}
                    }
                });
            }catch(Exception ignored){}
        });
    }
    private void shelfArt(ImageView image,DiscTitle d,boolean banner){
        image.animate().cancel();image.setAlpha(1f);
        image.setTag(null);image.setImageDrawable(null);
        image.setScaleType(ImageView.ScaleType.CENTER_CROP);
        String path=banner&&d.back.startsWith("/")?d.back:d.poster;
        discoveryImage(image,path,banner);
    }
    private void setFeature(DiscTitle d) {
        if(shelfName!=null)shelfName.setText(d.name);
    }
    private View shelfFade(GradientDrawable.Orientation orientation,int... colors) {
        View shade=new View(this);shade.setBackground(new GradientDrawable(orientation,colors));return shade;
    }
    private void addCinematicBackdrop(FrameLayout box,ImageView photo,int width,int height,int color){
        int artWidth=(int)(width*.73f);
        photo.setScaleType(ImageView.ScaleType.CENTER_CROP);
        FrameLayout.LayoutParams art=new FrameLayout.LayoutParams(artWidth,height,Gravity.RIGHT|Gravity.TOP);
        box.addView(photo,art);
        box.addView(shelfFade(GradientDrawable.Orientation.LEFT_RIGHT,color,color,0xd508090c,0x3508090c,0x0008090c),
                new FrameLayout.LayoutParams(width,height));
        box.addView(shelfFade(GradientDrawable.Orientation.TOP_BOTTOM,0x0008090c,0x1008090c,0x7008090c,color),
                new FrameLayout.LayoutParams(width,height));
        box.addView(shelfFade(GradientDrawable.Orientation.LEFT_RIGHT,0x0008090c,color),
                new FrameLayout.LayoutParams(su(28),height,Gravity.RIGHT));
    }
    private void displayShelf(LinearLayout host,String q,List<DiscTitle> titles){
        posterRows.clear();shelfName=null;shelfInfo=null;shelfStory=null;shelfScene=null;
        List<DiscTitle> found=new ArrayList<>(),hidden=new ArrayList<>();
        for(DiscTitle d:titles){
            if(prefs.getBoolean(d.key,false))hidden.add(d);else found.add(d);
        }
        if(!found.isEmpty()){
            shelfName=shelfText("",22,Color.WHITE,Typeface.create("sans-serif-medium",0));
            shelfName.setSingleLine(true);shelfName.setEllipsize(android.text.TextUtils.TruncateAt.END);
            shelfName.setGravity(Gravity.CENTER_VERTICAL);shelfName.setPadding(su(5),0,su(5),0);
            host.addView(shelfName,new LinearLayout.LayoutParams(MATCH,su(40)));
        }
        ScrollView scroll=new ScrollView(this);scroll.setVerticalScrollBarEnabled(false);
        scroll.setFocusable(false);scroll.setSmoothScrollingEnabled(true);
        LinearLayout body=new LinearLayout(this);body.setOrientation(LinearLayout.VERTICAL);
        body.setPadding(0,0,0,su(12));body.setClipChildren(false);body.setClipToPadding(false);
        scroll.addView(body,new FrameLayout.LayoutParams(MATCH,WRAP));
        host.addView(scroll,new LinearLayout.LayoutParams(MATCH,0,1));
        if(found.isEmpty()){
            addSearchPrompt(body,q.isEmpty()?"No matches in these India streaming listings. Try another filter.":hidden.isEmpty()?"No movie or series title matches. Try another spelling.":"Matching titles are hidden. Restore them below.");
        }else{
            List<DiscTitle> first=found;
            if(!q.isEmpty())discShelf(body,"Search results",found,scroll);
            else{
                List<DiscTitle> recent=new ArrayList<>(),catalog=new ArrayList<>(),featured=new ArrayList<>();
                for(DiscTitle d:found)(d.recentRelease?recent:catalog).add(d);
                // Keep the release shelf intact and select up to one older title per service for featured.
                java.util.HashSet<String> featuredKeys=new java.util.HashSet<>();
                for(int p=1;p<DISC_OPTIONS[2].length;p++){
                    List<DiscTitle> available=new ArrayList<>();
                    for(DiscTitle d:catalog)if((d.mask&(1<<p))!=0&&!featuredKeys.contains(d.key))available.add(d);
                    if(available.size()>1){DiscTitle d=available.get(0);featured.add(d);featuredKeys.add(d.key);}
                }
                if(!featured.isEmpty()){discShelf(body,"Featured",featured,scroll);first=featured;}
                else if(!recent.isEmpty())first=recent;
                if(!recent.isEmpty())discShelf(body,discChoice[0]==0?"New releases \u00b7 7 days":"New releases \u00b7 30 days",recent,scroll);
                java.util.HashSet<String> used=new java.util.HashSet<>(featuredKeys);
                for(int p=1;p<DISC_OPTIONS[2].length;p++){
                    List<DiscTitle> group=new ArrayList<>(),fallback=new ArrayList<>();
                    for(DiscTitle d:found)if((d.mask&(1<<p))!=0){
                        fallback.add(d);
                        if(!d.recentRelease&&!used.contains(d.key))group.add(d);
                    }
                    // Preserve access to each service even when its catalogue is small.
                    if(group.isEmpty())group=fallback;
                    if(!group.isEmpty()){
                        discShelf(body,"On "+DISC_OPTIONS[2][p],group,scroll);
                        for(DiscTitle d:group)used.add(d.key);
                    }
                }
                if(posterRows.isEmpty())discShelf(body,"Available now",found,scroll);
            }
            setFeature(first.get(0));
        }
        if(!hidden.isEmpty()){
            TextView restore=shelfText("Restore hidden titles ("+hidden.size()+")",14,Color.WHITE,Typeface.DEFAULT_BOLD);
            restore.setFocusable(true);restore.setGravity(Gravity.CENTER);
            restore.setOnFocusChangeListener((v,on)->tintOption(restore,false));tintOption(restore,false);
            restore.setOnClickListener(v->{
                String[] options=new String[hidden.size()+1];
                for(int i=0;i<hidden.size();i++)options[i]=hidden.get(i).name;
                options[hidden.size()]="Restore all";
                new AlertDialog.Builder(this).setTitle("Restore hidden titles").setItems(options,(dlg,i)->{
                    SharedPreferences.Editor editor=prefs.edit();
                    for(int k=0;k<hidden.size();k++)if(i==k||i==hidden.size())editor.remove(hidden.get(k).key);
                    editor.apply();renderSearch(host,q);focusDiscoveryHeader(0);
                }).show();
            });
            body.addView(restore,new LinearLayout.LayoutParams(su(260),su(38)));
            addShelfFooterFocus(restore);
        }
        addTmdbCreditsFooter(body);
        addShelfFooterFocus(body.getChildAt(body.getChildCount()-1));
    }
    private void addShelfFooterFocus(View view){
        final int row=posterRows.size();posterRows.add(Collections.singletonList(view));
        view.setOnKeyListener((v,k,e)->{
            if(e.getAction()!=KeyEvent.ACTION_DOWN)return false;
            if(k==KeyEvent.KEYCODE_DPAD_UP){if(row>0)posterRows.get(row-1).get(0).requestFocus();
                else focusDiscoveryHeader(0);return true;}
            if(k==KeyEvent.KEYCODE_DPAD_DOWN&&row+1<posterRows.size()){
                posterRows.get(row+1).get(0).requestFocus();return true;
            }
            return false;
        });
    }
    private LinearLayout providerMarks(DiscTitle d,boolean labelled){
        LinearLayout row=new LinearLayout(this);row.setGravity(Gravity.CENTER_VERTICAL);
        int count=0;
        if(d.mask==0){
            TextView note=shelfText(labelled?d.availability():d.availabilityChecked?"No listed service":"Not confirmed",
                    labelled?12.5f:9,0xffb9c3d1,Typeface.DEFAULT);
            note.setSingleLine(true);note.setGravity(Gravity.CENTER_VERTICAL);
            row.addView(note,new LinearLayout.LayoutParams(WRAP,WRAP));
            return row;
        }
        for(int p=1;p<DISC_OPTIONS[2].length;p++)if((d.mask&(1<<p))!=0){
            if(!labelled&&count>=3)break;
            LinearLayout mark=new LinearLayout(this);mark.setGravity(Gravity.CENTER_VERTICAL);
            String path=d.logos[p];
            if(path!=null&&path.startsWith("/")){
                // Keep the name as a fallback beneath the logo if image loading fails.
                FrameLayout icon=new FrameLayout(this);int size=su(labelled?25:17);
                icon.setBackground(round(0xff252a34,su(4)));icon.setClipToOutline(true);
                TextView initial=shelfText(DISC_OPTIONS[2][p].substring(0,1),labelled?13:10,Color.WHITE,Typeface.DEFAULT_BOLD);
                initial.setGravity(Gravity.CENTER);icon.addView(initial,new FrameLayout.LayoutParams(MATCH,MATCH));
                ImageView logo=new ImageView(this);logo.setScaleType(ImageView.ScaleType.FIT_CENTER);
                icon.addView(logo,new FrameLayout.LayoutParams(MATCH,MATCH));discoveryImage(logo,path,false);
                mark.addView(icon,new LinearLayout.LayoutParams(size,size));
            }
            if(labelled||path==null||!path.startsWith("/")){
                String[] compact={"","N","Prime","ZEE5","Apple","Hotstar","Sony"};
                TextView name=shelfText(labelled?DISC_OPTIONS[2][p]:compact[p],labelled?12.5f:9,0xffe6e9f1,Typeface.DEFAULT_BOLD);
                name.setSingleLine(true);name.setPadding(su(labelled?5:2),0,su(2),0);
                mark.addView(name);
            }
            mark.setContentDescription(DISC_OPTIONS[2][p]);
            LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(WRAP,WRAP);lp.rightMargin=su(labelled?9:4);
            row.addView(mark,lp);count++;
        }
        return row;
    }
    private void discShelf(LinearLayout body,String label,List<DiscTitle> items,ScrollView scroll) {
        final int row=posterRows.size();
        List<View> cards=new ArrayList<>();posterRows.add(cards);
        LinearLayout shelf=new LinearLayout(this);shelf.setOrientation(LinearLayout.VERTICAL);
        shelf.setClipChildren(false);shelf.setClipToPadding(false);
        body.addView(shelf,new LinearLayout.LayoutParams(MATCH,su(221)));
        if(row!=0)addRule(shelf,false);
        LinearLayout bar=new LinearLayout(this);bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setPadding(su(6),0,su(6),0);
        bar.addView(shelfText(label,18,Color.WHITE,Typeface.DEFAULT_BOLD),new LinearLayout.LayoutParams(0,WRAP,1));
        TextView position=shelfText(items.size()+" titles",11,0xffaeb5c2,Typeface.DEFAULT);
        bar.addView(position);shelf.addView(bar,new LinearLayout.LayoutParams(MATCH,su(31)));
        HorizontalScrollView track=new HorizontalScrollView(this);
        track.setHorizontalScrollBarEnabled(false);track.setFocusable(false);track.setClipToPadding(false);
        LinearLayout strip=new LinearLayout(this);strip.setClipChildren(false);strip.setClipToPadding(false);
        strip.setPadding(su(9),su(8),su(9),su(8));
        track.addView(strip,new FrameLayout.LayoutParams(WRAP,MATCH));
        shelf.addView(track,new LinearLayout.LayoutParams(MATCH,su(187)));
        for(DiscTitle d:items){
            final int index=cards.size();
            LinearLayout tile=new LinearLayout(this);tile.setOrientation(LinearLayout.VERTICAL);
            tile.setGravity(Gravity.CENTER_HORIZONTAL);tile.setClipChildren(false);tile.setClipToPadding(false);
            cards.add(tile);tile.setFocusable(true);tile.setClickable(true);
            disablePlatformFocusHighlight(tile);
            FrameLayout cover=new FrameLayout(this);
            cover.setBackground(round(0xff1a222c,su(7)));cover.setClipToOutline(true);
            TextView fallback=shelfText(d.name,13,Color.WHITE,Typeface.DEFAULT_BOLD);
            fallback.setGravity(Gravity.CENTER);fallback.setPadding(su(6),su(6),su(6),su(6));
            fallback.setMaxLines(5);cover.addView(fallback,new FrameLayout.LayoutParams(MATCH,MATCH));
            ImageView photo=new ImageView(this);shelfArt(photo,d,false);
            cover.addView(photo,new FrameLayout.LayoutParams(MATCH,MATCH));
            // 102 x 153, true 2:3 poster aspect ratio.
            tile.addView(cover,new LinearLayout.LayoutParams(su(102),su(153)));
            LinearLayout marks=providerMarks(d,false);marks.setGravity(Gravity.CENTER);
            tile.addView(marks,new LinearLayout.LayoutParams(MATCH,su(19)));
            GradientDrawable border=round(Color.TRANSPARENT,su(7));
            border.setStroke(su(1),0x22ffffff);cover.setForeground(border);
            tile.setContentDescription(d.name+", "+d.info());
            tile.setOnFocusChangeListener((v,on)->{
                border.setStroke(on?su(2):su(1),on?0xfff2f7ff:0x22ffffff);
                v.setTranslationZ(on?su(7):0);
                v.setBackground(on?round(0x183f6a9c,su(8)):null);
                float zoom=on?1.055f:1f;
                v.animate().scaleX(zoom).scaleY(zoom).setDuration(150).start();
                if(!on)return;
                setFeature(d);position.setText((index+1)+" / "+items.size());
                v.post(()->{
                    if(!v.hasFocus()||!v.isAttachedToWindow())return;
                    scroll.smoothScrollTo(0,shelf.getTop());
                    track.smoothScrollTo(Math.max(0,v.getLeft()-(track.getWidth()-v.getWidth())/2),0);
                });
            });
            tile.setOnKeyListener((v,k,e)->{
                if(e.getAction()!=KeyEvent.ACTION_DOWN)return false;
                if(k==KeyEvent.KEYCODE_DPAD_LEFT||k==KeyEvent.KEYCODE_DPAD_RIGHT){
                    int next=index+(k==KeyEvent.KEYCODE_DPAD_RIGHT?1:-1);
                    if(next>=0&&next<cards.size())cards.get(next).requestFocus();
                    return true;
                }
                if(k==KeyEvent.KEYCODE_DPAD_UP||k==KeyEvent.KEYCODE_DPAD_DOWN){
                    int next=row+(k==KeyEvent.KEYCODE_DPAD_DOWN?1:-1);
                    if(next<0)focusDiscoveryHeader(2);
                    else if(next<posterRows.size()){
                        List<View> other=posterRows.get(next);
                        other.get(Math.min(index,other.size()-1)).requestFocus();
                    }
                    return true;
                }
                return false;
            });
            tile.setOnClickListener(v->discDetails(d));
            tile.setOnLongClickListener(v->{discDetails(d);return true;});
            LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(su(102),su(172));
            if(index+1<items.size())lp.rightMargin=su(13);
            strip.addView(tile,lp);
        }
    }
    private TextView detailButton(String label,boolean primary){
        TextView button=shelfText(label,14,Color.WHITE,Typeface.DEFAULT_BOLD);
        button.setGravity(Gravity.CENTER);button.setSingleLine(true);button.setFocusable(true);
        button.setPadding(su(16),0,su(16),0);
        View.OnFocusChangeListener style=(v,on)->{
            GradientDrawable bg=round(on?0xfff4f5f8:primary?0xff344052:0xff242a33,su(19));
            if(on)bg.setStroke(su(1),0xffffffff);
            button.setTextColor(on?0xff0b111a:0xfff6f7f9);
            button.setBackground(bg);
        };
        button.setOnFocusChangeListener(style);style.onFocusChange(button,false);
        return button;
    }
    private static final String[][] TV_APPS={
        {},{"com.netflix.ninja","com.netflix.mediaclient"},{"com.amazon.firebat","com.amazon.avod","com.amazon.amazonvideo.livingroom","com.amazon.avod.thirdpartyclient"},
        {"com.zee5.amazon","com.zee5","com.graymatrix.did"},{"com.apple.atve.amazon.appletv","com.apple.atve.androidtv.appletv"},
        {"in.startv.hotstar","in.startv.hotstar.dplus.tv"},{"com.onemainstream.sonyliv.android","com.sonyliv","com.sonyliv.tv"}};
    private static boolean titlePage(int p,String address){
        try{
            java.net.URI u=new java.net.URI(address);
            if(!"https".equals(u.getScheme())||u.getHost()==null||u.getUserInfo()!=null||u.getPort()!=-1||u.getQuery()!=null||u.getFragment()!=null)return false;
            String host=u.getHost().toLowerCase(Locale.ROOT).replaceFirst("^www[.]","");
            String path=u.getRawPath();
            if(path.contains("..")||path.contains("%")||path.contains("//"))return false;
            switch(p){
                case 1:return host.equals("netflix.com")&&path.matches("/([a-z]{2}(-[a-z]{2})?/)?title/[0-9]+/?");
                case 2:return host.equals("primevideo.com")&&path.matches("/(region/[a-z]+/)?detail/([A-Za-z0-9_-]+/)?[A-Z0-9]{10,32}/?");
                case 3:return host.equals("zee5.com")&&path.matches("/(movies/details|tv-shows/details|web-series/details)/[^/]+/[^/]+/?");
                case 4:return host.equals("tv.apple.com")&&path.matches("/([a-z]{2}/)?(movie|show)/[^/]+/umc[.]cmc[.][A-Za-z0-9]+/?");
                case 5:return host.equals("hotstar.com")&&path.matches("/(in/)?(movies|shows|tv)/[^/]+/[0-9]+/?");
                case 6:return host.equals("sonyliv.com")&&path.matches("/(movies|shows|web-series)/[A-Za-z0-9_-]+-[0-9]+/?");
            }
        }catch(Exception ignored){}
        return false;
    }
    private final LruCache<String,String> directLinks=new LruCache<>(100);
    private static String cleanOffer(int p,String raw){
        String v=raw.split("[?#]",2)[0];
        if(p==2&&raw.matches("https://app[.]primevideo[.]com/detail[?]gti=amzn1[.]dv[.]gti[.][a-zA-Z0-9-]+(&.*)?"))
            return raw.split("&",2)[0];
        if(p==3)v=v.replaceFirst("^(https://www[.]zee5[.]com/(?:web-series|tv-shows)/details/[^/]+/[^/]+)/.*","$1");
        if(p==6)v=v.replaceFirst("^(https://www[.]sonyliv[.]com/shows/[^/]+)/.*","$1");
        if(p==4&&v.startsWith("https://tv.apple.com/in/episode/")){
            java.util.regex.Matcher m=java.util.regex.Pattern.compile("[?&]showId=(umc[.]cmc[.][a-zA-Z0-9]+)(&|$)").matcher(raw);
            if(m.find())v="https://tv.apple.com/in/show/"+v.split("/")[5]+"/"+m.group(1);
        }
        if(p==5&&v.matches("https://www[.]hotstar[.]com/in/[0-9]+"))return v;
        if(p==1)v=v.replaceFirst("^https://www[.]netflix[.]com/watch/","https://www.netflix.com/title/");
        return titlePage(p,v)?v:"";
    }
    private static String offerFor(org.json.JSONObject result,int id,int type,int p)throws Exception{
        org.json.JSONArray edges=result.getJSONObject("data").getJSONObject("popularTitles").getJSONArray("edges");
        for(int i=0;i<edges.length();i++){
            org.json.JSONObject node=edges.getJSONObject(i).getJSONObject("node");
            if(!(type==1?"Movie":"Show").equals(node.optString("__typename")))continue;
            org.json.JSONObject content=node.optJSONObject("content");
            org.json.JSONObject ext=content==null?null:content.optJSONObject("externalIds");
            if(ext==null||id<=0||!String.valueOf(id).equals(ext.optString("tmdbId")))continue;
            org.json.JSONArray offers=node.optJSONArray("offers");
            if(offers==null)continue;
            for(int j=0;j<offers.length();j++){
                org.json.JSONObject offer=offers.getJSONObject(j);
                if(service(offer.getJSONObject("package").optString("clearName"))!=p)continue;
                String link=cleanOffer(p,offer.optString("standardWebURL",""));
                if(p==5||p==6){
                    String path=p==5?"content":"asset",scheme=p==5?"hotstar":"sony";
                    java.util.regex.Matcher match=java.util.regex.Pattern.compile(
                        "^intent://"+path+"/([0-9]{1,20})#Intent;(?:launchFlags=0x[0-9A-Fa-f]+;)?scheme="+scheme+";end$"
                    ).matcher(offer.optString("tv",""));
                    if(match.matches())return scheme+"://"+path+"/"+match.group(1)+"|"+link;
                }
                if(!link.isEmpty())return link;
            }
        }
        return "";
    }
    private String indiaOffer(DiscTitle d,int p)throws Exception{
        org.json.JSONObject vars=new org.json.JSONObject().put("country","IN").put("language","en")
            .put("filter",new org.json.JSONObject().put("searchQuery",d.name));
        String query="query Lookup($filter:TitleFilter!, $country:Country!, $language:Language!){ popularTitles(country:$country,filter:$filter,first:12,sortBy:POPULAR,sortRandomSeed:0){ edges{node{__typename ... on MovieOrShowOrSeason { content(country:$country,language:$language){ ... on MovieOrShowOrSeasonContent {externalIds{tmdbId}} } offers(country:$country,platform:WEB,filter:{bestOnly:false}){standardWebURL package{clearName}} }}}}}";
        if(p==5||p==6)query=query.replace("standardWebURL package","standardWebURL tv:deeplinkURL(platform:ANDROID_TV) package");
        byte[] payload=new org.json.JSONObject().put("query",query).put("variables",vars).toString().getBytes("UTF-8");
        java.net.HttpURLConnection c=(java.net.HttpURLConnection)new java.net.URL("https://apis.justwatch.com/graphql").openConnection();
        c.setInstanceFollowRedirects(false);c.setConnectTimeout(5000);c.setReadTimeout(8500);
        c.setRequestMethod("POST");c.setDoOutput(true);c.setRequestProperty("Content-Type","application/json");
        try{
            try(java.io.OutputStream out=c.getOutputStream()){out.write(payload);}
            try(java.io.InputStream in=c.getInputStream();java.io.ByteArrayOutputStream buf=new java.io.ByteArrayOutputStream()){
                byte[] b=new byte[8192];int n;
                while((n=in.read(b))!=-1){if(n+buf.size()>2000000)return "";buf.write(b,0,n);}
                return offerFor(new org.json.JSONObject(buf.toString("UTF-8")),d.id,d.type,p);
            }
        }finally{c.disconnect();}
    }
    private String resolvePage(DiscTitle d,int p)throws Exception{
        String key=d.key+"."+p;
        String hit=directLinks.get(key);if(hit!=null)return hit;
        try{String page=indiaOffer(d,p);if(!page.isEmpty()){directLinks.put(key,page);return page;}}catch(Exception ignored){}
        String token=TmdbKeyStore.load(this);
        if(token==null||token.isEmpty())return "";
        org.json.JSONObject data=apiShelf(token,(d.type==1?"movie/":"tv/")+d.id+"?append_to_response=external_ids");
        String home=data.optString("homepage","").split("[?#]",2)[0];
        if(titlePage(p,home)){directLinks.put(key,home);return home;}
        org.json.JSONObject ids=data.optJSONObject("external_ids");
        String q=ids==null?"":ids.optString("wikidata_id","");
        if(!q.matches("Q[0-9]+"))return "";
        java.net.HttpURLConnection c=(java.net.HttpURLConnection)new java.net.URL("https://www.wikidata.org/wiki/Special:EntityData/"+q+".json").openConnection();
        c.setRequestProperty("User-Agent","LiquidHome/1.0 (https://github.com/Darklord9156/Fire-TV-Stick-launcher-claude-cleanyourTV)");
        c.setConnectTimeout(3500);c.setReadTimeout(5000);
        try(java.io.InputStream in=c.getInputStream();java.io.ByteArrayOutputStream buf=new java.io.ByteArrayOutputStream()){
            byte[] bytes=new byte[8192];int n;
            while((n=in.read(bytes))!=-1){if(buf.size()+n>1500000)return "";buf.write(bytes,0,n);}
            org.json.JSONObject claims=new org.json.JSONObject(buf.toString("UTF-8")).getJSONObject("entities").getJSONObject(q).getJSONObject("claims");
            for(String prop:new String[]{p==1?"P1874":p==2?"P14440":"","P856"}){
                org.json.JSONArray a=claims.optJSONArray(prop);if(a==null)continue;
                for(int j=0;j<a.length();j++){
                    org.json.JSONObject claim=a.getJSONObject(j);
                    if("deprecated".equals(claim.optString("rank")))continue;
                    org.json.JSONObject val=claim.getJSONObject("mainsnak").optJSONObject("datavalue");
                    if(val==null)continue;
                    String v=val.optString("value","");
                    if(prop.equals("P1874"))v="https://www.netflix.com/title/"+v;
                    if(prop.equals("P14440"))v="https://www.primevideo.com/detail/"+v;
                    if(titlePage(p,v)){directLinks.put(key,v);return v;}
                }
            }
        }finally{c.disconnect();}
        return "";
    }
    private void openProvider(DiscTitle d,int p,android.app.Dialog dialog,TextView play){
        if(!play.isEnabled())return;
        play.setEnabled(false);play.setText("Finding…");
        FEEDS.execute(()->{
            String link="";
            try{link=resolvePage(d,p);}catch(Exception ignored){}
            final String url=link;
            mainHandler.post(()->{
                play.setEnabled(true);play.setText("Play");
                if(!dialog.isShowing()||isFinishing()||homeHasPaused||!play.hasWindowFocus())return;
                if(!url.isEmpty()){
                    List<String> routes=new ArrayList<>();
                    if(p==1){
                        String id=Uri.parse(url).getLastPathSegment();
                        if(id!=null&&id.matches("[0-9]+"))routes.add("netflix://title/"+id);
                    }
                    int split=url.indexOf('|');
                    if((p==5||p==6)&&split>0){
                        routes.add(url.substring(0,split));
                        if(split+1<url.length())routes.add(url.substring(split+1));
                    }else routes.add(url);
                    for(String route:routes)for(String pkg:TV_APPS[p]){
                        Intent intent=new Intent(Intent.ACTION_VIEW,Uri.parse(route)).setPackage(pkg);
                        if(route.startsWith("netflix:"))intent.putExtra("amzn_deeplink_data",intent.getData().getLastPathSegment());
                        try{startActivity(intent);return;}catch(RuntimeException ignored){}
                    }
                }
                PhotoMenu fallback=new PhotoMenu(url.isEmpty()?"No matching title page":"App cannot open this link");
                for(String pkg:TV_APPS[p]){
                    Intent search=new Intent(Intent.ACTION_SEARCH).setPackage(pkg).putExtra(android.app.SearchManager.QUERY,d.name);
                    if(search.resolveActivity(getPackageManager())==null)continue;
                    fallback.row("Search "+DISC_OPTIONS[2][p],"",()->{
                        fallback.box.dismiss();
                        try{startActivity(search);}catch(RuntimeException ex){Toast.makeText(this,"Search unavailable",Toast.LENGTH_SHORT).show();}
                    });break;
                }
                for(String pkg:TV_APPS[p]){
                    Intent launch=getPackageManager().getLeanbackLaunchIntentForPackage(pkg);
                    if(launch==null)launch=getPackageManager().getLaunchIntentForPackage(pkg);
                    if(launch==null)continue;
                    final Intent app=launch;
                    fallback.row("Open "+DISC_OPTIONS[2][p],"Home",()->{
                        fallback.box.dismiss();
                        try{startActivity(app);}catch(RuntimeException ex){Toast.makeText(this,"App unavailable",Toast.LENGTH_SHORT).show();}
                    });
                    break;
                }
                fallback.row("Back to title","",fallback.box::dismiss);fallback.open(0);
            });
        });
    }
    private void chooseService(DiscTitle item,android.app.Dialog dialog,TextView play){
        if(item.mask==0){Toast.makeText(this,item.availability(),Toast.LENGTH_SHORT).show();return;}
        PhotoMenu options=new PhotoMenu("Choose a service");
        for(int i=1;i<=6;i++)if((item.mask&(1<<i))!=0){
            int p=i;
            if(Integer.bitCount(item.mask)==1){openProvider(item,p,dialog,play);return;}
            options.row(DISC_OPTIONS[2][p],"",()->{options.box.dismiss();openProvider(item,p,dialog,play);});
        }
        options.open(0);
    }
    private void discDetails(DiscTitle item){
        hideSearchKeyboard();
        final android.app.Dialog dialog=new android.app.Dialog(this);
        dialog.requestWindowFeature(android.view.Window.FEATURE_NO_TITLE);
        int width=su(560);
        int height=Math.min(su(265),getResources().getDisplayMetrics().heightPixels-su(44));
        FrameLayout card=new FrameLayout(this);
        card.setBackground(round(0xff10141c,su(19)));card.setClipToOutline(true);
        GradientDrawable edge=round(Color.TRANSPARENT,su(19));edge.setStroke(su(1),0x46ffffff);
        card.setForeground(edge);
        LinearLayout content=new LinearLayout(this);content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(su(22),su(20),su(22),su(14));
        card.addView(content,new FrameLayout.LayoutParams(MATCH,MATCH));
        LinearLayout section=new LinearLayout(this);section.setGravity(Gravity.CENTER_VERTICAL);
        content.addView(section,new LinearLayout.LayoutParams(MATCH,0,1));
        int coverWidth=Math.min(su(180),Math.max(su(95),(height-su(104))*2/3));
        FrameLayout poster=new FrameLayout(this);
        poster.setBackground(round(0xff222a34,su(10)));poster.setClipToOutline(true);
        TextView posterFallback=shelfText(item.name,19,Color.WHITE,Typeface.DEFAULT_BOLD);
        posterFallback.setGravity(Gravity.CENTER);posterFallback.setPadding(su(7),0,su(7),0);
        poster.addView(posterFallback,new FrameLayout.LayoutParams(MATCH,MATCH));
        ImageView art=new ImageView(this);shelfArt(art,item,false);
        poster.addView(art,new FrameLayout.LayoutParams(MATCH,MATCH));
        LinearLayout.LayoutParams posterLp=new LinearLayout.LayoutParams(coverWidth,coverWidth*3/2);
        posterLp.rightMargin=su(24);section.addView(poster,posterLp);
        LinearLayout info=new LinearLayout(this);info.setOrientation(LinearLayout.VERTICAL);
        section.addView(info,new LinearLayout.LayoutParams(0,MATCH,1));
        TextView title=shelfText(item.name,item.name.length()>30?20:24,Color.WHITE,Typeface.create("sans-serif-medium",0));
        title.setMaxLines(2);title.setEllipsize(android.text.TextUtils.TruncateAt.END);title.setIncludeFontPadding(false);title.setLetterSpacing(-.02f);
        info.addView(title,new LinearLayout.LayoutParams(MATCH,WRAP));
        String meta=item.year+"  \u00b7  "+(item.type==1?"Movie":"Series")+"  \u00b7  "+item.language;
        TextView metadata=shelfText(meta,13,0xffb6c0ce,Typeface.DEFAULT);
        metadata.setPadding(0,su(7),0,su(12));info.addView(metadata);
        TextView heading=shelfText(item.mask==0?"Streaming availability":"Available on",12,0xffc4ccd8,Typeface.DEFAULT_BOLD);
        info.addView(heading);
        HorizontalScrollView services=new HorizontalScrollView(this);services.setHorizontalScrollBarEnabled(false);
        services.setFocusable(false);
        services.addView(providerMarks(item,true),new FrameLayout.LayoutParams(WRAP,MATCH));
        LinearLayout.LayoutParams sp=new LinearLayout.LayoutParams(MATCH,su(33));
        sp.bottomMargin=su(7);info.addView(services,sp);
        if(!item.availabilityChecked){
            final String token=TmdbKeyStore.load(this);
            final int request=shelfRequest;
            if(token!=null&&!token.isEmpty())TITLE_PROVIDERS.execute(()->{
                try{
                    TitleAvailability available=findTitleProviders(token,item,request);
                    if(available==null)return;
                    mainHandler.post(()->{
                        if(request!=shelfRequest||isFinishing())return;
                        item.mask=available.mask;item.availabilityChecked=true;
                        System.arraycopy(available.logos,0,item.logos,0,7);
                        if(dialog.isShowing()){
                            heading.setText(item.mask==0?"Streaming availability":"Available on");
                            services.removeAllViews();
                            services.addView(providerMarks(item,true),new FrameLayout.LayoutParams(WRAP,MATCH));
                        }
                        if(shelfScene!=null&&item.key.equals(shelfScene.getContentDescription())&&shelfInfo!=null)shelfInfo.setText(item.info());
                    });
                }catch(Exception ignored){}
            });
        }
        LinearLayout footer=new LinearLayout(this);footer.setGravity(Gravity.CENTER_VERTICAL);
        footer.setPadding(0,su(12),0,0);
        TextView source=shelfText("Availability in India \u00b7 JustWatch / TMDB",10.5f,0xffa9b2bf,Typeface.DEFAULT);
        source.setMaxLines(2);footer.addView(source,new LinearLayout.LayoutParams(0,WRAP,1));
        TextView play=detailButton("Play",true);
        play.setOnClickListener(v->chooseService(item,dialog,play));
        TextView back=detailButton("Back",false);
        boolean hidden=prefs.getBoolean(item.key,false);
        TextView dismiss=detailButton(hidden?"Restore":"Not interested",false);
        LinearLayout.LayoutParams bp=new LinearLayout.LayoutParams(su(92),su(37));
        bp.rightMargin=su(8);footer.addView(play,bp);footer.addView(back,bp);
        footer.addView(dismiss,new LinearLayout.LayoutParams(su(145),su(37)));
        content.addView(footer,new LinearLayout.LayoutParams(MATCH,su(49)));
        back.setId(View.generateViewId());dismiss.setId(View.generateViewId());play.setId(View.generateViewId());
        play.setNextFocusRightId(back.getId());back.setNextFocusLeftId(play.getId());
        back.setNextFocusRightId(dismiss.getId());dismiss.setNextFocusLeftId(back.getId());
        back.setOnClickListener(v->dialog.dismiss());
        dismiss.setOnClickListener(v->{
            prefs.edit().putBoolean(item.key,!hidden).apply();dialog.dismiss();
            renderSearch(searchResultsHost,currentQuery);
            focusDiscoveryHeader(0);
            Toast.makeText(this,hidden?"Restored":"Hidden from discovery",Toast.LENGTH_SHORT).show();
        });
        dialog.setContentView(card);
        dialog.setCanceledOnTouchOutside(true);
        android.view.Window window=dialog.getWindow();
        if(window!=null){
            window.setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(Color.TRANSPARENT));
            window.addFlags(android.view.WindowManager.LayoutParams.FLAG_DIM_BEHIND);
            window.setDimAmount(.72f);
        }
        dialog.show();
        if(window!=null)window.setLayout(width,height);
        play.requestFocus();
    }
    private void buildSearch() {
        searchDetailOpen = false;
        LinearLayout column = pageColumn();
        column.setBackgroundColor(0xc007101a);
        if (!discLive) {
            for(int i=0;i<discChoice.length;i++) discChoice[i]=Math.max(0,Math.min(
                    DISC_OPTIONS[i].length-1,prefs.getInt("discovery_filter_"+i,0)));
        }
        GlassCard panel = glass(18); panel.setFocusable(false); panel.setClickable(false); panel.setPadding(dp(18), dp(4), dp(18), dp(4));
        searchField = new EditText(this) {
            private boolean backHandledBeforeIme;
            @Override public boolean onKeyPreIme(int keyCode, KeyEvent event) {
                if (keyCode == KeyEvent.KEYCODE_BACK && event.getAction() == KeyEvent.ACTION_DOWN
                        && (searchKeyboardOpenRequested || isSearchKeyboardVisible())) {
                    backHandledBeforeIme = true;
                    dismissSearchKeyboard();
                    return true;
                }
                if (keyCode == KeyEvent.KEYCODE_BACK && event.getAction() == KeyEvent.ACTION_UP && backHandledBeforeIme) {
                    backHandledBeforeIme = false;
                    return true;
                }
                return super.onKeyPreIme(keyCode, event);
            }
        }; searchField.setSingleLine(true); searchField.setTextSize(18);
        searchField.setTextColor(0xFFF3F3F5); searchField.setHintTextColor(0xAFFFFFFF); searchField.setHint(discLive?"Search TMDB titles or people":"Search movies and series");
        searchField.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH);
        searchField.setInputType(android.text.InputType.TYPE_CLASS_TEXT); searchField.setBackgroundColor(Color.TRANSPARENT);
        searchField.setFocusable(true); searchField.setFocusableInTouchMode(true);
        searchKeyboardSuppressed=true;
        searchField.setShowSoftInputOnFocus(false);
        searchField.setOnEditorActionListener((v,action,e)->{
            if(action!=android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH) return false;
            dismissSearchKeyboard(); return true;
        });
        searchField.setOnFocusChangeListener((v,on)->{
            searchField.setBackground(round(on?0x45ffffff:0x15ffffff,dp(12)));
            if(!on && searchKeyboardOpenRequested) hideSearchKeyboard();
        });
        searchField.setOnClickListener(v -> activateSearchInput());
        searchField.setOnKeyListener((v, keyCode, event) -> {
            if(!discLive && keyCode==KeyEvent.KEYCODE_DPAD_DOWN && event.getAction()==KeyEvent.ACTION_DOWN){
                hideSearchKeyboard(); if(!posterRows.isEmpty())posterRows.get(0).get(0).requestFocus();else if(!titleSearchActive)focusDiscoveryHeader(2);return true;
            }
            if ((keyCode == KeyEvent.KEYCODE_DPAD_CENTER || keyCode == KeyEvent.KEYCODE_ENTER)
                    && event.getAction() == KeyEvent.ACTION_UP) { activateSearchInput(); return true; }
            return false;
        });
        if (discLive) panel.addView(searchField, new FrameLayout.LayoutParams(MATCH, MATCH));
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(Math.round(getResources().getDisplayMetrics().widthPixels * .54f), dp(52));
        if (discLive) column.addView(panel,p);
        if(!discLive) addDiscoveryControls(column);
        LinearLayout results = new LinearLayout(this); results.setOrientation(LinearLayout.VERTICAL); searchResultsHost = results;
        LinearLayout.LayoutParams resultsLp = new LinearLayout.LayoutParams(MATCH, 0, 1); resultsLp.topMargin = dp(discLive?16:2);
        column.addView(results, resultsLp);
        renderSearch(results, "");
        searchField.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) { renderSearch(results, s.toString()); }
            @Override public void afterTextChanged(Editable s) {}
        });
        if(discLive)addTmdbCreditsFooter(column);
        pageHost.addView(column, new LinearLayout.LayoutParams(MATCH, MATCH));
    }

    private void renderSearch(LinearLayout host, String query) {
        final int generation = ++searchGeneration;
        final String q = query.trim(); currentQuery = q; searchDetailOpen = false;
        if (searchPending != null) mainHandler.removeCallbacks(searchPending);
        host.removeAllViews();
        if (!discLive) {renderDiscovery(host,q); return;}
        String token = TmdbKeyStore.load(this);
        if (q.isEmpty()) {
            addSearchPrompt(host, "Search TMDB for movies, television and people. Streaming availability is checked separately.");
            addAction(host, token == null ? "Set up TMDB" : "Change TMDB token",
                    token == null ? "Add your free non-commercial API Read Access Token" : "Token is encrypted on this device", "⌕", this::promptForTmdbToken);
            return;
        }
        if (token == null || token.trim().isEmpty()) {
            addSearchPrompt(host, "Add your free TMDB API Read Access Token to search movie, TV and actor catalogues.");
            addAction(host, "Set up TMDB", "Token is encrypted on this device", "⌕", this::promptForTmdbToken);
            return;
        }
        TextView loading = text("Searching TMDB…", 16, 0xCCFFFFFF, Typeface.create("sans-serif-light", 0)); host.addView(loading);
        searchPending = () -> SEARCH_EXECUTOR.execute(() -> TmdbClient.search(token, q, (items, error) -> mainHandler.post(() -> {
            if (generation != searchGeneration || isFinishing()) return;
            if (error != null) { host.removeAllViews(); addSearchPrompt(host, error); return; }
            currentSearchResults = items;
            renderSearchResults(items, q, host);
        })));
        mainHandler.postDelayed(searchPending, 350L);
    }

    private void addSearchPrompt(LinearLayout host, String message) {
        TextView prompt = text(message, 16, 0xCCFFFFFF, Typeface.create("sans-serif-light", 0));
        prompt.setLineSpacing(dp(3), 1f); host.addView(prompt, new LinearLayout.LayoutParams(MATCH, WRAP));
    }

    private void promptForTmdbToken() {
        EditText input = new EditText(this); input.setSingleLine(true); input.setTextColor(0xFF18243B);
        input.setHintTextColor(0xFF667085); input.setHint("API Read Access Token"); input.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        LinearLayout wrap = new LinearLayout(this); wrap.setPadding(dp(18), dp(8), dp(18), dp(4)); wrap.addView(input, new LinearLayout.LayoutParams(MATCH, WRAP));
        new AlertDialog.Builder(this).setTitle("Connect TMDB")
                .setMessage("Create a free non-commercial developer API key at themoviedb.org/settings/api, then paste its API Read Access Token here or import a .txt file containing only that token. The token is encrypted with Android Keystore and is not included in the app source.")
                .setView(wrap).setNegativeButton("Cancel", null).setPositiveButton("Save", (d, w) -> {
                    String token = input.getText().toString().trim();
                    if (token.length() < 20) { Toast.makeText(this, "That does not look like a TMDB read token", Toast.LENGTH_LONG).show(); return; }
                    try { TmdbKeyStore.save(this, token); renderSearch(searchResultsHost, currentQuery); }
                    catch (Exception e) { Toast.makeText(this, "Could not securely save the token", Toast.LENGTH_LONG).show(); }
                }).setNeutralButton("Import .txt", (d, w) -> openTmdbTokenPicker()).show();
    }

    private void openTmdbTokenPicker() {
        Intent picker = new Intent(Intent.ACTION_OPEN_DOCUMENT); picker.addCategory(Intent.CATEGORY_OPENABLE); picker.setType("text/plain");
        try { startActivityForResult(picker, REQUEST_TMDB_TOKEN); }
        catch (ActivityNotFoundException e) { Toast.makeText(this, "No file picker is available on this Fire TV", Toast.LENGTH_LONG).show(); }
    }

    private void importTmdbToken(Uri uri) {
        try (InputStream in = getContentResolver().openInputStream(uri); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            if (in == null) throw new java.io.IOException("Cannot read selected token file");
            byte[] buffer = new byte[2048]; int count; while ((count = in.read(buffer)) >= 0) out.write(buffer, 0, count);
            String token = new String(out.toByteArray(), java.nio.charset.StandardCharsets.UTF_8).trim();
            if (token.length() < 20 || token.contains("\n") || token.contains("\r")) throw new java.io.IOException("The file must contain only one TMDB read token on one line");
            TmdbKeyStore.save(this, token);
            renderSearch(searchResultsHost, currentQuery);
            Toast.makeText(this, "TMDB token encrypted and saved", Toast.LENGTH_LONG).show();
        } catch (Exception e) { Toast.makeText(this, "Could not import token. Choose a plain text file containing only the API Read Access Token.", Toast.LENGTH_LONG).show(); }
    }

    private void renderSearchResults(List<TmdbClient.Item> items, String query, LinearLayout host) {
        if (host == null) return;
        host.removeAllViews();
        if (items == null || items.isEmpty()) { addSearchPrompt(host, query.isEmpty() ? "Search TMDB for movies, television and people." : "No matching movies, shows or people."); return; }
        TextView label = text("CATALOGUE RESULTS", 13, 0xBFFFFFFF, Typeface.create("sans-serif-medium", 0));
        LinearLayout.LayoutParams labelLp = new LinearLayout.LayoutParams(MATCH, WRAP); labelLp.bottomMargin = dp(10); host.addView(label, labelLp);
        ScrollView vertical = new ScrollView(this); vertical.setVerticalScrollBarEnabled(false); vertical.setClipChildren(false); vertical.setClipToPadding(false); bindNavToScroll(vertical);
        LinearLayout rows = new LinearLayout(this); rows.setOrientation(LinearLayout.VERTICAL); rows.setClipChildren(false); rows.setClipToPadding(false);
        for (TmdbClient.Item item : items) {
            String typeName = "movie".equals(item.type) ? "MOVIE" : "tv".equals(item.type) ? "TV SHOW" : "PERSON";
            GlassCard card = glass(14); card.setFocusable(true); card.setFocusableInTouchMode(true); card.setPadding(dp(9), dp(8), dp(9), dp(8));
            LinearLayout row = new LinearLayout(this); row.setGravity(Gravity.CENTER_VERTICAL);
            ImageView poster = new ImageView(this); poster.setScaleType(ImageView.ScaleType.CENTER_CROP);
            LinearLayout.LayoutParams posterLp = new LinearLayout.LayoutParams(dp(74), dp(102)); posterLp.rightMargin = dp(14); row.addView(poster, posterLp);
            loadTmdbImage(item.imagePath(), poster);
            LinearLayout info = new LinearLayout(this); info.setOrientation(LinearLayout.VERTICAL);
            String line = item.title + (item.year().isEmpty() ? "" : "  ·  " + item.year()) + "  ·  " + typeName;
            TextView title = text(line, 18, 0xFFFFFFFF, Typeface.create("sans-serif-medium", 0)); title.setMaxLines(2); info.addView(title);
            String synopsis = item.overview == null || item.overview.isEmpty() ? ("person".equals(item.type) ? "Open for profile and filmography." : "Open for details and genres.") : item.overview;
            TextView overview = text(synopsis, 13, 0xD5FFFFFF, Typeface.create("sans-serif-light", 0)); overview.setMaxLines(3); overview.setEllipsize(android.text.TextUtils.TruncateAt.END);
            LinearLayout.LayoutParams overviewLp = new LinearLayout.LayoutParams(MATCH, WRAP); overviewLp.topMargin = dp(5); info.addView(overview, overviewLp);
            if (item.rating > 0) { TextView rating = text("★ " + String.format(Locale.US, "%.1f", item.rating) + " / 10", 12, 0xFFFFD49A, Typeface.create("sans-serif-medium", 0)); info.addView(rating); }
            row.addView(info, new LinearLayout.LayoutParams(0, WRAP, 1)); card.addView(row, new FrameLayout.LayoutParams(MATCH, MATCH));
            card.setTag(item.id);
            card.setOnClickListener(v -> { searchRestoreId = item.id; openTmdbDetail(item, host, () -> renderSearchResults(currentSearchResults, currentQuery, host)); });
            card.setOnFocusChangeListener((v, focus) -> card.setActive(focus));
            LinearLayout.LayoutParams cp = new LinearLayout.LayoutParams(Math.round(getResources().getDisplayMetrics().widthPixels * .74f), dp(122)); cp.bottomMargin = dp(9); rows.addView(card, cp);
        }
        vertical.addView(rows); host.addView(vertical, new LinearLayout.LayoutParams(MATCH, MATCH));
        int restoreId = searchRestoreId; searchRestoreId = -1;
        if (restoreId >= 0) host.post(() -> {
            for (int i = 0; i < rows.getChildCount(); i++) {
                View v = rows.getChildAt(i);
                if (v instanceof GlassCard && v.getTag() instanceof Integer && ((Integer) v.getTag()) == restoreId) { v.requestFocus(); break; }
            }
        });
    }

    private void addTmdbCreditsFooter(LinearLayout column) {
        LinearLayout credits = new LinearLayout(this); credits.setGravity(Gravity.CENTER_VERTICAL); credits.setFocusable(true); credits.setFocusableInTouchMode(true);
        ImageView logo = new ImageView(this); logo.setImageResource(R.drawable.tmdb_logo); logo.setScaleType(ImageView.ScaleType.FIT_CENTER);
        LinearLayout.LayoutParams logoLp = new LinearLayout.LayoutParams(dp(54), dp(38)); logoLp.rightMargin = dp(10); credits.addView(logo, logoLp);
        TextView notice = text("Streaming availability: JustWatch via TMDB. This product uses the TMDB API but is not endorsed or certified by TMDB.", 10, 0xBFFFFFFF, Typeface.create("sans-serif-light", 0));
        notice.setMaxLines(2);credits.addView(notice, new LinearLayout.LayoutParams(0, WRAP, 1));
        credits.setOnFocusChangeListener((v,on)->credits.setBackground(on?round(0x28ffffff,dp(8)):null));
        credits.setContentDescription("TMDB data credits"); credits.setOnClickListener(v -> showTmdbCredits());
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(MATCH, dp(42)); lp.topMargin = dp(4); column.addView(credits, lp);
    }

    private void showTmdbCredits() {
        LinearLayout content = new LinearLayout(this); content.setOrientation(LinearLayout.VERTICAL); content.setPadding(dp(20), dp(10), dp(20), dp(8));
        ImageView logo = new ImageView(this); logo.setImageResource(R.drawable.tmdb_logo); logo.setScaleType(ImageView.ScaleType.FIT_CENTER);
        LinearLayout.LayoutParams imageLp = new LinearLayout.LayoutParams(dp(112), dp(80)); imageLp.gravity = Gravity.CENTER_HORIZONTAL; imageLp.bottomMargin = dp(10); content.addView(logo, imageLp);
        TextView notice = text("This product uses the TMDB API but is not endorsed or certified by TMDB. TMDB data and images are used under its non-commercial developer API terms.", 15, 0xFFF0F3F8, Typeface.create("sans-serif", 0));
        notice.setLineSpacing(dp(4), 1f); content.addView(notice);
        new AlertDialog.Builder(this).setTitle("Credits").setView(content).setNegativeButton("Close", null)
                .setPositiveButton("TMDB website", (dialog, which) -> openWebLink("https://www.themoviedb.org")).show();
    }

    private void loadTmdbImage(String path, ImageView target) {
        if (path == null || path.isEmpty()) return;
        final Object tag = new Object(); target.setTag(tag);
        SEARCH_EXECUTOR.execute(() -> {
            try { android.graphics.Bitmap bitmap = TmdbClient.image(path); mainHandler.post(() -> { if (target.getTag() == tag && bitmap != null) target.setImageBitmap(bitmap); }); }
            catch (Exception ignored) { }
        });
    }

    private void openTmdbDetail(TmdbClient.Item item, LinearLayout host) {
        openTmdbDetail(item, host, () -> renderSearchResults(currentSearchResults, currentQuery, host));
    }

    private void openTmdbDetail(TmdbClient.Item item, LinearLayout host, Runnable backAction) {
        String token = TmdbKeyStore.load(this); if (token == null) return;
        final int generation = ++searchDetailGeneration; searchDetailOpen = true; searchDetailBackAction = backAction;
        host.removeAllViews();
        ScrollView detailScroll = new ScrollView(this); detailScroll.setVerticalScrollBarEnabled(false); detailScroll.setClipChildren(false); detailScroll.setClipToPadding(false); bindNavToScroll(detailScroll);
        LinearLayout detailContent = new LinearLayout(this); detailContent.setOrientation(LinearLayout.VERTICAL); detailContent.setPadding(0, dp(2), dp(10), dp(12));
        detailScroll.addView(detailContent, new ScrollView.LayoutParams(MATCH, WRAP)); host.addView(detailScroll, new LinearLayout.LayoutParams(MATCH, MATCH));
        addSearchPrompt(detailContent, "Loading details…");
        SEARCH_EXECUTOR.execute(() -> {
            if ("person".equals(item.type)) {
                TmdbClient.personDetails(token, item.id, (data, error) -> mainHandler.post(() -> {
                    if (generation != searchDetailGeneration || !searchDetailOpen) return;
                    if (error != null || data == null) { detailContent.removeAllViews(); addSearchPrompt(detailContent, error == null ? "Details unavailable." : error); return; }
                    showPersonDetail(item, data, detailContent);
                }));
            } else {
                final JSONObjectHolder detail = new JSONObjectHolder();
                TmdbClient.movieDetails(token, item, (data, error) -> {
                    detail.data = data; detail.error = error;
                    TmdbClient.providers(token, item, (providerData, providerError) -> mainHandler.post(() -> {
                        if (generation != searchDetailGeneration || !searchDetailOpen) return;
                        if (detail.error != null || detail.data == null) { detailContent.removeAllViews(); addSearchPrompt(detailContent, detail.error == null ? "Details unavailable." : detail.error); return; }
                        showMediaDetail(item, detail.data, providerData, providerError, detailContent);
                    }));
                });
            }
        });
    }

    private void showMediaDetail(TmdbClient.Item item, org.json.JSONObject data, org.json.JSONObject providerData, String providerError, LinearLayout host) {
        host.removeAllViews();
        String title = data.optString("title", data.optString("name", item.title));
        String date = data.optString("release_date", data.optString("first_air_date", item.date));
        String year = date != null && date.length() >= 4 ? "  ·  " + date.substring(0, 4) : "";
        TextView heading = text(title + year, 24, 0xFFFFFFFF, Typeface.create("sans-serif-light", 0)); host.addView(heading);
        String genres = genreNames(data.optJSONArray("genres"));
        String rating = data.optDouble("vote_average", item.rating) > 0 ? "★ " + String.format(Locale.US, "%.1f", data.optDouble("vote_average", item.rating)) + " / 10" : "";
        addDetailText(host, (genres.isEmpty() ? "" : genres + "    ") + rating);
        String backdrop = data.optString("backdrop_path", item.backdrop);
        if (backdrop != null && !backdrop.isEmpty() && !"null".equals(backdrop)) { ImageView image = new ImageView(this); image.setScaleType(ImageView.ScaleType.CENTER_CROP); LinearLayout.LayoutParams ip = new LinearLayout.LayoutParams(dp(520), dp(220)); ip.topMargin = dp(8); host.addView(image, ip); loadTmdbImage(backdrop, image); }
        addDetailText(host, data.optString("overview", item.overview));
        addSearchPrompt(host, "Streaming availability (India), when reported by TMDB / JustWatch:");
        JSONArrayHolder providers = providersInIndia(providerData);
        if (providers.names.isEmpty()) addDetailText(host, providerError == null ? "No India provider listing returned. This does not confirm availability." : "Availability could not be checked; metadata remains available.");
        else {
            addDetailText(host, android.text.TextUtils.join("  ·  ", providers.names));
            if (providers.link != null) addAction(host, "Open TMDB listing", "Availability source: JustWatch via TMDB", "↗", () -> openWebLink(providers.link));
        }
        addDetailText(host, "Provider listings are regional catalogue data, not a promise that an installed app can open this title. JustWatch attribution: availability data by JustWatch.");
    }

    private void showPersonDetail(TmdbClient.Item item, org.json.JSONObject data, LinearLayout host) {
        host.removeAllViews();
        String name = data.optString("name", item.title); TextView heading = text(name, 25, 0xFFFFFFFF, Typeface.create("sans-serif-light", 0)); host.addView(heading);
        String profile = data.optString("profile_path", item.profile);
        if (profile != null && !profile.isEmpty() && !"null".equals(profile)) { ImageView image = new ImageView(this); image.setScaleType(ImageView.ScaleType.CENTER_CROP); LinearLayout.LayoutParams ip = new LinearLayout.LayoutParams(dp(150), dp(190)); ip.topMargin = dp(10); host.addView(image, ip); loadTmdbImage(profile, image); }
        addDetailText(host, data.optString("known_for_department", "Actor"));
        addDetailText(host, data.optString("biography", ""));
        addDetailText(host, "Filmography");
        org.json.JSONObject credits = data.optJSONObject("combined_credits");
        org.json.JSONArray cast = credits == null ? null : credits.optJSONArray("cast");
        if (cast == null || cast.length() == 0) { addDetailText(host, "No filmography items returned."); return; }
        ArrayList<org.json.JSONObject> ordered = new ArrayList<>();
        for (int i = 0; i < cast.length(); i++) { org.json.JSONObject c = cast.optJSONObject(i); if (c != null) ordered.add(c); }
        Collections.sort(ordered, (a,b) -> Double.compare(b.optDouble("popularity", 0), a.optDouble("popularity", 0)));
        HorizontalScrollView scroll = new HorizontalScrollView(this); scroll.setHorizontalScrollBarEnabled(false); LinearLayout strip = new LinearLayout(this); strip.setClipChildren(false); strip.setClipToPadding(false);
        int count = Math.min(16, ordered.size());
        for (int i = 0; i < count; i++) {
            org.json.JSONObject entry = ordered.get(i); TmdbClient.Item media = new TmdbClient.Item(); media.id = entry.optInt("id"); media.type = entry.optString("media_type", "movie"); media.title = entry.optString("title", entry.optString("name")); media.date = entry.optString("release_date", entry.optString("first_air_date", "")); media.poster = entry.optString("poster_path", null); media.backdrop = entry.optString("backdrop_path", null); media.overview = entry.optString("overview", ""); media.rating = entry.optDouble("vote_average", 0);
            GlassCard card = glass(12); card.setFocusable(true); card.setPadding(dp(6), dp(6), dp(6), dp(6)); LinearLayout box = new LinearLayout(this); box.setOrientation(LinearLayout.VERTICAL);
            ImageView poster = new ImageView(this); poster.setScaleType(ImageView.ScaleType.CENTER_CROP); box.addView(poster, new LinearLayout.LayoutParams(dp(108), dp(140))); loadTmdbImage(media.poster, poster);
            TextView label = text(media.title + (media.year().isEmpty() ? "" : "\n" + media.year()), 12, 0xFFFFFFFF, Typeface.create("sans-serif-medium", 0)); label.setMaxLines(2); box.addView(label);
            card.addView(box); card.setOnClickListener(v -> openTmdbDetail(media, host, () -> showPersonDetail(item, data, host))); card.setOnFocusChangeListener((v, f) -> card.setActive(f)); LinearLayout.LayoutParams cp = new LinearLayout.LayoutParams(dp(124), dp(190)); cp.rightMargin = dp(8); strip.addView(card, cp);
        }
        scroll.addView(strip); LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(MATCH, dp(205)); lp.topMargin = dp(8); host.addView(scroll, lp);
    }

    private void addDetailText(LinearLayout host, String value) { if (value == null || value.trim().isEmpty()) return; TextView t = text(value, 14, 0xE6FFFFFF, Typeface.create("sans-serif-light", 0)); t.setLineSpacing(dp(3), 1f); LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(MATCH, WRAP); lp.topMargin = dp(7); host.addView(t, lp); }
    private String genreNames(org.json.JSONArray genres) { if (genres == null) return ""; ArrayList<String> names = new ArrayList<>(); for (int i=0;i<genres.length();i++) { org.json.JSONObject g=genres.optJSONObject(i); if(g!=null) names.add(g.optString("name")); } return android.text.TextUtils.join(" · ", names); }
    private JSONArrayHolder providersInIndia(org.json.JSONObject root) {
        JSONArrayHolder result = new JSONArrayHolder(); if (root == null) return result;
        org.json.JSONObject countries = root.optJSONObject("results"); org.json.JSONObject india = countries == null ? null : countries.optJSONObject("IN");
        if (india == null) return result; result.link = india.optString("link", null);
        for (String kind : new String[] {"flatrate", "free", "ads", "rent", "buy"}) { org.json.JSONArray a = india.optJSONArray(kind); if (a != null) for (int i=0;i<a.length();i++) { org.json.JSONObject p=a.optJSONObject(i); if(p!=null) { String name=p.optString("provider_name"); if(!result.names.contains(name)) result.names.add(name); } } }
        return result;
    }
    private void openWebLink(String link) { try { startActivity(new Intent(Intent.ACTION_VIEW, android.net.Uri.parse(link))); } catch (Exception e) { Toast.makeText(this, "Could not open link", Toast.LENGTH_SHORT).show(); } }
    private static final class JSONObjectHolder { org.json.JSONObject data; String error; }
    private static final class JSONArrayHolder { final ArrayList<String> names = new ArrayList<>(); String link; }

    private String greetingText() {
        String name = prefs == null ? "" : prefs.getString(DISPLAY_NAME_KEY, "");
        name = name == null ? "" : name.trim();
        return name.isEmpty() ? "Hello" : "Hello, " + name;
    }

    private void promptForGreetingName(boolean firstRun) {
        EditText input = new EditText(this);
        input.setSingleLine(true);
        input.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_WORDS);
        input.setHint("Your name");
        input.setText(prefs.getString(DISPLAY_NAME_KEY, ""));
        input.setSelectAllOnFocus(true);
        input.setFocusable(true);
        input.setFocusableInTouchMode(true);

        AlertDialog.Builder builder = new AlertDialog.Builder(this)
                .setTitle(firstRun ? "Personalise Liquid Home" : "Greeting name")
                .setMessage("What name would you like to see on your Fire TV home screen?")
                .setView(input)
                .setPositiveButton("Save", (dialog, which) -> {
                    String name = input.getText() == null ? "" : input.getText().toString().trim();
                    prefs.edit().putString(DISPLAY_NAME_KEY, name).putBoolean(NAME_SETUP_COMPLETE, true).apply();
                    if (homeGreetingView != null) {
                        homeGreetingView.finishFocusReveal();
                        homeGreetingView.setText(greetingText());
                        if (!homeAllAppsExpanded && homeViewportAnimator == null) playHomeGreeting();
                    }
                    Toast.makeText(this, name.isEmpty() ? "Greeting cleared" : "Greeting name saved", Toast.LENGTH_SHORT).show();
                });
        if (firstRun) {
            builder.setNegativeButton("Later", (dialog, which) ->
                    prefs.edit().putBoolean(NAME_SETUP_COMPLETE, true).apply());
        } else {
            builder.setNegativeButton("Cancel", null);
        }
        AlertDialog dialog = builder.create();
        dialog.setOnShowListener(ignored -> input.requestFocus());
        dialog.show();if(!firstRun)animateSettingsDialog(dialog);
    }

    private ImageView settingsBlur;
    private int settingsEpoch;
    private void updateSettingsBlur(){
        int ticket=++settingsEpoch;
        if(settingsBlur!=null){root.removeView(settingsBlur);settingsBlur=null;}
        if(!"settings".equals(page)||!(wallpaperView.getDrawable() instanceof android.graphics.drawable.BitmapDrawable))return;
        Bitmap source=((android.graphics.drawable.BitmapDrawable)wallpaperView.getDrawable()).getBitmap();
        WALLPAPER_BLUR_EXECUTOR.execute(()->{
            try{
                Bitmap low=Bitmap.createBitmap(256,144,Bitmap.Config.ARGB_8888);
                float ratio=Math.max(256f/source.getWidth(),144f/source.getHeight());
                float x=(256-source.getWidth()*ratio)/2,y=(144-source.getHeight()*ratio)/2;
                new Canvas(low).drawBitmap(source,null,new RectF(x,y,256-x,144-y),new Paint(Paint.FILTER_BITMAP_FLAG));
                boxBlur(low,4);
                mainHandler.post(()->{
                    if(ticket!=settingsEpoch||!"settings".equals(page)||isDestroyed()||isFinishing())return;
                    settingsBlur=new ImageView(this);settingsBlur.setScaleType(ImageView.ScaleType.CENTER_CROP);
                    settingsBlur.setImageBitmap(low);shadePhoto(settingsBlur,slideShade);
                    root.addView(settingsBlur,root.indexOfChild(wallpaperView)+1,new FrameLayout.LayoutParams(MATCH,MATCH));
                });
            }catch(RuntimeException|OutOfMemoryError ignored){}
        });
    }
    private final android.view.animation.DecelerateInterpolator settingsEase=new android.view.animation.DecelerateInterpolator(1.6f);
    private void enterSettings(View view){
        view.setScaleX(.94f);view.setScaleY(.91f);view.setAlpha(0f);
        view.animate().alpha(1f).scaleX(1f).scaleY(1f).setDuration(190).setInterpolator(settingsEase).start();
    }
    private void animateSettingsDialog(android.app.Dialog dialog){
        if(dialog.getWindow()!=null)enterSettings(dialog.getWindow().getDecorView());
    }
    private void focusSetting(View v,boolean focused){
        v.animate().alpha(focused?1f:.78f).translationX(focused?su(3):0)
            .setDuration(140).setInterpolator(settingsEase).start();
    }
    // Draw in content coordinates so a scrolling menu and its highlight move together.
    private final class SlidingSettings extends LinearLayout{
        final RectF shown=new RectF(),start=new RectF(),goal=new RectF();
        final android.graphics.Rect bounds=new android.graphics.Rect();
        final Paint highlight=new Paint(Paint.ANTI_ALIAS_FLAG);
        long since;
        final boolean gallery;
        SlidingSettings(boolean tiles){super(Home.this);gallery=tiles;}
        @Override protected void dispatchDraw(Canvas canvas){
            super.dispatchDraw(canvas);
            View focus=findFocus();
            if(focus==null||focus==this||focus.getWidth()==0){shown.setEmpty();return;}
            bounds.set(0,0,focus.getWidth(),focus.getHeight());
            offsetDescendantRectToMyCoords(focus,bounds);
            long now=android.os.SystemClock.uptimeMillis();
            if(shown.isEmpty()){
                goal.set(bounds);shown.set(goal);start.set(goal);since=now-165;
            }else if(goal.left!=bounds.left||goal.top!=bounds.top||goal.right!=bounds.right||goal.bottom!=bounds.bottom){
                start.set(shown);goal.set(bounds);since=now;
            }
            float t=settingsEase.getInterpolation(Math.min(1f,(now-since)/165f));
            shown.set(start.left+(goal.left-start.left)*t,start.top+(goal.top-start.top)*t,
                start.right+(goal.right-start.right)*t,start.bottom+(goal.bottom-start.bottom)*t);
            if(now-since<165)postInvalidateOnAnimation();
            float r=dp(gallery?15:13);
            highlight.setStyle(Paint.Style.FILL);highlight.setColor(gallery?0x12ffffff:0x35ffffff);
            canvas.drawRoundRect(shown,r,r,highlight);
            if(gallery){
                highlight.setStyle(Paint.Style.STROKE);highlight.setStrokeWidth(dp(2));highlight.setColor(Color.WHITE);
                canvas.drawRoundRect(shown,r,r,highlight);
            }
        }
        @Override public void requestChildFocus(View child,View focused){super.requestChildFocus(child,focused);invalidate();}
        @Override public void clearChildFocus(View child){super.clearChildFocus(child);invalidate();}
    }

    private void buildSettings() {
        LinearLayout column = pageColumn(); column.addView(pageTitle("Settings", "Personalise your home screen"));
        column.setBackgroundColor(0x67000000);
        LinearLayout list = new SlidingSettings(false); list.setOrientation(LinearLayout.VERTICAL);
        LinearLayout body = new LinearLayout(this);
        body.setClipChildren(false);
        list.setClipChildren(false);
        list.setClipToPadding(false);
        body.setGravity(Gravity.CENTER_VERTICAL);
        column.addView(body, new LinearLayout.LayoutParams(MATCH, 0, 1));
        body.addView(list, new LinearLayout.LayoutParams(0, WRAP, .42f));
        FrameLayout previewHost = new FrameLayout(this);
        body.addView(previewHost, new LinearLayout.LayoutParams(0, WRAP, .58f));
        LinearLayout sample = new LinearLayout(this);
        sample.setOrientation(LinearLayout.VERTICAL);
        sample.setGravity(Gravity.CENTER);
        sample.setPadding(dp(14), dp(14), dp(14), dp(8));
        sample.setBackground(themePanel(false,18));
        themedPanels.add(sample);
        FrameLayout.LayoutParams panel = new FrameLayout.LayoutParams(dp(312), WRAP, Gravity.CENTER);
        panel.bottomMargin = dp(9);
        previewHost.addView(sample, panel);
        List<AppItem> examples = favorites.isEmpty() ? apps : favorites;
        LinearLayout examplesRow = new LinearLayout(this);
        examplesRow.setGravity(Gravity.CENTER);
        for (int i = 0; i < Math.min(2, examples.size()); i++) {
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dp(128), dp(72));
            lp.setMargins(dp(6), 0, dp(6), 0);
            RoundedTileArtView tile = new RoundedTileArtView(examples.get(i), dp(12));
            examplesRow.addView(tile, lp);
            if (i == 0) tile.focusLogo(true);
        }
        sample.addView(examplesRow, new LinearLayout.LayoutParams(MATCH, WRAP));
        addSettingsAction(list, "Greeting name", "Choose the name shown on your home screen", "R", () -> promptForGreetingName(false));
        addSettingsAction(list, "App Animation", getAnimationProfileDescription(), "▶", this::showAnimationProfilePicker);
        addSettingsAction(list, "Icon Style", STYLES[iconStyle], "●", () -> {
            PhotoMenu choice=new PhotoMenu("Icon Style");
            for(int j=0;j<STYLES.length;j++){
                int which=j;
                choice.row(STYLES[which],which==iconStyle?"✓":"",()->{
                    iconStyle=which;
                    prefs.edit().putInt("icon_style",which).apply();
                    readTransparency();refreshGlass(root);
                    choice.box.dismiss();showPage("settings");
                    pageHost.post(()->{if(backgroundAction!=null)((LinearLayout)backgroundAction.getParent()).getChildAt(2).requestFocus();});
                });
            }
            choice.open(iconStyle);
        });
        android.widget.SeekBar slider = new android.widget.SeekBar(this);
        themeMeter=slider;slider.setMax(18);
        slider.setProgress(transparency / 5);
        slider.setFocusable(false);
        slider.setThumbTintList(android.content.res.ColorStateList.valueOf(luminous));
        slider.setProgressTintList(android.content.res.ColorStateList.valueOf(accent));
        slider.setOnTouchListener((v,e) -> true);
        LinearLayout meter = new LinearLayout(this);
        meter.setGravity(Gravity.CENTER_VERTICAL);
        meter.addView(slider, new LinearLayout.LayoutParams(0, WRAP, 1));
        TextView value = text(transparency + "%", 16, Color.WHITE, Typeface.DEFAULT);
        value.setGravity(Gravity.CENTER);
        meter.addView(value, new LinearLayout.LayoutParams(dp(54), WRAP));
        sample.addView(meter, new LinearLayout.LayoutParams(MATCH, dp(40)));
        addSettingsAction(list, "Icon Transparency", "Use left and right to adjust", "◑", () -> {});
        View control = list.getChildAt(list.getChildCount()-1);
        control.setOnKeyListener((v,key,event) -> {
            int step = key == KeyEvent.KEYCODE_DPAD_LEFT ? -5 : key == KeyEvent.KEYCODE_DPAD_RIGHT ? 5 : 0;
            if (step == 0) return false;
            if (event.getAction() == KeyEvent.ACTION_DOWN) {
                transparency = Math.max(0, Math.min(90, transparency + step));
                prefs.edit().putInt("glass_" + iconStyle, transparency).apply();
                slider.setProgress(transparency / 5);
                value.setText(transparency + "%");
                refreshGlass(root);
            }
            return true;
        });
        addSettingsAction(list, "Background", "Gallery, slideshow and adaptive colours", "◐", () -> photoSettings(0));
        backgroundAction=list.getChildAt(list.getChildCount()-1);
        addSettingsAction(list, "Amazon Home", "Return to the original Fire TV home screen", "⌂", this::openAmazonHome);
        enterSettings(body);
        pageHost.addView(column, new LinearLayout.LayoutParams(MATCH, MATCH));
    }

    private boolean isClassicAnimationProfile() {
        return prefs != null && prefs.getBoolean(ANIMATION_PROFILE_KEY, false);
    }

    private String getAnimationProfileDescription() {
        return isClassicAnimationProfile() ? "Previous: orbit tilt and lift" : "Current: counterflow focus effect";
    }

    private void showAnimationProfilePicker() {
        final String[] options = {"Current — counterflow focus effect", "Previous — orbit tilt and lift"};
        PhotoMenu menu=new PhotoMenu("App Animation");
        int current=isClassicAnimationProfile()?1:0;
        for(int i=0;i<options.length;i++){
            int index=i;
            menu.row(options[i],index==current?"✓":"",()->{
                prefs.edit().putBoolean(ANIMATION_PROFILE_KEY,index==1).apply();
                menu.box.dismiss();
                if("settings".equals(page)){
                    showPage("settings");
                    pageHost.post(()->{if(backgroundAction!=null)((LinearLayout)backgroundAction.getParent()).getChildAt(1).requestFocus();});
                }
            });
        }
        menu.open(current);
    }

    private void readTransparency() {
        transparency = prefs.getInt("glass_" + iconStyle, DEFAULT_GLASS[iconStyle]);
    }

    private int getFocusEffectColor() { return accent; }

    // Give the outer background more influence than bright subjects in the centre.
    private int[] extracted = {0xffcad6df};
    private int slideShade;
    private static int[] backdropColors(int[] pixels) {
        float[] votes = new float[24], hsv = new float[3];
        for(int i=0;i<pixels.length;i++){
            int x=i%40, y=i/40;
            Color.colorToHSV(pixels[i],hsv);
            if(hsv[1]<.12f || hsv[2]<.065f) continue;
            int bin=Math.round(hsv[0]/15f)%24;
            float weight=(x<5||x>=35||y<4||y>=20 ? 4f : 1f)
                * Math.min(1f,hsv[1]*2f)*Math.min(1f,hsv[2]*6f);
            // A quiet region spanning several samples is better evidence of the backdrop
            // than highlights or patterned foreground objects.
            int consistent=0;
            for(int dy=-2;dy<=2;dy++)for(int dx=-2;dx<=2;dx++){
                if(x+dx<0||x+dx>=40||y+dy<0||y+dy>=24)continue;
                int a=pixels[i],b=pixels[i+dy*40+dx];
                if(Math.abs((a>>16&255)-(b>>16&255))+Math.abs((a>>8&255)-(b>>8&255))
                     +Math.abs((a&255)-(b&255))<40)consistent++;
            }
            weight*=.2f+consistent*consistent/55f;
            votes[bin]+=weight;
            votes[(bin+23)%24]+=weight*.35f;
            votes[(bin+1)%24]+=weight*.35f;
        }
        int[] colors=new int[4]; int count=0;
        while(count<3){
            int best=0;
            for(int j=1;j<24;j++) if(votes[j]>votes[best]) best=j;
            if(votes[best]<12) break;
            colors[count++]=Color.HSVToColor(new float[]{best*15f,.74f,.94f});
            for(int d=-2;d<=2;d++) votes[(best+d+24)%24]=0;
        }
        colors[count++]=0xffdbe3eb;
        return Arrays.copyOf(colors,count);
    }
    private int themeTint(){
        int c=prefs.getInt("tone."+selectedWallpaper(),extracted[0]);
        if(!prefs.getBoolean("adaptive",true)) c=prefs.getInt("fixedTint",0xffdae1ec);
        float[] hsv=new float[3];Color.colorToHSV(c,hsv);
        hsv[1]=Math.min(.85f,hsv[1]*prefs.getInt("strength",65)/100f);
        hsv[2]=Math.max(.8f,hsv[2]);
        return Color.HSVToColor(hsv);
    }
    private void updatePalette(String key){
        if(!(wallpaperView.getDrawable() instanceof android.graphics.drawable.BitmapDrawable)) return;
        Bitmap b=((android.graphics.drawable.BitmapDrawable)wallpaperView.getDrawable()).getBitmap();
        int[] pixels=new int[960];float light=0;
        for(int i=0;i<960;i++){
            int c=pixels[i]=b.getPixel((i%40)*b.getWidth()/40,(i/40)*b.getHeight()/24);
            light+=.2126f*Color.red(c)+.7152f*Color.green(c)+.0722f*Color.blue(c);
        }
        extracted=backdropColors(pixels);
        slideShade=Math.round(255f*Math.max(0f,1f-108f/Math.max(1f,light/960f)));
        shadePhoto(wallpaperView,slideShade);if("settings".equals(page))updateSettingsBlur();
        applyTint(themeTint());
    }
    private void shadePhoto(ImageView view,int amount){
        if(amount==0) view.clearColorFilter();
        else view.setColorFilter(Color.argb(amount,0,0,0),android.graphics.PorterDuff.Mode.SRC_ATOP);
    }
    private void applyTint(int color){
        accent=color;
        glassBase=Color.rgb(Color.red(color)/5,Color.green(color)/5,Color.blue(color)/5);
        luminous=Color.rgb(164+Color.red(color)/3,164+Color.green(color)/3,164+Color.blue(color)/3);
        refreshGlass(root);
    }

    private static final int[] seconds={30,60,300,900,1800,3600,86400};
    private static final int[] fadeMs={500,1000,1500,2000,3000};
    private static final String[] periods={"Any time","Morning   06–12","Afternoon   12–17","Evening   17–22","Night   22–06"};
    private int period(){
        if(!prefs.getBoolean("schedule",false))return 0;
        int h=Calendar.getInstance().get(Calendar.HOUR_OF_DAY);
        return h<6||h>=22?4:h<12?1:h<17?2:3;
    }
    private List<String> collection(){
        List<String> names=new ArrayList<>();names.add(BUILTIN);
        File[] files=wallpaperDir().listFiles();
        if(files!=null){
            Arrays.sort(files,(a,b)->a.getName().compareToIgnoreCase(b.getName()));
            for(File f:files) if(isImage(f)&&!BUILTIN.equalsIgnoreCase(f.getName())) names.add(f.getName());
        }
        return names;
    }
    private List<String> chosenSlides(int p){
        List<String> all=collection();
        for(int slot:new int[]{p,0}){
            java.util.Set<String> picks=prefs.getStringSet("picks"+slot,null);
            if(picks==null)continue;
            List<String> available=new ArrayList<>(all);
            available.retainAll(picks);
            if(!available.isEmpty())return available;
        }
        return all;
    }
    private long dueAt,lastInput,awayAt;
    private int lastPeriod=-1;
    private ImageView previousPhoto;
    private ValueAnimator photoFade;
    private boolean slideBusy;
    private long nowSlide(){return android.os.SystemClock.elapsedRealtime();}
    private boolean slideReady(){
        return !homeHasPaused && "home".equals(page) && hasWindowFocus() &&
            !homeAllAppsExpanded && !movingMainRowApp && homeViewportAnimator==null && nowSlide()-lastInput>3500;
    }
    private void armSlide(){
        mainHandler.removeCallbacks(slideTick);
        dueAt=nowSlide()+1000L*seconds[prefs.getInt("interval",2)];
        if(!homeHasPaused&&prefs.getBoolean("slides",false))mainHandler.postDelayed(slideTick,1200);
    }
    private final Runnable slideTick=new Runnable(){
        public void run(){
            if(homeHasPaused||!prefs.getBoolean("slides",false))return;
            int p=period();
            if(slideReady()&&!slideBusy&&wallpaperLoadingKey==null&&photoFade==null){
                if(lastPeriod!=p||nowSlide()>=dueAt){
                    boolean boundary=lastPeriod!=p;
                    lastPeriod=p;
                    if(!boundary||nowSlide()>=dueAt||!chosenSlides(p).contains(selectedWallpaper())) advancePhoto(false);
                }
            }
            mainHandler.postDelayed(this,Math.min(15000L,Math.max(1500L,dueAt-nowSlide())));
        }
    };
    private void resumeSlides(boolean returning){
        long saved=dueAt;
        armSlide();
        if(returning&&awayAt!=0){
            dueAt=prefs.getBoolean("onReturn",true)&&nowSlide()-awayAt>3000?
                nowSlide()+2000:saved+nowSlide()-awayAt;
        }
    }
    private static List<String> playOrder(List<String> pool,String current,boolean shuffle,HashSet<String> seen){
        List<String> queue=new ArrayList<>(pool);
        if(shuffle){
            seen.retainAll(pool);seen.add(current);
            queue.removeAll(seen);
            if(queue.isEmpty()){
                seen.clear();queue.addAll(pool);
            }
            Collections.shuffle(queue);
        }else Collections.rotate(queue,-(queue.indexOf(current)+1));
        queue.remove(current);
        return queue;
    }
    private void advancePhoto(boolean manual){
        if(slideBusy||wallpaperLoadingKey!=null)return;
        finishSlide();
        int p=period();
        String seenKey="slideSeen"+p;
        HashSet<String> seen=new HashSet<>(prefs.getStringSet(seenKey,Collections.<String>emptySet()));
        List<String> queue=playOrder(chosenSlides(p),selectedWallpaper(),prefs.getBoolean("shuffle",true),seen);
        dueAt=nowSlide()+1000L*seconds[prefs.getInt("interval",2)];
        if(queue.isEmpty()){
            if(manual)Toast.makeText(this,"Select another wallpaper to rotate",Toast.LENGTH_SHORT).show();
            return;
        }
        slideBusy=true;
        int ticket=++wallpaperImageGeneration;
        int w=getResources().getDisplayMetrics().widthPixels,h=getResources().getDisplayMetrics().heightPixels;
        File folder=wallpaperDir();
        WALLPAPER_IMAGE_EXECUTOR.execute(()->{
            for(String name:queue){
                File f=new File(folder,name);
                Bitmap loaded=null;
                if(!BUILTIN.equals(name)){
                    try {loaded=decodeImage(f,w,h);}
                    catch(RuntimeException|OutOfMemoryError bad){continue;}
                    if(loaded==null)continue;
                }
                final Bitmap image=loaded;
                mainHandler.post(()->{
                    if(ticket!=wallpaperImageGeneration)return;
                    slideBusy=false;
                    if(!manual&&(!slideReady()||!prefs.getBoolean("slides",false)||period()!=p)){
                        dueAt=nowSlide()+1500;return;
                    }
                    seen.add(name);
                    prefs.edit().putStringSet(seenKey,seen).putString("wallpaper",name).apply();
                    renderSlide(image,name);
                    if(manual)Toast.makeText(this,BUILTIN.equals(name)?"Doom":name,Toast.LENGTH_SHORT).show();
                });
                return;
            }
            mainHandler.post(()->{
                if(ticket!=wallpaperImageGeneration)return;
                slideBusy=false;
                prefs.edit().remove(seenKey).apply();
                if(manual)Toast.makeText(this,"No readable images in this selection",Toast.LENGTH_SHORT).show();
            });
        });
    }
    private void finishSlide(){
        if(photoFade!=null)photoFade.end();
    }
    private void renderSlide(Bitmap image,String name){
        int mode=prefs.getInt("transition",2),before=accent;
        if(wallpaperView.getDrawable()==null||wallpaperView.getDrawable().getConstantState()==null)mode=0;
        final int effect=mode;
        if(mode!=0){
            previousPhoto=new ImageView(this);
            previousPhoto.setScaleType(ImageView.ScaleType.CENTER_CROP);
            previousPhoto.setImageDrawable(wallpaperView.getDrawable().getConstantState().newDrawable(getResources()).mutate());
            shadePhoto(previousPhoto,slideShade);
            root.addView(previousPhoto,root.indexOfChild(wallpaperView)+1,new FrameLayout.LayoutParams(MATCH,MATCH));
        }
        if(image==null)wallpaperView.setImageResource(R.drawable.doom);
        else wallpaperView.setImageBitmap(image);
        wallpaperRenderKey=image==null?BUILTIN:null;
        updatePalette(name);
        if(mode==0)return;
        int after=accent;
        applyTint(before);
        if(mode==1)wallpaperView.setAlpha(0f);
        photoFade=ValueAnimator.ofFloat(0f,1f);
        photoFade.setDuration(fadeMs[prefs.getInt("fadeTime",2)]);
        android.animation.ArgbEvaluator blend=new android.animation.ArgbEvaluator();
        photoFade.addUpdateListener(a->{
            float t=(Float)a.getAnimatedValue();
            previousPhoto.setAlpha(effect==1?Math.max(0,1-2*t):1-t);
            if(effect==1)wallpaperView.setAlpha(Math.max(0,2*t-1));
            int step=Math.round(t*24);
            int tint=(Integer)blend.evaluate(step/24f,before,after);
            if(tint!=accent)applyTint(tint);
        });
        photoFade.addListener(new android.animation.AnimatorListenerAdapter(){
            @Override public void onAnimationEnd(android.animation.Animator a){
                root.removeView(previousPhoto);previousPhoto=null;photoFade=null;
                wallpaperView.setAlpha(1f);applyTint(after);
            }
        });
        photoFade.start();
    }

    private View backgroundAction;
    private final List<View> themedPanels=new ArrayList<>();
    private android.widget.SeekBar themeMeter;
    private GradientDrawable themePanel(boolean focused,int radius){
        int base=focused&&iconStyle==1?iconGlassFocusColor():glassBase;
        int alpha=Math.round(2.55f*(100-transparency));
        GradientDrawable panel=round((base&0xffffff)|(alpha<<24),dp(radius));
        panel.setStroke(dp(focused?2.5f:1.3f),((focused?luminous:accent)&0xffffff)
            |(focused?0xff000000:iconStyle==2?0xa0000000:0x65000000));
        return panel;
    }
    private void updateSettingsTheme(){
        for(View v:themedPanels){
            v.setBackground(themePanel(false,18));
            if(v instanceof GlassCard)((GlassCard)v).setAmbientColor(accent);
        }
        if(themeMeter!=null){
            themeMeter.setThumbTintList(android.content.res.ColorStateList.valueOf(luminous));
            themeMeter.setProgressTintList(android.content.res.ColorStateList.valueOf(accent));
        }
        if(wallMenu!=null&&wallMenu.box.isShowing())wallMenu.paintRows();
    }
    private android.graphics.drawable.Drawable menuSurface(){
        return new android.graphics.drawable.LayerDrawable(new android.graphics.drawable.Drawable[]{
            round(0x9c06080d,dp(22)),themePanel(false,22)});
    }
    private PhotoMenu wallMenu;
    private final class PhotoMenu {
        final android.app.Dialog box=new android.app.Dialog(Home.this,android.R.style.Theme_Material_Dialog_NoActionBar);
        final LinearLayout rows=new SlidingSettings(false);
        final ScrollView scroller=new ScrollView(Home.this);
        final String title;
        boolean slidesPanel;
        LinearLayout surface;
        void paintRows(){
            surface.setBackground(menuSurface());
            for(int i=0;i<rows.getChildCount();i++){
                View row=rows.getChildAt(i);row.setBackground(themePanel(false,13));
            }
        }
        PhotoMenu(String label){
            title=label;
            rows.setOrientation(LinearLayout.VERTICAL);
            scroller.addView(rows);
            scroller.setVerticalScrollBarEnabled(false);
            LinearLayout body=new LinearLayout(Home.this);
            body.setOrientation(LinearLayout.VERTICAL);
            surface=body;body.setBackground(menuSurface());body.setPadding(dp(22),dp(16),dp(22),dp(16));
            body.addView(text(title,23,Color.WHITE,Typeface.DEFAULT_BOLD),new LinearLayout.LayoutParams(MATCH,dp(44)));
            body.addView(scroller,new LinearLayout.LayoutParams(MATCH,WRAP));
            box.setContentView(body);
        }
        void row(String label,String value,Runnable action){
            TextView line=text(label,16,Color.WHITE,Typeface.DEFAULT);
            line.setGravity(Gravity.CENTER_VERTICAL);
            line.setSingleLine(true);
            line.setPadding(dp(14),0,dp(14),0);
            line.setFocusable(true);
            line.setText(value.isEmpty()?label:label+"     ·     "+value);
            disablePlatformFocusHighlight(line);line.setAlpha(.78f);line.setBackground(themePanel(false,13));line.setShadowLayer(dp(3),0,1,Color.BLACK);
            line.setOnFocusChangeListener((v,f)->{
                line.setTextColor(f?luminous:Color.WHITE);
                focusSetting(line,f);
            });
            line.setOnClickListener(v->action.run());
            LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(MATCH,dp(43));lp.bottomMargin=dp(5);
            rows.addView(line,lp);
        }
        void toggle(String label,String key,boolean def){
            boolean on=prefs.getBoolean(key,def);
            row(label,on?"On":"Off",()->{
                prefs.edit().putBoolean(key,!on).apply();
                if(key.equals("adaptive"))applyTint(themeTint());
                if(key.equals("schedule")||key.equals("slides"))lastPeriod=-1;
                reload();
            });
        }
        void reload(){
            int pos=rows.indexOfChild(rows.getFocusedChild());
            box.dismiss();armSlide();if(slidesPanel)slideSettings(Math.max(0,pos));else photoSettings(Math.max(0,pos));
        }
        void option(String label,String key,int def,String... options){
            int idx=prefs.getInt(key,def);
            row(label,options[idx],()->{
                PhotoMenu choice=new PhotoMenu(label);
                for(int j=0;j<options.length;j++){
                    int i=j;
                    choice.row(options[i],i==idx?"✓":"",()->{
                        prefs.edit().putInt(key,i).apply();choice.box.dismiss();reload();
                    });
                }
                choice.open(idx);
            });
        }
        void open(int pos){
            box.getWindow().setWindowAnimations(0);box.show();enterSettings(surface);
            box.getWindow().setDimAmount(.74f);
            box.getWindow().setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(Color.TRANSPARENT));
            box.getWindow().setLayout(Math.min(dp(535),getResources().getDisplayMetrics().widthPixels*9/10),WRAP);
            rows.getChildAt(Math.min(pos,rows.getChildCount()-1)).requestFocus();
        }
    }
    private void photoSettings(int pos){
        warmTiles();
        PhotoMenu m=new PhotoMenu("Wallpaper & theme");
        m.row("Browse & transfer","Gallery",()->{m.box.dismiss();showPage("background");});
        wallMenu=m;
        m.box.setOnDismissListener(d->{if(wallMenu==m)wallMenu=null;});
        m.row("Slideshow",prefs.getBoolean("slides",false)?"On   ›":"Off   ›",()->{m.box.dismiss();slideSettings(0);});
        m.toggle("Adaptive theme","adaptive",true);
        m.row(prefs.getBoolean("adaptive",true)?"This wallpaper’s colour":"Fixed colour","Choose",this::pickTone);
        m.row("Colour intensity","Adjust",this::adjustStrength);
        m.open(pos);
    }
    private void slideSettings(int pos){
        PhotoMenu m=new PhotoMenu("Slideshow");
        m.slidesPanel=true;
        m.box.setOnCancelListener(d->{if("settings".equals(page)&&!isFinishing())photoSettings(1);});
        m.toggle("Automatic rotation","slides",false);
        m.row("Choose wallpapers","Select photos",()->pickSlides(0));
        if(prefs.getBoolean("slides",false)){
            m.option("Change every","interval",2,"30 seconds","1 minute","5 minutes","15 minutes","30 minutes","1 hour","Daily");
            m.toggle("Shuffle without repeats","shuffle",true);
            m.option("Transition","transition",2,"Instant","Fade through black","Crossfade");
            if(prefs.getInt("transition",2)!=0)m.option("Duration","fadeTime",2,"0.5 s","1 s","1.5 s","2 s","3 s");
            m.toggle("Change on return Home","onReturn",true);
            m.toggle("Time of day collections","schedule",false);
            if(prefs.getBoolean("schedule",false)){
                for(int i=1;i<=4;i++){
                    final int slot=i;
                    m.row(periods[i],"Select photos",()->pickSlides(slot));
                }
            }
            m.row("Next wallpaper","Show on Home",()->{
                m.box.dismiss();showPage("home");advancePhoto(true);
            });
        }
        m.open(pos);
    }
    private void adjustStrength(){
        android.widget.SeekBar bar=new android.widget.SeekBar(this);
        bar.setMax(100);bar.setKeyProgressIncrement(5);bar.setProgress(prefs.getInt("strength",65));
        AlertDialog d=new AlertDialog.Builder(this).setTitle("Colour intensity   "+bar.getProgress()+"%")
            .setView(bar).setPositiveButton("Done",null).create();
        bar.setOnSeekBarChangeListener(new android.widget.SeekBar.OnSeekBarChangeListener(){
            public void onProgressChanged(android.widget.SeekBar v,int n,boolean user){
                d.setTitle("Colour intensity   "+n+"%");
                prefs.edit().putInt("strength",n).apply();applyTint(themeTint());
            }
            public void onStartTrackingTouch(android.widget.SeekBar v){}
            public void onStopTrackingTouch(android.widget.SeekBar v){}
        });
        d.show();animateSettingsDialog(d);bar.requestFocus();
    }
    private void pickTone(){
        boolean auto=prefs.getBoolean("adaptive",true);
        String key=auto?"tone."+selectedWallpaper():"fixedTint";
        PhotoMenu m=new PhotoMenu(auto?"Current wallpaper":"Fixed theme");
        m.row(auto?"Automatic":"Default","",()->{
            prefs.edit().remove(key).apply();applyTint(themeTint());m.box.dismiss();
        });
        for(int color:extracted){
            String hex=String.format(Locale.US,"#%06X",color&0xffffff);
            m.row(hex,prefs.getInt(key,0)==color?"Selected":"",()->{
                prefs.edit().putInt(key,color).apply();applyTint(themeTint());m.box.dismiss();
            });
            TextView t=(TextView)m.rows.getChildAt(m.rows.getChildCount()-1);
            GradientDrawable chip=round(color,dp(12));chip.setBounds(0,0,dp(28),dp(24));
            t.setCompoundDrawables(chip,null,null,null);t.setCompoundDrawablePadding(dp(12));
        }
        m.row("Custom colour","#RRGGBB",()->{
            android.widget.EditText field=new android.widget.EditText(this);field.setHint("#75B99A");
            AlertDialog custom=new AlertDialog.Builder(this).setTitle("Enter a hex colour").setView(field)
              .setPositiveButton("Save",(d,i)->{
                String s=field.getText().toString().trim();
                if(!s.matches("#?[0-9A-Fa-f]{6}")){Toast.makeText(this,"Use six hex digits",Toast.LENGTH_SHORT).show();return;}
                prefs.edit().putInt(key,Color.parseColor(s.startsWith("#")?s:"#"+s)).apply();
                applyTint(themeTint());m.box.dismiss();
              }).setNegativeButton("Cancel",null).show();animateSettingsDialog(custom);
        });
        m.open(0);
    }
    private void pickSlides(int slot){ new SlidePicker(slot).open(); }

    private final class SlidePicker {
        final int slot;
        final String key;
        final List<String> items=collection();
        final HashSet<String> checked;
        final android.app.Dialog box=new android.app.Dialog(Home.this,android.R.style.Theme_Material_NoActionBar_Fullscreen){
            @Override public void onBackPressed(){finishSelection();}
        };
        final TextView count=text("",15,luminous,Typeface.DEFAULT_BOLD);
        final TextView hint=text("",14,0xffdfE4ea,Typeface.DEFAULT);
        final FrameLayout[] cards=new FrameLayout[8];
        final ImageView[] photos=new ImageView[8];
        final TextView[] ticks=new TextView[8], status=new TextView[8];
        final LinearLayout actions=new LinearLayout(Home.this);
        int offset;
        boolean inherit;
        SlidePicker(int p){
            slot=p;key="picks"+p;
            inherit=!prefs.contains(key);
            checked=new HashSet<>(prefs.getStringSet(key,new HashSet<>(p==0?items:chosenSlides(0))));
            checked.retainAll(items);
        }
        void persist(){
            if(checked.isEmpty())return;
            android.content.SharedPreferences.Editor edit=prefs.edit().remove("slideSeen"+slot);
            if(inherit)edit.remove(key);
            else edit.putStringSet(key,new HashSet<>(checked));
            if(slot==0)for(int i=1;i<=4;i++)if(!prefs.contains("picks"+i))edit.remove("slideSeen"+i);
            edit.apply();lastPeriod=-1;
        }
        void finishSelection(){
            if(checked.isEmpty())Toast.makeText(Home.this,"Previous selection kept",Toast.LENGTH_SHORT).show();
            box.dismiss();
        }
        void button(String title,Runnable run){
            TextView b=text(title,15,Color.WHITE,Typeface.DEFAULT_BOLD);
            b.setGravity(Gravity.CENTER);b.setSingleLine(true);b.setFocusable(true);
            b.setOnClickListener(v->run.run());
            b.setBackground(themePanel(false,14));
            b.setOnFocusChangeListener((v,f)->{
                focusSetting(b,f);
                b.setTextColor(f?luminous:Color.WHITE);
            });
            LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,MATCH,1);lp.setMargins(dp(5),0,dp(5),0);
            actions.addView(b,lp);
        }
        void updateMarks(){
            count.setText(checked.size()+" of "+items.size()+" selected     ·     "+(offset/8+1)+" / "+((items.size()+7)/8));
            hint.setText(checked.isEmpty()?"Select a photo or undo to keep the last selection":
                "OK to select    ·    Hold OK to preview    ·    Back saves");
            for(int i=0;i<8&&offset+i<items.size();i++){
                boolean selected=checked.contains(items.get(offset+i));
                ticks[i].setText(selected?"✓":"");
                ticks[i].setTextColor(Color.BLACK);
                GradientDrawable circle=round(selected?luminous:0x88000000,dp(15));
                circle.setStroke(dp(1.5f),selected?accent:0xdcffffff);
                ticks[i].setBackground(circle);
                photos[i].setAlpha(selected?1f:.49f);
                cards[i].setContentDescription(items.get(offset+i)+(selected?", selected":", excluded"));
            }
        }
        void display(int pageIndex){
            offset=8*pageIndex;
            for(int i=0;i<8;i++){
                boolean present=offset+i<items.size();
                cards[i].setVisibility(present?View.VISIBLE:View.INVISIBLE);
                photos[i].setTag(null);photos[i].setImageDrawable(null);
                if(!present)continue;
                String name=items.get(offset+i);
                status[i].setText("Loading…");
                fetchTile(photos[i],status[i],name);
            }
            updateMarks();
            cards[0].requestFocus();
        }
        void preview(String name,ImageView thumb){
            android.app.Dialog full=new android.app.Dialog(Home.this,android.R.style.Theme_Material_NoActionBar_Fullscreen);
            ImageView view=new ImageView(Home.this);view.setScaleType(ImageView.ScaleType.CENTER_CROP);
            view.setImageDrawable(thumb.getDrawable());
            view.setFocusable(true);view.setOnClickListener(v->full.dismiss());
            full.setContentView(view);full.show();enterSettings(view);view.requestFocus();
            WALLPAPER_IMAGE_EXECUTOR.execute(()->{
                Bitmap image=samplePhoto(name,1280,720);
                mainHandler.post(()->{if(full.isShowing()&&image!=null)view.setImageBitmap(image);});
            });
        }
        void addCard(LinearLayout row,int i){
            FrameLayout card=cards[i]=new FrameLayout(Home.this);
            card.setFocusable(true);card.setClickable(true);disablePlatformFocusHighlight(card);
            card.setBackground(round(0xff141b22,dp(15)));card.setClipToOutline(true);
            TextView state=status[i]=text("",13,Color.WHITE,Typeface.DEFAULT);
            state.setGravity(Gravity.CENTER);card.addView(state,new FrameLayout.LayoutParams(MATCH,MATCH));
            ImageView photo=photos[i]=new ImageView(Home.this);photo.setScaleType(ImageView.ScaleType.CENTER_CROP);
            card.addView(photo,new FrameLayout.LayoutParams(MATCH,MATCH));
            TextView mark=ticks[i]=text("",17,Color.WHITE,Typeface.DEFAULT_BOLD);mark.setGravity(Gravity.CENTER);
            FrameLayout.LayoutParams tl=new FrameLayout.LayoutParams(dp(26),dp(26),Gravity.RIGHT|Gravity.TOP);
            tl.rightMargin=tl.topMargin=dp(10);card.addView(mark,tl);
            card.setOnFocusChangeListener((v,f)->{
                GradientDrawable edge=round(Color.TRANSPARENT,dp(15));
                edge.setStroke(dp(1),0x55ffffff);
                card.setForeground(edge);
            });
            card.setOnClickListener(v->{
                String name=items.get(offset+i);
                if(checked.size()==1&&checked.contains(name)){
                    Toast.makeText(Home.this,"Keep at least one wallpaper selected",Toast.LENGTH_SHORT).show();return;
                }
                if(!checked.add(name))checked.remove(name);
                inherit=false;persist();updateMarks();
            });
            card.setOnLongClickListener(v->{preview(items.get(offset+i),photo);return true;});
            LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,MATCH,1);
            lp.setMargins(dp(6),dp(6),dp(6),dp(6));row.addView(card,lp);
        }
        void open(){
            LinearLayout body=new SlidingSettings(true);body.setOrientation(LinearLayout.VERTICAL);
            body.setPadding(dp(36),dp(22),dp(36),dp(24));
            body.setBackground(new GradientDrawable(GradientDrawable.Orientation.TL_BR,new int[]{glassBase,0xff0a0c11,0xff101419}));
            LinearLayout top=new LinearLayout(Home.this);top.setGravity(Gravity.CENTER_VERTICAL);
            top.addView(text(slot==0?"Choose wallpapers":periods[slot],28,Color.WHITE,Typeface.DEFAULT_BOLD),new LinearLayout.LayoutParams(0,WRAP,1));
            top.addView(count);body.addView(top,new LinearLayout.LayoutParams(MATCH,dp(45)));
            body.addView(hint,new LinearLayout.LayoutParams(MATCH,dp(32)));
            for(int r=0;r<2;r++){
                LinearLayout row=new LinearLayout(Home.this);
                for(int c=0;c<4;c++)addCard(row,r*4+c);
                body.addView(row,new LinearLayout.LayoutParams(MATCH,0,1));
            }
            if(items.size()>8){
                button("Previous",()->display(offset==0?(items.size()-1)/8:offset/8-1));
                button("Next",()->display(offset+8>=items.size()?0:offset/8+1));
            }
            button(slot==0?"Use all":"Use main",()->{
                checked.clear();checked.addAll(slot==0?items:chosenSlides(0));inherit=true;persist();updateMarks();
            });
            button("Clear / Undo",()->{
                if(checked.isEmpty()){
                    inherit=!prefs.contains(key);checked.addAll(chosenSlides(slot));
                }else checked.clear();
                updateMarks();
            });
            button("Save & close",()->{
                if(checked.isEmpty()){Toast.makeText(Home.this,"Choose a photo or undo",Toast.LENGTH_SHORT).show();return;}
                finishSelection();
            });
            LinearLayout.LayoutParams bar=new LinearLayout.LayoutParams(MATCH,dp(46));bar.topMargin=dp(12);
            body.addView(actions,bar);
            box.setContentView(body);box.show();enterSettings(body);
            box.getWindow().setLayout(MATCH,MATCH);
            display(0);
        }
    }

    private Bitmap samplePhoto(String name,int w,int h){
        File file=new File(wallpaperDir(),name);
        boolean built=BUILTIN.equals(name);
        BitmapFactory.Options o=new BitmapFactory.Options();o.inScaled=false;o.inJustDecodeBounds=true;
        try{
            if(built)BitmapFactory.decodeResource(getResources(),R.drawable.doom,o);
            else BitmapFactory.decodeFile(file.getPath(),o);
            if(o.outWidth<=0||o.outHeight<=0)return null;
            o.inJustDecodeBounds=false;o.inSampleSize=1;o.inPreferredConfig=Bitmap.Config.RGB_565;
            while((o.outWidth/o.inSampleSize>2*w||o.outHeight/o.inSampleSize>2*h)
                    &&o.inSampleSize<32768)o.inSampleSize*=2;
            Bitmap b=built?BitmapFactory.decodeResource(getResources(),R.drawable.doom,o):BitmapFactory.decodeFile(file.getPath(),o);
            if(b==null)return null;
            float ratio=Math.min(w/(float)b.getWidth(),h/(float)b.getHeight());
            if(ratio>=1)return b;
            Bitmap small=Bitmap.createScaledBitmap(b,Math.max(1,Math.round(b.getWidth()*ratio)),Math.max(1,Math.round(b.getHeight()*ratio)),true);
            if(small!=b)b.recycle();
            return small;
        }catch(RuntimeException|OutOfMemoryError bad){return null;}
    }
    private String thumbKey(String name){
        File f=new File(wallpaperDir(),name);
        return "thumb:"+name+":"+f.length()+":"+f.lastModified();
    }
    private Bitmap cachedPhoto(String name,String key){
        Bitmap b=WALLPAPER_THUMB_CACHE.get(key);
        if(b==null){
            b=samplePhoto(name,320,180);
            if(b!=null)WALLPAPER_THUMB_CACHE.put(key,b);
        }
        return b;
    }
    private void fetchTile(ImageView view,TextView status,String name){
        String key=thumbKey(name);view.setTag(key);
        Bitmap cached=WALLPAPER_THUMB_CACHE.get(key);
        if(cached!=null){view.setImageBitmap(cached);if(status!=null)status.setText("");return;}
        WALLPAPER_THUMB_EXECUTOR.execute(()->{
            Bitmap b=cachedPhoto(name,key);
            mainHandler.post(()->{
                if(!key.equals(view.getTag()))return;
                if(status!=null)status.setText(b==null?"Preview unavailable":"");
                if(b!=null)view.setImageBitmap(b);
            });
        });
    }
    private void warmTiles(){
        WALLPAPER_THUMB_EXECUTOR.execute(()->{
            List<String> files=collection();
            for(int i=0;i<Math.min(8,files.size());i++)cachedPhoto(files.get(i),thumbKey(files.get(i)));
        });
    }
    private void refreshGlass(View v) {
        if(v==root && "settings".equals(page))updateSettingsTheme();
        if (v instanceof GlassCard) ((GlassCard)v).refreshFocusEffectColor();
        if (v instanceof RoundedTileArtView) { ((RoundedTileArtView)v).tint(); v.invalidate(); }
        if(v instanceof TextView && "glassSettingIcon".equals(v.getTag()))((TextView)v).setTextColor(iconGlassGlyphColor());
        if (v instanceof NavGlyphView) v.invalidate();
        if (v instanceof ViewGroup) {
            ViewGroup group = (ViewGroup)v;
            for (int i=0;i<group.getChildCount();i++) refreshGlass(group.getChildAt(i));
        }
    }


    private void buildBackgrounds() {
        FrameLayout gallery = new FrameLayout(this);
        gallery.setClipChildren(false); gallery.setClipToPadding(false);
        // Full-screen preview lives only on this page; preferences are untouched until SELECT.
        galleryPreviewBack = new ImageView(this);
        galleryPreviewFront = new ImageView(this);
        for (ImageView layer : new ImageView[] {galleryPreviewBack, galleryPreviewFront}) {
            layer.setScaleType(ImageView.ScaleType.CENTER_CROP);
            layer.setAlpha(0f); layer.setFocusable(false);
            gallery.addView(layer, new FrameLayout.LayoutParams(MATCH, MATCH));
        }
        View shade = new View(this);
        shade.setBackground(new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                new int[] {0x96000000, 0x10000000, 0x08000000, 0xED000000}));
        gallery.addView(shade, new FrameLayout.LayoutParams(MATCH, MATCH));
        View heading = pageTitle("Background", "Explore and personalize your home screen.");
        FrameLayout.LayoutParams headingLp = new FrameLayout.LayoutParams(WRAP, WRAP, Gravity.TOP | Gravity.LEFT);
        headingLp.topMargin = dp(23); headingLp.leftMargin = dp(42); gallery.addView(heading, headingLp);

        // Centered carousel: the focused card grows while its neighbours recede.
        // Preserve the full-screen live preview, explicit apply and transfer actions.
        LinearLayout center = new LinearLayout(this); center.setOrientation(LinearLayout.VERTICAL);
        center.setGravity(Gravity.CENTER_HORIZONTAL);
        center.setClipChildren(false); center.setClipToPadding(false);
        int screenWidth = getResources().getDisplayMetrics().widthPixels;
        int cardWidth = Math.max(1, Math.min(dp(300), Math.round(screenWidth * .24f)));
        int cardHeight = Math.max(1, Math.round(cardWidth / HOME_TILE_ASPECT_RATIO));
        GalleryCarouselScroll scroll = new GalleryCarouselScroll(this, cardWidth);
        scroll.setHorizontalScrollBarEnabled(false); scroll.setOverScrollMode(View.OVER_SCROLL_NEVER);
        scroll.setClipChildren(false); scroll.setClipToPadding(false); scroll.setFocusable(false);
        scroll.setSmoothScrollingEnabled(false); // our centering animator owns scrollX
        LinearLayout strip = new SlidingSettings(true); strip.setGravity(Gravity.CENTER_VERTICAL);
        strip.setClipChildren(false); strip.setClipToPadding(false);
        int sidePadding = Math.max(0, (screenWidth - cardWidth) / 2);
        strip.setPadding(sidePadding, 0, sidePadding, 0);

        GlassCard transfer = glass(16); transfer.setId(View.generateViewId());
        transfer.setContentDescription("Transfer from Phone/PC");
        TextView transferLabel = text("+  Transfer from Phone/PC", 14, Color.WHITE, Typeface.create("sans-serif-medium", 0));
        transferLabel.setGravity(Gravity.CENTER);
        transfer.addView(transferLabel, new FrameLayout.LayoutParams(MATCH, MATCH));
        transfer.setOnClickListener(v -> startWallpaperTransfer());

        List<String> files = new ArrayList<>(); files.add(BUILTIN);
        File[] photos = wallpaperDir().listFiles();
        if (photos != null) {
            Arrays.sort(photos, (a,b) -> a.getName().compareToIgnoreCase(b.getName()));
            for (File f : photos) if (isImage(f) && !BUILTIN.equalsIgnoreCase(f.getName())) files.add(f.getName());
        }
        String selected = selectedWallpaper();
        for (int i = 0; i < files.size(); i++) {
            String file = files.get(i);
            FrameLayout card = galleryWallpaperCard(file, file.equals(selected));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(cardWidth, cardHeight);
            if (i < files.size() - 1) lp.rightMargin = dp(22);
            strip.addView(card, lp);
            card.setNextFocusUpId(transfer.getId()); card.setNextFocusDownId(transfer.getId());
            if (galleryInitialFocus == null || file.equals(selected)) galleryInitialFocus = card;
        }
        for (int i = 0; i < strip.getChildCount(); i++) {
            View item = strip.getChildAt(i);
            item.setNextFocusLeftId(strip.getChildAt(Math.max(0, i - 1)).getId());
            item.setNextFocusRightId(strip.getChildAt(Math.min(strip.getChildCount() - 1, i + 1)).getId());
        }
        if (galleryInitialFocus != null) {
            transfer.setNextFocusUpId(galleryInitialFocus.getId());
            transfer.setNextFocusDownId(galleryInitialFocus.getId());
        }
        scroll.addView(strip, new FrameLayout.LayoutParams(WRAP, MATCH));
        center.addView(scroll, new LinearLayout.LayoutParams(MATCH, Math.round(cardHeight * 1.26f) + dp(16)));
        galleryName = text("", 27, Color.WHITE, Typeface.create("sans-serif-light", 0));
        galleryName.setGravity(Gravity.CENTER); galleryName.setSingleLine(true);
        galleryName.setEllipsize(android.text.TextUtils.TruncateAt.END);
        galleryName.setShadowLayer(dp(5), 0, dp(2), 0xAA000000);
        galleryName.setPadding(dp(42), 0, dp(42), 0);
        galleryStatus = text("", 13, 0xDFFFFFFF, Typeface.create("sans-serif", 0));
        galleryStatus.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams nameLp = new LinearLayout.LayoutParams(MATCH, WRAP);
        nameLp.topMargin = dp(12); center.addView(galleryName, nameLp);
        LinearLayout.LayoutParams statusLp = new LinearLayout.LayoutParams(MATCH, WRAP);
        statusLp.topMargin = dp(4); center.addView(galleryStatus, statusLp);
        gallery.addView(center, new FrameLayout.LayoutParams(MATCH, WRAP, Gravity.CENTER));

        LinearLayout footer = new LinearLayout(this); footer.setGravity(Gravity.CENTER_VERTICAL);
        footer.setPadding(dp(42), 0, dp(42), dp(18));
        TextView hint = text("SELECT to apply  •  Hold SELECT to delete a photo  •  BACK to return", 12,
                0xBDFFFFFF, Typeface.create("sans-serif", 0));
        footer.addView(hint, new LinearLayout.LayoutParams(0, WRAP, 1f));
        LinearLayout.LayoutParams transferLp = new LinearLayout.LayoutParams(dp(220), dp(40));
        transferLp.leftMargin = dp(16); footer.addView(transfer, transferLp);
        gallery.addView(footer, new FrameLayout.LayoutParams(MATCH, WRAP, Gravity.BOTTOM));
        pageHost.addView(gallery, new LinearLayout.LayoutParams(MATCH, MATCH));
        showGalleryPreview(files.contains(selected) ? selected : BUILTIN);
    }

    private FrameLayout galleryWallpaperCard(String file, boolean selected) {
        FrameLayout card = new FrameLayout(this);
        card.setId(View.generateViewId()); card.setFocusable(true); card.setClickable(true);
        card.setBackground(round(0xFF182124, dp(9))); card.setClipToOutline(true);
        disablePlatformFocusHighlight(card);
        ImageView thumbnail = new ImageView(this); thumbnail.setScaleType(ImageView.ScaleType.CENTER_CROP);
        if (BUILTIN.equals(file)) fetchTile(thumbnail,null,BUILTIN);
        else loadWallpaperThumbnail(thumbnail, new File(wallpaperDir(), file));
        card.addView(thumbnail, new FrameLayout.LayoutParams(MATCH, MATCH));
        if (selected) {
            TextView tick = text("✓", 13, 0xFF183329, Typeface.DEFAULT_BOLD);
            tick.setGravity(Gravity.CENTER); tick.setBackground(round(0xFFF1F8F4, dp(11)));
            FrameLayout.LayoutParams tickLp = new FrameLayout.LayoutParams(dp(22), dp(22), Gravity.TOP | Gravity.RIGHT);
            tickLp.topMargin = dp(5); tickLp.rightMargin = dp(5); card.addView(tick, tickLp);
        }
        GradientDrawable border = round(Color.TRANSPARENT, dp(9));
        border.setStroke(dp(1), 0x55FFFFFF); card.setForeground(border); card.setAlpha(.50f);
        card.setScaleX(.85f); card.setScaleY(.85f);
        card.setContentDescription((BUILTIN.equals(file) ? "Doom" : file) + (selected ? ", current background" : ", preview"));
        card.setOnFocusChangeListener((v, focused) -> {
            border.setStroke(dp(focused ? 2 : 1), focused ? Color.WHITE : 0x55FFFFFF);
            card.animate().cancel();
            card.setTranslationZ(focused ? dp(4) : 0f);
            card.animate().alpha(focused ? 1f : .50f).scaleX(focused ? 1.19f : .85f)
                    .scaleY(focused ? 1.19f : .85f).setDuration(165L).setInterpolator(settingsEase).start();
            if (focused) {
                if (card.getParent() instanceof View && ((View) card.getParent()).getParent() instanceof GalleryCarouselScroll) {
                    GalleryCarouselScroll carousel = (GalleryCarouselScroll) ((View) card.getParent()).getParent();
                    carousel.post(() -> { if (card.hasFocus()) carousel.centerOn(card); });
                }
                transferGalleryFocus(card); showGalleryPreview(file);
            }
        });
        card.setOnClickListener(v -> chooseWallpaper(file));
        if (!BUILTIN.equals(file)) card.setOnLongClickListener(v -> { confirmDeleteWallpaper(file); return true; });
        return card;
    }

    private void transferGalleryFocus(View card) {
        // Keep the transfer action's DOWN route tied to the last browsed thumbnail.
        View transfer = pageHost.findViewById(card.getNextFocusUpId());
        if (transfer != null) {
            transfer.setNextFocusDownId(card.getId());
            transfer.setNextFocusUpId(card.getId());
        }
    }

    /** A single scroll animator that retargets from the current position on D-pad repeats. */
    private final class GalleryCarouselScroll extends HorizontalScrollView {
        private final int cardWidth;
        private ValueAnimator centerAnimator;
        private boolean centered;
        GalleryCarouselScroll(Context context, int cardWidth) {
            super(context); this.cardWidth = cardWidth;
        }
        @Override protected void onSizeChanged(int w, int h, int oldw, int oldh) {
            super.onSizeChanged(w, h, oldw, oldh);
            if (getChildCount() == 0 || w <= 0) return;
            View strip = getChildAt(0);
            int padding = Math.max(0, (w - cardWidth) / 2);
            strip.setPadding(padding, 0, padding, 0);
            if (w != oldw) {
                centered = false;
                post(() -> { View focus = strip.findFocus(); if (focus != null) centerOn(focus); });
            }
        }
        // The standard visibility scroll must not fight the explicit centered motion.
        @Override protected int computeScrollDeltaToGetChildRectOnScreen(Rect rect) { return 0; }
        void centerOn(View card) {
            if (getChildCount() == 0 || card.getParent() != getChildAt(0) || getWidth() <= 0) return;
            View strip = getChildAt(0);
            int target = card.getLeft() + card.getWidth() / 2 - getWidth() / 2;
            target = Math.max(0, Math.min(target, Math.max(0, strip.getWidth() - getWidth())));
            cancelCenter();
            if (!centered) { centered = true; scrollTo(target, 0); return; }
            if (target == getScrollX()) return;
            final ValueAnimator a = ValueAnimator.ofInt(getScrollX(), target);
            centerAnimator = a;
            a.setDuration(280L); a.setInterpolator(EASE_MOVE);
            a.addUpdateListener(v -> scrollTo((Integer) v.getAnimatedValue(), 0));
            a.addListener(new AnimatorListenerAdapter() {
                @Override public void onAnimationEnd(Animator animation) {
                    if (centerAnimator == a) centerAnimator = null;
                }
            });
            a.start();
        }
        private void cancelCenter() {
            if (centerAnimator != null) {
                ValueAnimator old = centerAnimator; centerAnimator = null; old.cancel();
            }
        }
        @Override protected void onDetachedFromWindow() {
            cancelCenter(); super.onDetachedFromWindow();
        }
    }

    private void clearGalleryPreview() {
        galleryPreviewGeneration++;
        if (galleryPreviewPending != null) mainHandler.removeCallbacks(galleryPreviewPending);
        galleryPreviewPending = null;
        for (ImageView layer : new ImageView[] {galleryPreviewFront, galleryPreviewBack}) if (layer != null) {
            layer.animate().cancel(); layer.setImageDrawable(null);
        }
        galleryPreviewFront = null; galleryPreviewBack = null; galleryInitialFocus = null;
        galleryName = null; galleryStatus = null; galleryPreviewKey = null;
    }

    private void showGalleryPreview(String file) {
        if (galleryName == null || !"background".equals(page)) return;
        galleryName.setText(BUILTIN.equals(file) ? "Doom" : file.replaceFirst("\\.[^.]+$", ""));
        galleryStatus.setText(file.equals(selectedWallpaper()) ? "✓ Current background" : "Preview  ·  Press SELECT to apply");
        if (file.equals(galleryPreviewKey)) return;
        galleryPreviewKey = file;
        final int generation = ++galleryPreviewGeneration;
        if (galleryPreviewPending != null) mainHandler.removeCallbacks(galleryPreviewPending);
        if (BUILTIN.equals(file)) { displayGalleryPreview(null, generation); return; }
        // Debounce rapid D-pad repeats. Decode only a bounded 1280px preview off the UI thread.
        galleryPreviewPending = () -> WALLPAPER_IMAGE_EXECUTOR.execute(() -> {
            if (generation != galleryPreviewGeneration) return;
            Bitmap bitmap = null;
            try {
                File photo = new File(wallpaperDir(), file);
                BitmapFactory.Options options = new BitmapFactory.Options(); options.inJustDecodeBounds = true;
                BitmapFactory.decodeFile(photo.getAbsolutePath(), options);
                options.inSampleSize = 1;
                while (Math.max(options.outWidth, options.outHeight) / options.inSampleSize > 1280) options.inSampleSize *= 2;
                options.inJustDecodeBounds = false;
                bitmap = BitmapFactory.decodeFile(photo.getAbsolutePath(), options);
            } catch (RuntimeException | OutOfMemoryError ignored) { }
            final Bitmap result = bitmap;
            mainHandler.post(() -> {
                if (generation != galleryPreviewGeneration || !"background".equals(page) || galleryPreviewFront == null) {
                    if (result != null) result.recycle(); return;
                }
                if (result != null) displayGalleryPreview(result, generation);
                else { galleryPreviewKey = null; galleryStatus.setText("Preview unavailable"); }
            });
        });
        mainHandler.postDelayed(galleryPreviewPending, 100L);
    }

    private void displayGalleryPreview(Bitmap bitmap, int generation) {
        if (generation != galleryPreviewGeneration || galleryPreviewFront == null) {
            if (bitmap != null) bitmap.recycle(); return;
        }
        ImageView old = galleryPreviewFront, next = galleryPreviewBack;
        old.animate().cancel(); next.animate().cancel();
        if (old.getDrawable() != null) old.setAlpha(1f);
        next.setAlpha(0f);
        if (bitmap == null) next.setImageResource(R.drawable.doom); else next.setImageBitmap(bitmap);
        // Keep both images behind the shade, headings and controls, with incoming above outgoing.
        next.setTranslationZ(0f); old.setTranslationZ(0f);
        FrameLayout parent = (FrameLayout) next.getParent();
        parent.removeView(next); parent.addView(next, 1, new FrameLayout.LayoutParams(MATCH, MATCH));
        galleryPreviewFront = next; galleryPreviewBack = old;
        next.animate().alpha(1f).setDuration(320L).setInterpolator(EASE_MOVE).withEndAction(() -> {
            if (galleryPreviewFront == next && galleryPreviewBack == old) {
                old.setAlpha(0f); old.setImageDrawable(null);
            }
        }).start();
    }

    private void loadWallpaperThumbnail(ImageView preview, File image) {
        fetchTile(preview,null,image.getName());
    }

    private void addAction(LinearLayout list, String title, String detail, String glyph, Runnable onClick) {
        addAction(list, title, detail, glyph, 68f, 42f, 12f, onClick);
    }

    private void addSettingsAction(LinearLayout list, String title, String detail, String glyph, Runnable onClick) {
        // Settings bars and their icon lane use 70% of their former dimensions.
        // Text sizes and the gap between rows remain unchanged for readability.
        addAction(list, title, detail, glyph, 47.6f, 29.4f, 8.4f, onClick);
    }

    private void addAction(LinearLayout list, String title, String detail, String glyph,
                          float heightDp, float iconWidthDp, float iconGapDp, Runnable onClick) {
        GlassCard card = glass(16); LinearLayout row = new LinearLayout(this); row.setGravity(Gravity.CENTER_VERTICAL);
        if("settings".equals(page)){
            card.setFloatingStyle(true);card.setClipToOutline(false);
            card.setAlpha(.78f);card.setOnFocusChangeListener((v,f)->focusSetting(v,f));
        }
        TextView icon = text(glyph, 21, iconGlassGlyphColor(), Typeface.create("sans-serif-light", 0));
        icon.setGravity(Gravity.CENTER);
        if("settings".equals(page))icon.setTag("glassSettingIcon");
        LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(dp(iconWidthDp), MATCH); ilp.rightMargin = dp(iconGapDp); row.addView(icon, ilp);
        LinearLayout labels = new LinearLayout(this); labels.setOrientation(LinearLayout.VERTICAL);
        labels.addView(text(title, 16, 0xFFF3F3F5, Typeface.create("sans-serif-medium", 0)));
        TextView sub = text(detail, 12, 0xCFFFFFFF, Typeface.create("sans-serif-light", 0)); LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(WRAP, WRAP); slp.topMargin = dp(3); labels.addView(sub, slp);
        row.addView(labels, new LinearLayout.LayoutParams(0, WRAP, 1));
        card.addView(row, new FrameLayout.LayoutParams(MATCH, MATCH)); card.setOnClickListener(v -> onClick.run());
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(MATCH, dp(heightDp)); lp.bottomMargin = dp(9); list.addView(card, lp);
    }

    /** Extra height under each tile for the app name that sits outside the tile. */
    private int tileLabelBlock() { return dp(30); }
    private View labeledTile(GlassCard card, AppItem item, int tileHeight) {
        return labeledTile(card, item, tileHeight, tileHeight);
    }

    private View labeledTile(GlassCard card, AppItem item, int tileHeight, int rowTileHeight) {
        LinearLayout col = new LinearLayout(this); col.setOrientation(LinearLayout.VERTICAL);
        col.setClipChildren(false); col.setClipToPadding(false);
        FrameLayout tileSlot = new FrameLayout(this); tileSlot.setClipChildren(false); tileSlot.setClipToPadding(false);
        if (card.spotlightEnabled) {
            // The shadow sits behind the artwork and has its own bounds, so scaling
            // the card never clips the soft light or changes the row layout.
            SpotlightHaloView halo = new SpotlightHaloView(this);
            int haloWidth = homeAppTileWidthPixels() + dp(88);
            int haloHeight = tileHeight + dp(88);
            tileSlot.addView(halo, new FrameLayout.LayoutParams(haloWidth, haloHeight, Gravity.CENTER));
            card.spotlightHalo = halo;
        }
        tileSlot.addView(card, new FrameLayout.LayoutParams(MATCH, tileHeight, Gravity.CENTER));
        col.addView(tileSlot, new LinearLayout.LayoutParams(MATCH, rowTileHeight));
        TextView label = text(item.label, 13, 0xFFF4F7FF,
                Typeface.create(card.spotlightEnabled ? "sans-serif" : "sans-serif-medium", 0));
        label.setGravity(Gravity.CENTER); label.setMaxLines(1); label.setEllipsize(android.text.TextUtils.TruncateAt.END);
        label.setShadowLayer(dp(4), 0, dp(1), 0xAA000000);
        LinearLayout.LayoutParams llp = new LinearLayout.LayoutParams(MATCH, WRAP); llp.topMargin = dp(8);
        col.addView(label, llp);
        if (card.spotlightEnabled) card.setFloatingLabel(label);
        return col;
    }

    private int averageColor(Drawable drawable) {
        if (drawable == null) return 0xFF1A2438;
        try {
            Drawable.ConstantState state = drawable.getConstantState();
            Drawable copy = state == null ? drawable : state.newDrawable().mutate();
            Bitmap sample = Bitmap.createBitmap(8, 8, Bitmap.Config.ARGB_8888);
            copy.setBounds(0, 0, 8, 8);
            copy.draw(new Canvas(sample));
            long red = 0, green = 0, blue = 0, count = 0;
            for (int y = 0; y < 8; y++) for (int x = 0; x < 8; x++) {
                int pixel = sample.getPixel(x, y);
                if ((pixel >>> 24) < 128) continue;
                red += Color.red(pixel); green += Color.green(pixel); blue += Color.blue(pixel); count++;
            }
            sample.recycle();
            return count == 0 ? 0xFF1A2438 : Color.rgb((int)(red / count), (int)(green / count), (int)(blue / count));
        } catch (RuntimeException ignored) { return 0xFF1A2438; }
    }

    // Cache the completed, opaque artwork rather than several separately clipped views.
    // Limit the retained cache to 8 MiB; visible views own their shader bitmaps.
    private final LruCache<String, Bitmap> roundedTileCache = new LruCache<String, Bitmap>(8192) {
        @Override protected int sizeOf(String key, Bitmap bitmap) {
            return Math.max(1, (bitmap.getByteCount() + 1023) / 1024);
        }
    };
    private final LightingColorFilter[] tileBrightnessFilters = new LightingColorFilter[256];

    private LightingColorFilter tileBrightnessFilter(int brightness) {
        if (brightness >= 255) return null;
        LightingColorFilter filter = tileBrightnessFilters[brightness];
        if (filter == null) {
            filter = new LightingColorFilter(Color.rgb(brightness, brightness, brightness), 0);
            tileBrightnessFilters[brightness] = filter;
        }
        return filter;
    }

    /** {trimmed art, left edge strip, right edge strip, edge color, aspect} for an app's banner or icon. */
    private Object[] tileArt(AppItem item, int targetLongEdge) {
        Drawable d = item.banner != null ? item.banner : item.icon;
        Bitmap art, left, right; int edge = 0xFF1A2438;
        try {
            int iw = d.getIntrinsicWidth(), ih = d.getIntrinsicHeight();
            if (iw <= 0 || ih <= 0) { iw = 256; ih = 256; }
            if (d instanceof BitmapDrawable) {
                Bitmap source = ((BitmapDrawable) d).getBitmap();
                if (source != null) { iw = source.getWidth(); ih = source.getHeight(); }
            }
            // Retain source detail at the largest displayed focus size, without
            // inventing pixels in a low-resolution source or retaining huge art.
            float k = Math.min(1f, Math.max(8, targetLongEdge) / (float) Math.max(iw, ih));
            int w = Math.max(8, Math.round(iw * k)), h = Math.max(8, Math.round(ih * k));
            Bitmap full = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
            Drawable.ConstantState cs = d.getConstantState();
            Drawable copy = cs == null ? d : cs.newDrawable().mutate();
            if (copy instanceof BitmapDrawable) {
                ((BitmapDrawable) copy).setFilterBitmap(true);
                ((BitmapDrawable) copy).setAntiAlias(true);
            }
            Rect originalBounds = new Rect(copy.getBounds());
            try {
                // A single bilinear reduction can skip fine strokes between samples.
                // Use one bounded intermediate for large raster banners only.
                if (copy instanceof BitmapDrawable && k < .5f && Math.max(w,h) <= 384) {
                    Bitmap intermediate = Bitmap.createBitmap(w*2, h*2, Bitmap.Config.ARGB_8888);
                    try {
                        copy.setBounds(0, 0, w*2, h*2);
                        copy.draw(new Canvas(intermediate));
                        new Canvas(full).drawBitmap(intermediate, null, new Rect(0,0,w,h),
                                new Paint(Paint.FILTER_BITMAP_FLAG));
                    } finally { intermediate.recycle(); }
                } else {
                    copy.setBounds(0, 0, w, h);
                    copy.draw(new Canvas(full));
                }
            }
            finally { if (copy == d) copy.setBounds(originalBounds); }
            int[] px = new int[w * h]; full.getPixels(px, 0, w, 0, 0, w, h);
            int minX = w, minY = h, maxX = -1, maxY = -1;
            for (int y = 0; y < h; y++) for (int x = 0; x < w; x++) {
                if ((px[y * w + x] >>> 24) > 24) { if (x < minX) minX = x; if (x > maxX) maxX = x; if (y < minY) minY = y; if (y > maxY) maxY = y; }
            }
            art = full;
            if (maxX >= minX && maxY >= minY) {
                int mx = Math.round(w * 0.22f), my = Math.round(h * 0.22f); // never trim more than 22% per side
                int l = Math.min(minX, mx), t = Math.min(minY, my);
                int r = Math.max(maxX, w - 1 - mx), b = Math.max(maxY, h - 1 - my);
                if (l > 0 || t > 0 || r < w - 1 || b < h - 1) art = Bitmap.createBitmap(full, l, t, r - l + 1, b - t + 1);
            }
            int aw = art.getWidth(), ah = art.getHeight();
            int sw = Math.max(2, aw / 24);
            left = Bitmap.createBitmap(art, 0, 0, sw, ah);
            right = Bitmap.createBitmap(art, aw - sw, 0, sw, ah);
            long r0 = 0, g0 = 0, b0 = 0, n = 0;
            int[] ap = new int[aw * ah]; art.getPixels(ap, 0, aw, 0, 0, aw, ah);
            for (int y = 0; y < ah; y += 2) for (int x = 0; x < aw; x++) {
                if (x > 2 && x < aw - 3 && y > 2 && y < ah - 3) { x = aw - 4; continue; } // border ring only
                int c = ap[y * aw + x]; if ((c >>> 24) < 128) continue;
                r0 += Color.red(c); g0 += Color.green(c); b0 += Color.blue(c); n++;
            }
            if (n > 0) edge = Color.rgb((int) (r0 / n), (int) (g0 / n), (int) (b0 / n));
            if (art != full) full.recycle();
        } catch (RuntimeException | OutOfMemoryError e) {
            art = Bitmap.createBitmap(8, 8, Bitmap.Config.ARGB_8888); art.eraseColor(edge);
            left = art; right = art;
        }
        return new Object[] { art, left, right, edge, art.getWidth() / (float) art.getHeight() };
    }

    private Bitmap composedTileArt(AppItem item, int w, int h) {
        // The size is bounded to the actual focused tile (at most 512 pixels
        // along its longest edge). No regeneration occurs on focus changes.
        float scale = Math.min(SPOTLIGHT_SCALE, 512f / Math.max(w, h));
        int bw = Math.max(1, Math.round(w * scale));
        int bh = Math.max(1, Math.round(h * scale));
        String key = item.pkg + (item.banner != null ? "#b:" : "#i:") + bw + "x" + bh;
        Bitmap cached = roundedTileCache.get(key);
        if (cached != null) return cached;
        Object[] source = tileArt(item, Math.max(bw, bh));
        Bitmap art = (Bitmap) source[0], left = (Bitmap) source[1], right = (Bitmap) source[2];
        try {
            // An opaque composition lets a single rounded draw provide clean
            // coverage at the edge, rather than stacking several AA masks.
            Bitmap result = Bitmap.createBitmap(bw, bh, Bitmap.Config.ARGB_8888);
            Canvas canvas = new Canvas(result);
            canvas.drawColor((Integer) source[3]);
            Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG | Paint.DITHER_FLAG);
            RectF rect = new RectF();
            boolean fillCrop = (Float) source[4] >= 1.45f;
            if (!fillCrop) {
                rect.set(0, 0, bw * .5f, bh);
                canvas.drawBitmap(left, null, rect, paint);
                rect.set(bw * .5f, 0, bw, bh);
                canvas.drawBitmap(right, null, rect, paint);
            }
            float sx = bw / (float) art.getWidth(), sy = bh / (float) art.getHeight();
            float fit = fillCrop ? Math.max(sx, sy) : Math.min(sx, sy);
            float aw = art.getWidth() * fit, ah = art.getHeight() * fit;
            rect.set((bw - aw) * .5f, (bh - ah) * .5f, (bw + aw) * .5f, (bh + ah) * .5f);
            canvas.drawBitmap(art, null, rect, paint);
            // Preserve the two existing subtle lighting gradients, baked once.
            paint.setShader(new android.graphics.LinearGradient(0, 0, 0, bh,
                    new int[] { 0x1CFFFFFF, 0x00FFFFFF, 0x00000000, 0x2E000000 }, null, Shader.TileMode.CLAMP));
            canvas.drawRect(0, 0, bw, bh, paint);
            paint.setShader(new android.graphics.LinearGradient(0, 0, 0, bh * .62f,
                    0x36FFFFFF, 0x00FFFFFF, Shader.TileMode.CLAMP));
            canvas.drawRect(0, 0, bw, bh, paint);
            result.setHasAlpha(false);
            roundedTileCache.put(key, result);
            return result;
        } finally {
            // These source rasters are private to this composition, never used
            // by a view or cache. In the fallback they can be the same bitmap.
            if (left != art) left.recycle();
            if (right != art && right != left) right.recycle();
            art.recycle();
        }
    }

    private static final java.util.concurrent.ExecutorService LOGOS =
            java.util.concurrent.Executors.newSingleThreadExecutor();
    private final LruCache<Bitmap,Bitmap> logos = new LruCache<Bitmap,Bitmap>(8192) {
        protected int sizeOf(Bitmap k, Bitmap v) { return 1 + (k.getByteCount()+v.getByteCount())/1024; }
    };

    // Fire TV distributes different artwork from the generic Android TV banners.
    // Only adjust the monochrome mask. Keep the branded bitmap intact for focus.
    private static Bitmap separateLogo(Bitmap src, String pkg) {
        int w=src.getWidth(), h=src.getHeight(), n=w*h;
        int[] pixels=new int[n], mask=new int[n];
        src.getPixels(pixels,0,w,0,0,w,h);
        boolean whiteInk = "in.startv.hotstar".equals(pkg) || "com.zee5.amazon".equals(pkg);
        boolean folder = "com.lonelycatgames.Xplore".equals(pkg);
        boolean badge = "com.onemainstream.sonyliv.android".equals(pkg);
        boolean layered = badge || "com.stremio.one".equals(pkg) || "com.nuvio.tv".equals(pkg);
        // Check the actual background so a new X-plore banner can use normal extraction.
        int edge = pixels[(h/2)*w];
        folder &= Color.blue(edge) - Color.red(edge) > 50 && Color.green(edge) > Color.red(edge);
        whiteInk &= Math.min(Color.red(edge), Math.min(Color.green(edge),Color.blue(edge))) < 110;
        int area = 0, rimInk = 0, rimSize = 0;
        int span = Math.max(1, w - 1);
        int margin = Math.max(1, Math.min(w,h) / 24);
        for (int y = 0; y < h; y++) {
            int row = y*w;
            int left = pixels[row], right = pixels[row+w-1];
            float r = Color.red(left), g = Color.green(left), b = Color.blue(left);
            float dr = (Color.red(right)-r)/span;
            float dg = (Color.green(right)-g)/span;
            float db = (Color.blue(right)-b)/span;
            for (int x = 0; x < w; x++, r += dr, g += dg, b += db) {
                int c = pixels[row+x];
                float diff = Math.max(Math.abs(Color.red(c)-r),
                        Math.max(Math.abs(Color.green(c)-g), Math.abs(Color.blue(c)-b)));
                int alpha = Math.min(255, Math.max(0, Math.round((diff-12)*5)));
                int tone = 255;
                if (whiteInk) {
                    // Saturated gradients and corner highlights do not share the
                    // high neutral floor of the white text and metallic star.
                    int floor = Math.min(Color.red(c), Math.min(Color.green(c), Color.blue(c)));
                    alpha = Math.max(0, Math.min(255, (floor-129)*4));
                } else if (folder) {
                    // Key out the cyan field, retaining the red X, black text,
                    // and the internal tools on the grey folder.
                    int cyan = Math.min(Color.green(c), Color.blue(c)) - Color.red(c);
                    alpha = Math.max(0, Math.min(255, (49-cyan)*7));
                    if (x < w*.34f) tone = Math.min(255, 42 + (Color.red(c)*3+Color.green(c)*6+Color.blue(c))/10);
                } else if (layered) {
                    // A binary silhouette erases white-on-colour details such
                    // as the play triangle and the lettering within the badge.
                    int light = (Color.red(c)*3 + Color.green(c)*6 + Color.blue(c))/10;
                    tone = Math.min(255, Math.round(light*1.12f) + (badge ? 4 : 12));
                    alpha = Math.min(255, Math.max(0, Math.round((diff-27)*4)));
                }
                if (alpha > 128) area++;
                // Check the inner rim, since the endpoints fit the model by definition.
                if (x < margin || x >= w-margin || y < margin || y >= h-margin) {
                    rimSize++;
                    if (alpha > 128) rimInk++;
                }
                mask[row+x] = Color.argb(alpha,tone,tone,tone);
            }
        }
        if (area < n*.012 || area > n*.49 || rimInk > rimSize*.35) {
            for (int i=0;i<n;i++) {
                int c=pixels[i];
                int gray=(Color.red(c)*3+Color.green(c)*6+Color.blue(c))/10;
                mask[i]=Color.argb(90+gray*165/255,gray,gray,gray);
            }
        } else {
            // Small contrast outline keeps light marks visible on bright photos.
            int d=Math.max(1,w/150);
            for (int y=d;y<h-d;y++) for(int x=d;x<w-d;x++) {
                int i=y*w+x;
                if (Color.alpha(mask[i])<32 && (Color.alpha(mask[i-d])>180 ||
                        Color.alpha(mask[i+d])>180 || Color.alpha(mask[i-w*d])>180 ||
                        Color.alpha(mask[i+w*d])>180)) mask[i]=0x90000000;
            }
        }
        return Bitmap.createBitmap(mask,w,h,Bitmap.Config.ARGB_8888);
    }

    // App tiles and top controls use one palette, one opacity, and one glass rim.
    private int iconGlassGlyphColor() {
        return iconStyle == 2 ? luminous : Color.WHITE;
    }

    private void drawIconGlassBase(Canvas canvas, RectF bounds, float corner, Paint pane) {
        pane.setShader(null);
        pane.setStyle(Paint.Style.FILL);
        pane.setColor(glassBase);
        pane.setAlpha(Math.round(2.55f*(100-transparency)));
        canvas.drawRoundRect(bounds, corner, corner, pane);
    }

    private int iconGlassFocusColor() {
        // System symbols have no branded artwork. Use the same wallpaper palette
        // for their Colour on Focus fill, with sufficient contrast for the symbol.
        return Color.rgb(
                Math.round((Color.red(glassBase)+Color.red(accent))*.5f),
                Math.round((Color.green(glassBase)+Color.green(accent))*.5f),
                Math.round((Color.blue(glassBase)+Color.blue(accent))*.5f));
    }

    private void drawIconGlassRim(Canvas canvas, RectF bounds, float corner, Paint pane,
                                  float focus, float thickness) {
        float mix = Math.max(0f, Math.min(1f, focus));
        pane.setShader(null);
        pane.setStyle(Paint.Style.STROKE);
        if (mix > 0f && iconStyle == 2) {
            pane.setStrokeWidth(dpF(9f)*thickness);
            pane.setColor(accent);
            pane.setAlpha(Math.round(52f*mix));
            canvas.drawRoundRect(bounds, corner, corner, pane);
        }
        int idleAlpha = iconStyle == 2 ? 160 : 65;
        pane.setStrokeWidth(dpF(1.6f+1.8f*mix)*thickness);
        pane.setColor(accent);
        pane.setAlpha(Math.round(idleAlpha+(215-idleAlpha)*mix));
        canvas.drawRoundRect(bounds, corner, corner, pane);
    }

    private final class RoundedTileArtView extends View {
        private final AppItem item;
        private final float radius;
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG | Paint.DITHER_FLAG);
        private final RectF bounds = new RectF();
        private int brightness = 255;

        private final Paint logo = new Paint(Paint.FILTER_BITMAP_FLAG);
        private final Paint pane = new Paint(Paint.ANTI_ALIAS_FLAG);
        private Bitmap source;
        private android.animation.ValueAnimator fade;
        private float reveal;
        private boolean highlighted;
        private float tileFocus=-1f;
        private int sweepDirection;
        private final Paint sheenPaint=new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Matrix sheenMatrix=new Matrix();
        private final android.graphics.LinearGradient sheenBand=new android.graphics.LinearGradient(
            -1,0,1,0,new int[]{0x00ffffff,0x38ffffff,0x00ffffff},null,Shader.TileMode.CLAMP);
        void syncTileFocus(float progress){
            if(tileFocus==progress)return;
            tileFocus=progress;
            if(iconStyle==1)reveal=progress;
            invalidate();
        }

        void focusLogo(boolean focused) {
            highlighted = focused;
            invalidate();
            if (tileFocus>=0f || iconStyle != 1) return;
            if (fade != null) fade.cancel();
            fade = android.animation.ValueAnimator.ofFloat(reveal, focused ? 1f : 0f);
            fade.setDuration(170);
            fade.addUpdateListener(a -> { reveal=(Float)a.getAnimatedValue(); invalidate(); });
            fade.start();
        }

        RoundedTileArtView(AppItem item, float radius) {
            super(Home.this);
            this.item = item; this.radius = radius;
            setFocusable(false); setClickable(false);
            setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        }

        @Override protected void onSizeChanged(int w, int h, int oldw, int oldh) {
            super.onSizeChanged(w, h, oldw, oldh);
            bounds.set(0, 0, w, h);
            if (w <= 0 || h <= 0) { paint.setShader(null); return; }
            Bitmap bitmap = composedTileArt(item, w, h);
            BitmapShader shader = new BitmapShader(bitmap, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP);
            Matrix matrix = new Matrix();
            matrix.setScale(w / (float) bitmap.getWidth(), h / (float) bitmap.getHeight());
            shader.setLocalMatrix(matrix);
            paint.setShader(shader);
            source = bitmap;
            logo.setShader(null);
            Bitmap ready = logos.get(bitmap);
            if (ready != null) bindLogo(ready, matrix);
            else LOGOS.execute(() -> {
                Bitmap result = logos.get(bitmap);
                if (result == null) logos.put(bitmap, result = separateLogo(bitmap, item.pkg));
                final Bitmap processed = result;
                mainHandler.post(() -> { if (source == bitmap) bindLogo(processed, matrix); });
            });
        }

        private void bindLogo(Bitmap processed, Matrix matrix) {
            BitmapShader shader = new BitmapShader(processed, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP);
            shader.setLocalMatrix(matrix);
            logo.setShader(shader);
            tint();
            invalidate();
        }

        private void tint() {
            int c = iconGlassGlyphColor();
            int level = 255 - (255-brightness)/3;
            logo.setColorFilter(new LightingColorFilter(Color.rgb(Color.red(c)*level/255,
                    Color.green(c)*level/255,Color.blue(c)*level/255),0));
        }

        void setDim(float dim) {
            int next = Math.max(0, Math.min(255, Math.round(255f * (1f - dim))));
            if (next == brightness) return;
            brightness = next;
            paint.setColorFilter(tileBrightnessFilter(brightness));
            tint();
            invalidate();
        }

        @Override protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            if (paint.getShader() == null) return;
            float corner = Math.min(radius, Math.min(bounds.width(), bounds.height()) * .5f);
            drawIconGlassBase(canvas, bounds, corner, pane);
            if (logo.getShader()!=null) canvas.drawRoundRect(bounds, corner, corner, logo);
            if (reveal>0) {
                paint.setAlpha(Math.round(255*reveal));
                canvas.drawRoundRect(bounds, corner, corner, paint);
            }
            // Only the incoming tile can draw the accent. Its own canvas inherits
            // all tilt, scale, lift and scroll transforms, even during a reversal.
            float focus=highlighted?(tileFocus<0f?1f:tileFocus):0f;
            if(sweepDirection!=0 && focus>0f && focus<1f){
                boolean vertical=Math.abs(sweepDirection)==2;
                float size=vertical?bounds.height():bounds.width();
                float center=((sweepDirection>0?focus:1f-focus)*1.8f-.4f)*size;
                sheenMatrix.setScale(.4f*size,1f);
                if(vertical)sheenMatrix.postRotate(90f);
                sheenMatrix.postTranslate(vertical?0:center,vertical?center:0);
                sheenBand.setLocalMatrix(sheenMatrix);
                sheenPaint.setShader(sheenBand);
                canvas.drawRoundRect(bounds,corner,corner,sheenPaint);
            }
            drawIconGlassRim(canvas,bounds,corner,pane,focus,1f);
        }
    }

    private GlassCard appCard(AppItem item, int width, int height) {
        int cornerRadiusDp = Math.min(20, Math.max(8,
                Math.round(height / (2f * getResources().getDisplayMetrics().density))));
        GlassCard card = glass(cornerRadiusDp); card.setAppTile(true); card.setPadding(0, 0, 0, 0);
        card.setAmbientColor(0xFF198BFF);
        // Render the entire artwork and its finish with one anti-aliased
        // rounded rectangle. Avoid hardware outline clipping on older Fire OS.
        RoundedTileArtView art = new RoundedTileArtView(item, dp(cornerRadiusDp));
        card.roundedTileArt = art;
        card.addView(art, new FrameLayout.LayoutParams(MATCH, MATCH));
        TextView position = text("", 13, Color.WHITE, Typeface.create("sans-serif-medium", 0));
        position.setTag("main-row-position"); position.setVisibility(View.GONE);
        position.setGravity(Gravity.CENTER); position.setPadding(dp(8), dp(4), dp(8), dp(4));
        position.setBackground(round(0xE6000000, dp(10)));
        FrameLayout.LayoutParams positionLp = new FrameLayout.LayoutParams(WRAP, WRAP, Gravity.TOP | Gravity.RIGHT);
        positionLp.topMargin = dp(6); positionLp.rightMargin = dp(6); card.addView(position, positionLp);
        card.setContentDescription(item.label);
        card.setOnClickListener(v -> openApp(item));
        if (width > 0 && height > 0) card.setLayoutParams(new LinearLayout.LayoutParams(width, height));
        return card;
    }

    private void openApp(AppItem item) {
        try { startActivity(item.intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)); }
        catch (ActivityNotFoundException | SecurityException e) { Toast.makeText(this, "Could not open " + item.label, Toast.LENGTH_SHORT).show(); }
    }

    /** Opens the first of the given system settings actions this device can handle, else Fire TV Settings. */
    private void openSystemSettings(String[] actions, String[] activityKeywords) {
        for (String action : actions) {
            Intent i = new Intent(action).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            if (i.resolveActivity(getPackageManager()) == null) continue;
            try { startActivity(i); return; } catch (ActivityNotFoundException | SecurityException ignored) { }
        }
        if (openFireTvSettingsActivity(activityKeywords)) return;
        openFireSettings();
    }

    private void openRemoteBluetoothSettings() {
        // Some Fire OS builds map HURLEY to the remote setup wizard.
        String pkg = "com.amazon.tv.settings.v2";
        String controllers = pkg + ".tv.controllers_bluetooth_devices.";
        Intent[] routes = {
            new Intent().setClassName(pkg, controllers + "OtherBluetoothDevicesActivity"),
            new Intent(Settings.ACTION_BLUETOOTH_SETTINGS).setPackage(pkg),
            new Intent().setClassName(pkg, controllers + "ControllersAndBluetoothActivity"),
            new Intent("android.settings.CONTROLLERS_SETTINGS"),
            new Intent(Settings.ACTION_BLUETOOTH_SETTINGS)
        };
        for (Intent route : routes) {
            try {
                ComponentName target = route.resolveActivity(getPackageManager());
                if (target == null) continue;
                String name = target.getClassName().toLowerCase(java.util.Locale.US);
                if (name.contains("pair") || name.contains("hurley") || name.contains("addaccessory")
                        || name.contains("remotecontrol") || name.contains("wizard")) continue;
                startActivity(route.setComponent(target).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
                return;
            } catch (ActivityNotFoundException | SecurityException ignored) { }
        }
        // Stock Android TV API 25 may expose only AddAccessory, which starts pairing.
        openFireSettings();
    }

    /** Finds a Fire TV Settings screen by name (Fire OS has no public action for these) and opens it. */
    private boolean openFireTvSettingsActivity(String[] keywords) {
        PackageManager pm = getPackageManager();
        for (String pkg : new String[] { "com.amazon.tv.settings.v2", "com.amazon.tv.settings", "com.amazon.tv.launcher" }) {
            android.content.pm.PackageInfo info;
            try { info = pm.getPackageInfo(pkg, PackageManager.GET_ACTIVITIES); } catch (PackageManager.NameNotFoundException | RuntimeException e) { continue; }
            if (info.activities == null) continue;
            for (String key : keywords) {
                for (android.content.pm.ActivityInfo ai : info.activities) {
                    String name = ai.name.toLowerCase(java.util.Locale.US);
                    if (!name.contains(key) || name.contains("pair") || name.contains("dialog") || name.contains("receiver")) continue;
                    try {
                        startActivity(new Intent().setComponent(new ComponentName(ai.packageName, ai.name)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
                        return true;
                    } catch (ActivityNotFoundException | SecurityException ignored) { }
                }
            }
        }
        return false;
    }

    private void openFireSettings() {
        Intent i = new Intent(Intent.ACTION_MAIN).addCategory("android.intent.category.LEANBACK_SETTINGS");
        if (i.resolveActivity(getPackageManager()) == null) i = new Intent(Settings.ACTION_SETTINGS);
        try {
            startActivity(i);
        } catch (ActivityNotFoundException | SecurityException e) {
            Toast.makeText(this, "Settings unavailable", Toast.LENGTH_SHORT).show();
        }
    }

    private void openAmazonHome() {
        Intent i = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME).setPackage("com.amazon.tv.launcher");
        Keeper.pause();
        try { startActivity(i); } catch (ActivityNotFoundException e) { Keeper.resume(); Toast.makeText(this, "Amazon Home unavailable", Toast.LENGTH_SHORT).show(); }
    }

    private void chooseWallpaper(String file) {
        prefs.edit().putString("wallpaper", file).apply(); setWallpaper(); showPage("background");
    }

    private void openWallpaperPicker() {
        Intent picker = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        picker.addCategory(Intent.CATEGORY_OPENABLE);
        picker.setType("image/*");
        try {
            startActivityForResult(picker, REQUEST_ADD_WALLPAPER);
        } catch (ActivityNotFoundException e) {
            Toast.makeText(this, "No file picker is available. Connect a USB drive and try again.", Toast.LENGTH_LONG).show();
        }
    }

    private void startWallpaperTransfer() {
        if (wallpaperTransferServer != null && wallpaperTransferServer.isRunning()) {
            Toast.makeText(this, "A wallpaper transfer session is already running", Toast.LENGTH_SHORT).show();
            return;
        }
        final WallpaperTransferServer server = new WallpaperTransferServer(wallpaperDir(), new WallpaperTransferServer.Listener() {
            @Override public void onUpload(String filename, boolean success, String message) {
                mainHandler.post(() -> {
                    if (wallpaperTransferStatus != null) {
                        wallpaperTransferStatus.setText(success
                                ? message + " " + filename + " is saved. Close this session to choose it in Backgrounds."
                                : "Upload failed: " + message);
                    }
                });
            }
            @Override public void onServerStopped(String message) {
                mainHandler.post(() -> {
                    if (wallpaperTransferStatus != null) wallpaperTransferStatus.setText(message);
                });
            }
        }, null, (image, filename) -> {
            BitmapFactory.Options options = new BitmapFactory.Options();
            options.inJustDecodeBounds = true;
            BitmapFactory.decodeFile(image.getAbsolutePath(), options);
            return options.outWidth > 0 && options.outHeight > 0;
        });
        try {
            server.start();
            String address = WallpaperTransferServer.findLanAddress();
            String url = "http://" + address + ":" + server.getPort() + "/upload/" + server.getToken();
            Bitmap qr = createQrBitmap(url);

            LinearLayout content = new LinearLayout(this);
            content.setOrientation(LinearLayout.HORIZONTAL);
            content.setGravity(Gravity.CENTER_VERTICAL);
            content.setPadding(dp(20), dp(8), dp(20), dp(8));
            ImageView qrView = new ImageView(this);
            qrView.setImageBitmap(qr);
            qrView.setContentDescription("QR code for the temporary Fire TV wallpaper upload page");
            qrView.setScaleType(ImageView.ScaleType.FIT_CENTER);
            LinearLayout.LayoutParams qrParams = new LinearLayout.LayoutParams(dp(220), dp(220));
            qrParams.rightMargin = dp(24);
            content.addView(qrView, qrParams);

            LinearLayout details = new LinearLayout(this);
            details.setOrientation(LinearLayout.VERTICAL);
            TextView instructions = text("Scan with your phone camera, or open this address in a browser on the same Wi-Fi network. Choose a JPG, JPEG, PNG or WebP image. Uploads are saved to your wallpaper collection and are not applied automatically.", 15, 0xFFF3F5FA, Typeface.create("sans-serif", 0));
            instructions.setLineSpacing(dp(5), 1f);
            details.addView(instructions);
            TextView addressView = text(url, 13, 0xFFFFD49A, Typeface.create("sans-serif-medium", 0));
            addressView.setTextIsSelectable(true);
            LinearLayout.LayoutParams urlParams = new LinearLayout.LayoutParams(MATCH, WRAP); urlParams.topMargin = dp(12); details.addView(addressView, urlParams);
            wallpaperTransferStatus = text("Waiting for an image… The server stops when you close this session or after inactivity.", 13, 0xDFFFFFFF, Typeface.create("sans-serif-light", 0));
            wallpaperTransferStatus.setLineSpacing(dp(4), 1f);
            LinearLayout.LayoutParams statusParams = new LinearLayout.LayoutParams(MATCH, WRAP); statusParams.topMargin = dp(12); details.addView(wallpaperTransferStatus, statusParams);
            content.addView(details, new LinearLayout.LayoutParams(0, WRAP, 1f));

            wallpaperTransferServer = server;
            AlertDialog dialog = new AlertDialog.Builder(this)
                    .setTitle("Transfer from Phone/PC")
                    .setView(content)
                    .setPositiveButton("Stop session", null)
                    .create();
            wallpaperTransferDialog = dialog;
            dialog.setCanceledOnTouchOutside(false);
            dialog.setOnDismissListener(ignored -> {
                stopWallpaperTransfer();
                wallpaperTransferDialog = null;
                wallpaperTransferStatus = null;
                if ("background".equals(page)) showPage("background");
            });
            dialog.show();animateSettingsDialog(dialog);
            dialog.getWindow().setLayout(dp(900), WRAP);
        } catch (Exception e) {
            server.close();
            wallpaperTransferServer = null;
            Toast.makeText(this, "Could not start photo transfer: " + e.getMessage(), Toast.LENGTH_LONG).show();
        }
    }

    private Bitmap createQrBitmap(String value) {
        boolean[][] matrix = QrMatrix.encode(value);
        int quiet = 4, scale = 5;
        int side = (matrix.length + quiet * 2) * scale;
        int[] pixels = new int[side * side];
        Arrays.fill(pixels, Color.WHITE);
        for (int y = 0; y < matrix.length; y++) for (int x = 0; x < matrix.length; x++) if (matrix[y][x]) {
            int left = (x + quiet) * scale, top = (y + quiet) * scale;
            for (int py = 0; py < scale; py++) Arrays.fill(pixels, (top + py) * side + left, (top + py) * side + left + scale, Color.BLACK);
        }
        return Bitmap.createBitmap(pixels, side, side, Bitmap.Config.ARGB_8888);
    }

    private void stopWallpaperTransfer() {
        WallpaperTransferServer server = wallpaperTransferServer;
        wallpaperTransferServer = null;
        if (server != null) server.close();
    }

    private void confirmDeleteWallpaper(String filename) {
        File previewFile = new File(wallpaperDir(), filename);
        LinearLayout confirmation = new LinearLayout(this);
        confirmation.setOrientation(LinearLayout.HORIZONTAL);
        confirmation.setGravity(Gravity.CENTER_VERTICAL);
        confirmation.setPadding(dp(20), dp(12), dp(20), dp(8));
        ImageView preview = new ImageView(this);
        preview.setScaleType(ImageView.ScaleType.CENTER_CROP);
        Bitmap thumbnail = decodeImage(previewFile, dp(420), dp(240));
        if (thumbnail != null) preview.setImageBitmap(thumbnail);
        preview.setContentDescription("Preview of " + filename + " to be deleted");
        LinearLayout.LayoutParams previewParams = new LinearLayout.LayoutParams(dp(220), dp(124));
        previewParams.rightMargin = dp(18);
        confirmation.addView(preview, previewParams);
        LinearLayout labels = new LinearLayout(this);
        labels.setOrientation(LinearLayout.VERTICAL);
        labels.addView(text("Delete this exact image?", 16, 0xFFF5F5F5, Typeface.create("sans-serif-medium", 0)));
        TextView exactName = text(filename, 14, 0xFFFFD49A, Typeface.create("sans-serif", 0));
        exactName.setMaxLines(2);
        labels.addView(exactName);
        TextView warning = text("This removes the image from your wallpaper collection.", 12, 0xDFFFFFFF, Typeface.create("sans-serif-light", 0));
        LinearLayout.LayoutParams warningParams = new LinearLayout.LayoutParams(WRAP, WRAP);
        warningParams.topMargin = dp(6);
        labels.addView(warning, warningParams);
        confirmation.addView(labels, new LinearLayout.LayoutParams(0, WRAP, 1f));
        AlertDialog removal=new AlertDialog.Builder(this)
                .setTitle("Confirm wallpaper deletion")
                .setView(confirmation)
                .setNegativeButton("Keep image", null)
                .setPositiveButton("Delete", (dialog, which) -> {
                    File image = new File(wallpaperDir(), filename);
                    try {
                        if (!image.getCanonicalFile().getParentFile().equals(wallpaperDir().getCanonicalFile()) || !isImage(image) || !image.delete()) {
                            Toast.makeText(this, "Could not delete that wallpaper", Toast.LENGTH_LONG).show();
                            return;
                        }
                        if (filename.equals(selectedWallpaper())) {
                            prefs.edit().putString("wallpaper", BUILTIN).apply();
                            setWallpaper();
                        }
                        showPage("background");
                        Toast.makeText(this, "Wallpaper deleted", Toast.LENGTH_SHORT).show();
                    } catch (Exception e) {
                        Toast.makeText(this, "Could not delete that wallpaper", Toast.LENGTH_LONG).show();
                    }
                }).show();animateSettingsDialog(removal);
    }

    private void importWallpaper(Uri uri) {
        String name = wallpaperDisplayName(uri);
        String safe = name.replaceAll("[^A-Za-z0-9._-]", "_");
        if (!isImageName(safe)) safe = safe + ".jpg";
        File target = new File(wallpaperDir(), safe);
        String base = safe;
        int suffix = 2;
        while (target.exists()) {
            int dot = base.lastIndexOf('.');
            String stem = dot > 0 ? base.substring(0, dot) : base;
            String ext = dot > 0 ? base.substring(dot) : ".jpg";
            target = new File(wallpaperDir(), stem + "_" + suffix++ + ext);
        }
        try (InputStream in = getContentResolver().openInputStream(uri);
             FileOutputStream out = new FileOutputStream(target)) {
            if (in == null) throw new java.io.IOException("The selected image could not be opened.");
            byte[] buffer = new byte[32768];
            int count;
            while ((count = in.read(buffer)) != -1) out.write(buffer, 0, count);
            prefs.edit().putString("wallpaper", target.getName()).apply();
            setWallpaper();
            showPage("background");
            Toast.makeText(this, "Wallpaper added", Toast.LENGTH_SHORT).show();
        } catch (Exception e) {
            if (target.exists()) target.delete();
            Toast.makeText(this, "Could not add that image", Toast.LENGTH_LONG).show();
        }
    }

    private String wallpaperDisplayName(Uri uri) {
        Cursor cursor = null;
        try {
            cursor = getContentResolver().query(uri, new String[] {OpenableColumns.DISPLAY_NAME}, null, null, null);
            if (cursor != null && cursor.moveToFirst()) {
                int column = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME);
                if (column >= 0) {
                    String value = cursor.getString(column);
                    if (value != null && !value.trim().isEmpty()) return value.trim();
                }
            }
        } catch (Exception ignored) {
        } finally {
            if (cursor != null) cursor.close();
        }
        return "wallpaper.jpg";
    }

    private boolean isImageName(String name) {
        String n = name.toLowerCase(Locale.ROOT);
        return n.endsWith(".jpg") || n.endsWith(".jpeg") || n.endsWith(".png") || n.endsWith(".webp");
    }

    private void setWallpaper() {
        finishSlide();slideBusy=false;
        if (wallpaperView == null) return;
        String file = selectedWallpaper();
        File chosen = new File(wallpaperDir(), file);
        boolean custom = !BUILTIN.equalsIgnoreCase(file) && chosen.isFile();
        String renderKey = BUILTIN;
        if (custom) {
            try { renderKey = chosen.getCanonicalPath() + ":" + chosen.lastModified() + ":" + chosen.length(); }
            catch (java.io.IOException ignored) { renderKey = chosen.getAbsolutePath(); }
        }
        if (!custom) {
            if (BUILTIN.equals(wallpaperRenderKey) && wallpaperView.getDrawable() != null && wallpaperLoadingKey == null) return;
            wallpaperImageGeneration++;
            wallpaperLoadingKey = null;
            wallpaperRenderKey = BUILTIN;
            wallpaperView.setImageResource(R.drawable.doom);
            updatePalette(BUILTIN);
            return;
        }
        if (renderKey.equals(wallpaperRenderKey) && wallpaperView.getDrawable() != null && wallpaperLoadingKey == null) return;
        if (renderKey.equals(wallpaperLoadingKey)) return;
        final int generation = ++wallpaperImageGeneration;
        wallpaperLoadingKey = renderKey;
        final int targetWidth = Math.min(3840, getResources().getDisplayMetrics().widthPixels);
        final int targetHeight = Math.min(2160, getResources().getDisplayMetrics().heightPixels);
        final String requestedKey = renderKey;
        WALLPAPER_IMAGE_EXECUTOR.execute(() -> {
            Bitmap preview = decodeImage(chosen, 640, 360);
            final Bitmap[] previewHolder = new Bitmap[] {preview};
            if (preview != null) mainHandler.post(() -> {
                if (generation != wallpaperImageGeneration || wallpaperView == null) {
                    if (!preview.isRecycled()) preview.recycle();
                    return;
                }
                wallpaperView.setImageBitmap(preview);
                updatePalette(requestedKey);
            });
            Bitmap selected = decodeImage(chosen, targetWidth, targetHeight);
            mainHandler.post(() -> {
                if (generation != wallpaperImageGeneration || wallpaperView == null) {
                    if (selected != null && !selected.isRecycled()) selected.recycle();
                    return;
                }
                wallpaperLoadingKey = null;
                if (selected == null) {
                    if (previewHolder[0] != null) {
                        wallpaperRenderKey = requestedKey;
                    } else {
                        wallpaperRenderKey = BUILTIN;
                        wallpaperView.setImageResource(R.drawable.doom);
                        updatePalette(BUILTIN);
                    }
                } else {
                    wallpaperRenderKey = requestedKey;
                    wallpaperView.setImageBitmap(selected);
                    updatePalette(requestedKey);
                }
            });
        });
    }

    private void applyWallpaperMotion(float fraction) {
        float f = Math.max(0f, Math.min(1f, fraction));
        if (wallpaperView != null) {
            wallpaperView.animate().cancel();
            float scale = 1f + (ALL_APPS_WALLPAPER_ZOOM - 1f) * f;
            wallpaperView.setScaleX(scale); wallpaperView.setScaleY(scale); wallpaperView.setTranslationY(0f);
        }
        if (wallpaperTransitionShade != null) {
            wallpaperTransitionShade.animate().cancel();
            wallpaperTransitionShade.setAlpha(ALL_APPS_WALLPAPER_SHADE * f);
        }
    }

    private Bitmap decodeImage(File file, int targetWidth, int targetHeight) {
        BitmapFactory.Options options = new BitmapFactory.Options();
        options.inJustDecodeBounds = true;
        BitmapFactory.decodeFile(file.getAbsolutePath(), options);
        if (options.outWidth <= 0 || options.outHeight <= 0) return null;
        options.inSampleSize = 1;
        while (options.outWidth / (options.inSampleSize * 2) >= targetWidth
                && options.outHeight / (options.inSampleSize * 2) >= targetHeight) options.inSampleSize *= 2;
        // Bound decoded memory even for panoramas and high-resolution uploads.
        while ((long)(options.outWidth / options.inSampleSize) * (options.outHeight / options.inSampleSize)
                > 3840L * 2160L) options.inSampleSize *= 2;
        options.inJustDecodeBounds = false;
        return BitmapFactory.decodeFile(file.getAbsolutePath(), options);
    }

    private File wallpaperDir() {
        File dir = getExternalFilesDir("wallpapers");
        if (dir == null) dir = new File(getFilesDir(), "wallpapers");
        if (!dir.exists()) dir.mkdirs();
        return dir;
    }

    private String selectedWallpaper() {
        if (prefs == null) return BUILTIN;
        if (prefs.getBoolean(BUILTIN_WALLPAPER_DELETED_KEY, false)) prefs.edit().remove(BUILTIN_WALLPAPER_DELETED_KEY).apply();
        String selected = prefs.getString("wallpaper", BUILTIN);
        if (LEGACY_BUILTIN_WALLPAPER.equalsIgnoreCase(selected)) {
            prefs.edit().putString("wallpaper", BUILTIN).apply();
            selected = BUILTIN;
        }
        if (NO_WALLPAPER.equals(selected)) {
            prefs.edit().putString("wallpaper", BUILTIN).apply();
            return BUILTIN;
        }
        return selected;
    }

    private boolean isImage(File file) {
        String n = file.getName().toLowerCase(Locale.ROOT);
        return file.isFile() && (n.endsWith(".jpg") || n.endsWith(".jpeg") || n.endsWith(".png") || n.endsWith(".webp"));
    }

    private void bindNavToScroll(View scrollable) {
        scrollable.setOnScrollChangeListener((view, x, y, oldX, oldY) -> {
            if (scrollable == homeScroll && homeViewportAnimator == null) updateHomeHeroForScroll(y);
            if (scrollable != homeScroll) setNavCompact(x > dp(20) || y > dp(20));
        });
    }

    private void updateHomeHeroForScroll(int scrollY) {
        if (homeScroll == null || homeScroll.getChildCount() == 0) return;
        View content = homeScroll.getChildAt(0);
        if (!(content instanceof ViewGroup) || ((ViewGroup) content).getChildCount() == 0) return;
        View hero = ((ViewGroup) content).getChildAt(0);
        if (!(hero instanceof LinearLayout)) return;
        float scale = 1f - (1f - HOME_HERO_COMPACT_SCALE) * homeHeroCollapseFraction;
        hero.setTranslationY(scrollY - dpF(5f) * homeHeroCollapseFraction);
        if (homeViewportAnimator == null) {
            hero.setScaleX(scale); hero.setScaleY(scale);
            hero.setAlpha(homeHeroAlpha(homeHeroCollapseFraction));
            if (homeGreetingView != null) homeGreetingView.setAlpha(homeGreetingAlpha(homeHeroCollapseFraction));
            applyNavScale(homeHeroCollapseFraction);
        }
    }

    private float homeHeroAlpha(float fraction) {
        // Preserve the existing auto-hide rule for larger app libraries.
        return 1f - (1f - (homeChromeAutoHide ? 0f : HOME_HERO_COMPACT_ALPHA)) * fraction;
    }

    private float homeGreetingAlpha(float fraction) {
        return 1f - (1f - HOME_GREETING_COMPACT_ALPHA) * fraction;
    }

    /** Top icons retain their normal eased resize during viewport navigation. */
    private void applyNavScale(float fraction) {
        if (floatingNav == null) return;
        float s = 1f - (1f - navCompactSize / (float) navExpandedSize) * fraction;
        setFloatingNavPivot();
        floatingNav.setScaleX(s); floatingNav.setScaleY(s);
        navCompact = fraction > .5f;
    }

    private void setFloatingNavPivot() {
        if (floatingNav == null) return;
        float x = floatingNav.getWidth(), y = floatingNav.getHeight() / 2f;
        if (floatingNav.getPivotX() != x) floatingNav.setPivotX(x);
        if (floatingNav.getPivotY() != y) floatingNav.setPivotY(y);
    }

    private void setNavCompact(boolean compact) {
        if (floatingNav == null || navCompact == compact) return;
        navCompact = compact;
        float target = compact ? navCompactSize / (float) navExpandedSize : 1f;
        setFloatingNavPivot();
        floatingNav.animate().cancel();
        floatingNav.animate().scaleX(target).scaleY(target).setDuration(MOTION_NAV_MS).setInterpolator(EASE_MOVE).start();
    }

    private void hideSearchKeyboard() {
        searchKeyboardSuppressed = true;
        searchKeyboardOpenRequested = false;
        EditText target = searchField;
        if (target == null || target.getWindowToken() == null) return;
        target.setShowSoftInputOnFocus(false);
        InputMethodManager imm = (InputMethodManager) getSystemService(Context.INPUT_METHOD_SERVICE);
        if (imm != null) imm.hideSoftInputFromWindow(target.getWindowToken(), 0);
    }

    private boolean isSearchKeyboardVisible() {
        if (searchImeVisible) return true;
        Rect visibleFrame = new Rect(); getWindow().getDecorView().getWindowVisibleDisplayFrame(visibleFrame);
        return getResources().getDisplayMetrics().heightPixels - visibleFrame.bottom > dp(150);
    }

    private void dismissSearchKeyboard() {
        EditText target = searchField;
        hideSearchKeyboard();
        searchKeyboardOpenRequested = false;
        searchImeVisible = false;
        if (target != null) target.requestFocus();
    }

    private void activateSearchInput() {
        if (searchField == null) return;
        searchKeyboardSuppressed = false;
        searchField.setShowSoftInputOnFocus(true);
        searchField.requestFocus();
        showSearchKeyboard();
    }

    private void showSearchKeyboard() {
        final EditText target = searchField;
        if (target == null || searchKeyboardSuppressed) return;
        target.setShowSoftInputOnFocus(true);
        target.postDelayed(() -> {
            if (searchField != target || searchKeyboardSuppressed || !target.hasFocus() || !target.hasWindowFocus()) return;
            InputMethodManager imm = (InputMethodManager) getSystemService(Context.INPUT_METHOD_SERVICE);
            if (imm != null) {
                boolean shown = imm.showSoftInput(target, InputMethodManager.SHOW_FORCED);
                if (shown) searchKeyboardOpenRequested = true;
            }
        }, 220);
    }

    private LinearLayout pageColumn() {
        LinearLayout col = new LinearLayout(this); col.setOrientation(LinearLayout.VERTICAL);
        col.setClipChildren(false); col.setClipToPadding(false); col.setPadding(dp(42), dp(23), dp(42), dp(16)); return col;
    }

    private View pageTitle(String title, String subtitle) {
        LinearLayout b = new LinearLayout(this); b.setOrientation(LinearLayout.VERTICAL);
        b.addView(text(title, 34, 0xFFF5F5F5, Typeface.create("sans-serif-light", 0)));
        TextView sub = text(subtitle, 15, 0xD9FFFFFF, Typeface.create("sans-serif-light", 0));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(WRAP, WRAP); lp.topMargin = dp(7); b.addView(sub, lp); return b;
    }

    private void setWallpaperWithPreview() { setWallpaper(); root.invalidate(); }
    private int dp(float x) { return Math.round(x * getResources().getDisplayMetrics().density); }
    private float dpF(float x) { return x * getResources().getDisplayMetrics().density; }
    private TextView text(String s, float size, int color, Typeface typeface) {
        TextView t = new TextView(this); t.setText(s); t.setTextSize(size); t.setTextColor(color); t.setTypeface(typeface); t.setIncludeFontPadding(false); return t;
    }
    private GradientDrawable round(int color, float radius) { GradientDrawable d = new GradientDrawable(); d.setColor(color); d.setCornerRadius(radius); return d; }
    private GlassCard glass(int radius) { return new GlassCard(this, dp(radius)); }

    private static final class AppItem {
        final String pkg, label; final Intent intent; final Drawable icon, banner;
        AppItem(String pkg, String label, Intent intent, Drawable icon, Drawable banner) {
            this.pkg=pkg; this.label=label; this.intent=intent; this.icon=icon; this.banner=banner;
        }
    }

    private static final class NavGlyph {
        static final int SEARCH = 0, APPS = 1, SETTINGS = 2, FIRE_SETTINGS = 3, WIFI = 4, BLUETOOTH = 5;
    }

    /** Crisp vector icons stay lightweight on Fire OS 6. */
    private final class NavGlyphView extends View {
        private final int kind;
        private final android.graphics.Paint paint = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
        private int brightness = 255;
        NavGlyphView(Context context, int kind) { super(context); this.kind = kind; setFocusable(false); }
        void setDim(float dim) {
            int next = Math.max(0, Math.min(255, Math.round(255f * (1f - dim))));
            if (next == brightness) return;
            brightness = next;
            invalidate();
        }
        @Override protected void onDraw(android.graphics.Canvas canvas) {
            super.onDraw(canvas);
            float cx = getWidth() / 2f, cy = getHeight() / 2f, u = Math.min(getWidth(), getHeight()) / 24f;
            int glyph = iconGlassGlyphColor();
            // Match RoundedTileArtView's logo dimming. Keep the symbol opaque so
            // bright wallpaper cannot wash it out through view transparency.
            int level = 255 - (255-brightness)/3;
            paint.setColor(Color.rgb(Color.red(glyph)*level/255,
                    Color.green(glyph)*level/255, Color.blue(glyph)*level/255));
            paint.setStrokeWidth(2.0f * u); paint.setStrokeCap(android.graphics.Paint.Cap.ROUND);
            paint.setStrokeJoin(android.graphics.Paint.Join.ROUND); paint.setStyle(android.graphics.Paint.Style.STROKE);
            if (kind == NavGlyph.SEARCH) {
                canvas.drawCircle(cx - 2*u, cy - 2*u, 6.5f*u, paint);
                canvas.drawLine(cx + 3*u, cy + 3*u, cx + 9*u, cy + 9*u, paint);
            } else if (kind == NavGlyph.APPS) {
                paint.setStyle(android.graphics.Paint.Style.FILL);
                for (int y = -1; y <= 1; y++) for (int x = -1; x <= 1; x++) {
                    float r = 2.1f*u; canvas.drawRoundRect(cx + x*6.2f*u-r, cy + y*6.2f*u-r,
                            cx + x*6.2f*u+r, cy + y*6.2f*u+r, 1.2f*u, 1.2f*u, paint);
                }
            } else if (kind == NavGlyph.SETTINGS) {
                paint.setStyle(android.graphics.Paint.Style.FILL);
                for (int i = 0; i < 8; i++) {
                    canvas.save(); canvas.rotate(i*45, cx, cy);
                    canvas.drawRoundRect(cx-1.8f*u, cy-10.5f*u, cx+1.8f*u, cy-6.7f*u, 1*u, 1*u, paint);
                    canvas.restore();
                }
                paint.setStyle(android.graphics.Paint.Style.STROKE);
                canvas.drawCircle(cx, cy, 7.2f*u, paint); canvas.drawCircle(cx, cy, 2.6f*u, paint);
            } else if (kind == NavGlyph.WIFI) {
                float wy = cy + 6.5f * u;
                for (float r : new float[] { 4.8f, 9.2f, 13.6f }) {
                    canvas.drawArc(new android.graphics.RectF(cx - r * u, wy - r * u, cx + r * u, wy + r * u), 225, 90, false, paint);
                }
                paint.setStyle(android.graphics.Paint.Style.FILL);
                canvas.drawCircle(cx, wy, 1.6f * u, paint);
            } else if (kind == NavGlyph.BLUETOOTH) {
                android.graphics.Path bt = new android.graphics.Path();
                bt.moveTo(cx - 5.5f * u, cy - 4.5f * u); bt.lineTo(cx + 5f * u, cy + 4.5f * u); bt.lineTo(cx, cy + 9f * u);
                bt.lineTo(cx, cy - 9f * u); bt.lineTo(cx + 5f * u, cy - 4.5f * u); bt.lineTo(cx - 5.5f * u, cy + 4.5f * u);
                canvas.drawPath(bt, paint);
            } else if (kind == NavGlyph.FIRE_SETTINGS) {
                canvas.drawRoundRect(cx-10*u, cy-7*u, cx+10*u, cy+7*u, 1.6f*u, 1.6f*u, paint);
                canvas.drawLine(cx-3*u, cy+10*u, cx+3*u, cy+10*u, paint);
                canvas.drawLine(cx, cy+7*u, cx, cy+10*u, paint);
                canvas.save(); canvas.scale(.62f, .62f, cx+6*u, cy+5*u);
                paint.setStyle(android.graphics.Paint.Style.FILL);
                for (int i = 0; i < 8; i++) {
                    canvas.save(); canvas.rotate(i*45, cx+6*u, cy+5*u);
                    canvas.drawRoundRect(cx+4.4f*u, cy-5.5f*u, cx+7.6f*u, cy-2.4f*u, .8f*u, .8f*u, paint);
                    canvas.restore();
                }
                paint.setStyle(android.graphics.Paint.Style.STROKE);
                canvas.drawCircle(cx+6*u, cy+5*u, 4.5f*u, paint); canvas.drawCircle(cx+6*u, cy+5*u, 1.6f*u, paint);
                canvas.restore();
            }
        }
    }

    private final class HomeScrollView extends ScrollView {
        private boolean suppressFocusAutoScroll;
        private View deferredChild;
        private View deferredFocus;
        HomeScrollView(Context context) { super(context); }
        private ValueAnimator focusGlide;
        private boolean inFocusScroll;
        boolean isGliding() { return focusGlide != null; }
        void cancelGlide() { if (focusGlide != null) { ValueAnimator g = focusGlide; focusGlide = null; g.cancel(); } }
        /** Eased scroll that re-targets cleanly when the remote is pressed repeatedly. */
        void glideBy(int dy) {
            int from = getScrollY();
            int max = Math.max(0, getChildAt(0).getHeight() - (getHeight() - getPaddingTop() - getPaddingBottom()));
            int target = Math.max(0, Math.min(max, from + dy));
            if (target == from) return;
            cancelGlide();
            final ValueAnimator a = ValueAnimator.ofInt(from, target);
            focusGlide = a;
            a.setDuration(Math.min(160L, 80L + Math.round(Math.abs(target - from) * .10f)));
            a.setInterpolator(EASE_MOVE);
            a.addUpdateListener(v -> scrollTo(0, (Integer) v.getAnimatedValue()));
            a.addListener(new AnimatorListenerAdapter() {
                @Override public void onAnimationEnd(Animator animation) { if (focusGlide == a) focusGlide = null; }
            });
            a.start();
        }
        @Override public void scrollBy(int x, int y) {
            if (inFocusScroll) glideBy(y); else super.scrollBy(x, y);
        }
        void setSuppressFocusAutoScroll(boolean suppress) {
            if (suppress) cancelGlide();
            suppressFocusAutoScroll = suppress;
            if (!suppress) { deferredChild = null; deferredFocus = null; }
        }
        void finishFocusTransition() {
            suppressFocusAutoScroll = false;
            deferredChild = null; deferredFocus = null;
        }
        @Override public void requestChildFocus(View child, View focused) {
            if (suppressFocusAutoScroll) {
                deferredChild = child; deferredFocus = focused;
                if (getParent() != null) getParent().requestChildFocus(this, focused);
                return;
            }
            inFocusScroll = true; // ScrollView jumps with scrollBy() here; route it through the eased glide
            try { super.requestChildFocus(child, focused); } finally { inFocusScroll = false; }
        }
        @Override public boolean requestChildRectangleOnScreen(View child, Rect rectangle, boolean immediate) {
            if (suppressFocusAutoScroll) return false;
            rectangle.offset(child.getLeft() - child.getScrollX(), child.getTop() - child.getScrollY());
            int delta = computeScrollDeltaToGetChildRectOnScreen(rectangle);
            if (delta == 0) return false;
            glideBy(delta);
            return true;
        }
    }

    /** Small GPU shader glow; it redraws only when D-pad focus changes. */
    private final class AmbientGlowView extends View {
        private final android.graphics.Paint glowPaint = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
        private int glowColor;
        private float glowX, glowY;
        private boolean hasGlowPosition;
        private ValueAnimator glowAnimator;
        private android.graphics.RadialGradient glowShader; private int shaderColor; private float shaderRadius;
        AmbientGlowView(Context context) { super(context); }
        /** Trails the tile smoothly while it moves with the scroll (the focus glide is cancelled so only one writer moves the glow). */
        void follow(View anchor) {
            if (glowColor == 0 || anchor == null) return;
            if (glowAnimator != null) { glowAnimator.cancel(); glowAnimator = null; }
            anchor.getLocationOnScreen(screenLocationScratch);
            float tx = screenLocationScratch[0] + anchor.getWidth() * .5f;
            float ty = screenLocationScratch[1] + anchor.getHeight() * .5f;
            if (!hasGlowPosition) { glowX = tx; glowY = ty; }
            else { glowX = tx; glowY = ty; }
            hasGlowPosition = true;
            postInvalidateOnAnimation();
        }
        void settle(View anchor) {
            if (glowColor == 0 || anchor == null) return;
            anchor.getLocationOnScreen(screenLocationScratch);
            glowX = screenLocationScratch[0] + anchor.getWidth() * .5f;
            glowY = screenLocationScratch[1] + anchor.getHeight() * .5f;
            hasGlowPosition = true;
            invalidate();
        }
        void setFocus(int color, View anchor) {
            if (glowAnimator != null) { glowAnimator.cancel(); glowAnimator = null; }
            if (color == 0 || anchor == null) {
                glowColor = 0;
                invalidate();
                return;
            }
            int[] point = new int[2]; anchor.getLocationOnScreen(point);
            float targetX = point[0] + anchor.getWidth() * .5f;
            float targetY = point[1] + anchor.getHeight() * .5f;
            glowColor = color;
            if (!hasGlowPosition || Math.abs(targetX - glowX) + Math.abs(targetY - glowY) < dp(2)) {
                glowX = targetX; glowY = targetY; hasGlowPosition = true; invalidate(); return;
            }
            final float fromX = glowX, fromY = glowY;
            ValueAnimator glide = ValueAnimator.ofFloat(0f, 1f);
            glowAnimator = glide;
            glide.setDuration(MOTION_GLOW_MS);
            glide.setInterpolator(EASE_MOVE);
            glide.addUpdateListener(a -> {
                float t = (Float) a.getAnimatedValue();
                glowX = fromX + (targetX - fromX) * t;
                glowY = fromY + (targetY - fromY) * t;
                postInvalidateOnAnimation();
            });
            glide.addListener(new AnimatorListenerAdapter() {
                @Override public void onAnimationEnd(Animator animation) {
                    if (glowAnimator == glide) glowAnimator = null;
                }
            });
            glide.start();
        }
        @Override protected void onDraw(android.graphics.Canvas canvas) {
            if (glowColor == 0) return;
            float radius = Math.max(dp(220), getWidth() * .28f);
            if (glowShader == null || shaderColor != glowColor || shaderRadius != radius) {
                int soft = Color.argb(28, Color.red(glowColor), Color.green(glowColor), Color.blue(glowColor));
                glowShader = new android.graphics.RadialGradient(0f, 0f, radius, soft, 0x00000000, android.graphics.Shader.TileMode.CLAMP);
                shaderColor = glowColor; shaderRadius = radius;
                glowPaint.setShader(glowShader);
            }
            canvas.save(); canvas.translate(glowX, glowY);
            canvas.drawCircle(0f, 0f, radius, glowPaint);
            canvas.restore();
        }
    }

    /** Cached neutral contact shadow, drawn only behind focused app artwork. */
    private static final class SpotlightHaloView extends View {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        SpotlightHaloView(Context context) {
            super(context);
            setFocusable(false);
            setClickable(false);
            setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
            setAlpha(0f);
            paint.setShader(new android.graphics.RadialGradient(0f, 0f, 1f,
                    new int[] {0x80000000, 0x55000000, 0x20000000, 0x00000000},
                    new float[] {0f, .48f, .78f, 1f}, android.graphics.Shader.TileMode.CLAMP));
        }
        @Override protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            canvas.save();
            canvas.translate(getWidth() * .5f, getHeight() * .58f);
            canvas.scale(getWidth() * .48f, getHeight() * .42f);
            canvas.drawCircle(0f, 0f, 1f, paint);
            canvas.restore();
        }
    }

    private final class GlassCard extends FrameLayout {
        private final GradientDrawable idle = round(0x50101F3A, dp(18));
        private final GradientDrawable activeBg = round(0x74335D97, dp(18));
        private final GradientDrawable focusedBg = round(0x403F6FB0, dp(18));
        private final GradientDrawable sheen = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                new int[] {0x32FFFFFF, 0x00FFFFFF});
        private boolean floatingStyle;
        private boolean appTile;
        private boolean spotlightEnabled;
        private SpotlightHaloView spotlightHalo;
        private TextView floatingLabel;
        private RoundedTileArtView roundedTileArt;
        private ValueAnimator spotlightAnimator;
        private int spotlightTarget;
        private float spotlightDim, spotlightGlow;
        private View counterflowCell;
        private float counterflowTargetY;
        private View orbitCell;
        private float orbitTargetRotation, orbitTargetY;
        private final Paint navGlassPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF navGlassBounds = new RectF();
        private final Paint spotlightDimPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final int radius;
        private boolean focused, active;
        private int ambientColor = 0xFF258BFF;
        private int focusEffectColor = 0xFF00651E;
        private final Paint edgePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint edgeHaloPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private Path edgePath;
        private final Path edgeCoreSweepPath = new Path();
        private final Path edgeOutlineSweepPath = new Path();
        private final Path edgeHaloSweepPath = new Path();
        private final android.graphics.PathMeasure edgeMeasure = new android.graphics.PathMeasure();
        private final float[] edgeLeftContour = new float[130];
        private final float[] edgeRightContour = new float[130];
        private final float[] edgeMeasurePosition = new float[2];
        private final float[] edgeMeasureTangent = new float[2];
        private float edgePathLength;
        private float edgePhase;
        private float edgePhaseShift, edgeSkipFrom;
        private boolean edgeSkipping;
        private float edgeAlpha;
        private ValueAnimator edgeAnimator;
        void setAppTile(boolean value) {
            appTile = value;
            if (value) {
                setBackground(null); setForeground(null); setElevation(0f); setStateListAnimator(null);
                refreshFocusEffectColor();
            }
        }
        void setSpotlightEnabled(boolean value) {
            spotlightEnabled = value;
            if(value && roundedTileArt!=null)roundedTileArt.syncTileFocus(spotlightGlow);
            if (value) {
                setEdgeFocused(false);
                // Fire OS 6 may add its own focus highlight; use the spotlight alone.
                if (android.os.Build.VERSION.SDK_INT >= 26) {
                    try { View.class.getMethod("setDefaultFocusHighlightEnabled", boolean.class).invoke(this, false); }
                    catch (Exception ignored) { }
                }
            }
        }

        void setFloatingLabel(TextView label) {
            floatingLabel = label;
            // Retain measured label space and original typography.
            label.setAlpha(spotlightTarget > 0 ? 1f : 0f);
            label.setTranslationY(spotlightTarget > 0 ? 0f : dpF(4f));
        }

        boolean isSpotlightEntering() {
            return spotlightTarget == 1 && spotlightAnimator != null && spotlightAnimator.isStarted();
        }

        /** State: 1 = focused, -1 = dimmed neighbour, 0 = focus outside the group. */
        void animateSpotlight(int target, View cell) {
            if (!spotlightEnabled) return;
            if (spotlightTarget == target && counterflowCell == cell) return;
            // Capture the previous target before retargeting. Only a tile
            // losing focus dips; a subsequent focus gain starts at its
            // actual rendered position, including an interrupted dip.
            final boolean departing = cell != null && spotlightTarget > 0 && target <= 0;
            final float lift = cell != null && target > 0 ? -dpF(COUNTERFLOW_LIFT_DP) : 0f;
            spotlightTarget = target;
            counterflowCell = cell;
            counterflowTargetY = lift;
            if (spotlightAnimator != null) { spotlightAnimator.cancel(); spotlightAnimator = null; }
            animate().cancel();
            final float startScale = getScaleX(), startDim = spotlightDim, startGlow = spotlightGlow;
            final float endScale = spotlightScaleFor(target);
            final float endDim = spotlightDimFor(target);
            final float endGlow = target > 0 ? 1f : 0f;
            final float startLift = cell == null ? 0f : cell.getTranslationY();
            final float dip = dpF(COUNTERFLOW_DIP_DP);
            final float labelStartAlpha = floatingLabel == null ? 0f : floatingLabel.getAlpha();
            final float labelStartY = floatingLabel == null ? 0f : floatingLabel.getTranslationY();
            final float labelEndAlpha = target > 0 ? 1f : 0f;
            final float labelEndY = target > 0 ? 0f : dpF(4f);
            if (reduceMotionEnabled()) {
                applySpotlight(endScale, endDim, endGlow);
                applyCounterflow(lift);
                applyFloatingLabel(labelEndAlpha, labelEndY);
                return;
            }
            final ValueAnimator motion = ValueAnimator.ofFloat(0f, 1f);
            spotlightAnimator = motion;
            motion.setDuration(spotlightRepeatDispatch ? SPOTLIGHT_REPEAT_MS
                    : floatingStyle ? NAV_SPOTLIGHT_MS : SPOTLIGHT_MS);
            motion.setInterpolator(floatingStyle ? EASE_MOVE : settingsEase);
            motion.addUpdateListener(a -> {
                float t = (Float) a.getAnimatedValue();
                applySpotlight(startScale + (endScale - startScale) * t,
                        startDim + (endDim - startDim) * t, startGlow + (endGlow - startGlow) * t);
                float position = startLift + (lift - startLift) * t;
                if (departing) {
                    // Two smooth segments, with a brief downward overshoot
                    // before settling exactly onto the original baseline.
                    if (t < COUNTERFLOW_DIP_PEAK) {
                        float u = t / COUNTERFLOW_DIP_PEAK;
                        u = u * u * (3f - 2f * u);
                        position = startLift + (dip - startLift) * u;
                    } else {
                        float u = (t - COUNTERFLOW_DIP_PEAK) / (1f - COUNTERFLOW_DIP_PEAK);
                        u = u * u * (3f - 2f * u);
                        position = dip * (1f - u);
                    }
                }
                applyCounterflow(position);
                applyFloatingLabel(labelStartAlpha + (labelEndAlpha - labelStartAlpha) * t,
                        labelStartY + (labelEndY - labelStartY) * t);
            });
            motion.addListener(new AnimatorListenerAdapter() {
                @Override public void onAnimationEnd(Animator animation) {
                    if (spotlightAnimator == motion) spotlightAnimator = null;
                }
            });
            motion.start();
        }

        void animateOrbitSpotlight(int target, View cell, float rotation, float lift) {
            if (!spotlightEnabled) return;
            if (spotlightTarget == target && orbitCell == cell
                    && orbitTargetRotation == rotation && orbitTargetY == lift) return;
            spotlightTarget = target;
            orbitCell = cell;
            orbitTargetRotation = rotation;
            orbitTargetY = lift;
            if (cell != null) cell.setCameraDistance(dpF(900f));
            if (spotlightAnimator != null) { spotlightAnimator.cancel(); spotlightAnimator = null; }
            animate().cancel();
            final float startScale = getScaleX(), startDim = spotlightDim, startGlow = spotlightGlow;
            final float endScale = spotlightScaleFor(target);
            final float endDim = spotlightDimFor(target);
            final float endGlow = target > 0 ? 1f : 0f;
            final float startRotation = cell == null ? 0f : cell.getRotationY();
            final float startLift = cell == null ? 0f : cell.getTranslationY();
            final float labelStartAlpha = floatingLabel == null ? 0f : floatingLabel.getAlpha();
            final float labelStartY = floatingLabel == null ? 0f : floatingLabel.getTranslationY();
            final float labelEndAlpha = target > 0 ? 1f : 0f;
            final float labelEndY = target > 0 ? 0f : dpF(4f);
            if (reduceMotionEnabled()) {
                applySpotlight(endScale, endDim, endGlow);
                applyOrbit(rotation, lift);
                applyFloatingLabel(labelEndAlpha, labelEndY);
                return;
            }
            final ValueAnimator motion = ValueAnimator.ofFloat(0f, 1f);
            spotlightAnimator = motion;
            motion.setDuration(spotlightRepeatDispatch ? SPOTLIGHT_REPEAT_MS
                    : floatingStyle ? NAV_SPOTLIGHT_MS : SPOTLIGHT_MS);
            motion.setInterpolator(floatingStyle ? EASE_MOVE : settingsEase);
            motion.addUpdateListener(a -> {
                float t = (Float) a.getAnimatedValue();
                applySpotlight(startScale + (endScale - startScale) * t,
                        startDim + (endDim - startDim) * t, startGlow + (endGlow - startGlow) * t);
                applyOrbit(startRotation + (rotation - startRotation) * t,
                        startLift + (lift - startLift) * t);
                applyFloatingLabel(labelStartAlpha + (labelEndAlpha - labelStartAlpha) * t,
                        labelStartY + (labelEndY - labelStartY) * t);
            });
            motion.addListener(new AnimatorListenerAdapter() {
                @Override public void onAnimationEnd(Animator animation) {
                    if (spotlightAnimator == motion) spotlightAnimator = null;
                }
            });
            motion.start();
        }

        private void applyOrbit(float rotation, float lift) {
            if (orbitCell == null) return;
            orbitCell.setRotationY(rotation);
            orbitCell.setTranslationY(lift);
        }

        private void applyCounterflow(float lift) {
            if (counterflowCell != null) counterflowCell.setTranslationY(lift);
        }

        private float spotlightScaleFor(int target) {
            return floatingStyle ? 1f : target > 0 ? SPOTLIGHT_SCALE : target < 0 ? SPOTLIGHT_DIM_SCALE : 1f;
        }

        private float spotlightDimFor(int target) {
            return floatingStyle ? (target > 0 ? 0f : .68f) : target < 0 ? SPOTLIGHT_DIM_AMOUNT : 0f;
        }

        private void applySpotlight(float scale, float dim, float glow) {
            setScaleX(scale); setScaleY(scale);
            spotlightDim = dim; spotlightGlow = glow;
            if (roundedTileArt != null) {
                roundedTileArt.syncTileFocus(glow);
                roundedTileArt.setDim(dim);
            }
            // App tiles keep their glass pane opaque and dim only their artwork.
            // Do the same for top controls instead of fading the entire button.
            if (floatingStyle) {
                setAlpha(1f);
                for (int i=0;i<getChildCount();i++) {
                    View child=getChildAt(i);
                    if (child instanceof NavGlyphView) ((NavGlyphView)child).setDim(dim);
                }
            }
            if (spotlightHalo != null) spotlightHalo.setAlpha(glow);
            invalidate();
        }

        private void applyFloatingLabel(float alpha, float translationY) {
            if (floatingLabel == null) return;
            floatingLabel.setAlpha(alpha);
            floatingLabel.setTranslationY(translationY);
        }

        void refreshFocusEffectColor() { focusEffectColor = getFocusEffectColor(); invalidate(); }
        private int getBrighterFocusEffectColor() {
            final float lift = .14f;
            final float brightness = 1.30f;
            return Color.rgb(
                    Math.min(255, Math.round((Color.red(focusEffectColor) + (255 - Color.red(focusEffectColor)) * lift) * brightness)),
                    Math.min(255, Math.round((Color.green(focusEffectColor) + (255 - Color.green(focusEffectColor)) * lift) * brightness)),
                    Math.min(255, Math.round((Color.blue(focusEffectColor) + (255 - Color.blue(focusEffectColor)) * lift) * brightness)));
        }
        private int getContrastShadowColor() {
            float luminance = .2126f * Color.red(focusEffectColor)
                    + .7152f * Color.green(focusEffectColor) + .0722f * Color.blue(focusEffectColor);
            int alpha = Math.round((180f - Math.min(255f, luminance) * .18f) * .70f);
            return Color.argb(alpha, 0, 0, 0);
        }
        void setAmbientColor(int color) { ambientColor = color; if (focused && ambientGlow != null) ambientGlow.setFocus(color, this); }
        void setFloatingStyle(boolean enabled) { floatingStyle = enabled; if (enabled) {
            setBackground(null); setElevation(0);
            setForeground(null); setStateListAnimator(null); setClipToOutline(true); setWillNotDraw(false);
            refreshFocusEffectColor();
            disablePlatformFocusHighlight(this);
            setOutlineProvider(new android.view.ViewOutlineProvider() {
                @Override public void getOutline(View v, android.graphics.Outline outline) { outline.setRoundRect(0, 0, v.getWidth(), v.getHeight(), Math.min(v.getWidth(), v.getHeight()) / 2f); }
            });
        } }
        GlassCard(Context context, int radius) {
            super(context); this.radius = radius; setFocusable(true); setClickable(true); setClipChildren(false);
            idle.setCornerRadius(radius); activeBg.setCornerRadius(radius); focusedBg.setCornerRadius(radius); sheen.setCornerRadius(radius);
            setBackground(idle); setElevation(dp(4));
            setOnFocusChangeListener((v, hasFocus) -> {
                if (roundedTileArt != null) roundedTileArt.focusLogo(hasFocus);
                focused = hasFocus; setBackground(appTile || floatingStyle ? null
                        : (focused ? focusedBg : active ? activeBg : idle));
                if (spotlightEnabled) {
                    final List<GlassCard> group = spotlightGroup(this);
                    if (hasFocus) updateSpotlightGroup(group, this);
                    else if (group != null) {
                        // Focus loss precedes gain on D-pad moves. Defer only the
                        // group-exit check to avoid flashing all tiles bright.
                        mainHandler.post(() -> {
                            if (spotlightGroup(this) != group) return;
                            if (indexOfCard(group, getCurrentFocus()) < 0)
                                updateSpotlightGroup(group, null);
                        });
                    }
                    return;
                }
                animate().cancel();
                float z = appTile ? (hasFocus ? dp(5) : 0f) : floatingStyle ? 0f : dp(hasFocus ? 14 : 3);
                long focusDuration = appTile
                        ? (hasFocus ? MOTION_APP_TILE_FOCUS_IN_MS : MOTION_APP_TILE_FOCUS_OUT_MS)
                        : (hasFocus ? MOTION_FOCUS_IN_MS : MOTION_FOCUS_OUT_MS);
                android.view.animation.Interpolator focusCurve = appTile
                        ? EASE_MOVE : (hasFocus ? EASE_OUT : EASE_MOVE);
                float focusedScale = appTile ? 1.04f : 1.08f;
                animate().scaleX(hasFocus ? focusedScale : 1f).scaleY(hasFocus ? focusedScale : 1f).translationZ(z)
                        .setInterpolator(focusCurve).setDuration(focusDuration).start();
                if (!appTile && ambientGlow != null) ambientGlow.setFocus(hasFocus ? ambientColor : 0, hasFocus ? this : null);
                if (floatingStyle) animateFocusMix(hasFocus);
                if (appTile || floatingStyle) setEdgeFocused(hasFocus);
                invalidate();
            });
        }
        void setActive(boolean value) {
            active=value;
            if (floatingStyle) { invalidate(); return; }
            if (!focused) setBackground(appTile ? null : (active ? activeBg : idle));
        }
        private float focusMix;
        private ValueAnimator mixAnimator;
        private void animateFocusMix(boolean on) {
            if (mixAnimator != null) mixAnimator.cancel();
            final ValueAnimator a = ValueAnimator.ofFloat(focusMix, on ? 1f : 0f);
            mixAnimator = a;
            a.setDuration(on ? MOTION_FOCUS_IN_MS : MOTION_FOCUS_OUT_MS);
            a.setInterpolator(on ? EASE_OUT : EASE_MOVE);
            a.addUpdateListener(v -> { focusMix = (Float) v.getAnimatedValue(); invalidate(); });
            a.start();
        }
        private float navStyleFocus() {
            return Math.max(0f, Math.min(1f, spotlightEnabled ? spotlightGlow : focusMix));
        }
        @Override protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            if (!floatingStyle || getWidth() <= 0 || getHeight() <= 0) return;
            navGlassBounds.set(0, 0, getWidth(), getHeight());
            float corner = Math.min(radius, Math.min(getWidth(), getHeight()) * .5f);
            drawIconGlassBase(canvas, navGlassBounds, corner, navGlassPaint);
            // Apply the existing spotlight progress to the selected style.
            // No extra animator, translation, scale, or duration is introduced.
            float focus = navStyleFocus();
            if (iconStyle == 1 && focus > 0f) {
                navGlassPaint.setColor(iconGlassFocusColor());
                navGlassPaint.setAlpha(Math.round(255f*focus));
                canvas.drawRoundRect(navGlassBounds, corner, corner, navGlassPaint);
            }
        }
        private final Paint drawPaint = new Paint(3);
        private final RectF drawRect = new RectF();
        private final RectF ringRect = new RectF();
        private android.graphics.LinearGradient sheenShader;
        @Override protected void dispatchDraw(android.graphics.Canvas canvas) {
            android.graphics.Paint p = drawPaint;
            super.dispatchDraw(canvas);
            android.graphics.RectF r = drawRect; r.set(0, 0, getWidth(), getHeight());
            if (roundedTileArt == null && !floatingStyle) {
                if (sheenShader == null) sheenShader = new android.graphics.LinearGradient(0, 0, 0, getHeight() * .62f, 0x36FFFFFF, 0x00FFFFFF, android.graphics.Shader.TileMode.CLAMP);
                p.setStyle(Paint.Style.FILL); p.setShader(sheenShader);
                canvas.drawRoundRect(r, radius, radius, p); p.setShader(null);
            }
            if (floatingStyle) {
                float focus = Math.max(navStyleFocus(), active ? .22f : 0f);
                float corner = Math.min(radius, Math.min(r.width(),r.height())*.5f);
                drawIconGlassRim(canvas, r, corner, navGlassPaint, focus, 1f);
            }
            if (!appTile && !floatingStyle) {
                p.setStyle(android.graphics.Paint.Style.STROKE); p.setStrokeWidth(dp(floatingStyle ? (focused ? 2.2f : active ? 1.5f : .9f) : (focused ? 2.4f : active ? 1.2f : .8f)));
                p.setColor(floatingStyle ? (focused ? 0x81C9E7FF : active ? 0xB477C5FF : 0x664E83B0)
                        : focused ? 0x76C8CFFF : active ? 0x9A73B5EF : 0x626A8FB8);
                canvas.drawRoundRect(r, radius, radius, p);
            }
            if (focused && !appTile && !floatingStyle) { // preserve non-app tile focus styling
                p.setStrokeWidth(dp(3));
                int base = floatingStyle ? 53 : 38;
                for (int i = 1; i <= 5; i++) {
                    p.setColor(Color.argb(base - i * (base / 6), 120, 185, 255));
                    float g = dp(3) * i;
                    ringRect.set(-g, -g, getWidth() + g, getHeight() + g); canvas.drawRoundRect(ringRect, radius + g, radius + g, p);
                }
            }
            if (spotlightEnabled) {
                // A black overlay multiplies the finished artwork's RGB values;
                // unlike view alpha, it does not let the wallpaper show through.
                if (!floatingStyle && roundedTileArt == null && spotlightDim > 0f) {
                    spotlightDimPaint.setColor(Color.argb(Math.round(255f * spotlightDim), 0, 0, 0));
                    canvas.drawRoundRect(r, radius, radius, spotlightDimPaint);
                }
            } else drawEdgeSweep(canvas);
        }

        @Override protected void onSizeChanged(int w, int h, int oldw, int oldh) {
            super.onSizeChanged(w, h, oldw, oldh);
            sheenShader = null;
            if (w <= 0 || h <= 0) { edgePath = null; edgePathLength = 0f; return; }
            float inset = dpF(.5f);
            RectF bounds = new RectF(inset, inset, w - inset, h - inset);
            float corner = Math.max(0, radius - inset);
            edgePath = new Path();
            edgePath.addRoundRect(bounds, corner, corner, Path.Direction.CW);
            edgeMeasure.setPath(edgePath, false);
            edgePathLength = edgeMeasure.getLength();
            edgePaint.setStyle(Paint.Style.STROKE); edgePaint.setStrokeCap(Paint.Cap.ROUND); edgePaint.setStrokeJoin(Paint.Join.ROUND);
            edgeHaloPaint.setStyle(Paint.Style.STROKE); edgeHaloPaint.setStrokeCap(Paint.Cap.ROUND); edgeHaloPaint.setStrokeJoin(Paint.Join.ROUND);
        }

        private boolean reduceMotionEnabled() {
            try {
                return Settings.Global.getFloat(getContentResolver(), Settings.Global.ANIMATOR_DURATION_SCALE, 1f) <= 0f
                        || Settings.Global.getFloat(getContentResolver(), Settings.Global.TRANSITION_ANIMATION_SCALE, 1f) <= 0f;
            } catch (RuntimeException ignored) { return false; }
        }

        private void setEdgeFocused(boolean hasFocus) {
            if (edgeAnimator != null) { edgeAnimator.cancel(); edgeAnimator = null; }
            if (hasFocus) {
                edgePhase = 0f; edgePhaseShift = 0f; edgeSkipping = false;
                edgeAlpha = 1f;
                if (!reduceMotionEnabled()) {
                    ValueAnimator travel = ValueAnimator.ofFloat(0f, 1f);
                    edgeAnimator = travel;
                    travel.setDuration(6000L); travel.setRepeatCount(ValueAnimator.INFINITE);
                    travel.setInterpolator(new LinearInterpolator());
                    travel.addUpdateListener(a -> {
                        float f = (Float) a.getAnimatedValue();
                        if (viewportMotionBusy()) { // path tessellation each frame is the costliest thing on Fire TV: hold the dashes still while scrolling
                            if (!edgeSkipping) { edgeSkipping = true; edgeSkipFrom = f; }
                            return;
                        }
                        if (edgeSkipping) { edgePhaseShift -= f - edgeSkipFrom; edgeSkipping = false; }
                        float phase = f + edgePhaseShift;
                        edgePhase = phase - (float) Math.floor(phase);
                        postInvalidateOnAnimation();
                    });
                    travel.start();
                }
                invalidate();
                return;
            }
            // Clear synchronously on focus loss. No previous-tile fade or trailing glow.
            edgeAlpha = 0f;
            invalidate();
        }

        private void drawEdgeSweep(Canvas canvas) {
            if (!(appTile || floatingStyle) || edgePath == null || edgePathLength <= 0f || edgeAlpha <= 0f) return;
            int glowColor = getBrighterFocusEffectColor();
            // Keep the full rounded rectangle connected with a thin, faded blue stroke.
            edgePaint.setShader(null); edgePaint.setPathEffect(null); edgePaint.setAlpha(255);
            edgePaint.clearShadowLayer();
            // Faint, thin connecting line so the two travelling dashes stay distinct with faded ends.
            edgePaint.setStrokeWidth(dpF(1.0f));
            edgePaint.setColor(Color.argb(Math.round(120 * edgeAlpha), Color.red(glowColor),
                    Color.green(glowColor), Color.blue(glowColor)));
            canvas.drawPath(edgePath, edgePaint);

            // Two bright dashes travel counter-clockwise around the rounded path.
            // Layered strokes create a soft neon halo without covering app artwork.
            float dashLength = edgePathLength * .4004f; // 30% longer than the previous 30.8% segment
            float travel = (1f - edgePhase) * edgePathLength;
            for (int segment = 0; segment < 2; segment++) {
                float start = (travel + segment * edgePathLength * .5f) % edgePathLength;
                drawNeonSegment(canvas, start, dashLength, glowColor);
            }
            edgePaint.setAlpha(255); edgeHaloPaint.setAlpha(255);
        }

        private int deepOutlineColor(int color) {
            return Color.rgb(Math.round(Color.red(color) * .36f), Math.round(Color.green(color) * .36f), Math.round(Color.blue(color) * .36f));
        }

        private void drawNeonSegment(Canvas canvas, float start, float length, int glowColor) {
            // Build a single filled contour with smoothly narrowing ends. This
            // keeps the fade continuous without the dotted appearance of many strokes.
            buildTaperedSweep(edgeHaloSweepPath, start, length, dpF(4.2000f));
            buildTaperedSweep(edgeCoreSweepPath, start, length, dpF(2.2f));
            edgeHaloPaint.setStyle(Paint.Style.FILL);
            edgeHaloPaint.clearShadowLayer();
            edgeHaloPaint.setColor(glowColor);
            edgeHaloPaint.setAlpha(Math.round(84 * edgeAlpha));
            canvas.drawPath(edgeHaloSweepPath, edgeHaloPaint);
            buildTaperedSweep(edgeOutlineSweepPath, start, length, dpF(3.4f));
            edgePaint.setStyle(Paint.Style.FILL);
            edgePaint.setColor(deepOutlineColor(glowColor));
            edgePaint.setAlpha(Math.round(230 * edgeAlpha));
            canvas.drawPath(edgeOutlineSweepPath, edgePaint);
            edgePaint.setColor(glowColor);
            edgePaint.setAlpha(Math.round(255 * edgeAlpha));
            canvas.drawPath(edgeCoreSweepPath, edgePaint);
            edgePaint.setStyle(Paint.Style.STROKE);
            edgeHaloPaint.setStyle(Paint.Style.STROKE);
        }

        private void buildTaperedSweep(Path out, float start, float length, float fullWidth) {
            final int samples = edgeLeftContour.length / 2 - 1;
            out.reset();
            for (int i = 0; i <= samples; i++) {
                float progress = i / (float) samples;
                float distance = (start + length * progress) % edgePathLength;
                if (!edgeMeasure.getPosTan(distance, edgeMeasurePosition, edgeMeasureTangent)) continue;
                float fade = Math.min(1f, Math.min(progress / .16f, (1f - progress) / .16f));
                fade = fade * fade * (3f - 2f * fade);
                float halfWidth = fullWidth * .5f * fade;
                float offsetX = -edgeMeasureTangent[1] * halfWidth;
                float offsetY = edgeMeasureTangent[0] * halfWidth;
                int index = i * 2;
                edgeLeftContour[index] = edgeMeasurePosition[0] + offsetX;
                edgeLeftContour[index + 1] = edgeMeasurePosition[1] + offsetY;
                edgeRightContour[index] = edgeMeasurePosition[0] - offsetX;
                edgeRightContour[index + 1] = edgeMeasurePosition[1] - offsetY;
            }
            out.moveTo(edgeLeftContour[0], edgeLeftContour[1]);
            for (int i = 1; i <= samples; i++) out.lineTo(edgeLeftContour[i * 2], edgeLeftContour[i * 2 + 1]);
            for (int i = samples; i >= 0; i--) out.lineTo(edgeRightContour[i * 2], edgeRightContour[i * 2 + 1]);
            out.close();
        }

        @Override protected void onDetachedFromWindow() {
            if (edgeAnimator != null) { edgeAnimator.cancel(); edgeAnimator = null; }
            if (spotlightAnimator != null) {
                spotlightAnimator.cancel(); spotlightAnimator = null;
                applySpotlight(spotlightScaleFor(spotlightTarget), spotlightDimFor(spotlightTarget),
                        spotlightTarget > 0 ? 1f : 0f);
                if (isClassicAnimationProfile()) applyOrbit(orbitTargetRotation, orbitTargetY);
                else applyCounterflow(counterflowTargetY);
                applyFloatingLabel(spotlightTarget > 0 ? 1f : 0f,
                        spotlightTarget > 0 ? 0f : dpF(4f));
            }
            super.onDetachedFromWindow();
        }
    }
}
