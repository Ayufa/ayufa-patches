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
import android.graphics.drawable.GradientDrawable;
import android.view.HapticFeedbackConstants;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewParent;
import android.view.ViewTreeObserver;
import android.widget.ImageView;
import android.widget.Toast;

import java.lang.ref.WeakReference;
import java.util.Map;
import java.util.WeakHashMap;

/**
 * Adds a visible reload button on the bottom-right of live and VOD player control overlays.
 * Tapping the button reloads the active stream/VOD through Twitch's own Retry presenter path.
 */
@SuppressWarnings("unused")
public final class TwitchReloadButton {
    private static final String RELOAD_TAG = "ayufa_twitch_reload_btn";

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
    }

    /**
     * Injection point: called right after a classic live or VOD player overlay resolves its settings_button.
     * Installs a matching reload button at the bottom-right of the player overlay, synced with controls visibility.
     */
    public static void attach(final View settingsButton) {
        if (settingsButton == null) return;
        try {
            settingsButton.post(new Runnable() {
                @Override
                public void run() {
                    installBottomRight(settingsButton);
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

    private static void installBottomRight(final View settingsButton) {
        try {
            final ViewGroup overlay = findOverlayContainer(settingsButton);
            if (overlay == null) return;
            if (overlay.findViewWithTag(RELOAD_TAG) != null) return;

            final Context ctx = settingsButton.getContext();
            final int size = dp(ctx, 36);
            final int pad = dp(ctx, 7);

            final ImageView reloadBtn = new ImageView(ctx);
            reloadBtn.setTag(RELOAD_TAG);
            reloadBtn.setImageDrawable(new ReloadIconDrawable(ctx));
            reloadBtn.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
            reloadBtn.setContentDescription(TwitchI18n.t(TwitchI18n.ACTION_RELOAD_STREAM));
            reloadBtn.setClickable(true);
            reloadBtn.setFocusable(true);
            reloadBtn.setPadding(pad, pad, pad, pad);

            GradientDrawable circleBg = new GradientDrawable();
            circleBg.setShape(GradientDrawable.OVAL);
            circleBg.setColor(0x66000000);
            reloadBtn.setBackground(circleBg);

            reloadBtn.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    if (!TwitchSettings.isReloadButtonEnabled()) return;
                    triggerReload(v);
                }
            });

            ViewGroup.LayoutParams lp = new ViewGroup.LayoutParams(size, size);
            overlay.addView(reloadBtn, lp);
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
        if (desiredVis != View.VISIBLE) return;

        int overlayW = overlay.getWidth();
        int overlayH = overlay.getHeight();
        int btnW = reloadBtn.getWidth() > 0 ? reloadBtn.getWidth() : dp(reloadBtn.getContext(), 36);
        int btnH = reloadBtn.getHeight() > 0 ? reloadBtn.getHeight() : dp(reloadBtn.getContext(), 36);
        if (overlayW <= 0 || overlayH <= 0) return;

        Context ctx = reloadBtn.getContext();
        int marginRight = dp(ctx, 12);
        int marginBottom = dp(ctx, 12);
        int gap = dp(ctx, 8);

        // Place neatly above the bottom-right control row (e.g. fullscreen/rotate button)
        // so it never overlaps existing bottom-right icons and stays clearly at bottom-right.
        Rect bottomRightControl = findBottomRightControlRect(overlay, reloadBtn, overlayW, overlayH);
        float targetX;
        float targetY;
        if (bottomRightControl != null) {
            targetX = overlayW - btnW - marginRight;
            targetY = bottomRightControl.top - btnH - gap;
            if (targetY < dp(ctx, 48)) {
                // In very short portrait overlays, place immediately to the left of the bottom-right button.
                targetX = Math.max(marginRight, bottomRightControl.left - btnW - gap);
                targetY = bottomRightControl.top + (bottomRightControl.height() - btnH) / 2f;
            }
        } else {
            targetX = overlayW - btnW - marginRight;
            targetY = overlayH - btnH - marginBottom;
        }

        reloadBtn.setX(targetX);
        reloadBtn.setY(targetY);
    }

    private static Rect findBottomRightControlRect(ViewGroup overlay, View ignore, int overlayW, int overlayH) {
        int[] overlayLoc = new int[2];
        overlay.getLocationInWindow(overlayLoc);
        Rect best = null;
        return scanBottomRight(overlay, overlayLoc, ignore, overlayW, overlayH, best);
    }

    private static Rect scanBottomRight(ViewGroup group, int[] overlayLoc, View ignore, int overlayW, int overlayH, Rect best) {
        for (int i = 0; i < group.getChildCount(); i++) {
            View child = group.getChildAt(i);
            if (child == ignore || !child.isShown() || child.getWidth() <= 0 || child.getHeight() <= 0) continue;
            if (child instanceof ImageView && child.isClickable()) {
                int[] loc = new int[2];
                child.getLocationInWindow(loc);
                int left = loc[0] - overlayLoc[0];
                int top = loc[1] - overlayLoc[1];
                int right = left + child.getWidth();
                int bottom = top + child.getHeight();
                if (left >= overlayW * 0.65f && top >= overlayH * 0.55f) {
                    Rect r = new Rect(left, top, right, bottom);
                    if (best == null || r.right > best.right || (r.right == best.right && r.bottom > best.bottom)) {
                        best = r;
                    }
                }
            } else if (child instanceof ViewGroup) {
                best = scanBottomRight((ViewGroup) child, overlayLoc, ignore, overlayW, overlayH, best);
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

    /** Crisp white circular-arrow reload icon drawn programmatically (no extra resources required). */
    private static final class ReloadIconDrawable extends Drawable {
        private final Paint arcPaint;
        private final Paint arrowPaint;
        private final float density;

        ReloadIconDrawable(Context ctx) {
            this.density = ctx.getResources().getDisplayMetrics().density;
            this.arcPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
            this.arcPaint.setColor(Color.WHITE);
            this.arcPaint.setStyle(Paint.Style.STROKE);
            this.arcPaint.setStrokeCap(Paint.Cap.ROUND);

            this.arrowPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
            this.arrowPaint.setColor(Color.WHITE);
            this.arrowPaint.setStyle(Paint.Style.FILL);
        }

        @Override
        public void draw(Canvas canvas) {
            Rect b = getBounds();
            float size = Math.min(b.width(), b.height());
            if (size <= 0f) return;

            float cx = b.exactCenterX();
            float cy = b.exactCenterY();
            float radius = size * 0.34f;
            float stroke = Math.max(1.8f * density, size * 0.085f);
            arcPaint.setStrokeWidth(stroke);

            RectF oval = new RectF(cx - radius, cy - radius, cx + radius, cy + radius);
            canvas.drawArc(oval, 20f, 285f, false, arcPaint);

            double rad = Math.toRadians(305.0);
            float tipX = cx + (float) (radius * Math.cos(rad));
            float tipY = cy + (float) (radius * Math.sin(rad));
            float arrowSize = stroke * 2.15f;

            Path arrow = new Path();
            arrow.moveTo(tipX + arrowSize * 0.35f, tipY + arrowSize * 0.35f);
            arrow.lineTo(tipX + arrowSize * 0.55f, tipY - arrowSize * 0.75f);
            arrow.lineTo(tipX - arrowSize * 0.65f, tipY + arrowSize * 0.10f);
            arrow.close();
            canvas.drawPath(arrow, arrowPaint);
        }

        @Override
        public void setAlpha(int alpha) {
            arcPaint.setAlpha(alpha);
            arrowPaint.setAlpha(alpha);
        }

        @Override
        public void setColorFilter(ColorFilter colorFilter) {
            arcPaint.setColorFilter(colorFilter);
            arrowPaint.setColorFilter(colorFilter);
        }

        @Override
        public int getOpacity() {
            return PixelFormat.TRANSLUCENT;
        }
    }
}
