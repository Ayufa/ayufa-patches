package app.ayufa.extension.twitch;

import android.app.Activity;
import android.content.Context;
import android.content.ContextWrapper;
import android.content.res.Configuration;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.lang.ref.WeakReference;
import java.lang.reflect.Constructor;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;

/**
 * Integrates the "Ayufaパッチ設定" row directly into Twitch's main settings
 * list ({@code MainSettingsFragmentV2} / {@code MainSettingsFragment}) so its
 * look, typography, divider, and touch ripple match stock Twitch rows.
 */
public final class TwitchSettingsEntry {

    private static final String WRAPPER_TAG = "ayufa_twitch_settings_wrapper";
    private static final ThreadLocal<Boolean> PENDING_MAIN_FRAGMENT = new ThreadLocal<>();
    private static volatile WeakReference<Activity> currentSettingsActivity = new WeakReference<>(null);
    private static volatile Object cachedOpenAction;

    private TwitchSettingsEntry() {
    }

    /** Records the active {@code SettingsActivity} so the native Compose row can open our settings UI. */
    public static void registerSettingsActivity(Activity activity) {
        if (activity != null) {
            TwitchSettings.init(activity);
            currentSettingsActivity = new WeakReference<>(activity);
        }
    }

    /** Returns a cached {@code Lvji;} ({@code Function0<Unit>}) proxy that opens {@link TwitchSettingsUi}. */
    public static Object createOpenSettingsAction() {
        Object cached = cachedOpenAction;
        if (cached != null) {
            return cached;
        }
        try {
            Activity act = currentSettingsActivity.get();
            ClassLoader cl = act != null
                    ? act.getClass().getClassLoader()
                    : TwitchSettingsEntry.class.getClassLoader();
            Class<?> fn0Iface = Class.forName("vji", false, cl);
            final Object unitInstance = Class.forName("kotlin.Unit", false, cl)
                    .getField("INSTANCE")
                    .get(null);
            Object proxy = Proxy.newProxyInstance(
                    cl,
                    new Class<?>[]{fn0Iface},
                    new InvocationHandler() {
                        @Override
                        public Object invoke(Object p, Method method, Object[] args) {
                            Activity a = currentSettingsActivity.get();
                            if (a != null && !a.isFinishing()) {
                                TwitchSettingsUi.show(a);
                            }
                            return unitInstance;
                        }
                    });
            cachedOpenAction = proxy;
            return proxy;
        } catch (Throwable ignored) {
            return null;
        }
    }

    /** Records whether the current {@code BaseSettingsFragment} inflation belongs to {@code MainSettingsFragment}. */
    public static void recordSettingsFragment(Object fragment) {
        PENDING_MAIN_FRAGMENT.set(
                fragment != null && fragment.getClass().getName().endsWith("MainSettingsFragment"));
    }

    /** Wraps the returned fragment view only if {@link #recordSettingsFragment(Object)} marked it as main settings. */
    public static View wrapRecordedSettingsView(View originalView) {
        Boolean isMain = PENDING_MAIN_FRAGMENT.get();
        PENDING_MAIN_FRAGMENT.remove();
        if (Boolean.TRUE.equals(isMain)) {
            return wrapMainSettingsView(originalView);
        }
        return originalView;
    }

    /** Backwards-compatible wrapper that checks fragment class name before wrapping. */
    public static View wrapSettingsView(Object fragment, View originalView) {
        if (originalView == null || fragment == null) {
            return originalView;
        }
        String cls = fragment.getClass().getName();
        if (!cls.endsWith("MainSettingsFragmentV2") && !cls.endsWith("MainSettingsFragment")) {
            return originalView;
        }
        return wrapMainSettingsView(originalView);
    }

    /** Wraps the main settings view with a stock-styled "Ayufaパッチ設定" row at the top. */
    public static View wrapMainSettingsView(View originalView) {
        if (originalView == null) {
            return null;
        }
        try {
            if (WRAPPER_TAG.equals(originalView.getTag())) {
                return originalView;
            }

            final Context ctx = originalView.getContext();
            TwitchSettings.init(ctx);

            boolean isDark = (ctx.getResources().getConfiguration().uiMode
                    & Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES;
            int bgColor = isDark ? 0xFF0E0E10 : 0xFFFFFFFF;
            int textPrimary = isDark ? 0xFFEFEFF1 : 0xFF0E0E10;
            int textSecondary = isDark ? 0xFFADADB8 : 0xFF53535F;
            int dividerColor = isDark ? 0xFF1F1F23 : 0xFFE5E5E8;

            float density = ctx.getResources().getDisplayMetrics().density;
            int padH = (int) (16 * density);
            int padV = (int) (14 * density);
            int minHeight = (int) (52 * density);

            LinearLayout headerContainer = new LinearLayout(ctx);
            headerContainer.setOrientation(LinearLayout.VERTICAL);
            headerContainer.setBackgroundColor(bgColor);

            LinearLayout row = new LinearLayout(ctx);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setMinimumHeight(minHeight);
            row.setPadding(padH, padV, padH, padV);
            row.setClickable(true);
            row.setFocusable(true);

            TypedValue outValue = new TypedValue();
            if (ctx.getTheme().resolveAttribute(android.R.attr.selectableItemBackground, outValue, true)) {
                row.setBackgroundResource(outValue.resourceId);
            }

            TextView title = new TextView(ctx);
            title.setText("Ayufaパッチ設定");
            title.setTextColor(textPrimary);
            title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16);
            LinearLayout.LayoutParams titleLp = new LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            row.addView(title, titleLp);

            TextView chevron = new TextView(ctx);
            chevron.setText("›");
            chevron.setTextColor(textSecondary);
            chevron.setTextSize(TypedValue.COMPLEX_UNIT_SP, 20);
            chevron.setPadding((int) (8 * density), 0, 0, 0);
            row.addView(chevron);

            row.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    Activity activity = resolveActivity(v.getContext());
                    if (activity != null) {
                        TwitchSettingsUi.show(activity);
                    }
                }
            });

            View divider = new View(ctx);
            divider.setBackgroundColor(dividerColor);

            headerContainer.addView(row, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT));
            headerContainer.addView(divider, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    Math.max(1, (int) density)));

            ViewGroup existingParent = originalView.getParent() instanceof ViewGroup
                    ? (ViewGroup) originalView.getParent()
                    : null;
            if (existingParent != null) {
                existingParent.removeView(originalView);
            }

            View coordinator = tryWrapScrollableCoordinator(ctx, bgColor, headerContainer, originalView);
            if (coordinator != null) {
                return coordinator;
            }

            LinearLayout wrapper = new LinearLayout(ctx);
            wrapper.setTag(WRAPPER_TAG);
            wrapper.setOrientation(LinearLayout.VERTICAL);
            wrapper.setBackgroundColor(bgColor);
            wrapper.setLayoutParams(new ViewGroup.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT));

            wrapper.addView(headerContainer, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT));
            wrapper.addView(originalView, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    0,
                    1f));
            return wrapper;
        } catch (Throwable ignored) {
            return originalView;
        }
    }

    private static View tryWrapScrollableCoordinator(
            Context ctx, int bgColor, View headerContainer, View originalView) {
        try {
            ClassLoader cl = ctx.getClassLoader();
            Class<?> coordClass = Class.forName("androidx.coordinatorlayout.widget.CoordinatorLayout", false, cl);
            Class<?> coordLpClass = Class.forName("androidx.coordinatorlayout.widget.CoordinatorLayout$LayoutParams", false, cl);
            Class<?> behaviorClass = Class.forName("androidx.coordinatorlayout.widget.CoordinatorLayout$Behavior", false, cl);
            Class<?> appBarClass = Class.forName("com.google.android.material.appbar.AppBarLayout", false, cl);
            Class<?> appBarLpClass = Class.forName("com.google.android.material.appbar.AppBarLayout$LayoutParams", false, cl);
            Class<?> scrollBehaviorClass = Class.forName("com.google.android.material.appbar.AppBarLayout$ScrollingViewBehavior", false, cl);

            ViewGroup coordinator = (ViewGroup) coordClass.getConstructor(Context.class).newInstance(ctx);
            coordinator.setTag(WRAPPER_TAG);
            coordinator.setBackgroundColor(bgColor);
            coordinator.setLayoutParams(new ViewGroup.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT));

            ViewGroup appBar = (ViewGroup) appBarClass.getConstructor(Context.class).newInstance(ctx);
            appBar.setBackgroundColor(bgColor);
            appBar.setElevation(0f);
            try {
                appBar.setStateListAnimator(null);
            } catch (Throwable ignored) {
            }
            try {
                Method setTargetElev = appBarClass.getMethod("setTargetElevation", float.class);
                setTargetElev.invoke(appBar, 0f);
            } catch (Throwable ignored) {
            }

            ViewGroup.LayoutParams appBarChildLp = (ViewGroup.LayoutParams)
                    appBarLpClass.getConstructor(int.class, int.class).newInstance(
                            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            // AppBarLayout.LayoutParams.SCROLL_FLAG_SCROLL = 1
            appBarLpClass.getMethod("setScrollFlags", int.class).invoke(appBarChildLp, 1);
            appBar.addView(headerContainer, appBarChildLp);

            Constructor<?> coordLpCtor = coordLpClass.getConstructor(int.class, int.class);
            ViewGroup.LayoutParams appBarCoordLp = (ViewGroup.LayoutParams) coordLpCtor.newInstance(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            coordinator.addView(appBar, appBarCoordLp);

            Object contentCoordLp = coordLpCtor.newInstance(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT);
            Object scrollBehavior = scrollBehaviorClass.getConstructor().newInstance();
            coordLpClass.getMethod("setBehavior", behaviorClass).invoke(contentCoordLp, scrollBehavior);
            coordinator.addView(originalView, (ViewGroup.LayoutParams) contentCoordLp);

            return coordinator;
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static Activity resolveActivity(Context context) {
        Context cur = context;
        while (cur instanceof ContextWrapper) {
            if (cur instanceof Activity) {
                return (Activity) cur;
            }
            cur = ((ContextWrapper) cur).getBaseContext();
        }
        return null;
    }
}
