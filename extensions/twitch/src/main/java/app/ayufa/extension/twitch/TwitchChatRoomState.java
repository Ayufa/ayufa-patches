package app.ayufa.extension.twitch;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.drawable.GradientDrawable;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewParent;
import android.view.ViewTreeObserver;
import android.view.animation.AccelerateDecelerateInterpolator;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.RelativeLayout;
import android.widget.TextView;

import java.lang.ref.WeakReference;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.WeakHashMap;

/**
 * Default built-in behavior for Twitch live chat:
 * 1. Captures parsed IRC ROOMSTATE events (@r9k=1;slow=...;followers-only=...;subs-only=1;emote-only=1)
 *    so non-blocking room modes like "重複コメント禁止" (Unique Chat) and "スローモード" (Slow Mode)
 *    are always shown right above the chat input when opening a live stream, then after 4 seconds
 *    smoothly fade out while sliding down behind the chat input bar.
 * 2. Also tucks Twitch's own non-blocking native chat restriction strip after 4 seconds.
 * 3. Collapses the empty chat_header_container band when leaderboards/Bits/Sub buttons are hidden.
 */
@SuppressWarnings("unused")
public final class TwitchChatRoomState {
    private static final String OVERLAY_TAG = "ayufa_room_state_strip";
    private static final long SHOW_DURATION_MS = 4000L;
    private static final long SLIDE_DURATION_MS = 420L;
    private static final long FRESH_ROOMSTATE_WINDOW_MS = 1800L;

    private static final String[] BLOCKING_KEYWORDS = {
            "ログイン", "log in", "login", "sign in", "ban", "ブロック", "タイムアウト", "timeout"
    };

    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static final Map<View, NativeBannerController> CONTROLLERS = new WeakHashMap<View, NativeBannerController>();
    private static final List<WeakReference<RootWatcher>> ACTIVE_WATCHERS = new ArrayList<WeakReference<RootWatcher>>();

    // Latest parsed IRC ROOMSTATE tags for the active live channel.
    private static final Object STATE_LOCK = new Object();
    private static String currentRoomId = "";
    private static final Map<String, String> currentTags = new HashMap<String, String>();
    private static String currentSummary = "";
    private static long stateVersion = 0L;
    private static long lastRoomStateElapsedMs = 0L;
    private static WeakReference<Object> lastProcessedComponents = new WeakReference<Object>(null);

    // Cached reflection fields for IrcEventComponents.
    private static volatile Class<?> cachedComponentsClass;
    private static volatile Field cachedTagsField;
    private static volatile Field[] cachedStringFields;

    private TwitchChatRoomState() {
    }

    /** Called when a player attaches so a freshly opened stream re-displays the room-state strip. */
    public static void onStreamOpened() {
        synchronized (STATE_LOCK) {
            if (SystemClock.elapsedRealtime() - lastRoomStateElapsedMs > FRESH_ROOMSTATE_WINDOW_MS) {
                currentTags.clear();
                currentSummary = "";
            }
            stateVersion++;
        }
        MAIN.post(new Runnable() {
            @Override
            public void run() {
                synchronized (CONTROLLERS) {
                    for (NativeBannerController c : CONTROLLERS.values()) {
                        if (c != null) c.resetForNewStream();
                    }
                }
                notifyWatchers();
            }
        });
    }

    /**
     * Bytecode hook: called at the start of IrcEventComponents.<init>(Map, ...).
     * Initial ROOMSTATE messages on channel join always carry both "r9k" and "slow" tags
     * (which no PRIVMSG/USERNOTICE/CLEARCHAT ever carries in Twitch IRC v3).
     */
    @SuppressWarnings("unchecked")
    public static void onIrcTags(Map<?, ?> rawTags) {
        if (rawTags == null || rawTags.isEmpty()) return;
        try {
            if (rawTags.containsKey("r9k") && rawTags.containsKey("slow")) {
                applyRoomStateTags((Map<String, ?>) rawTags, true);
            }
        } catch (Throwable ignored) {
        }
    }

    /**
     * Bytecode hook: called with a constructed IrcEventComponents instance.
     * Handles both initial ROOMSTATE and partial mid-stream ROOMSTATE updates (where command == "ROOMSTATE").
     */
    @SuppressWarnings("unchecked")
    public static void onIrcComponents(Object components) {
        if (components == null) return;
        try {
            if (lastProcessedComponents.get() == components) return;
            ensureComponentsReflection(components.getClass());
            Field[] strFields = cachedStringFields;
            Field mapField = cachedTagsField;
            if (strFields == null || mapField == null) return;

            boolean isRoomState = false;
            for (int i = 0; i < strFields.length; i++) {
                Object val = strFields[i].get(components);
                if ("ROOMSTATE".equals(val)) {
                    isRoomState = true;
                    break;
                }
            }
            if (!isRoomState) return;

            lastProcessedComponents = new WeakReference<Object>(components);
            Object mapObj = mapField.get(components);
            if (mapObj instanceof Map<?, ?>) {
                Map<String, ?> tags = (Map<String, ?>) mapObj;
                boolean isFull = tags.containsKey("r9k") && tags.containsKey("slow");
                applyRoomStateTags(tags, isFull);
            }
        } catch (Throwable ignored) {
        }
    }

    private static void ensureComponentsReflection(Class<?> cls) {
        if (cachedComponentsClass == cls && cachedTagsField != null && cachedStringFields != null) {
            return;
        }
        Field mapF = null;
        List<Field> strings = new ArrayList<Field>(4);
        for (Field f : cls.getDeclaredFields()) {
            if (Modifier.isStatic(f.getModifiers())) continue;
            f.setAccessible(true);
            if (Map.class.isAssignableFrom(f.getType()) && mapF == null) {
                mapF = f;
            } else if (f.getType() == String.class) {
                strings.add(f);
            }
        }
        cachedTagsField = mapF;
        cachedStringFields = strings.toArray(new Field[0]);
        cachedComponentsClass = cls;
    }

    private static void applyRoomStateTags(Map<String, ?> tags, boolean isFullRoomState) {
        if (tags == null || tags.isEmpty()) return;
        Map<String, String> clean = new HashMap<String, String>(tags.size());
        for (Map.Entry<String, ?> e : tags.entrySet()) {
            if (e.getKey() != null && e.getValue() != null) {
                clean.put(String.valueOf(e.getKey()), String.valueOf(e.getValue()));
            }
        }
        if (clean.isEmpty()) return;

        String roomId = clean.get("room-id");
        if (roomId == null) roomId = "";

        synchronized (STATE_LOCK) {
            boolean roomChanged = !roomId.isEmpty() && !roomId.equals(currentRoomId);
            if (roomChanged || isFullRoomState) {
                if (!roomId.isEmpty()) currentRoomId = roomId;
                currentTags.clear();
            }
            currentTags.putAll(clean);
            String newSummary = buildRoomStateSummary(currentTags);
            lastRoomStateElapsedMs = SystemClock.elapsedRealtime();
            if (roomChanged || isFullRoomState || !newSummary.equals(currentSummary)) {
                currentSummary = newSummary;
                stateVersion++;
            }
        }

        MAIN.post(new Runnable() {
            @Override
            public void run() {
                notifyWatchers();
            }
        });
    }

    private static String buildRoomStateSummary(Map<String, String> tags) {
        boolean ja = "ja".equals(TwitchI18n.resolveLanguage());
        List<String> parts = new ArrayList<String>(4);

        if ("1".equals(tags.get("r9k"))) {
            parts.add(ja ? "重複コメント禁止" : "Unique-Chat Mode");
        }
        if ("1".equals(tags.get("emote-only"))) {
            parts.add(ja ? "エモート限定チャット" : "Emote-Only Chat");
        }
        if ("1".equals(tags.get("subs-only"))) {
            parts.add(ja ? "サブスクライバー限定チャット" : "Subscribers-Only Chat");
        }
        String followers = tags.get("followers-only");
        if (followers != null) {
            try {
                int mins = Integer.parseInt(followers);
                if (mins >= 0) {
                    if (mins == 0) {
                        parts.add(ja ? "フォロワー限定チャット" : "Followers-Only Chat");
                    } else {
                        parts.add(ja ? ("フォロワー限定 (" + formatMinutesJa(mins) + ")")
                                : ("Followers-Only (" + mins + "m)"));
                    }
                }
            } catch (NumberFormatException ignored) {
            }
        }
        String slow = tags.get("slow");
        if (slow != null) {
            try {
                int secs = Integer.parseInt(slow);
                if (secs > 0) {
                    parts.add(ja ? ("スローモード (" + secs + "秒)") : ("Slow Mode (" + secs + "s)"));
                }
            } catch (NumberFormatException ignored) {
            }
        }

        if (parts.isEmpty()) return "";
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < parts.size(); i++) {
            if (i > 0) sb.append("  ·  ");
            sb.append(parts.get(i));
        }
        return sb.toString();
    }

    private static String formatMinutesJa(int mins) {
        if (mins >= 60 * 24 * 30) return (mins / (60 * 24 * 30)) + "か月";
        if (mins >= 60 * 24) return (mins / (60 * 24)) + "日";
        if (mins >= 60) return (mins / 60) + "時間";
        return mins + "分";
    }

    private static void notifyWatchers() {
        for (int i = ACTIVE_WATCHERS.size() - 1; i >= 0; i--) {
            RootWatcher w = ACTIVE_WATCHERS.get(i).get();
            if (w == null) {
                ACTIVE_WATCHERS.remove(i);
            } else {
                w.applyRoomStateIfNeeded();
            }
        }
    }

    /**
     * Bytecode hook: called at the end of Twitch's native chat restriction label renderer.
     */
    public static void onRestrictionRendered(final Object host) {
        if (host == null) return;
        try {
            final View banner = resolveRestrictionView(host);
            if (banner == null) return;
            MAIN.post(new Runnable() {
                @Override
                public void run() {
                    handleNativeBanner(banner);
                }
            });
        } catch (Throwable ignored) {
        }
    }

    /**
     * Bytecode hook: called in Twitch's native chat view delegate constructor.
     */
    public static void attach(View root) {
        if (root == null) return;
        try {
            synchronized (STATE_LOCK) {
                if (SystemClock.elapsedRealtime() - lastRoomStateElapsedMs > FRESH_ROOMSTATE_WINDOW_MS) {
                    currentTags.clear();
                    currentSummary = "";
                }
            }
            RootWatcher watcher = new RootWatcher(root);
            ACTIVE_WATCHERS.add(new WeakReference<RootWatcher>(watcher));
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
                                if (!t.isEmpty()) return pickStripView(view);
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
        int maxStripHeight = Math.round(72 * density);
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

    private static void handleNativeBanner(View banner) {
        if (banner == null || containsEditText(banner)) return;
        if (OVERLAY_TAG.equals(banner.getTag())) return;
        String text = collectText(banner);
        if (text.isEmpty() || isBlockingPrompt(text)) return;

        NativeBannerController controller;
        synchronized (CONTROLLERS) {
            controller = CONTROLLERS.get(banner);
            if (controller == null) {
                controller = new NativeBannerController(banner);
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

    private static View findByName(View root, String name) {
        try {
            int id = root.getResources().getIdentifier(name, "id", root.getContext().getPackageName());
            return id == 0 ? null : root.findViewById(id);
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static int dp(Context ctx, int value) {
        return Math.round(value * ctx.getResources().getDisplayMetrics().density);
    }

    /** Tucks Twitch's own non-blocking native restriction view after 4s if Twitch renders one. */
    private static final class NativeBannerController implements View.OnAttachStateChangeListener {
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
                tuck();
            }
        };

        NativeBannerController(View banner) {
            this.banner = banner;
        }

        void onTextVisible(String text) {
            if (text == null || text.isEmpty()) return;
            if (text.equals(lastText) && (animating || tucked)) {
                if (animating) return;
                ViewGroup.LayoutParams lp = banner.getLayoutParams();
                if (lp != null && lp.height != 0) {
                    lp.height = 0;
                    banner.setLayoutParams(lp);
                }
                banner.setAlpha(0f);
                return;
            }
            if (!text.equals(lastText)) {
                lastText = text;
                tucked = false;
                timerScheduled = false;
                MAIN.removeCallbacks(tuckRunnable);
                restore();
            }
            if (!tucked && !timerScheduled && banner.isShown() && banner.getHeight() > 0) {
                timerScheduled = true;
                MAIN.postDelayed(tuckRunnable, SHOW_DURATION_MS);
            }
        }

        void resetForNewStream() {
            MAIN.removeCallbacks(tuckRunnable);
            timerScheduled = false;
            tucked = false;
            lastText = "";
            restore();
        }

        private void restore() {
            try {
                if (currentAnimator != null) {
                    currentAnimator.cancel();
                    currentAnimator = null;
                }
                animating = false;
                // Animator.cancel() dispatches onAnimationEnd synchronously, which marks the banner tucked.
                tucked = false;
                banner.setTranslationY(0f);
                banner.setAlpha(1f);
                ViewGroup.LayoutParams lp = banner.getLayoutParams();
                if (lp != null && lp.height == 0) {
                    lp.height = originalLayoutHeight > 0 ? originalLayoutHeight : ViewGroup.LayoutParams.WRAP_CONTENT;
                    banner.setLayoutParams(lp);
                }
            } catch (Throwable ignored) {
            }
        }

        private void tuck() {
            if (!banner.isAttachedToWindow() || tucked || animating) return;
            final int startHeight = banner.getHeight();
            if (startHeight <= 0 || !banner.isShown()) return;
            try {
                ViewGroup.LayoutParams existing = banner.getLayoutParams();
                if (existing != null && existing.height != 0) originalLayoutHeight = existing.height;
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
                });
                currentAnimator = anim;
                anim.start();
            } catch (Throwable ignored) {
                animating = false;
            }
        }

        @Override
        public void onViewAttachedToWindow(View v) {
            resetForNewStream();
        }

        @Override
        public void onViewDetachedFromWindow(View v) {
            MAIN.removeCallbacks(tuckRunnable);
            timerScheduled = false;
        }
    }

    /**
     * Watches chat_view_delegate:
     * - Collapses empty chat_header_container band when leaderboards/Bits/Sub buttons are hidden.
     * - Displays the IRC ROOMSTATE summary strip ("重複コメント禁止", "スローモード", etc.) right
     *   above chat_message_input_view_container when opening a live stream, then after 4 seconds
     *   fades it out while sliding it down behind the chat input bar.
     */
    private static final class RootWatcher implements View.OnAttachStateChangeListener, ViewTreeObserver.OnGlobalLayoutListener {
        private final View root;
        private ViewTreeObserver observed;
        private int savedHeaderHeight = ViewGroup.LayoutParams.WRAP_CONTENT;
        private boolean headerCollapsed = false;

        private TextView stripView;
        private long shownVersion = -1L;
        private String shownText = "";
        private boolean stripDismissed = false;
        private boolean stripAnimating = false;
        private ValueAnimator stripAnimator;

        private final Runnable hideStripRunnable = new Runnable() {
            @Override
            public void run() {
                animateStripIntoInput();
            }
        };

        RootWatcher(View root) {
            this.root = root;
        }

        @Override
        public void onViewAttachedToWindow(View v) {
            shownVersion = -1L;
            stripDismissed = false;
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
            MAIN.removeCallbacks(hideStripRunnable);
            if (stripAnimator != null) {
                stripAnimator.cancel();
                stripAnimator = null;
            }
            stripAnimating = false;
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
                applyRoomStateIfNeeded();
                positionStripAboveInput();
            } catch (Throwable ignored) {
            }
        }

        void applyRoomStateIfNeeded() {
            if (!root.isAttachedToWindow()) return;
            String summary;
            long ver;
            synchronized (STATE_LOCK) {
                summary = currentSummary;
                ver = stateVersion;
            }
            if (summary == null || summary.isEmpty()) {
                if (stripView != null && stripView.getVisibility() != View.GONE) {
                    stripView.setVisibility(View.GONE);
                }
                return;
            }

            // Wait until the chat input container is actually laid out and visible.
            View input = findByName(root, "chat_message_input_view_container");
            if (input == null || !input.isShown() || input.getHeight() <= 0 || input.getWidth() <= 0) {
                return;
            }

            if (ver != shownVersion || !summary.equals(shownText)) {
                shownVersion = ver;
                shownText = summary;
                stripDismissed = false;
                showRoomStateStrip(input, summary);
            }
        }

        private void showRoomStateStrip(View input, String text) {
            if (!(root instanceof ViewGroup)) return;
            ViewGroup hostGroup = (ViewGroup) root;
            if (stripView == null) {
                View existing = hostGroup.findViewWithTag(OVERLAY_TAG);
                if (existing instanceof TextView) {
                    stripView = (TextView) existing;
                } else {
                    stripView = createStripTextView(root.getContext());
                    if (hostGroup instanceof LinearLayout && ((LinearLayout) hostGroup).getOrientation() == LinearLayout.VERTICAL) {
                        View directChild = input;
                        while (directChild != null && directChild.getParent() != hostGroup) {
                            ViewParent p = directChild.getParent();
                            directChild = (p instanceof View) ? (View) p : null;
                        }
                        int idx = directChild != null ? hostGroup.indexOfChild(directChild) : -1;
                        if (idx < 0) idx = hostGroup.getChildCount();
                        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                                ViewGroup.LayoutParams.MATCH_PARENT,
                                ViewGroup.LayoutParams.WRAP_CONTENT
                        );
                        hostGroup.addView(stripView, idx, lp);
                    } else if (hostGroup instanceof FrameLayout) {
                        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(
                                ViewGroup.LayoutParams.MATCH_PARENT,
                                ViewGroup.LayoutParams.WRAP_CONTENT
                        );
                        lp.gravity = Gravity.TOP | Gravity.START;
                        hostGroup.addView(stripView, lp);
                    } else if (hostGroup instanceof RelativeLayout) {
                        RelativeLayout.LayoutParams lp = new RelativeLayout.LayoutParams(
                                ViewGroup.LayoutParams.MATCH_PARENT,
                                ViewGroup.LayoutParams.WRAP_CONTENT
                        );
                        hostGroup.addView(stripView, lp);
                    } else {
                        ViewGroup.LayoutParams lp = new ViewGroup.LayoutParams(
                                ViewGroup.LayoutParams.MATCH_PARENT,
                                ViewGroup.LayoutParams.WRAP_CONTENT
                        );
                        hostGroup.addView(stripView, lp);
                    }
                }
            }

            if (stripAnimator != null) {
                stripAnimator.cancel();
                stripAnimator = null;
            }
            stripAnimating = false;
            // Animator.cancel() dispatches onAnimationEnd synchronously, which sets stripDismissed=true.
            stripDismissed = false;

            stripView.setText(text);
            stripView.setAlpha(1f);
            stripView.setTranslationY(0f);
            stripView.setTranslationZ(4f);
            stripView.setVisibility(View.VISIBLE);

            // Keep chat input elevated above the strip so the strip slides cleanly underneath it.
            if (input.getTranslationZ() < 12f) {
                input.setTranslationZ(12f);
            }

            positionStripAboveInput();
            MAIN.removeCallbacks(hideStripRunnable);
            MAIN.postDelayed(hideStripRunnable, SHOW_DURATION_MS);
        }

        private void positionStripAboveInput() {
            if (stripView == null || stripDismissed || stripAnimating || stripView.getVisibility() != View.VISIBLE) {
                return;
            }
            if (root instanceof LinearLayout && ((LinearLayout) root).getOrientation() == LinearLayout.VERTICAL) {
                return;
            }
            View input = findByName(root, "chat_message_input_view_container");
            if (input == null || input.getHeight() <= 0) return;

            int stripH = stripView.getHeight();
            if (stripH <= 0) {
                int w = input.getWidth() > 0 ? input.getWidth() : root.getWidth();
                if (w > 0) {
                    stripView.measure(
                            View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY),
                            View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED)
                    );
                    stripH = stripView.getMeasuredHeight();
                }
            }
            if (stripH <= 0) return;

            int[] rootLoc = new int[2];
            int[] inputLoc = new int[2];
            root.getLocationInWindow(rootLoc);
            input.getLocationInWindow(inputLoc);
            int inputTopInRoot = inputLoc[1] - rootLoc[1];
            int inputLeftInRoot = inputLoc[0] - rootLoc[0];

            ViewGroup.LayoutParams lp = stripView.getLayoutParams();
            if (lp != null && input.getWidth() > 0 && lp.width != input.getWidth()) {
                lp.width = input.getWidth();
                stripView.setLayoutParams(lp);
            }
            stripView.setX(inputLeftInRoot);
            stripView.setY(Math.max(0, inputTopInRoot - stripH));
        }

        private void animateStripIntoInput() {
            final TextView strip = stripView;
            if (strip == null || stripDismissed || stripAnimating || strip.getVisibility() != View.VISIBLE) {
                return;
            }
            final int h = strip.getHeight() > 0 ? strip.getHeight() : dp(root.getContext(), 28);
            final boolean isVerticalLinear = (root instanceof LinearLayout)
                    && ((LinearLayout) root).getOrientation() == LinearLayout.VERTICAL;
            final float startY = strip.getY();

            stripAnimating = true;
            ValueAnimator anim = ValueAnimator.ofFloat(0f, 1f);
            anim.setDuration(SLIDE_DURATION_MS);
            anim.setInterpolator(new AccelerateDecelerateInterpolator());
            anim.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() {
                @Override
                public void onAnimationUpdate(ValueAnimator animation) {
                    float t = (Float) animation.getAnimatedValue();
                    strip.setAlpha(1f - t);
                    if (isVerticalLinear) {
                        strip.setTranslationY(h * t);
                        ViewGroup.LayoutParams lp = strip.getLayoutParams();
                        if (lp != null) {
                            lp.height = Math.max(0, Math.round(h * (1f - t)));
                            strip.setLayoutParams(lp);
                        }
                    } else {
                        strip.setY(startY + h * t);
                    }
                }
            });
            anim.addListener(new AnimatorListenerAdapter() {
                @Override
                public void onAnimationEnd(Animator animation) {
                    stripAnimating = false;
                    stripAnimator = null;
                    stripDismissed = true;
                    strip.setVisibility(View.GONE);
                    strip.setAlpha(0f);
                    if (isVerticalLinear) {
                        ViewGroup.LayoutParams lp = strip.getLayoutParams();
                        if (lp != null) {
                            lp.height = ViewGroup.LayoutParams.WRAP_CONTENT;
                            strip.setLayoutParams(lp);
                        }
                        strip.setTranslationY(0f);
                    }
                }
            });
            stripAnimator = anim;
            anim.start();
        }

        private static TextView createStripTextView(Context ctx) {
            TextView tv = new TextView(ctx);
            tv.setTag(OVERLAY_TAG);
            tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
            tv.setTextColor(0xFFE4E4EA);
            tv.setSingleLine(true);
            tv.setEllipsize(TextUtils.TruncateAt.END);
            tv.setGravity(Gravity.CENTER_VERTICAL | Gravity.START);
            int padH = dp(ctx, 12);
            int padV = dp(ctx, 7);
            tv.setPadding(padH, padV, padH, padV);

            GradientDrawable bg = new GradientDrawable();
            bg.setColor(0xEE18181B);
            bg.setStroke(Math.max(1, dp(ctx, 1) / 2), 0x22FFFFFF);
            tv.setBackground(bg);
            return tv;
        }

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
                if (child instanceof TextView) {
                    CharSequence t = ((TextView) child).getText();
                    if (t != null && t.toString().trim().length() > 0) return true;
                } else if (child instanceof ImageView) {
                    if (child.isClickable() && ((ImageView) child).getDrawable() != null) return true;
                } else if (child instanceof ViewGroup) {
                    if (hasVisibleHeaderContent((ViewGroup) child)) return true;
                } else if (child.isClickable() && child.getWidth() > 0 && child.getHeight() > 0) {
                    return true;
                }
            }
            return false;
        }
    }
}
