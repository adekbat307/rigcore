package com.mtkai.nativeui.ui;

import android.app.Activity;
import android.graphics.Typeface;
import android.os.Bundle;
import android.view.Gravity;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.mtkai.nativeui.R;
import com.mtkai.nativeui.core.AppPrefs;
import com.mtkai.nativeui.core.ThemeTokens;

public final class MainActivity extends Activity {

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        AppPrefs prefs = new AppPrefs(this);
        ThemeTokens.Palette p = ThemeTokens.Palette.forPrefs(prefs);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setGravity(Gravity.CENTER);
        root.setBackgroundColor(p.bg);
        int pad = ThemeTokens.dp(this, 24);
        root.setPadding(pad, pad, pad, pad);

        TextView title = new TextView(this);
        title.setText(R.string.app_name);
        title.setTextColor(p.textPrimary);
        title.setTextSize(22f);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        title.setGravity(Gravity.CENTER);

        TextView subtitle = new TextView(this);
        subtitle.setText(R.string.stub_subtitle);
        subtitle.setTextColor(p.textSecondary);
        subtitle.setTextSize(14f);
        subtitle.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams subLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
        );
        subLp.topMargin = ThemeTokens.dp(this, 8);
        subtitle.setLayoutParams(subLp);

        root.addView(title);
        root.addView(subtitle);

        setContentView(root);
        ThemeTokens.applyEdgeToEdge(this, root);
    }
}
