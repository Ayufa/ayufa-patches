package app.ayufa.extension.twitch;

import android.view.View;

/**
 * Runtime hooks for hiding player clutter (Share, Clip, Cast buttons),
 * promotional upsells (Subscribe, Gift a Sub, Upgrade, Turbo / Try Ad-Free),
 * and content classification labels ("Intended for certain audiences" / mature warning).
 */
@SuppressWarnings("unused")
public final class TwitchStreamUi {
    private TwitchStreamUi() {
    }

    // -------------------------------------------------------------------------
    // Share button
    // -------------------------------------------------------------------------

    public static boolean isHideShareEnabled() {
        return TwitchSettings.isHideShareButtonEnabled();
    }

    public static boolean shareButtonVisible(boolean original) {
        return original && !TwitchSettings.isHideShareButtonEnabled();
    }

    public static void hideShareButton(View view) {
        if (view != null && TwitchSettings.isHideShareButtonEnabled()) {
            view.setVisibility(View.GONE);
        }
    }

    // -------------------------------------------------------------------------
    // Clip button
    // -------------------------------------------------------------------------

    public static boolean clipButtonVisible(boolean original) {
        return original && !TwitchSettings.isHideClipButtonEnabled();
    }

    // -------------------------------------------------------------------------
    // Cast button (Chromecast / MediaRouteButton)
    // -------------------------------------------------------------------------

    public static int castVisibility(int visibility) {
        return TwitchSettings.isHideCastButtonEnabled() ? View.GONE : visibility;
    }

    public static void hideCastButton(View view) {
        if (view != null && TwitchSettings.isHideCastButtonEnabled()) {
            view.setVisibility(View.GONE);
        }
    }

    // -------------------------------------------------------------------------
    // Content label ("Intended for certain audiences") & mature warning
    // -------------------------------------------------------------------------

    public static boolean isHideContentLabelEnabled() {
        return TwitchSettings.isHideContentLabelEnabled();
    }

    public static boolean hideContentLabel(View view) {
        if (!TwitchSettings.isHideContentLabelEnabled()) return false;
        if (view != null) {
            view.setVisibility(View.GONE);
        }
        return true;
    }

    // -------------------------------------------------------------------------
    // Stream promotions (Subscribe / Gift a Sub / Upgrade / Turbo)
    // -------------------------------------------------------------------------

    public static boolean isHidePromotionsEnabled() {
        return TwitchSettings.isHidePromotionsEnabled();
    }

    public static boolean promotionVisible(boolean original) {
        return original && !TwitchSettings.isHidePromotionsEnabled();
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    public static Enum<?> subscriptionButtons(Enum<?> state) {
        if (state == null || !TwitchSettings.isHidePromotionsEnabled()) return state;
        String name = state.name();
        if ("DISABLED".equals(name) || "SUBSCRIBED".equals(name)) return state;
        String replacement = "GIFTING_ENABLED".equals(name) ? "SUBSCRIBED" : "DISABLED";
        try {
            return Enum.valueOf((Class<? extends Enum>) state.getDeclaringClass(), replacement);
        } catch (Throwable ignored) {
            return state;
        }
    }

    public static Object turboIngress(Object visible) {
        if (!TwitchSettings.isHidePromotionsEnabled()) return visible;
        Object hidden = turboIngressHidden();
        return hidden != null ? hidden : visible;
    }

    /** Replaced at patch time with the hidden Turbo offer state singleton. */
    private static Object turboIngressHidden() {
        return null;
    }

    // -------------------------------------------------------------------------
    // Bits ("Get Bits" / ビッツを購入), Leaderboards (ギフトランキング), Tooltips
    // -------------------------------------------------------------------------

    public static boolean bitsVisible(boolean original) {
        return original && !TwitchSettings.isHideBitsEnabled();
    }

    public static boolean leaderboardEnabled(boolean original) {
        return original && !TwitchSettings.isHideLeaderboardsEnabled();
    }

    public static boolean playerTooltipVisible(boolean original) {
        return false;
    }
}
