package app.ayufa.extension.twitch;

import android.content.Context;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;

import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.Collections;
import java.util.Set;
import java.util.WeakHashMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Rewrites Twitch Usher HLS playlist URLs to the configured ad-free proxy URL.
 * {@link #getDefaultCustomProxyUrl()} is patched at patch time when the user sets
 * the {@code proxyUrl} option in {@code StreamAdProxyPatch}.
 */
public final class TwitchAdProxy {

    private static final String USHER_HOST = "usher.ttvnw.net";
    private static final Pattern CHANNEL_HLS_PATTERN =
            Pattern.compile("^/api/(?:v2/)?channel/hls/([^/?#]+?)(?:\\.m3u8)?$", Pattern.CASE_INSENSITIVE);

    private static final WeakHashMap<Object, PendingLoad> PENDING_LOADS = new WeakHashMap<>();
    private static final Set<Object> FALLBACK_OPTIONS =
            Collections.newSetFromMap(new WeakHashMap<Object, Boolean>());

    private static final class PendingLoad {
        final Object originalLoadOptions;
        final String channel;
        final String rewrittenUrl;
        final boolean backupTried;

        PendingLoad(Object originalLoadOptions, String channel, String rewrittenUrl, boolean backupTried) {
            this.originalLoadOptions = originalLoadOptions;
            this.channel = channel;
            this.rewrittenUrl = rewrittenUrl;
            this.backupTried = backupTried;
        }
    }

    private static volatile int rewriteCount = 0;
    private static volatile int loadCount = 0;
    private static volatile int preloadCount = 0;
    private static volatile int loadSourceCount = 0;
    private static volatile int exoCount = 0;
    private static volatile String lastChannel = "";
    private static volatile String lastStatus = "未通信";
    private static volatile String lastSeenHost = "";
    private static volatile String lastNonTargetHost = "";
    private static volatile String lastExoHost = "";

    private TwitchAdProxy() {
    }

    /** Returns the patch-time custom proxy URL option, or {@code ""} when unset. */
    public static String getDefaultCustomProxyUrl() {
        return "";
    }

    /** Returns a compact human-readable summary of recent Usher proxy rewrites. */
    public static String getStatusSummary() {
        if (rewriteCount == 0 && "未通信".equals(lastStatus)) {
            return "プロキシ状態: 未通信（配信を開くとここに記録されます）";
        }
        StringBuilder sb = new StringBuilder("プロキシ状態: " + lastStatus + "（計 " + rewriteCount + " 回）");
        sb.append(" [load:").append(loadCount)
                .append(" pre:").append(preloadCount)
                .append(" src:").append(loadSourceCount)
                .append(" exo:").append(exoCount).append(']');
        if (!lastSeenHost.isEmpty()) {
            sb.append(" / 直近ロード: ").append(lastSeenHost);
        }
        if (!lastExoHost.isEmpty()) {
            sb.append(" / Exo: ").append(lastExoHost);
        }
        if (!lastNonTargetHost.isEmpty()) {
            sb.append(" / 対象外: ").append(lastNonTargetHost);
        }
        return sb.toString();
    }

    /**
     * Intercepts {@code CorePlayerImpl.load(MediaPlayer$LoadOptions)}, rewriting
     * live Usher HLS URIs to the configured proxy while preserving original options
     * for automatic fallback if the proxy fails during playback.
     */
    public static Object prepareLoadOptions(Object player, Object loadOptionsObj) {
        loadCount++;
        if (loadOptionsObj == null) {
            return null;
        }
        try {
            if (player != null) {
                try {
                    Field ctxField = player.getClass().getDeclaredField("context");
                    ctxField.setAccessible(true);
                    Object ctxObj = ctxField.get(player);
                    if (ctxObj instanceof Context) {
                        TwitchSettings.init((Context) ctxObj);
                    }
                } catch (Throwable ignored) {
                }
            }

            synchronized (PENDING_LOADS) {
                if (FALLBACK_OPTIONS.remove(loadOptionsObj)) {
                    if (player != null) {
                        PendingLoad cur = PENDING_LOADS.get(player);
                        if (cur != null && cur.originalLoadOptions == loadOptionsObj) {
                            PENDING_LOADS.remove(player);
                        }
                    }
                    return loadOptionsObj;
                }
            }

            Class<?> optionsClass = loadOptionsObj.getClass();
            Method getUriMethod = optionsClass.getMethod("getUri");
            Object origUriObj = getUriMethod.invoke(loadOptionsObj);
            if (!(origUriObj instanceof Uri)) {
                if (player != null) {
                    synchronized (PENDING_LOADS) {
                        PENDING_LOADS.remove(player);
                    }
                }
                return loadOptionsObj;
            }

            String originalUrl = origUriObj.toString();
            String seenHost = ((Uri) origUriObj).getHost();
            if (seenHost != null && !seenHost.isEmpty()) {
                lastSeenHost = seenHost;
            }
            String rewrittenUrl = rewriteUrl(originalUrl);
            if (rewrittenUrl == null || rewrittenUrl.equals(originalUrl)) {
                if (seenHost != null && !seenHost.isEmpty()) {
                    lastNonTargetHost = seenHost;
                }
                if (TwitchSettings.streamAdBlock()
                        && rewriteCount == 0
                        && "未通信".equals(lastStatus)) {
                    lastStatus = "対象外URL: " + (seenHost != null ? seenHost : "unknown");
                }
                if (player != null) {
                    synchronized (PENDING_LOADS) {
                        PENDING_LOADS.remove(player);
                    }
                }
                return loadOptionsObj;
            }

            Constructor<?> ctor = optionsClass.getConstructor(Uri.class);
            Object newOptions = ctor.newInstance(Uri.parse(rewrittenUrl));

            String mediaType = null;
            try {
                Object mtObj = optionsClass.getMethod("getMediaType").invoke(loadOptionsObj);
                if (mtObj instanceof String) {
                    mediaType = (String) mtObj;
                }
            } catch (Throwable ignored) {
            }
            if (mediaType == null || mediaType.trim().isEmpty()) {
                mediaType = "application/x-mpegURL";
            }
            optionsClass.getMethod("setMediaType", String.class).invoke(newOptions, mediaType);

            try {
                Object sessionConfig = optionsClass.getMethod("getSessionConfig").invoke(loadOptionsObj);
                if (sessionConfig != null) {
                    optionsClass.getMethod("setSessionConfig", sessionConfig.getClass())
                            .invoke(newOptions, sessionConfig);
                }
            } catch (Throwable ignored) {
            }

            if (player != null) {
                synchronized (PENDING_LOADS) {
                    PENDING_LOADS.put(player, new PendingLoad(loadOptionsObj, lastChannel, rewrittenUrl, false));
                }
            }
            return newOptions;
        } catch (Throwable t) {
            lastStatus = "準備エラー: " + t.getClass().getSimpleName();
            if (player != null) {
                synchronized (PENDING_LOADS) {
                    PENDING_LOADS.remove(player);
                }
            }
            return loadOptionsObj;
        }
    }

    /**
     * Suppresses player error UI and automatically fails over to a backup ad-free
     * proxy first, then reloads the original Usher {@code MediaPlayer$LoadOptions}
     * if the backup proxy also fails.
     */
    public static boolean tryFallbackOnError(
            final Object player, String source, int code, String message) {
        if (player == null) {
            return false;
        }
        final PendingLoad pending;
        synchronized (PENDING_LOADS) {
            pending = PENDING_LOADS.remove(player);
            if (pending == null) {
                return false;
            }
        }
        String safeMsg = message != null ? message : "";

        if (!pending.backupTried && pending.channel != null && !pending.channel.isEmpty()) {
            String backupHost = pending.rewrittenUrl != null && pending.rewrittenUrl.contains("as.luminous.dev")
                    ? "eu.luminous.dev"
                    : "as.luminous.dev";
            String backupUrl = "https://" + backupHost + "/live/" + pending.channel
                    + "?allow_source=true&allow_audio_only=true&fast_bread=true";
            final Object backupOptions = cloneLoadOptionsWithUrl(pending.originalLoadOptions, backupUrl);
            if (backupOptions != null) {
                synchronized (PENDING_LOADS) {
                    PENDING_LOADS.put(player, new PendingLoad(
                            pending.originalLoadOptions, pending.channel, backupUrl, true));
                    FALLBACK_OPTIONS.add(backupOptions);
                }
                lastStatus = "バックアップ切替(" + code + "): " + pending.channel + " -> " + backupHost;
                new Handler(Looper.getMainLooper()).post(new Runnable() {
                    @Override
                    public void run() {
                        try {
                            Method loadMethod = player.getClass().getMethod(
                                    "load", backupOptions.getClass());
                            loadMethod.invoke(player, backupOptions);
                        } catch (Throwable ignored) {
                        }
                    }
                });
                return true;
            }
        }

        synchronized (PENDING_LOADS) {
            FALLBACK_OPTIONS.add(pending.originalLoadOptions);
        }
        lastStatus = "プロキシ失敗(" + code + ":" + safeMsg + ") -> 純正に自動復帰 (" + pending.channel + ")";

        new Handler(Looper.getMainLooper()).post(new Runnable() {
            @Override
            public void run() {
                try {
                    Method loadMethod = player.getClass().getMethod(
                            "load", pending.originalLoadOptions.getClass());
                    loadMethod.invoke(player, pending.originalLoadOptions);
                } catch (Throwable ignored) {
                }
            }
        });
        return true;
    }

    private static Object cloneLoadOptionsWithUrl(Object originalLoadOptions, String targetUrl) {
        if (originalLoadOptions == null || targetUrl == null) {
            return null;
        }
        try {
            Class<?> optionsClass = originalLoadOptions.getClass();
            Object newOptions = optionsClass.getConstructor(Uri.class).newInstance(Uri.parse(targetUrl));
            String mediaType = null;
            try {
                Object mtObj = optionsClass.getMethod("getMediaType").invoke(originalLoadOptions);
                if (mtObj instanceof String) {
                    mediaType = (String) mtObj;
                }
            } catch (Throwable ignored) {
            }
            if (mediaType == null || mediaType.trim().isEmpty()) {
                mediaType = "application/x-mpegURL";
            }
            optionsClass.getMethod("setMediaType", String.class).invoke(newOptions, mediaType);
            try {
                Object sessionConfig = optionsClass.getMethod("getSessionConfig").invoke(originalLoadOptions);
                if (sessionConfig != null) {
                    optionsClass.getMethod("setSessionConfig", sessionConfig.getClass())
                            .invoke(newOptions, sessionConfig);
                }
            } catch (Throwable ignored) {
            }
            return newOptions;
        } catch (Throwable ignored) {
            return null;
        }
    }

    /** Rewrites preloaded {@code Source} Usher URIs so preloaded live streams also use the proxy. */
    public static Uri rewritePreloadUri(Uri uri) {
        preloadCount++;
        if (uri != null) {
            Uri rewritten = rewriteUri(uri);
            if (rewritten == uri) {
                String h = uri.getHost();
                if (h != null && !h.isEmpty() && !h.endsWith("luminous.dev")) {
                    lastNonTargetHost = h;
                }
            }
            return rewritten;
        }
        return null;
    }

    /** Rewrites URIs loaded by the ExoPlayer-backed core player ({@code tv.twitch.android.shared.player.core.b.A0}). */
    public static Uri rewriteExoUri(Uri uri) {
        exoCount++;
        if (uri == null) {
            return null;
        }
        try {
            String h = uri.getHost();
            if (h != null && !h.isEmpty()) {
                lastExoHost = h;
            }
        } catch (Throwable ignored) {
        }
        return rewriteUri(uri);
    }

    /** Records when playback enters via {@code loadSource(Source)} for diagnostics. */
    public static void noteLoadSource(Object source) {
        loadSourceCount++;
        if (rewriteCount == 0 && "未通信".equals(lastStatus)) {
            lastStatus = "loadSource経由で再生";
        }
    }

    /** Rewrites an Usher HLS {@link Uri} when stream ad blocking is active. */
    public static Uri rewriteUri(Uri uri) {
        if (uri == null) {
            return null;
        }
        try {
            String original = uri.toString();
            String rewritten = rewriteUrl(original);
            if (rewritten == null || rewritten.equals(original)) {
                return uri;
            }
            return Uri.parse(rewritten);
        } catch (Throwable ignored) {
            return uri;
        }
    }

    /** Rewrites an Usher HLS URL string when stream ad blocking is active. */
    public static String rewriteUrl(String url) {
        if (url == null || url.isEmpty()) {
            return url;
        }
        try {
            Uri parsed = Uri.parse(url);
            String host = parsed.getHost();
            String path = parsed.getPath();
            if (host == null || !USHER_HOST.equalsIgnoreCase(host) || path == null) {
                return url;
            }

            Matcher matcher = CHANNEL_HLS_PATTERN.matcher(path);
            if (!matcher.matches()) {
                return url;
            }
            String channel = matcher.group(1);

            String proxy = TwitchSettings.getEffectiveProxyUrl();
            if (proxy == null || proxy.trim().isEmpty()) {
                lastChannel = channel;
                lastStatus = "OFF のためバイパス (" + channel + ")";
                return url;
            }
            proxy = proxy.trim();

            String rewritten;
            if (proxy.contains("{channel}")) {
                rewritten = proxy.replace("{channel}", channel);
            } else if (proxy.contains("%s")) {
                rewritten = proxy.replace("%s", channel);
            } else if (proxy.contains("{url}")) {
                rewritten = proxy.replace("{url}", Uri.encode(url));
            } else {
                String base = proxy.endsWith("/") ? proxy.substring(0, proxy.length() - 1) : proxy;
                StringBuilder rebuilt = new StringBuilder(base).append(path);
                String query = parsed.getEncodedQuery();
                if (query != null && !query.isEmpty()) {
                    rebuilt.append('?').append(query);
                }
                rewritten = rebuilt.toString();
            }

            Uri targetUri = Uri.parse(rewritten);
            String targetHost = targetUri.getHost() != null ? targetUri.getHost() : proxy;
            lastChannel = channel;
            lastStatus = "リライト済み: " + channel + " -> " + targetHost;
            rewriteCount++;
            return rewritten;
        } catch (Throwable ignored) {
            return url;
        }
    }
}
