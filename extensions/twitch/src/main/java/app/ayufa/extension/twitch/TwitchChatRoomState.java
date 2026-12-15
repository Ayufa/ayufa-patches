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

import java.lang.reflect.Field;
import java.util.Locale;
import java.util.Map;
import java.util.WeakHashMap;

/**
 * Default built-in behavior: when opening a live stream, the chat room-state strip
 * (e.g. Unique Chat / 重複チャット禁止, Slow Mode / スローモード, Followers-Only / フォロワー限定,
 * Emote-Only / エモート限定) is shown briefly and then smoothly slides down into/behind
 * the chat input bar so it no longer occupies space permanently.
 */
@SuppressWarnings("unused")
public final class TwitchChatRoomState {
    private static final long SHOW_DURATION_MS = 4000L;
    private static final long SLIDE_DURATION_MS = 380L;

    private static final String[] ID_KEYWORDS = {
            "chat_mode", "room_mode", "chat_restriction", "restriction", "room_state",
            "chat_state", "input_notice", "notice_banner", "slow_mode", "unique_chat", "r9k"
    };

    private static final String[] TEXT_KEYWORDS = {
            "重複", "ユニーク", "スロー", "フォロワー限定", "サブスクライバー限定",
            "サブスク限定", "エモート限定", "チャットモード", "認証済み",
            "slow mode", "unique", "r9k", "followers-only", "follower-only",
            "subscribers-only", "subscriber-only", "emote-only", "verified",
            "chat mode", "only chat"
    };

    private static final String[] BLOCKING_KEYWORDS = {
            "ログイン", "log in", "login", "sign in", "ban", "ブロック", "タイムアウト", "timeout"
    };

    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static final Map<View, BannerController> CONTROLLERS = new WeakHashMap<View, BannerController>();

    private TwitchChatRoomState() {
    }

    /** Called when a stream/player attaches so room-state banners always show briefly on new streams. */
    public static void onStreamOpened() {
        MAIN.post(new Runnable() {
            @Override
            public void run() {
                synchronized (CONTROLLERS) {
                    for (BannerController c : CONTROLLERS.values()) {
                        if (c != null) {
                            c.resetForNewStream();
                        }
                    }
                }
            }
        });
    }

    /**
     * Injection point 1: called at the end of Twitch's chat restriction label renderer
     * (ChatRestrictionLabelRoomStateFingerprint). Directly receives the delegate or view
     * that renders "重複チャット禁止", slow mode, emote-only, etc. above the chat input.
     */
    public static void onRestrictionRendered(final Object host) {
        if (host == null) return;
        try {
            final View banner = resolveRestrictionView(host);
            if (banner == null) return;
            MAIN.post(new Runnable() {
                @Override
                public void run() {
                    handleBanner(banner);
                }
            });
        } catch (Throwable ignored) {
        }
    }

    /**
     * Injection point 2: called in Twitch's native chat view delegate constructor as a fallback
     * watcher for any room-state strip inside or above chat_message_input_view_container.
     */
    public static void attach(View root) {
        if (root == null) return;
        try {
            RootWatcher watcher = new RootWatcher(root);
            root.addOnAttachStateChangeListener(watcher);
            if (root.isAttachedToWindow()) {
                watcher.onViewAttachedToWindow(root);
            }
        } catch (Throwable ignored) {
        }
    }

    private static View resolveRestrictionView(Object host) {
        if (host instanceof View) {
            return pickStripView((View) host);
        }
        View candidate = null;
        Class<?> cls = host.getClass();
        while (cls != null && cls != Object.class) {
            for (Field f : cls.getDeclaredFields()) {
                if (View.class.isAssignableFrom(f.getType())) {
                    try {
                        f.setAccessible(true);
                        Object v = f.get(host);
                        if (v instanceof View) {
                            View view = (View) v;
                            if (!containsEditText(view)) {
                                String t = collectText(view);
                                if (!t.isEmpty()) {
                                    return pickStripView(view);
                                }
                                if (candidate == null) candidate = view;
                            }
                        }
                    } catch (Throwable ignored) {
                    }
                }
            }
            cls = cls.getSuperclass();
        }
        return candidate != null ? pickStripView(candidate) : null;
    }

    private static View pickStripView(View view) {
        if (view == null) return null;
        float density = view.getResources().getDisplayMetrics().density;
        int maxStripHeight = Math.round(96 * density);
        View best = view;
        ViewParent p = view.getParent();
        int depth = 0;
        while (p instanceof ViewGroup && depth < 3) {
            ViewGroup g = (ViewGroup) p;
            if (containsEditText(g) || isScrollableList(g)) break;
            int h = g.getHeight();
            if (h > 0 && h <= maxStripHeight && g.getChildCount() <= 3) {
                best = g;
                p = g.getParent();
                depth++;
            } else {
                break;
            }
        }
        return best;
    }

    private static void handleBanner(View banner) {
        if (banner == null || containsEditText(banner)) return;
        String text = collectText(banner);
        if (text.isEmpty() || isBlockingPrompt(text)) return;

        BannerController controller;
        synchronized (CONTROLLERS) {
            controller = CONTROLLERS.get(banner);
            if (controller == null) {
                controller = new BannerController(banner);
                CONTROLLERS.put(banner, controller);
                banner.addOnAttachStateChangeListener(controller);
            }
        }
        controller.onTextVisible(text);
    }

    private static boolean isBlockingPrompt(String text) {
        if (text == null) return false;
        String lower = text.toLowerCase(Locale.ROOT);
        for (String kw : BLOCKING_KEYWORDS) {
            if (lower.contains(kw)) return true;
        }
        return false;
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

    private static boolean isScrollableList(View v) {
        String cls = v.getClass().getName();
        return cls.contains("RecyclerView") || cls.contains("ListView");
    }

    private static boolean isInsideScrollableList(View v, View root) {
        ViewParent p = v.getParent();
        while (p instanceof View && p != root) {
            if (isScrollableList((View) p)) return true;
            p = p.getParent();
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
        if (isBlockingPrompt(text)) return false;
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

    private static View findByName(View root, String name) {
        try {
            int id = root.getResources().getIdentifier(name, "id", root.getContext().getPackageName());
            return id == 0 ? null : root.findViewById(id);
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static View findSiblingInputRow(View banner) {
        ViewParent p = banner.getParent();
        if (!(p instanceof ViewGroup)) return null;
        ViewGroup parent = (ViewGroup) p;
        for (int i = 0; i < parent.getChildCount(); i++) {
            View child = parent.getChildAt(i);
            if (child != banner && containsEditText(child)) {
                return child;
            }
        }
        return null;
    }

    private static final class BannerController implements View.OnAttachStateChangeListener {
        private final View banner;
        private String lastText = "";
        private int originalLayoutHeight = ViewGroup.LayoutParams.WRAP_CONTENT;
        private boolean tucked = false;
        private boolean animating = false;
        private boolean timerScheduled = false;
        private ValueAnimator currentAnimator;

        private final Runnable tuckRunnable = new Runnable() {
            @Override
            public void run() {
                timerScheduled = false;
                tuckIntoChatInput();
            }
        };

        BannerController(View banner) {
            this.banner = banner;
        }

        void onTextVisible(String text) {
            if (text == null || text.isEmpty()) return;
            if (animating) return;

            if (tucked && text.equals(lastText)) {
                ViewGroup.LayoutParams lp = banner.getLayoutParams();
                if (lp != null && lp.height != 0) {
                    lp.height = 0;
                    banner.setLayoutParams(lp);
                }
                banner.setAlpha(0f);
                return;
            }

            boolean textChanged = !text.equals(lastText);
            if (textChanged) {
                lastText = text;
                tucked = false;
                timerScheduled = false;
                MAIN.removeCallbacks(tuckRunnable);
                restoreBanner();
            }

            // Only start the 4-second display countdown once the banner is actually visible on screen.
            if (!tucked && !timerScheduled && banner.isAttachedToWindow()
                    && banner.isShown() && banner.hasWindowFocus()
                    && banner.getHeight() > 0 && banner.getWidth() > 0) {
                timerScheduled = true;
                MAIN.postDelayed(tuckRunnable, SHOW_DURATION_MS);
            }
        }

        private void restoreBanner() {
            try {
                cancelAnimation();
                banner.setTranslationY(0f);
                banner.setAlpha(1f);
                ViewGroup.LayoutParams lp = banner.getLayoutParams();
                if (lp != null && lp.height == 0) {
                    lp.height = originalLayoutHeight > 0
                            ? originalLayoutHeight
                            : ViewGroup.LayoutParams.WRAP_CONTENT;
                    banner.setLayoutParams(lp);
                }
            } catch (Throwable ignored) {
            }
        }

        private void cancelAnimation() {
            if (currentAnimator != null) {
                currentAnimator.cancel();
                currentAnimator = null;
            }
            animating = false;
        }

        private void tuckIntoChatInput() {
            if (!banner.isAttachedToWindow() || tucked || animating) return;
            if (!banner.isShown() || !banner.hasWindowFocus() || banner.getHeight() <= 0) {
                // Not visible to the user yet; wait until it is actually seen before hiding.
                timerScheduled = true;
                MAIN.postDelayed(tuckRunnable, SHOW_DURATION_MS);
                return;
            }
            final int startHeight = banner.getHeight();

            try {
                ViewGroup.LayoutParams existing = banner.getLayoutParams();
                if (existing != null && existing.height != 0) {
                    originalLayoutHeight = existing.height;
                }

                // Elevate the sibling EditText row so the banner visually slides behind/into it.
                View inputRow = findSiblingInputRow(banner);
                if (inputRow != null && inputRow.getTranslationZ() <= banner.getTranslationZ()) {
                    inputRow.setTranslationZ(banner.getTranslationZ() + 4f);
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

        void resetForNewStream() {
            MAIN.removeCallbacks(tuckRunnable);
            timerScheduled = false;
            tucked = false;
            lastText = "";
            restoreBanner();
        }

        @Override
        public void onViewAttachedToWindow(View v) {
            resetForNewStream();
        }

        @Override
        public void onViewDetachedFromWindow(View v) {
            MAIN.removeCallbacks(tuckRunnable);
            timerScheduled = false;
            cancelAnimation();
        }
    }

    private static final class RootWatcher implements View.OnAttachStateChangeListener, ViewTreeObserver.OnGlobalLayoutListener {
        private final View root;
        private ViewTreeObserver observed;
        private int savedHeaderHeight = ViewGroup.LayoutParams.WRAP_CONTENT;
        private boolean headerCollapsed = false;

        RootWatcher(View root) {
            this.root = root;
        }

        @Override
        public void onViewAttachedToWindow(View v) {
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
            detachObserver();
        }

        private void detachObserver() {
            if (observed != null && observed.isAlive()) {
                observed.removeOnGlobalLayoutListener(this);
            }
            observed = null;
        }

        @Override
        public void onGlobalLayout() {
            try {
                View header = findByName(root, "chat_header_container");
                collapseEmptyChatHeader(header);

                float density = root.getResources().getDisplayMetrics().density;
                int maxStripHeight = Math.round(96 * density);
                View found = searchBanner(root, root, header, maxStripHeight);
                if (found != null) {
                    handleBanner(pickStripView(found));
                }
            } catch (Throwable ignored) {
            }
        }

        /**
         * When leaderboards, Get Bits, and Subscribe/Gift buttons are hidden, Twitch still
         * renders an empty fixed-height band (chat_header_container / header_container) with
         * a thin divider between the video and chat. Collapse it to 0 height whenever no real
         * interactive/text content remains visible inside it.
         */
        private void collapseEmptyChatHeader(View headerContainer) {
            if (!(headerContainer instanceof ViewGroup)) return;
            ViewGroup header = (ViewGroup) headerContainer;
            View row = findByName(header, "header_container");
            ViewGroup checkTarget = (row instanceof ViewGroup) ? (ViewGroup) row : header;

            boolean hasContent = hasVisibleHeaderContent(checkTarget);
            ViewGroup.LayoutParams lp = header.getLayoutParams();
            if (lp == null) return;

            if (!hasContent) {
                if (lp.height != 0) {
                    savedHeaderHeight = lp.height;
                    headerCollapsed = true;
                    lp.height = 0;
                    header.setLayoutParams(lp);
                }
            } else if (headerCollapsed) {
                headerCollapsed = false;
                if (lp.height == 0) {
                    lp.height = savedHeaderHeight;
                    header.setLayoutParams(lp);
                }
            }
        }

        private static boolean hasVisibleHeaderContent(ViewGroup group) {
            for (int i = 0; i < group.getChildCount(); i++) {
                View child = group.getChildAt(i);
                if (child.getVisibility() != View.VISIBLE) continue;
                // Ignore pure 1-2px horizontal divider views.
                if (child.getHeight() <= 4 && !(child instanceof TextView) && !(child instanceof ViewGroup)) {
                    continue;
                }
                if (child instanceof TextView) {
                    CharSequence t = ((TextView) child).getText();
                    if (t != null && t.toString().trim().length() > 0) return true;
                } else if (child instanceof ViewGroup) {
                    if (hasVisibleHeaderContent((ViewGroup) child)) return true;
                } else if (child.isClickable() && child.getWidth() > 0 && child.getHeight() > 0) {
                    return true;
                }
            }
            return false;
        }

        private static View searchBanner(View cur, View root, View header, int maxStripHeight) {
            if (cur == null || cur == header || !cur.isShown()) return null;
            if (cur != root && !containsEditText(cur)) {
                if (looksLikeRoomStateId(cur)) {
                    String t = collectText(cur);
                    if (!t.isEmpty() && !isBlockingPrompt(t)) return cur;
                }
                if (cur instanceof TextView && !isInsideScrollableList(cur, root)) {
                    CharSequence cs = ((TextView) cur).getText();
                    if (cs != null && looksLikeRoomStateText(cs.toString().trim())) {
                        int h = cur.getHeight();
                        if (h > 0 && h <= maxStripHeight) return cur;
                    }
                }
            }
            if (cur instanceof ViewGroup) {
                ViewGroup g = (ViewGroup) cur;
                for (int i = 0; i < g.getChildCount(); i++) {
                    View f = searchBanner(g.getChildAt(i), root, header, maxStripHeight);
                    if (f != null) return f;
                }
            }
            return null;
        }
    }
}
