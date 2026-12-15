package app.ayufa.extension.twitch;

import android.view.View;
import android.view.ViewGroup;
import android.view.ViewParent;
import android.widget.EditText;
import android.widget.TextView;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.List;
import java.util.Locale;

/**
 * Runtime hooks for hiding player clutter (Share, Clip, Cast buttons),
 * promotional upsells (Subscribe, Gift a Sub, Upgrade, Turbo / Try Ad-Free),
 * and content classification labels ("Intended for certain audiences" / mature warning).
 */
@SuppressWarnings("unused")
public final class TwitchStreamUi {
    private static final String[] TOOLTIP_KEYWORDS = {
            "チャットモードの切り替え",
            "チャットの表示をカスタマイズ",
            "設定でチャットモード",
            "customize chat",
            "chat mode switching",
            "chat display in settings"
    };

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

    /**
     * Dismisses Twitch's floating "Customize chat mode switching and chat display in Settings"
     * tooltip bubble without ever touching player control buttons (such as settings_button).
     */
    public static void dismissChatModeTooltips(View anchor) {
        try {
            View activityDecor = anchor != null ? anchor.getRootView() : null;

            // 1. Check separate PopupWindow / Balloon windows via WindowManagerGlobal.
            Class<?> wmgClass = Class.forName("android.view.WindowManagerGlobal");
            Method getInstance = wmgClass.getMethod("getInstance");
            Object wmg = getInstance.invoke(null);
            if (wmg != null) {
                Field viewsField = wmgClass.getDeclaredField("mViews");
                viewsField.setAccessible(true);
                Object viewsObj = viewsField.get(wmg);
                if (viewsObj instanceof List) {
                    List<?> views = (List<?>) viewsObj;
                    for (int i = 0; i < views.size(); i++) {
                        Object item = views.get(i);
                        if (item instanceof View) {
                            View winRoot = (View) item;
                            if (winRoot != activityDecor && winRoot.getVisibility() == View.VISIBLE
                                    && containsTooltipText(winRoot)) {
                                winRoot.setVisibility(View.GONE);
                                winRoot.setAlpha(0f);
                            }
                        }
                    }
                }
            }

            // 2. Check inside the activity window, strictly refusing to hide any container
            //    that holds clickable ImageViews (so settings_button and player controls are never touched).
            if (activityDecor != null) {
                hideTooltipSafelyInTree(activityDecor, activityDecor);
            }
        } catch (Throwable ignored) {
        }
    }

    private static boolean matchesTooltipText(CharSequence cs) {
        if (cs == null || cs.length() == 0) return false;
        String lower = cs.toString().toLowerCase(Locale.ROOT);
        for (String kw : TOOLTIP_KEYWORDS) {
            if (lower.contains(kw)) return true;
        }
        return false;
    }

    private static boolean containsTooltipText(View v) {
        if (v instanceof TextView && !(v instanceof EditText)) {
            if (matchesTooltipText(((TextView) v).getText())) return true;
        }
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) {
                if (containsTooltipText(g.getChildAt(i))) return true;
            }
        }
        return false;
    }

    private static boolean containsClickableIcon(View v) {
        if (v instanceof android.widget.ImageView && v.isClickable()) return true;
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) {
                if (containsClickableIcon(g.getChildAt(i))) return true;
            }
        }
        return false;
    }

    private static void hideTooltipSafelyInTree(View cur, View root) {
        if (cur == null || cur.getVisibility() != View.VISIBLE) return;
        if (cur instanceof TextView && !(cur instanceof EditText)) {
            if (matchesTooltipText(((TextView) cur).getText())) {
                View target = cur;
                ViewParent p = cur.getParent();
                int depth = 0;
                while (p instanceof ViewGroup && p != root && depth < 3) {
                    ViewGroup g = (ViewGroup) p;
                    // Never climb into any container that holds player control icons (settings, mute, etc.).
                    if (containsClickableIcon(g) || g.getChildCount() > 3) {
                        break;
                    }
                    target = g;
                    p = g.getParent();
                    depth++;
                }
                target.setVisibility(View.GONE);
                target.setAlpha(0f);
                return;
            }
        }
        if (cur instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) cur;
            for (int i = 0; i < g.getChildCount(); i++) {
                hideTooltipSafelyInTree(g.getChildAt(i), root);
            }
        }
    }
}
