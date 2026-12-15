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
import android.view.HapticFeedbackConstants;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewParent;
import android.view.ViewTreeObserver;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.Toast;

import java.lang.ref.WeakReference;
import java.util.Map;
import java.util.WeakHashMap;

/**
 * Adds a visible reload button beside the player's settings gear in live and VOD overlays.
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
     * Inserts a matching reload button next to the settings gear.
     */
    public static void attach(final View settingsButton) {
        if (settingsButton == null) return;
        try {
            settingsButton.post(new Runnable() {
                @Override
                public void run() {
                    installBeside(settingsButton);
                }
            });
        } catch (Throwable ignored) {
        }
    }

    private static void installBeside(final View settingsButton) {
        try {
            ViewParent parentObj = settingsButton.getParent();
            if (!(parentObj instanceof ViewGroup)) return;
            final ViewGroup parent = (ViewGroup) parentObj;
            if (parent.findViewWithTag(RELOAD_TAG) != null) return;

            final Context ctx = settingsButton.getContext();
            final ImageView reloadBtn = new ImageView(ctx);
            reloadBtn.setTag(RELOAD_TAG);
            reloadBtn.setImageDrawable(new ReloadIconDrawable(ctx));
            reloadBtn.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
            reloadBtn.setContentDescription(TwitchI18n.t(TwitchI18n.ACTION_RELOAD_STREAM));
            reloadBtn.setClickable(true);
            reloadBtn.setFocusable(true);

            int padL = settingsButton.getPaddingLeft();
            int padT = settingsButton.getPaddingTop();
            int padR = settingsButton.getPaddingRight();
            int padB = settingsButton.getPaddingBottom();
            reloadBtn.setPadding(padL, padT, padR, padB);
            if (settingsButton.getBackground() != null && settingsButton.getBackground().getConstantState() != null) {
                reloadBtn.setBackground(settingsButton.getBackground().getConstantState().newDrawable(ctx.getResources()));
            }

            reloadBtn.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    if (!TwitchSettings.isReloadButtonEnabled()) return;
                    triggerReload(v);
                }
            });

            if (parent instanceof LinearLayout) {
                int index = parent.indexOfChild(settingsButton);
                LinearLayout.LayoutParams srcLp = (LinearLayout.LayoutParams) settingsButton.getLayoutParams();
                LinearLayout.LayoutParams lp = srcLp != null
                        ? new LinearLayout.LayoutParams(srcLp)
                        : new LinearLayout.LayoutParams(dp(ctx, 40), dp(ctx, 40));
                parent.addView(reloadBtn, Math.max(0, index), lp);
            } else {
                int w = settingsButton.getWidth() > 0 ? settingsButton.getWidth() : dp(ctx, 40);
                int h = settingsButton.getHeight() > 0 ? settingsButton.getHeight() : dp(ctx, 40);
                ViewGroup.LayoutParams lp = new ViewGroup.LayoutParams(w, h);
                parent.addView(reloadBtn, lp);
            }

            syncState(settingsButton, reloadBtn, parent instanceof LinearLayout);

            final ViewTreeObserver.OnPreDrawListener syncListener = new ViewTreeObserver.OnPreDrawListener() {
                @Override
                public boolean onPreDraw() {
                    syncState(settingsButton, reloadBtn, parent instanceof LinearLayout);
                    return true;
                }
            };
            settingsButton.getViewTreeObserver().addOnPreDrawListener(syncListener);
            settingsButton.addOnAttachStateChangeListener(new View.OnAttachStateChangeListener() {
                @Override
                public void onViewAttachedToWindow(View v) {
                    syncState(settingsButton, reloadBtn, parent instanceof LinearLayout);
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

    private static void syncState(View settingsButton, ImageView reloadBtn, boolean inLinearLayout) {
        boolean enabled = TwitchSettings.isReloadButtonEnabled();
        int desiredVis = enabled ? settingsButton.getVisibility() : View.GONE;
        if (reloadBtn.getVisibility() != desiredVis) {
            reloadBtn.setVisibility(desiredVis);
        }
        reloadBtn.setAlpha(settingsButton.getAlpha());

        if (!inLinearLayout && desiredVis == View.VISIBLE) {
            int w = settingsButton.getWidth();
            int h = settingsButton.getHeight();
            if (w > 0 && h > 0) {
                ViewGroup.LayoutParams lp = reloadBtn.getLayoutParams();
                if (lp != null && (lp.width != w || lp.height != h)) {
                    lp.width = w;
                    lp.height = h;
                    reloadBtn.setLayoutParams(lp);
                }
                int gap = dp(reloadBtn.getContext(), 4);
                reloadBtn.setX(settingsButton.getX() - w - gap);
                reloadBtn.setY(settingsButton.getY());
            }
        }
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
            // Draw a 285-degree clockwise arc ending near top-right (-55 deg).
            canvas.drawArc(oval, 20f, 285f, false, arcPaint);

            // Arrowhead at the end of the arc (angle = 305 deg = -55 deg).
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
