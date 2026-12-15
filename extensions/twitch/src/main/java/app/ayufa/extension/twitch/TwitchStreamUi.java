package app.ayufa.extension.twitch;

import android.view.View;

/**
 * Runtime hooks for hiding the Share button and promotional upsells (Subscribe, Gift a Sub,
 * Upgrade, Turbo / Try Ad-Free) on Twitch stream screens.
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
}
