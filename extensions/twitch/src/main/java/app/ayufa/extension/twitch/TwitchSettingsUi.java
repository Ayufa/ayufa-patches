package app.ayufa.extension.twitch;

import android.app.Activity;
import android.app.Dialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.DialogInterface;
import android.content.res.Resources;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.os.Build;
import android.text.InputType;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.widget.CompoundButton;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.RadioButton;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

/**
 * Full-screen native settings sub-page rendered entirely with the host
 * activity's own theme (the stock Twitch settings theme): no hardcoded
 * palette and no manual widget tinting, so switches, radio buttons, text
 * and backgrounds look exactly like the stock settings screens.
 */
public final class TwitchSettingsUi {

    private TwitchSettingsUi() {
    }

    /** Resolves a theme color attribute, falling back when unresolved. */
    private static int themeColor(Context ctx, int attr, int fallback) {
        TypedValue out = new TypedValue();
        if (ctx.getTheme().resolveAttribute(attr, out, true)) {
            if (out.type >= TypedValue.TYPE_FIRST_COLOR_INT
                    && out.type <= TypedValue.TYPE_LAST_COLOR_INT) {
                return out.data;
            }
            if (out.resourceId != 0) {
                try {
                    return ctx.getResources().getColor(out.resourceId, ctx.getTheme());
                } catch (Resources.NotFoundException ignored) {
                }
            }
        }
        return fallback;
    }

    private static boolean isDarkColor(int color) {
        double luminance = (0.299 * Color.red(color) + 0.587 * Color.green(color)
                + 0.114 * Color.blue(color)) / 255.0;
        return luminance < 0.5;
    }

    /** Blends fg over bg with the given alpha (0-255) for fg. */
    private static int blendOver(int fg, int bg, int alpha) {
        float a = alpha / 255f;
        int r = (int) (Color.red(fg) * a + Color.red(bg) * (1 - a));
        int g = (int) (Color.green(fg) * a + Color.green(bg) * (1 - a));
        int b = (int) (Color.blue(fg) * a + Color.blue(bg) * (1 - a));
        return Color.rgb(r, g, b);
    }

    public static void show(final Activity activity) {
        if (activity == null || activity.isFinishing()) {
            return;
        }
        TwitchSettings.init(activity);

        // Every color comes from the host (stock Twitch settings) theme.
        final int bg = themeColor(activity, android.R.attr.colorBackground, 0xFF0E0E10);
        final int textPrimary = themeColor(activity, android.R.attr.textColorPrimary, 0xFFEFEFF1);
        final int textSecondary = themeColor(activity, android.R.attr.textColorSecondary, 0xFFADADB8);
        final int dividerColor = blendOver(textSecondary, bg, 0x40);
        final boolean isDark = isDarkColor(bg);

        final float density = activity.getResources().getDisplayMetrics().density;

        // No explicit theme: the dialog inherits the activity's theme, so all
        // widgets (Switch, RadioButton, EditText) render exactly like stock.
        final Dialog dialog = new Dialog(activity);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);

        LinearLayout root = new LinearLayout(activity);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(bg);
        root.setFitsSystemWindows(true);

        // Top app bar (56dp)
        LinearLayout appBar = new LinearLayout(activity);
        appBar.setOrientation(LinearLayout.HORIZONTAL);
        appBar.setGravity(Gravity.CENTER_VERTICAL);
        appBar.setBackgroundColor(bg);
        int barHeight = (int) (56 * density);
        appBar.setPadding((int) (4 * density), 0, (int) (16 * density), 0);

        TextView backBtn = new TextView(activity);
        backBtn.setText("←");
        backBtn.setTextColor(textPrimary);
        backBtn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 22);
        backBtn.setGravity(Gravity.CENTER);
        backBtn.setClickable(true);
        backBtn.setFocusable(true);
        applyBorderlessRipple(activity, backBtn);
        backBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                dialog.dismiss();
            }
        });
        int backSize = (int) (48 * density);
        appBar.addView(backBtn, new LinearLayout.LayoutParams(backSize, backSize));

        TextView barTitle = new TextView(activity);
        barTitle.setText("Ayufaパッチ設定");
        barTitle.setTextColor(textPrimary);
        barTitle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 20);
        barTitle.setTypeface(Typeface.DEFAULT_BOLD);
        LinearLayout.LayoutParams titleLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        titleLp.leftMargin = (int) (8 * density);
        appBar.addView(barTitle, titleLp);

        root.addView(appBar, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, barHeight));
        addDivider(activity, root, density, dividerColor);

        ScrollView scroll = new ScrollView(activity);
        scroll.setBackgroundColor(bg);

        LinearLayout list = new LinearLayout(activity);
        list.setOrientation(LinearLayout.VERTICAL);
        scroll.addView(list, new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        // Section: 広告ブロック
        addSectionHeader(activity, list, density, textSecondary, "広告ブロック");
        addToggleRow(activity, list, density, textPrimary, textSecondary, dividerColor,
                "ライブ配信の本編広告をブロック",
                "配信の HLS プレイリストを広告回避プロキシ経由にします",
                TwitchSettings.streamAdBlock(),
                new CompoundButton.OnCheckedChangeListener() {
                    @Override
                    public void onCheckedChanged(CompoundButton buttonView, boolean isChecked) {
                        TwitchSettings.setStreamAdBlock(isChecked);
                    }
                });
        addToggleRow(activity, list, density, textPrimary, textSecondary, dividerColor,
                "画面内・フィード広告を非表示",
                "フィード動画広告・ディスプレイ広告・音声広告を非表示にします",
                TwitchSettings.hideAds(),
                new CompoundButton.OnCheckedChangeListener() {
                    @Override
                    public void onCheckedChanged(CompoundButton buttonView, boolean isChecked) {
                        TwitchSettings.setHideAds(isChecked);
                    }
                });

        // Section: チャット・プライバシー
        addSectionHeader(activity, list, density, textSecondary, "チャット・プライバシー");
        addToggleRow(activity, list, density, textPrimary, textSecondary, dividerColor,
                "削除済みチャットメッセージを残す",
                "CLEARMSG / CLEARCHAT によるチャット削除を無視します",
                TwitchSettings.showDeletedMessages(),
                new CompoundButton.OnCheckedChangeListener() {
                    @Override
                    public void onCheckedChanged(CompoundButton buttonView, boolean isChecked) {
                        TwitchSettings.setShowDeletedMessages(isChecked);
                    }
                });
        addToggleRow(activity, list, density, textPrimary, textSecondary, dividerColor,
                "トラッキング・解析を無効化",
                "ComScore / Branch / Spade を停止（minute-watched は維持）",
                TwitchSettings.disableTracking(),
                new CompoundButton.OnCheckedChangeListener() {
                    @Override
                    public void onCheckedChanged(CompoundButton buttonView, boolean isChecked) {
                        TwitchSettings.setDisableTracking(isChecked);
                    }
                });

        // Section: 自動受け取り
        addSectionHeader(activity, list, density, textSecondary, "自動受け取り");
        addToggleRow(activity, list, density, textPrimary, textSecondary, dividerColor,
                "チャンネルポイントを自動取得",
                "配信視聴中のボーナス宝箱を自動で受け取ります",
                TwitchSettings.autoClaimPoints(),
                new CompoundButton.OnCheckedChangeListener() {
                    @Override
                    public void onCheckedChanged(CompoundButton buttonView, boolean isChecked) {
                        TwitchSettings.setAutoClaimPoints(isChecked);
                    }
                });
        addToggleRow(activity, list, density, textPrimary, textSecondary, dividerColor,
                "Drops を自動受け取り",
                "獲得条件を満たした Drops を自動で受け取ります",
                TwitchSettings.autoClaimDrops(),
                new CompoundButton.OnCheckedChangeListener() {
                    @Override
                    public void onCheckedChanged(CompoundButton buttonView, boolean isChecked) {
                        TwitchSettings.setAutoClaimDrops(isChecked);
                    }
                });
        addToggleRow(activity, list, density, textPrimary, textSecondary, dividerColor,
                "連続視聴ボーナスを自動受け取り",
                "連続視聴マイルストーン到達時に自動で共有・受け取りします",
                TwitchSettings.autoClaimWatchStreak(),
                new CompoundButton.OnCheckedChangeListener() {
                    @Override
                    public void onCheckedChanged(CompoundButton buttonView, boolean isChecked) {
                        TwitchSettings.setAutoClaimWatchStreak(isChecked);
                    }
                });

        // Section: 起動時のホームタブ
        addSectionHeader(activity, list, density, textSecondary, "起動時のホームタブ");

        final RadioButton[] tabRadios = new RadioButton[4];
        final String[] tabValues = {
                TwitchSettings.TAB_DEFAULT,
                TwitchSettings.TAB_FOLLOWING,
                TwitchSettings.TAB_LIVE,
                TwitchSettings.TAB_CLIPS
        };
        String currentTab = TwitchSettings.getStartupTab();

        View.OnClickListener tabSelectListener = new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                Object tag = v.getTag();
                if (!(tag instanceof Integer)) {
                    return;
                }
                int idx = (Integer) tag;
                for (int i = 0; i < tabRadios.length; i++) {
                    if (tabRadios[i] != null) {
                        tabRadios[i].setChecked(i == idx);
                    }
                }
                TwitchSettings.setStartupTab(tabValues[idx]);
            }
        };

        tabRadios[0] = addRadioRow(activity, list, density, textPrimary, textSecondary, dividerColor,
                0, "デフォルト（純正のまま）", null,
                TwitchSettings.TAB_DEFAULT.equals(currentTab), tabSelectListener);
        tabRadios[1] = addRadioRow(activity, list, density, textPrimary, textSecondary, dividerColor,
                1, "フォロー中", null,
                TwitchSettings.TAB_FOLLOWING.equals(currentTab), tabSelectListener);
        tabRadios[2] = addRadioRow(activity, list, density, textPrimary, textSecondary, dividerColor,
                2, "ライブ", null,
                TwitchSettings.TAB_LIVE.equals(currentTab), tabSelectListener);
        tabRadios[3] = addRadioRow(activity, list, density, textPrimary, textSecondary, dividerColor,
                3, "クリップ", null,
                TwitchSettings.TAB_CLIPS.equals(currentTab), tabSelectListener);

        // Section: 広告ブロックプロキシ
        addSectionHeader(activity, list, density, textSecondary, "広告ブロックプロキシ");

        final RadioButton[] radioRefs = new RadioButton[4];
        final String[] presets = {
                TwitchSettings.PRESET_EU,
                TwitchSettings.PRESET_AS,
                TwitchSettings.PRESET_EU2,
                TwitchSettings.PRESET_CUSTOM
        };
        String currentPreset = TwitchSettings.getProxyPreset();

        View.OnClickListener radioSelectListener = new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                Object tag = v.getTag();
                if (!(tag instanceof Integer)) {
                    return;
                }
                int idx = (Integer) tag;
                for (int i = 0; i < radioRefs.length; i++) {
                    if (radioRefs[i] != null) {
                        radioRefs[i].setChecked(i == idx);
                    }
                }
                TwitchSettings.setProxyPreset(presets[idx]);
            }
        };

        radioRefs[0] = addRadioRow(activity, list, density, textPrimary, textSecondary, dividerColor,
                0, "EU (eu.luminous.dev)", "推奨・高速",
                TwitchSettings.PRESET_EU.equals(currentPreset), radioSelectListener);
        radioRefs[1] = addRadioRow(activity, list, density, textPrimary, textSecondary, dividerColor,
                1, "Asia (as.luminous.dev)", null,
                TwitchSettings.PRESET_AS.equals(currentPreset), radioSelectListener);
        radioRefs[2] = addRadioRow(activity, list, density, textPrimary, textSecondary, dividerColor,
                2, "EU2 (eu2.luminous.dev)", null,
                TwitchSettings.PRESET_EU2.equals(currentPreset), radioSelectListener);
        radioRefs[3] = addRadioRow(activity, list, density, textPrimary, textSecondary, dividerColor,
                3, "カスタム URL", null,
                TwitchSettings.PRESET_CUSTOM.equals(currentPreset), radioSelectListener);

        LinearLayout inputWrap = new LinearLayout(activity);
        inputWrap.setOrientation(LinearLayout.VERTICAL);
        inputWrap.setPadding((int) (16 * density), (int) (12 * density),
                (int) (16 * density), (int) (12 * density));

        // No custom background/border: the theme styles the EditText like stock.
        final EditText customInput = new EditText(activity);
        customInput.setHint("https://eu.luminous.dev/live/{channel}");
        customInput.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        customInput.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI);
        customInput.setSingleLine(true);
        customInput.setText(TwitchSettings.getCustomProxyUrl());
        inputWrap.addView(customInput, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        list.addView(inputWrap, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        addDivider(activity, list, density, dividerColor);

        // Section: ステータス
        addSectionHeader(activity, list, density, textSecondary, "ステータス");

        final String statusText = TwitchAdProxy.getStatusSummary()
                + "\n" + TwitchAutoClaim.getStatusSummary()
                + "\n" + TwitchStartupTab.getStatusSummary()
                + "\n" + TwitchSettings.getAdBlockStatusSummary();
        LinearLayout statusRow = new LinearLayout(activity);
        statusRow.setOrientation(LinearLayout.VERTICAL);
        statusRow.setPadding((int) (16 * density), (int) (12 * density),
                (int) (16 * density), (int) (12 * density));
        statusRow.setClickable(true);
        statusRow.setFocusable(true);
        applyRipple(activity, statusRow);

        TextView statusView = new TextView(activity);
        statusView.setText(statusText);
        statusView.setTextColor(textSecondary);
        statusView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        statusRow.addView(statusView);

        statusRow.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                try {
                    ClipboardManager cm = (ClipboardManager) activity.getSystemService(Context.CLIPBOARD_SERVICE);
                    if (cm != null) {
                        cm.setPrimaryClip(ClipData.newPlainText("Ayufa Twitch Status", statusText));
                        Toast.makeText(activity, "ステータスをコピーしました", Toast.LENGTH_SHORT).show();
                    }
                } catch (Throwable ignored) {
                }
            }
        });
        list.addView(statusRow, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        addDivider(activity, list, density, dividerColor);

        TextView note = new TextView(activity);
        note.setText("変更は即時保存されます。配信広告プロキシの変更は配信を開き直すと、起動時のホームタブ変更はアプリ再起動後に反映されます。");
        note.setTextColor(textSecondary);
        note.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
        note.setPadding((int) (16 * density), (int) (12 * density),
                (int) (16 * density), (int) (24 * density));
        list.addView(note, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        root.addView(scroll, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        dialog.setContentView(root);
        dialog.setOnDismissListener(new DialogInterface.OnDismissListener() {
            @Override
            public void onDismiss(DialogInterface d) {
                TwitchSettings.setCustomProxyUrl(customInput.getText().toString());
            }
        });
        dialog.setOnCancelListener(new DialogInterface.OnCancelListener() {
            @Override
            public void onCancel(DialogInterface d) {
                TwitchSettings.setCustomProxyUrl(customInput.getText().toString());
            }
        });

        try {
            Window window = dialog.getWindow();
            if (window != null) {
                window.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT);
                window.setBackgroundDrawable(new ColorDrawable(bg));
                window.setStatusBarColor(bg);
                window.setNavigationBarColor(bg);
                if (!isDark && Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                    View decor = window.getDecorView();
                    decor.setSystemUiVisibility(decor.getSystemUiVisibility() | View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR);
                }
            }
        } catch (Throwable ignored) {
        }

        dialog.show();
    }

    private static void addSectionHeader(
            Context ctx, LinearLayout parent, float density, int textSecondary, String title) {
        TextView tv = new TextView(ctx);
        tv.setText(title);
        tv.setTextColor(textSecondary);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
        tv.setTypeface(Typeface.DEFAULT_BOLD);
        tv.setPadding((int) (16 * density), (int) (20 * density),
                (int) (16 * density), (int) (8 * density));
        parent.addView(tv, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
    }

    private static void addToggleRow(
            Context ctx,
            LinearLayout parent,
            float density,
            int textPrimary,
            int textSecondary,
            int dividerColor,
            String title,
            String subtitle,
            boolean initialValue,
            CompoundButton.OnCheckedChangeListener listener) {

        LinearLayout row = new LinearLayout(ctx);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setMinimumHeight((int) (52 * density));
        row.setPadding((int) (16 * density), (int) (12 * density),
                (int) (16 * density), (int) (12 * density));
        row.setClickable(true);
        row.setFocusable(true);
        applyRipple(ctx, row);

        LinearLayout textCol = new LinearLayout(ctx);
        textCol.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams textLp = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        textLp.rightMargin = (int) (16 * density);

        TextView titleView = new TextView(ctx);
        titleView.setText(title);
        titleView.setTextColor(textPrimary);
        titleView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16);
        textCol.addView(titleView);

        if (subtitle != null && !subtitle.isEmpty()) {
            TextView subView = new TextView(ctx);
            subView.setText(subtitle);
            subView.setTextColor(textSecondary);
            subView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
            LinearLayout.LayoutParams subLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            subLp.topMargin = (int) (2 * density);
            textCol.addView(subView, subLp);
        }

        // No manual tinting: the host theme styles the switch like stock.
        final Switch sw = new Switch(ctx);
        sw.setChecked(initialValue);
        sw.setOnCheckedChangeListener(listener);

        row.addView(textCol, textLp);
        row.addView(sw);

        row.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                sw.toggle();
            }
        });

        parent.addView(row, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        addDivider(ctx, parent, density, dividerColor);
    }

    private static RadioButton addRadioRow(
            Context ctx,
            LinearLayout parent,
            float density,
            int textPrimary,
            int textSecondary,
            int dividerColor,
            int index,
            String title,
            String subtitle,
            boolean checked,
            View.OnClickListener rowClickListener) {

        LinearLayout row = new LinearLayout(ctx);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setMinimumHeight((int) (52 * density));
        row.setPadding((int) (16 * density), (int) (12 * density),
                (int) (16 * density), (int) (12 * density));
        row.setClickable(true);
        row.setFocusable(true);
        row.setTag(index);
        applyRipple(ctx, row);

        LinearLayout textCol = new LinearLayout(ctx);
        textCol.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams textLp = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        textLp.rightMargin = (int) (16 * density);

        TextView titleView = new TextView(ctx);
        titleView.setText(title);
        titleView.setTextColor(textPrimary);
        titleView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16);
        textCol.addView(titleView);

        if (subtitle != null && !subtitle.isEmpty()) {
            TextView subView = new TextView(ctx);
            subView.setText(subtitle);
            subView.setTextColor(textSecondary);
            subView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
            LinearLayout.LayoutParams subLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            subLp.topMargin = (int) (2 * density);
            textCol.addView(subView, subLp);
        }

        // No manual tinting: the host theme styles the radio button like stock.
        RadioButton rb = new RadioButton(ctx);
        rb.setChecked(checked);
        rb.setClickable(false);
        rb.setFocusable(false);

        row.addView(textCol, textLp);
        row.addView(rb);
        row.setOnClickListener(rowClickListener);

        parent.addView(row, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        addDivider(ctx, parent, density, dividerColor);
        return rb;
    }

    private static void addDivider(Context ctx, LinearLayout parent, float density, int dividerColor) {
        View divider = new View(ctx);
        divider.setBackgroundColor(dividerColor);
        parent.addView(divider, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, Math.max(1, (int) density)));
    }

    private static void applyRipple(Context ctx, View view) {
        try {
            TypedValue out = new TypedValue();
            if (ctx.getTheme().resolveAttribute(android.R.attr.selectableItemBackground, out, true)) {
                view.setBackgroundResource(out.resourceId);
            }
        } catch (Throwable ignored) {
        }
    }

    private static void applyBorderlessRipple(Context ctx, View view) {
        try {
            TypedValue out = new TypedValue();
            if (ctx.getTheme().resolveAttribute(android.R.attr.selectableItemBackgroundBorderless, out, true)) {
                view.setBackgroundResource(out.resourceId);
            } else {
                applyRipple(ctx, view);
            }
        } catch (Throwable ignored) {
        }
    }
}
