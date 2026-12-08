package app.ayufa.extension.twitch;

import android.content.Context;

/**
 * Overrides the initial Home tab ({@code DiscoveryFeedPage}) so the user can
 * choose whether Twitch opens on フォロー中 (Following), ライブ (Live), or
 * クリップ (Clips).
 *
 * Two entry points:
 * <ul>
 *   <li>{@link #resolveConfiguredPage()} — called at the head of the app's own
 *       default-home-page provider ({@code Lqhk;.b()}), whose result feeds the
 *       bottom-navigation home destination. Returning {@code null} keeps the
 *       stock behavior.</li>
 *   <li>{@link #resolveInitialHomePage(Context, Object)} — called at the head
 *       of {@code DiscoveryFeedHomePresenter} ({@code Le5e;.<init>}) as a
 *       second layer for surfaces that construct the presenter directly.</li>
 * </ul>
 */
public final class TwitchStartupTab {

    private static volatile String lastStatus = "未呼出";

    private TwitchStartupTab() {
    }

    public static String getStatusSummary() {
        return "ホームタブ: " + lastStatus + " (設定: " + TwitchSettings.getStartupTab() + ")";
    }

    /**
     * Returns the page for the configured startup tab, or {@code null} when
     * the setting is "default" or the page cannot be built (stock behavior).
     */
    public static Object resolveConfiguredPage() {
        try {
            String tab = TwitchSettings.getStartupTab();
            if (TwitchSettings.TAB_DEFAULT.equals(tab)) {
                lastStatus = "純正のまま";
                return null;
            }
            Object page = buildConfiguredPage(tab, TwitchStartupTab.class.getClassLoader());
            if (page == null) {
                lastStatus = "解決失敗";
            }
            return page;
        } catch (Throwable t) {
            lastStatus = "エラー: " + t.getClass().getSimpleName();
            return null;
        }
    }

    public static Object resolveInitialHomePage(Context context, Object originalPage) {
        try {
            if (context != null) {
                TwitchSettings.init(context);
            }
            String tab = TwitchSettings.getStartupTab();
            if (TwitchSettings.TAB_DEFAULT.equals(tab)) {
                lastStatus = "純正のまま";
                return originalPage;
            }

            ClassLoader cl = originalPage != null
                    ? originalPage.getClass().getClassLoader()
                    : (context != null ? context.getClassLoader() : TwitchStartupTab.class.getClassLoader());

            Object page = buildConfiguredPage(tab, cl);
            return page != null ? page : originalPage;
        } catch (Throwable t) {
            lastStatus = "エラー: " + t.getClass().getSimpleName();
            return originalPage;
        }
    }

    /** Builds the {@code DiscoveryFeedPage} for a non-default tab value; sets {@code lastStatus}. */
    private static Object buildConfiguredPage(String tab, ClassLoader cl) throws Exception {
        if (TwitchSettings.TAB_FOLLOWING.equals(tab)) {
            Object page = Class.forName(
                    "tv.twitch.android.models.feed.DiscoveryFeedPage$FollowingPage", false, cl)
                    .getField("INSTANCE")
                    .get(null);
            lastStatus = "適用済み(フォロー中)";
            return page;
        }

        String locationClassName = null;
        String label = tab;
        if (TwitchSettings.TAB_LIVE.equals(tab)) {
            locationClassName = "tv.twitch.android.models.feed.FeedLocation$Live";
            label = "ライブ";
        } else if (TwitchSettings.TAB_CLIPS.equals(tab)) {
            locationClassName = "tv.twitch.android.models.feed.FeedLocation$Clips";
            label = "クリップ";
        }
        if (locationClassName == null) {
            return null;
        }

        Class<?> feedLocationBase = Class.forName(
                "tv.twitch.android.models.feed.FeedLocation", false, cl);
        Object locationInstance = Class.forName(locationClassName, false, cl)
                .getField("INSTANCE")
                .get(null);
        Class<?> pageClass = Class.forName(
                "tv.twitch.android.models.feed.DiscoveryFeedPage$FeedLocationPage", false, cl);
        Object page = pageClass.getConstructor(feedLocationBase).newInstance(locationInstance);
        lastStatus = "適用済み(" + label + ")";
        return page;
    }
}
