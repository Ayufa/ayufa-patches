package app.ayufa.extension.twitch;

import android.content.Context;

/**
 * Overrides the initial Home tab ({@code DiscoveryFeedPage}) passed to
 * {@code DiscoveryFeedHomePresenter} ({@code Le5e;.<init>}) so the user can
 * choose whether Twitch opens on フォロー中 (Following), ライブ (Live), or クリップ (Clips).
 */
public final class TwitchStartupTab {

    private static volatile String lastStatus = "未呼出";

    private TwitchStartupTab() {
    }

    public static String getStatusSummary() {
        return "ホームタブ: " + lastStatus + " (設定: " + TwitchSettings.getStartupTab() + ")";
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
                return originalPage;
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
        } catch (Throwable t) {
            lastStatus = "エラー: " + t.getClass().getSimpleName();
            return originalPage;
        }
    }
}
