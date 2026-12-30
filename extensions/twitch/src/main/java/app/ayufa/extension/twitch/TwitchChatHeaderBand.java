package app.ayufa.extension.twitch;

import android.view.View;
import android.view.ViewGroup;
import android.view.ViewTreeObserver;
import android.widget.ImageView;
import android.widget.TextView;

import java.lang.ref.WeakReference;
import java.util.Map;
import java.util.WeakHashMap;

/**
 * Runtime hook for hiding the empty gray band that appears above chat when the leaderboards
 * header has no visible content (for example while pinned/paid comments or Drops are shown and
 * leaderboards/Bits buttons are hidden).
 *
 * The band is the "leaderboards_with_extension_header" container. It is collapsed by setting its
 * layout height to 0 while neither the leaderboards row nor the extension icons row has visible
 * content. Twitch's header pager view may call setVisibility(VISIBLE) on this container again, so
 * height collapsing (rather than changing visibility) keeps the band gone without fighting it.
 */
@SuppressWarnings("unused")
public final class TwitchChatHeaderBand {
    private static final Map<View, BandWatcher> WATCHERS = new WeakHashMap<View, BandWatcher>();

    private TwitchChatHeaderBand() {
    }

    /** Bytecode hook: called at the start of the chat view delegate constructor with the chat root. */
    public static void attach(View root) {
        if (root == null) return;
        synchronized (WATCHERS) {
            if (WATCHERS.containsKey(root)) return;
            BandWatcher watcher = new BandWatcher(root);
            WATCHERS.put(root, watcher);
            root.addOnAttachStateChangeListener(watcher);
            if (root.isAttachedToWindow()) {
                watcher.onViewAttachedToWindow(root);
            }
        }
    }

    private static final class BandWatcher implements View.OnAttachStateChangeListener, ViewTreeObserver.OnGlobalLayoutListener {
        private final WeakReference<View> rootRef;
        private ViewTreeObserver observed;
        private boolean collapsed = false;
        private int savedHeight = ViewGroup.LayoutParams.WRAP_CONTENT;
        private int bandId;
        private int leaderboardsId;
        private int extensionsId;

        BandWatcher(View root) {
            this.rootRef = new WeakReference<View>(root);
        }

        @Override
        public void onViewAttachedToWindow(View v) {
            View root = rootRef.get();
            if (root == null) return;
            ViewTreeObserver vto = root.getViewTreeObserver();
            if (observed != vto) {
                detachObserver();
                observed = vto;
                if (vto.isAlive()) {
                    vto.addOnGlobalLayoutListener(this);
                }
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
                View root = rootRef.get();
                if (root == null) return;
                View band = findCached(root, bandId, "leaderboards_with_extension_header");
                if (band == null) return;
                bandId = band.getId();
                collapseIfEmpty(root, band);
            } catch (Throwable ignored) {
            }
        }

        private View findCached(View root, int cachedId, String name) {
            try {
                int id = cachedId;
                if (id == 0) {
                    id = root.getResources().getIdentifier(name, "id", root.getContext().getPackageName());
                }
                return id == 0 ? null : root.findViewById(id);
            } catch (Throwable ignored) {
                return null;
            }
        }

        private void collapseIfEmpty(View root, View band) {
            ViewGroup.LayoutParams lp = band.getLayoutParams();
            if (lp == null) return;

            if (!TwitchSettings.isHideEmptyChatHeaderBandEnabled()) {
                if (collapsed) {
                    collapsed = false;
                    if (lp.height == 0) {
                        lp.height = savedHeight;
                        band.setLayoutParams(lp);
                    }
                }
                return;
            }

            View leaderboards = findCached(root, leaderboardsId, "leaderboards_container");
            if (leaderboards != null) leaderboardsId = leaderboards.getId();
            View extensions = findCached(root, extensionsId, "leaderboards_extensions_container");
            if (extensions != null) extensionsId = extensions.getId();

            boolean hasContent = hasMeaningfulContent(leaderboards) || hasMeaningfulContent(extensions);
            if (!hasContent) {
                if (lp.height != 0) {
                    savedHeight = lp.height;
                    collapsed = true;
                    lp.height = 0;
                    band.setLayoutParams(lp);
                }
            } else if (collapsed) {
                collapsed = false;
                if (lp.height == 0) {
                    lp.height = savedHeight;
                    band.setLayoutParams(lp);
                }
            }
        }

        private static boolean hasMeaningfulContent(View view) {
            if (view == null || view.getVisibility() != View.VISIBLE) return false;
            if (view instanceof TextView) {
                CharSequence text = ((TextView) view).getText();
                return text != null && text.toString().trim().length() > 0;
            }
            if (view instanceof ImageView) {
                return ((ImageView) view).getDrawable() != null;
            }
            if (view instanceof ViewGroup) {
                ViewGroup group = (ViewGroup) view;
                if (view.getClass().getName().contains("Compose")
                        && view.getWidth() > 0 && view.getHeight() > 0) {
                    return true;
                }
                for (int i = 0; i < group.getChildCount(); i++) {
                    if (hasMeaningfulContent(group.getChildAt(i))) return true;
                }
                return false;
            }
            CharSequence desc = view.getContentDescription();
            return desc != null && desc.toString().trim().length() > 0;
        }
    }
}
