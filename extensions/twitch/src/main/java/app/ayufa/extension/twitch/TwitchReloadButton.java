package app.ayufa.extension.twitch;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.drawable.Drawable;
import android.util.TypedValue;
import android.view.HapticFeedbackConstants;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewParent;
import android.view.ViewTreeObserver;
import android.widget.ImageView;
import android.widget.Toast;

import java.lang.ref.WeakReference;
import java.util.Locale;
import java.util.Map;
import java.util.WeakHashMap;

/**
 * Adds a stock-styled reload button beside the speaker (mute/unmute) button in live and VOD
 * player control overlays. Tapping reloads the active stream/VOD through Twitch's Retry path.
 */
@SuppressWarnings("unused")
public final class TwitchReloadButton {
    private static final String RELOAD_TAG = "ayufa_twitch_reload_btn";

    private static final String[] SPEAKER_ID_CANDIDATES = {
            "mute_button", "player_mute_button", "audio_button",
            "volume_button", "sound_button", "mute_unmute_button"
    };

    private static final String[] SPEAKER_NAME_KEYWORDS = {
            "mute", "audio", "volume", "sound", "speaker"
    };

    private static final String[] SPEAKER_DESC_KEYWORDS = {
            "ミュート", "消音", "音声", "音量", "mute", "unmute", "audio", "sound", "volume"
    };

    private static final class AttachedPlayer {
        final WeakReference<View> view;
        final long order;

        AttachedPlayer(View view, long order) {
            this.view = new WeakReference<View>(view);
            this.order = order;
        }
    }

    private static final Map<Object, AttachedPlayer> PLAYER_VIEWS = new WeakHashMap<Object, AttachedPlayer>();
    private static long attachOrder = 0L;

    private TwitchReloadButton() {
    }

    /** Injection point: called when a native player presenter attaches its player view. */
    public static void playerView(Object presenter, View view) {
        if (presenter == null || view == null) return;
        synchronized (PLAYER_VIEWS) {
            PLAYER_VIEWS.put(presenter, new AttachedPlayer(view, ++attachOrder));
        }
        TwitchChatRoomState.onStreamOpened();
    }

    /**
     * Injection point: called right after a classic live or VOD player overlay resolves its settings_button.
     */
    public static void attach(final View settingsButton) {
        if (settingsButton == null) return;
        try {
            settingsButton.post(new Runnable() {
                @Override
                public void run() {
                    installOverlayButton(settingsButton);
                }
            });
        } catch (Throwable ignored) {
        }
    }

    private static ViewGroup findOverlayContainer(View settingsButton) {
        int minHeight = dp(settingsButton.getContext(), 120);
        ViewGroup fallback = null;
        ViewParent p = settingsButton.getParent();
        int depth = 0;
        while (p instanceof ViewGroup && depth < 6) {
            ViewGroup g = (ViewGroup) p;
            if (fallback == null) fallback = g;
            if (g.getHeight() >= minHeight && g.getWidth() >= minHeight) {
                return g;
            }
            p = g.getParent();
            depth++;
        }
        return fallback;
    }

    private static void installOverlayButton(final View settingsButton) {
        try {
            final ViewGroup overlay = findOverlayContainer(settingsButton);
            if (overlay == null) return;
            if (overlay.findViewWithTag(RELOAD_TAG) != null) return;

            final Context ctx = settingsButton.getContext();
            final ImageView reloadBtn = new ImageView(ctx);
            reloadBtn.setTag(RELOAD_TAG);
            reloadBtn.setImageDrawable(new StockReloadIconDrawable(ctx));
            reloadBtn.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
            reloadBtn.setContentDescription(TwitchI18n.t(TwitchI18n.ACTION_RELOAD_STREAM));
            reloadBtn.setClickable(true);
            reloadBtn.setFocusable(true);

            // Match Twitch's stock borderless icon button style (no dark circle background).
            TypedValue outValue = new TypedValue();
            if (ctx.getTheme().resolveAttribute(android.R.attr.selectableItemBackgroundBorderless, outValue, true)) {
                reloadBtn.setBackgroundResource(outValue.resourceId);
            } else if (settingsButton.getBackground() != null && settingsButton.getBackground().getConstantState() != null) {
                reloadBtn.setBackground(settingsButton.getBackground().getConstantState().newDrawable(ctx.getResources()));
            }

            int padL = settingsButton.getPaddingLeft();
            int padT = settingsButton.getPaddingTop();
            int padR = settingsButton.getPaddingRight();
            int padB = settingsButton.getPaddingBottom();
            if (padL == 0 && padT == 0 && padR == 0 && padB == 0) {
                int p = dp(ctx, 8);
                reloadBtn.setPadding(p, p, p, p);
            } else {
                reloadBtn.setPadding(padL, padT, padR, padB);
            }

            reloadBtn.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    if (!TwitchSettings.isReloadButtonEnabled()) return;
                    triggerReload(v);
                }
            });

            int initialW = settingsButton.getWidth() > 0 ? settingsButton.getWidth() : dp(ctx, 40);
            int initialH = settingsButton.getHeight() > 0 ? settingsButton.getHeight() : dp(ctx, 40);
            overlay.addView(reloadBtn, new ViewGroup.LayoutParams(initialW, initialH));
            reloadBtn.bringToFront();

            syncState(settingsButton, overlay, reloadBtn);

            final ViewTreeObserver.OnPreDrawListener syncListener = new ViewTreeObserver.OnPreDrawListener() {
                @Override
                public boolean onPreDraw() {
                    syncState(settingsButton, overlay, reloadBtn);
                    return true;
                }
            };
            settingsButton.getViewTreeObserver().addOnPreDrawListener(syncListener);
            settingsButton.addOnAttachStateChangeListener(new View.OnAttachStateChangeListener() {
                @Override
                public void onViewAttachedToWindow(View v) {
                    syncState(settingsButton, overlay, reloadBtn);
                }

                @Override
                public void onViewDetachedFromWindow(View v) {
                    ViewTreeObserver vto = v.getViewTreeObserver();
                    if (vto.isAlive()) {
                        vto.removeOnPreDrawListener(syncListener);
                    }
                }
            });
        } catch (Throwable ignored) {
        }
    }

    private static void syncState(View settingsButton, ViewGroup overlay, ImageView reloadBtn) {
        boolean enabled = TwitchSettings.isReloadButtonEnabled();
        boolean controlsShown = settingsButton.isShown() && settingsButton.getVisibility() == View.VISIBLE;
        int desiredVis = (enabled && controlsShown) ? View.VISIBLE : View.GONE;
        if (reloadBtn.getVisibility() != desiredVis) {
            reloadBtn.setVisibility(desiredVis);
        }
        reloadBtn.setAlpha(settingsButton.getAlpha());
        if (controlsShown) {
            TwitchStreamUi.dismissChatModeTooltips(overlay);
            overlay.postDelayed(new Runnable() {
                @Override
                public void run() {
                    TwitchStreamUi.dismissChatModeTooltips(overlay);
                }
            }, 150L);
        }
        if (desiredVis != View.VISIBLE) return;

        int overlayW = overlay.getWidth();
        int overlayH = overlay.getHeight();
        if (overlayW <= 0 || overlayH <= 0) return;

        Context ctx = reloadBtn.getContext();
        int gap = dp(ctx, 4);

        // 1. Prefer placing immediately to the left of the speaker (mute/unmute) button.
        View anchor = findSpeakerButton(overlay, reloadBtn, overlayH);
        // 2. Fallback (e.g. VOD overlay without mute button): beside the bottom-right control button.
        if (anchor == null) {
            anchor = findBottomRightControl(overlay, reloadBtn, overlayW, overlayH);
        }

        int btnW = (anchor != null && anchor.getWidth() > 0)
                ? anchor.getWidth()
                : (settingsButton.getWidth() > 0 ? settingsButton.getWidth() : dp(ctx, 40));
        int btnH = (anchor != null && anchor.getHeight() > 0)
                ? anchor.getHeight()
                : (settingsButton.getHeight() > 0 ? settingsButton.getHeight() : dp(ctx, 40));

        ViewGroup.LayoutParams lp = reloadBtn.getLayoutParams();
        if (lp != null && (lp.width != btnW || lp.height != btnH)) {
            lp.width = btnW;
            lp.height = btnH;
            reloadBtn.setLayoutParams(lp);
        }

        if (anchor != null) {
            int[] overlayLoc = new int[2];
            int[] anchorLoc = new int[2];
            overlay.getLocationInWindow(overlayLoc);
            anchor.getLocationInWindow(anchorLoc);
            int anchorLeft = anchorLoc[0] - overlayLoc[0];
            int anchorTop = anchorLoc[1] - overlayLoc[1];
            float targetX = Math.max(dp(ctx, 8), anchorLeft - btnW - gap);
            float targetY = anchorTop + (anchor.getHeight() - btnH) / 2f;
            reloadBtn.setX(targetX);
            reloadBtn.setY(targetY);
        } else {
            reloadBtn.setX(overlayW - btnW - dp(ctx, 12));
            reloadBtn.setY(overlayH - btnH - dp(ctx, 12));
        }
    }

    private static View findSpeakerButton(ViewGroup overlay, View ignore, int overlayH) {
        String pkg = overlay.getContext().getPackageName();
        for (String name : SPEAKER_ID_CANDIDATES) {
            try {
                int id = overlay.getResources().getIdentifier(name, "id", pkg);
                if (id != 0) {
                    View v = overlay.findViewById(id);
                    if (v != null && v != ignore && v.isShown() && v.getWidth() > 0 && v.getHeight() > 0) {
                        return v;
                    }
                }
            } catch (Throwable ignored) {
            }
        }
        int[] overlayLoc = new int[2];
        overlay.getLocationInWindow(overlayLoc);
        return scanForSpeaker(overlay, overlayLoc, ignore, overlayH);
    }

    private static View scanForSpeaker(ViewGroup group, int[] overlayLoc, View ignore, int overlayH) {
        for (int i = 0; i < group.getChildCount(); i++) {
            View child = group.getChildAt(i);
            if (child == ignore || !child.isShown() || child.getWidth() <= 0 || child.getHeight() <= 0) continue;
            if (child instanceof ImageView && child.isClickable()) {
                int[] loc = new int[2];
                child.getLocationInWindow(loc);
                int top = loc[1] - overlayLoc[1];
                if (top >= overlayH * 0.45f && looksLikeSpeaker(child)) {
                    return child;
                }
            } else if (child instanceof ViewGroup) {
                View found = scanForSpeaker((ViewGroup) child, overlayLoc, ignore, overlayH);
                if (found != null) return found;
            }
        }
        return null;
    }

    private static boolean looksLikeSpeaker(View v) {
        int id = v.getId();
        if (id != View.NO_ID && id != 0) {
            try {
                String entry = v.getResources().getResourceEntryName(id);
                if (entry != null) {
                    String lower = entry.toLowerCase(Locale.ROOT);
                    for (String kw : SPEAKER_NAME_KEYWORDS) {
                        if (lower.contains(kw)) return true;
                    }
                }
            } catch (Throwable ignored) {
            }
        }
        CharSequence desc = v.getContentDescription();
        if (desc != null) {
            String lower = desc.toString().toLowerCase(Locale.ROOT);
            for (String kw : SPEAKER_DESC_KEYWORDS) {
                if (lower.contains(kw)) return true;
            }
        }
        return false;
    }

    private static View findBottomRightControl(ViewGroup overlay, View ignore, int overlayW, int overlayH) {
        int[] overlayLoc = new int[2];
        overlay.getLocationInWindow(overlayLoc);
        return scanBottomRight(overlay, overlayLoc, ignore, overlayW, overlayH, null, -1);
    }

    private static View scanBottomRight(ViewGroup group, int[] overlayLoc, View ignore, int overlayW, int overlayH, View best, int bestLeft) {
        for (int i = 0; i < group.getChildCount(); i++) {
            View child = group.getChildAt(i);
            if (child == ignore || !child.isShown() || child.getWidth() <= 0 || child.getHeight() <= 0) continue;
            if (child instanceof ImageView && child.isClickable()) {
                int[] loc = new int[2];
                child.getLocationInWindow(loc);
                int left = loc[0] - overlayLoc[0];
                int top = loc[1] - overlayLoc[1];
                if (left >= overlayW * 0.55f && top >= overlayH * 0.55f) {
                    // Pick the leftmost button in the bottom-right control cluster so we sit cleanly beside it.
                    if (best == null || left < bestLeft) {
                        best = child;
                        bestLeft = left;
                    }
                }
            } else if (child instanceof ViewGroup) {
                View candidate = scanBottomRight((ViewGroup) child, overlayLoc, ignore, overlayW, overlayH, best, bestLeft);
                if (candidate != best && candidate != null) {
                    int[] loc = new int[2];
                    candidate.getLocationInWindow(loc);
                    best = candidate;
                    bestLeft = loc[0] - overlayLoc[0];
                }
            }
        }
        return best;
    }

    private static void triggerReload(View button) {
        try {
            int[] loc = new int[2];
            button.getLocationOnScreen(loc);
            float cx = loc[0] + button.getWidth() / 2f;
            float cy = loc[1] + button.getHeight() / 2f;
            Object presenter = presenterAt(button, cx, cy);
            if (presenter == null) return;

            button.animate().cancel();
            button.setRotation(0f);
            button.animate().rotation(360f).setDuration(350L).start();
            button.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);

            retryPlayer(presenter, 0, true);
            Toast.makeText(
                    button.getContext().getApplicationContext(),
                    TwitchI18n.t(TwitchI18n.TOAST_RELOADING_STREAM),
                    Toast.LENGTH_SHORT
            ).show();
        } catch (Throwable ignored) {
        }
    }

    private static Object presenterAt(View anchor, float x, float y) {
        Object best = null;
        Object fallback = null;
        long bestOrder = -1L;
        long fallbackOrder = -1L;
        int[] loc = new int[2];
        synchronized (PLAYER_VIEWS) {
            for (Map.Entry<Object, AttachedPlayer> entry : PLAYER_VIEWS.entrySet()) {
                View view = entry.getValue().view.get();
                long order = entry.getValue().order;
                if (view == null || !view.isShown() || view.getWidth() <= 0) continue;
                if (anchor != null && view.getRootView() != anchor.getRootView()) continue;
                view.getLocationOnScreen(loc);
                boolean contains = x >= loc[0] && x < loc[0] + view.getWidth()
                        && y >= loc[1] && y < loc[1] + view.getHeight();
                if (contains && order > bestOrder) {
                    best = entry.getKey();
                    bestOrder = order;
                } else if (!contains && order > fallbackOrder) {
                    fallback = entry.getKey();
                    fallbackOrder = order;
                }
            }
        }
        return best != null ? best : fallback;
    }

    /** Replaced at patch time with the resolved player presenter Retry interface call. */
    private static void retryPlayer(Object presenter, Integer position, boolean newToken) {
    }

    private static int dp(Context ctx, int value) {
        return Math.round(value * ctx.getResources().getDisplayMetrics().density);
    }

    /**
     * Minimal stock-style white refresh icon (2dp stroke, clean open-circle arrow)
     * matching Twitch's native 24dp player control icons.
     */
    private static final class StockReloadIconDrawable extends Drawable {
        private final Paint strokePaint;
        private final Paint fillPaint;
        private final float density;

        StockReloadIconDrawable(Context ctx) {
            this.density = ctx.getResources().getDisplayMetrics().density;
            this.strokePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
            this.strokePaint.setColor(Color.WHITE);
            this.strokePaint.setStyle(Paint.Style.STROKE);
            this.strokePaint.setStrokeCap(Paint.Cap.ROUND);
            this.strokePaint.setStrokeJoin(Paint.Join.ROUND);

            this.fillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
            this.fillPaint.setColor(Color.WHITE);
            this.fillPaint.setStyle(Paint.Style.FILL);
        }

        @Override
        public void draw(Canvas canvas) {
            Rect b = getBounds();
            float size = Math.min(b.width(), b.height());
            if (size <= 0f) return;

            float cx = b.exactCenterX();
            float cy = b.exactCenterY();
            // Match Twitch's 24dp icon optical size inside a 40dp touch target.
            float iconSize = Math.min(size, 22f * density);
            float radius = iconSize * 0.36f;
            float stroke = Math.max(2.0f * density, iconSize * 0.095f);
            strokePaint.setStrokeWidth(stroke);

            RectF oval = new RectF(cx - radius, cy - radius, cx + radius, cy + radius);
            // Clean 270-degree clockwise arc ending at top-right (-45 deg).
            canvas.drawArc(oval, 45f, 270f, false, strokePaint);

            // Crisp stock Material/Twitch chevron arrowhead at -45 degrees.
            double rad = Math.toRadians(-45.0);
            float tipX = cx + (float) (radius * Math.cos(rad));
            float tipY = cy + (float) (radius * Math.sin(rad));
            float a = stroke * 1.9f;

            Path arrow = new Path();
            arrow.moveTo(tipX + a * 0.55f, tipY + a * 0.25f);
            arrow.lineTo(tipX + a * 0.45f, tipY - a * 0.85f);
            arrow.lineTo(tipX - a * 0.65f, tipY + a * 0.05f);
            arrow.close();
            canvas.drawPath(arrow, fillPaint);
        }

        @Override
        public void setAlpha(int alpha) {
            strokePaint.setAlpha(alpha);
            fillPaint.setAlpha(alpha);
        }

        @Override
        public void setColorFilter(ColorFilter colorFilter) {
            strokePaint.setColorFilter(colorFilter);
            fillPaint.setColorFilter(colorFilter);
        }

        @Override
        public int getOpacity() {
            return PixelFormat.TRANSLUCENT;
        }
    }
}
