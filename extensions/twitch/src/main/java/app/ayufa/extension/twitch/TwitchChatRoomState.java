package app.ayufa.extension.twitch;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ValueAnimator;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewParent;
import android.view.ViewTreeObserver;
import android.view.animation.AccelerateDecelerateInterpolator;
import android.widget.EditText;
import android.widget.TextView;

import java.util.Locale;

/**
 * Default built-in behavior: when opening a live stream, the chat room-state strip
 * (e.g. Unique Chat / 重複不可, Slow Mode / スローモード, Followers-Only / フォロワー限定,
 * Emote-Only / エモート限定) is shown briefly and then smoothly slides down behind/into
 * the chat input bar so it no longer occupies space permanently.
 */
@SuppressWarnings("unused")
public final class TwitchChatRoomState {
    private static final long SHOW_DURATION_MS = 4000L;
    private static final long SLIDE_DURATION_MS = 380L;

    private static final String[] ID_KEYWORDS = {
            "chat_mode", "room_mode", "chat_restriction", "room_state", "chat_state",
            "input_notice", "notice_banner", "slow_mode", "unique_chat", "r9k"
    };

    private static final String[] TEXT_KEYWORDS = {
            "重複", "ユニーク", "スロー", "フォロワー限定", "サブスクライバー限定",
            "サブスク限定", "エモート限定", "チャットモード", "認証済み",
            "slow mode", "unique", "r9k", "followers-only", "follower-only",
            "subscribers-only", "subscriber-only", "emote-only", "verified",
            "chat mode", "only chat"
    };

    private static final Handler MAIN = new Handler(Looper.getMainLooper());

    private TwitchChatRoomState() {
    }

    /** Injection point: called at the end of Twitch's native chat view delegate constructor. */
    public static void attach(View root) {
        if (root == null) return;
        try {
            Watcher watcher = new Watcher(root);
            root.addOnAttachStateChangeListener(watcher);
            if (root.isAttachedToWindow()) {
                watcher.onViewAttachedToWindow(root);
            }
        } catch (Throwable ignored) {
        }
    }

    private static View findByName(View root, String name) {
        try {
            int id = root.getResources().getIdentifier(name, "id", root.getContext().getPackageName());
            return id == 0 ? null : root.findViewById(id);
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static boolean containsEditText(View v) {
        if (v instanceof EditText) return true;
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) {
                if (containsEditText(g.getChildAt(i))) return true;
            }
        }
        return false;
    }

    private static boolean isInside(View candidate, View ancestor) {
        if (candidate == null || ancestor == null) return false;
        View cur = candidate;
        while (cur != null) {
            if (cur == ancestor) return true;
            ViewParent p = cur.getParent();
            cur = p instanceof View ? (View) p : null;
        }
        return false;
    }

    private static String collectText(View v) {
        if (v instanceof TextView && !(v instanceof EditText)) {
            CharSequence cs = ((TextView) v).getText();
            return cs == null ? "" : cs.toString().trim();
        }
        if (v instanceof ViewGroup) {
            StringBuilder sb = new StringBuilder();
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) {
                String t = collectText(g.getChildAt(i));
                if (!t.isEmpty()) {
                    if (sb.length() > 0) sb.append(' ');
                    sb.append(t);
                }
            }
            return sb.toString();
        }
        return "";
    }

    private static boolean looksLikeRoomStateText(String text) {
        if (text == null || text.isEmpty() || text.length() > 160) return false;
        String lower = text.toLowerCase(Locale.ROOT);
        for (String kw : TEXT_KEYWORDS) {
            if (lower.contains(kw)) return true;
        }
        return false;
    }

    private static boolean looksLikeRoomStateId(View v) {
        int id = v.getId();
        if (id == View.NO_ID || id == 0) return false;
        try {
            String entry = v.getResources().getResourceEntryName(id);
            if (entry == null) return false;
            String lower = entry.toLowerCase(Locale.ROOT);
            for (String kw : ID_KEYWORDS) {
                if (lower.contains(kw)) return true;
            }
        } catch (Throwable ignored) {
        }
        return false;
    }

    private static View findRoomStateBanner(View root, View header, View input) {
        if (root == null) return null;
        float density = root.getResources().getDisplayMetrics().density;
        int maxStripHeight = Math.round(96 * density);

        // Pass 1: find by resource ID keyword (excluding header & EditText containers).
        View byId = searchById(root, root, header, input);
        if (byId != null && !containsEditText(byId)) {
            String text = collectText(byId);
            if (!text.isEmpty()) return byId;
        }

        // Pass 2: find a compact TextView near the bottom of chat whose text describes room modes.
        View byText = searchByText(root, root, header, input, maxStripHeight);
        if (byText != null) {
            return climbToStripContainer(byText, root, header, input, maxStripHeight);
        }
        return null;
    }

    private static View searchById(View cur, View root, View header, View input) {
        if (cur == null || cur == header) return null;
        if (cur != root && cur != input && looksLikeRoomStateId(cur) && !containsEditText(cur)) {
            return cur;
        }
        if (cur instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) cur;
            for (int i = 0; i < g.getChildCount(); i++) {
                View found = searchById(g.getChildAt(i), root, header, input);
                if (found != null) return found;
            }
        }
        return null;
    }

    private static View searchByText(View cur, View root, View header, View input, int maxStripHeight) {
        if (cur == null || cur == header || !cur.isShown()) return null;
        if (cur instanceof TextView && !(cur instanceof EditText)) {
            // Skip messages inside a vertically scrollable list (RecyclerView / chat messages).
            if (!isInsideScrollableList(cur, root)) {
                CharSequence cs = ((TextView) cur).getText();
                if (cs != null && looksLikeRoomStateText(cs.toString().trim())) {
                    int h = cur.getHeight();
                    if (h > 0 && h <= maxStripHeight) {
                        return cur;
                    }
                }
            }
        }
        if (cur instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) cur;
            for (int i = 0; i < g.getChildCount(); i++) {
                View found = searchByText(g.getChildAt(i), root, header, input, maxStripHeight);
                if (found != null) return found;
            }
        }
        return null;
    }

    private static boolean isInsideScrollableList(View v, View root) {
        ViewParent p = v.getParent();
        while (p instanceof View && p != root) {
            View pv = (View) p;
            String cls = pv.getClass().getName();
            if (cls.contains("RecyclerView") || cls.contains("ListView")) return true;
            p = pv.getParent();
        }
        return false;
    }

    private static View climbToStripContainer(View leaf, View root, View header, View input, int maxStripHeight) {
        View best = leaf;
        ViewParent p = leaf.getParent();
        while (p instanceof ViewGroup && p != root && p != input && p != header) {
            ViewGroup group = (ViewGroup) p;
            if (containsEditText(group)) break;
            int h = group.getHeight();
            if (h > 0 && h <= maxStripHeight) {
                best = group;
                p = group.getParent();
            } else {
                break;
            }
        }
        return best;
    }

    private static final class Watcher implements View.OnAttachStateChangeListener, ViewTreeObserver.OnGlobalLayoutListener {
        private final View root;
        private ViewTreeObserver observed;
        private View activeBanner;
        private String lastSignature = "";
        private int originalLayoutHeight = ViewGroup.LayoutParams.WRAP_CONTENT;
        private boolean tucked = false;
        private boolean animating = false;
        private ValueAnimator currentAnimator;

        private final Runnable tuckRunnable = new Runnable() {
            @Override
            public void run() {
                tuckIntoChatInput();
            }
        };

        Watcher(View root) {
            this.root = root;
        }

        @Override
        public void onViewAttachedToWindow(View v) {
            resetForNewStream();
            ViewTreeObserver vto = root.getViewTreeObserver();
            if (observed != vto) {
                detachObserver();
                observed = vto;
                vto.addOnGlobalLayoutListener(this);
            }
            onGlobalLayout();
        }

        @Override
        public void onViewDetachedFromWindow(View v) {
            MAIN.removeCallbacks(tuckRunnable);
            cancelAnimation();
            detachObserver();
        }

        private void detachObserver() {
            if (observed != null && observed.isAlive()) {
                observed.removeOnGlobalLayoutListener(this);
            }
            observed = null;
        }

        private void cancelAnimation() {
            if (currentAnimator != null) {
                currentAnimator.cancel();
                currentAnimator = null;
            }
            animating = false;
        }

        private void resetForNewStream() {
            MAIN.removeCallbacks(tuckRunnable);
            cancelAnimation();
            if (activeBanner != null) {
                restoreBanner(activeBanner);
            }
            activeBanner = null;
            lastSignature = "";
            tucked = false;
        }

        private void restoreBanner(View banner) {
            try {
                banner.setTranslationY(0f);
                banner.setAlpha(1f);
                ViewGroup.LayoutParams lp = banner.getLayoutParams();
                if (lp != null && lp.height == 0) {
                    lp.height = originalLayoutHeight;
                    banner.setLayoutParams(lp);
                }
            } catch (Throwable ignored) {
            }
        }

        @Override
        public void onGlobalLayout() {
            try {
                View header = findByName(root, "chat_header_container");
                View input = findByName(root, "chat_message_input_view_container");

                // Keep the tucked banner collapsed if Twitch re-lays out the same room state.
                if (tucked && activeBanner != null && !animating) {
                    String currentText = collectText(activeBanner);
                    if (currentText.isEmpty()) {
                        // Room mode was cleared by the streamer; reset so a future mode shows again.
                        restoreBanner(activeBanner);
                        tucked = false;
                        lastSignature = "";
                        return;
                    }
                    if (currentText.equals(lastSignature)) {
                        ViewGroup.LayoutParams lp = activeBanner.getLayoutParams();
                        if (lp != null && lp.height != 0) {
                            lp.height = 0;
                            activeBanner.setLayoutParams(lp);
                        }
                        return;
                    }
                    // Room state text changed (e.g. switched channel or mode changed): show briefly again.
                    restoreBanner(activeBanner);
                    tucked = false;
                }

                if (animating) return;

                View banner = findRoomStateBanner(root, header, input);
                if (banner == null || banner.getVisibility() != View.VISIBLE || banner.getHeight() <= 0) {
                    return;
                }

                String text = collectText(banner);
                if (text.isEmpty()) return;

                if (banner != activeBanner || !text.equals(lastSignature)) {
                    activeBanner = banner;
                    lastSignature = text;
                    tucked = false;
                    ViewGroup.LayoutParams lp = banner.getLayoutParams();
                    if (lp != null && lp.height != 0) {
                        originalLayoutHeight = lp.height;
                    }
                    banner.setTranslationY(0f);
                    banner.setAlpha(1f);
                    MAIN.removeCallbacks(tuckRunnable);
                    MAIN.postDelayed(tuckRunnable, SHOW_DURATION_MS);
                }
            } catch (Throwable ignored) {
            }
        }

        private void tuckIntoChatInput() {
            final View banner = activeBanner;
            if (banner == null || !banner.isAttachedToWindow() || tucked || animating) return;
            final int startHeight = banner.getHeight();
            if (startHeight <= 0) return;

            try {
                // Raise the chat input container slightly so the banner visually slides behind/into it.
                View input = findByName(root, "chat_message_input_view_container");
                if (input != null && input != banner && !isInside(banner, input)) {
                    if (input.getTranslationZ() <= banner.getTranslationZ()) {
                        input.setTranslationZ(banner.getTranslationZ() + 4f);
                    }
                }

                animating = true;
                final ViewGroup.LayoutParams lp = banner.getLayoutParams();
                ValueAnimator anim = ValueAnimator.ofFloat(0f, 1f);
                anim.setDuration(SLIDE_DURATION_MS);
                anim.setInterpolator(new AccelerateDecelerateInterpolator());
                anim.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() {
                    @Override
                    public void onAnimationUpdate(ValueAnimator animation) {
                        float t = (Float) animation.getAnimatedValue();
                        banner.setTranslationY(startHeight * t);
                        banner.setAlpha(1f - t);
                        if (lp != null) {
                            lp.height = Math.max(0, Math.round(startHeight * (1f - t)));
                            banner.setLayoutParams(lp);
                        }
                    }
                });
                anim.addListener(new AnimatorListenerAdapter() {
                    @Override
                    public void onAnimationEnd(Animator animation) {
                        animating = false;
                        currentAnimator = null;
                        tucked = true;
                        if (lp != null) {
                            lp.height = 0;
                            banner.setLayoutParams(lp);
                        }
                        banner.setAlpha(0f);
                    }

                    @Override
                    public void onAnimationCancel(Animator animation) {
                        animating = false;
                        currentAnimator = null;
                    }
                });
                currentAnimator = anim;
                anim.start();
            } catch (Throwable ignored) {
                animating = false;
            }
        }
    }
}
