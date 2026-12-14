package org.kinolite.probe;

import android.app.Activity;
import android.content.Intent;
import android.content.pm.ApplicationInfo;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.StateListDrawable;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;

/** Two sections only. All displayed provider states are real local states, not mock data. */
public final class HomeActivity extends Activity {
    private static final int BG = Color.rgb(17, 23, 29);
    private static final int PANEL = Color.rgb(35, 44, 53);
    private static final int ACCENT = Color.rgb(66, 211, 160);
    private static final String STATE_SECTION = "section";
    private int section = NativeCore.CHANNELS;
    private Button channels;
    private Button series;
    private TextView heading;
    private TextView status;

    @Override public void onCreate(Bundle saved) {
        super.onCreate(saved);
        if (saved != null && saved.getInt(STATE_SECTION) == NativeCore.SERIES) {
            section = NativeCore.SERIES;
        }
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(24), dp(16), dp(24), dp(16));
        root.setBackgroundColor(BG);

        TextView title = label("KinoLite RS", 24, ACCENT);
        title.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        root.addView(title);
        // Diagnostics stays outside product navigation, available only in debug builds.
        if ((getApplicationInfo().flags & ApplicationInfo.FLAG_DEBUGGABLE) != 0) {
            title.setFocusable(true);
            title.setOnLongClickListener(v -> {
                startActivity(new Intent(this, MainActivity.class)); return true;
            });
        }

        LinearLayout tabs = new LinearLayout(this);
        tabs.setOrientation(LinearLayout.HORIZONTAL);
        channels = tab("Телеканалы", NativeCore.CHANNELS);
        series = tab("Сериалы", NativeCore.SERIES);
        channels.setId(View.generateViewId());
        series.setId(View.generateViewId());
        channels.setNextFocusRightId(series.getId());
        series.setNextFocusLeftId(channels.getId());
        LinearLayout.LayoutParams left = new LinearLayout.LayoutParams(0, dp(58), 1);
        left.setMargins(0, dp(16), dp(8), dp(12));
        LinearLayout.LayoutParams right = new LinearLayout.LayoutParams(0, dp(58), 1);
        right.setMargins(dp(8), dp(16), 0, dp(12));
        tabs.addView(channels, left);
        tabs.addView(series, right);
        root.addView(tabs);

        LinearLayout panel = new LinearLayout(this);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setGravity(Gravity.CENTER);
        panel.setPadding(dp(16), dp(12), dp(16), dp(12));
        panel.setBackground(shape(PANEL, Color.TRANSPARENT));
        heading = label("", 23, Color.WHITE);
        heading.setGravity(Gravity.CENTER);
        status = label("", 16, Color.rgb(194, 205, 215));
        status.setGravity(Gravity.CENTER);
        panel.addView(heading);
        panel.addView(status);
        root.addView(panel, new LinearLayout.LayoutParams(-1, 0, 1));
        setContentView(root);
        showSection(section);
        (section == NativeCore.SERIES ? series : channels).requestFocus();
    }

    private Button tab(String text, int target) {
        Button b = new Button(this);
        b.setText(text); b.setTextSize(20); b.setAllCaps(false);
        b.setTextColor(Color.WHITE); b.setFocusable(true);
        b.setBackground(focusBackground());
        b.setOnClickListener(v -> showSection(target));
        return b;
    }

    private void showSection(int value) {
        section = value;
        channels.setSelected(value == NativeCore.CHANNELS);
        series.setSelected(value == NativeCore.SERIES);
        heading.setText(value == NativeCore.CHANNELS ? "Телеканалы" : "Сериалы");
        int result = NativeCore.status(value);
        if (result == NativeCore.NATIVE_ERROR) {
            status.setText("Ядро Rust недоступно.\nТребуется проверка сборки.");
        } else if (result == NativeCore.NOT_CONFIGURED) {
            status.setText("Источник Кинопоиска не подключён.\nКаталог пока недоступен.");
        } else {
            status.setText("Каталог недоступен.\nВоспроизведение не запущено.");
        }
    }

    private TextView label(String value, int sp, int color) {
        TextView t = new TextView(this);
        t.setText(value); t.setTextSize(sp); t.setTextColor(color);
        return t;
    }

    private GradientDrawable shape(int color, int stroke) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(color); d.setCornerRadius(dp(10)); d.setStroke(dp(2), stroke);
        return d;
    }

    private StateListDrawable focusBackground() {
        StateListDrawable d = new StateListDrawable();
        d.addState(new int[]{android.R.attr.state_focused}, shape(Color.rgb(38, 72, 66), ACCENT));
        d.addState(new int[]{android.R.attr.state_selected}, shape(PANEL, ACCENT));
        d.addState(new int[]{}, shape(PANEL, Color.TRANSPARENT));
        return d;
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    @Override protected void onSaveInstanceState(Bundle out) {
        out.putInt(STATE_SECTION, section);
        super.onSaveInstanceState(out);
    }
}
