package app.ayufa.extension.twitch;

import android.content.Context;
import android.content.SharedPreferences;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Runtime-configurable settings for the Ayufa Twitch patches, backed by
 * {@link SharedPreferences} so toggles and proxy choices apply without re-patching.
 */
public final class TwitchSettings {

    private static final String PREFS_NAME = "ayufa_twitch_prefs";
    private static final String KEY_HIDE_ADS = "hide_ads";
    private static final String KEY_STREAM_AD_BLOCK = "stream_ad_block";
    private static final String KEY_SHOW_DELETED = "show_deleted_messages";
    private static final String KEY_DISABLE_TRACKING = "disable_tracking";
    private static final String KEY_AUTO_CLAIM_POINTS = "auto_claim_points";
    private static final String KEY_AUTO_CLAIM_DROPS = "auto_claim_drops";
    private static final String KEY_AUTO_CLAIM_STREAK = "auto_claim_watch_streak";
    private static final String KEY_STARTUP_TAB = "startup_tab";
    private static final String KEY_PROXY_PRESET = "proxy_preset";
    private static final String KEY_CUSTOM_PROXY_URL = "custom_proxy_url";

    public static final String PRESET_EU = "eu";
    public static final String PRESET_AS = "as";
    public static final String PRESET_EU2 = "eu2";
    public static final String PRESET_CUSTOM = "custom";

    public static final String TAB_DEFAULT = "default";
    public static final String TAB_FOLLOWING = "following";
    public static final String TAB_LIVE = "live";
    public static final String TAB_CLIPS = "clips";

    private static final String URL_EU =
            "https://eu.luminous.dev/live/{channel}?allow_source=true&allow_audio_only=true&fast_bread=true";
    private static final String URL_AS =
            "https://as.luminous.dev/live/{channel}?allow_source=true&allow_audio_only=true&fast_bread=true";
    private static final String URL_EU2 =
            "https://eu2.luminous.dev/live/{channel}?allow_source=true&allow_audio_only=true&fast_bread=true";

    private static volatile Context cachedAppContext;

    private TwitchSettings() {
    }

    public static void init(Context context) {
        if (context != null) {
            Context app = context.getApplicationContext();
            cachedAppContext = app != null ? app : context;
        }
    }

    private static Context resolveContext() {
        Context ctx = cachedAppContext;
        if (ctx != null) {
            return ctx;
        }
        try {
            Class<?> at = Class.forName("android.app.ActivityThread");
            Method currentApplication = at.getMethod("currentApplication");
            Object app = currentApplication.invoke(null);
            if (app instanceof Context) {
                cachedAppContext = (Context) app;
                return cachedAppContext;
            }
        } catch (Throwable ignored) {
        }
        return null;
    }

    private static SharedPreferences prefs() {
        try {
            Context ctx = resolveContext();
            if (ctx == null) {
                return null;
            }
            return ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        } catch (Throwable ignored) {
            return null;
        }
    }

    public static boolean hideAds() {
        try {
            SharedPreferences sp = prefs();
            return sp == null || sp.getBoolean(KEY_HIDE_ADS, true);
        } catch (Throwable ignored) {
            return true;
        }
    }

    public static void setHideAds(boolean enabled) {
        try {
            SharedPreferences sp = prefs();
            if (sp != null) {
                sp.edit().putBoolean(KEY_HIDE_ADS, enabled).apply();
            }
        } catch (Throwable ignored) {
        }
    }

    public static boolean streamAdBlock() {
        try {
            SharedPreferences sp = prefs();
            return sp == null || sp.getBoolean(KEY_STREAM_AD_BLOCK, true);
        } catch (Throwable ignored) {
            return true;
        }
    }

    public static void setStreamAdBlock(boolean enabled) {
        try {
            SharedPreferences sp = prefs();
            if (sp != null) {
                sp.edit().putBoolean(KEY_STREAM_AD_BLOCK, enabled).apply();
            }
        } catch (Throwable ignored) {
        }
    }

    public static boolean showDeletedMessages() {
        try {
            SharedPreferences sp = prefs();
            return sp == null || sp.getBoolean(KEY_SHOW_DELETED, true);
        } catch (Throwable ignored) {
            return true;
        }
    }

    public static void setShowDeletedMessages(boolean enabled) {
        try {
            SharedPreferences sp = prefs();
            if (sp != null) {
                sp.edit().putBoolean(KEY_SHOW_DELETED, enabled).apply();
            }
        } catch (Throwable ignored) {
        }
    }

    public static boolean disableTracking() {
        try {
            SharedPreferences sp = prefs();
            return sp == null || sp.getBoolean(KEY_DISABLE_TRACKING, true);
        } catch (Throwable ignored) {
            return true;
        }
    }

    public static void setDisableTracking(boolean enabled) {
        try {
            SharedPreferences sp = prefs();
            if (sp != null) {
                sp.edit().putBoolean(KEY_DISABLE_TRACKING, enabled).apply();
            }
        } catch (Throwable ignored) {
        }
    }

    public static boolean autoClaimPoints() {
        try {
            SharedPreferences sp = prefs();
            return sp == null || sp.getBoolean(KEY_AUTO_CLAIM_POINTS, true);
        } catch (Throwable ignored) {
            return true;
        }
    }

    public static void setAutoClaimPoints(boolean enabled) {
        try {
            SharedPreferences sp = prefs();
            if (sp != null) {
                sp.edit().putBoolean(KEY_AUTO_CLAIM_POINTS, enabled).apply();
            }
        } catch (Throwable ignored) {
        }
    }

    public static boolean autoClaimDrops() {
        try {
            SharedPreferences sp = prefs();
            return sp == null || sp.getBoolean(KEY_AUTO_CLAIM_DROPS, true);
        } catch (Throwable ignored) {
            return true;
        }
    }

    public static void setAutoClaimDrops(boolean enabled) {
        try {
            SharedPreferences sp = prefs();
            if (sp != null) {
                sp.edit().putBoolean(KEY_AUTO_CLAIM_DROPS, enabled).apply();
            }
        } catch (Throwable ignored) {
        }
    }

    public static boolean autoClaimWatchStreak() {
        try {
            SharedPreferences sp = prefs();
            return sp == null || sp.getBoolean(KEY_AUTO_CLAIM_STREAK, true);
        } catch (Throwable ignored) {
            return true;
        }
    }

    public static void setAutoClaimWatchStreak(boolean enabled) {
        try {
            SharedPreferences sp = prefs();
            if (sp != null) {
                sp.edit().putBoolean(KEY_AUTO_CLAIM_STREAK, enabled).apply();
            }
        } catch (Throwable ignored) {
        }
    }

    public static String getStartupTab() {
        // There is no "stock default" choice anymore: the app always starts
        // on one of the three tabs, falling back to Following when unset.
        try {
            SharedPreferences sp = prefs();
            if (sp == null) {
                return TAB_FOLLOWING;
            }
            String val = sp.getString(KEY_STARTUP_TAB, TAB_FOLLOWING);
            if (TAB_FOLLOWING.equals(val) || TAB_LIVE.equals(val) || TAB_CLIPS.equals(val)) {
                return val;
            }
            return TAB_FOLLOWING;
        } catch (Throwable ignored) {
            return TAB_FOLLOWING;
        }
    }

    public static void setStartupTab(String tab) {
        try {
            SharedPreferences sp = prefs();
            if (sp != null && tab != null) {
                sp.edit().putString(KEY_STARTUP_TAB, tab).apply();
            }
        } catch (Throwable ignored) {
        }
    }

    public static String getProxyPreset() {
        try {
            String patchDefault = TwitchAdProxy.getDefaultCustomProxyUrl();
            String defaultPreset = (patchDefault != null && !patchDefault.trim().isEmpty())
                    ? PRESET_CUSTOM
                    : PRESET_EU;
            SharedPreferences sp = prefs();
            if (sp == null) {
                return defaultPreset;
            }
            String val = sp.getString(KEY_PROXY_PRESET, defaultPreset);
            if (PRESET_EU.equals(val) || PRESET_AS.equals(val)
                    || PRESET_EU2.equals(val) || PRESET_CUSTOM.equals(val)) {
                return val;
            }
            return defaultPreset;
        } catch (Throwable ignored) {
            return PRESET_EU;
        }
    }

    public static void setProxyPreset(String preset) {
        try {
            SharedPreferences sp = prefs();
            if (sp != null && preset != null) {
                sp.edit().putString(KEY_PROXY_PRESET, preset).apply();
            }
        } catch (Throwable ignored) {
        }
    }

    public static String getCustomProxyUrl() {
        try {
            String patchDefault = TwitchAdProxy.getDefaultCustomProxyUrl();
            if (patchDefault == null) {
                patchDefault = "";
            }
            SharedPreferences sp = prefs();
            if (sp == null) {
                return patchDefault;
            }
            String val = sp.getString(KEY_CUSTOM_PROXY_URL, patchDefault);
            return val != null ? val : patchDefault;
        } catch (Throwable ignored) {
            return "";
        }
    }

    public static void setCustomProxyUrl(String url) {
        try {
            SharedPreferences sp = prefs();
            if (sp != null) {
                sp.edit().putString(KEY_CUSTOM_PROXY_URL, url != null ? url.trim() : "").apply();
            }
        } catch (Throwable ignored) {
        }
    }

    /** Returns the active proxy URL template, or {@code ""} if stream ad blocking is off. */
    public static String getEffectiveProxyUrl() {
        try {
            if (!streamAdBlock()) {
                return "";
            }
            String preset = getProxyPreset();
            if (PRESET_AS.equals(preset)) {
                return URL_AS;
            }
            if (PRESET_EU2.equals(preset)) {
                return URL_EU2;
            }
            if (PRESET_CUSTOM.equals(preset)) {
                return getCustomProxyUrl();
            }
            return URL_EU;
        } catch (Throwable ignored) {
            return URL_EU;
        }
    }

    /** Zero-scratch helper for ad string getters when {@link #hideAds()} is enabled. */
    public static String filterAdString(String original) {
        return hideAds() ? "" : original;
    }

    /** Zero-scratch helper for ad list getters when {@link #hideAds()} is enabled. */
    public static List<?> filterAdList(List<?> original) {
        return hideAds() ? Collections.emptyList() : original;
    }

    // ---- Ad-block gate hit counters (in-memory session diagnostics) ----

    private static final AtomicInteger VIDEO_AD_PARSE_COUNT = new AtomicInteger(0);
    private static final AtomicInteger VIDEO_AD_BUILD_COUNT = new AtomicInteger(0);
    private static final AtomicInteger VIDEO_AD_ACTIVE_COUNT = new AtomicInteger(0);
    private static final AtomicInteger AD_PROPS_SANITIZED_COUNT = new AtomicInteger(0);
    private static final AtomicInteger SHOULD_SHOW_ADS_BLOCKED_COUNT = new AtomicInteger(0);

    /** Called when the feed video ad player's parse step is blocked. */
    public static void countVideoAdParse() {
        VIDEO_AD_PARSE_COUNT.incrementAndGet();
    }

    /** Called when the feed video ad player's player-build step is blocked. */
    public static void countVideoAdBuild() {
        VIDEO_AD_BUILD_COUNT.incrementAndGet();
    }

    /** Called when the feed video ad player's activation step is blocked. */
    public static void countVideoAdActive() {
        VIDEO_AD_ACTIVE_COUNT.incrementAndGet();
    }

    /** Called when the Bundle shouldShowAds helper is forced to false. */
    public static void countShouldShowAdsBlocked() {
        SHOULD_SHOW_ADS_BLOCKED_COUNT.incrementAndGet();
    }

    /**
     * Forces client-side {@code AdProperties} fields so pre-rolls are disabled
     * and VOD ads are off whenever {@link #hideAds()} is enabled.
     */
    public static void sanitizeAdProperties(Object adProperties) {
        if (adProperties == null || !hideAds()) {
            return;
        }
        try {
            Class<?> cls = adProperties.getClass();
            Field prerollsDisabled = cls.getDeclaredField("hasPrerollsDisabled");
            prerollsDisabled.setAccessible(true);
            prerollsDisabled.setBoolean(adProperties, true);

            Field vodAdsEnabled = cls.getDeclaredField("hasVodAdsEnabled");
            vodAdsEnabled.setAccessible(true);
            vodAdsEnabled.setBoolean(adProperties, false);

            Field turboDisabled = cls.getDeclaredField("hasTurboDisabled");
            turboDisabled.setAccessible(true);
            turboDisabled.setBoolean(adProperties, false);

            AD_PROPS_SANITIZED_COUNT.incrementAndGet();
        } catch (Throwable ignored) {
        }
    }

    /** Forces {@code UserAdProperties.getPrerollsDisabled()} to true when {@link #hideAds()} is enabled. */
    public static boolean filterPrerollsDisabled(boolean original) {
        if (hideAds()) {
            return true;
        }
        return original;
    }

    public static String getAdBlockStatusSummary() {
        return "広告ブロック: 動画 parse " + VIDEO_AD_PARSE_COUNT.get()
                + " / build " + VIDEO_AD_BUILD_COUNT.get()
                + " / active " + VIDEO_AD_ACTIVE_COUNT.get()
                + " / props " + AD_PROPS_SANITIZED_COUNT.get()
                + " / bundle " + SHOULD_SHOW_ADS_BLOCKED_COUNT.get();
    }
}
