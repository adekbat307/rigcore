package io.github.adekbat307.rigcore.ui;

import android.app.AlertDialog;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import io.github.adekbat307.rigcore.core.AppPrefs;
import io.github.adekbat307.rigcore.core.CoreForegroundService;
import io.github.adekbat307.rigcore.core.ThemeTokens;
import io.github.adekbat307.rigcore.gamespace.GameModels;
import io.github.adekbat307.rigcore.gamespace.GameProfileStore;
import io.github.adekbat307.rigcore.launcher.LauncherFilter;

import java.io.File;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ExecutorService;

public final class GameSpaceTabView {

    private final Context ctx;
    private final AppPrefs prefs;
    private final ThemeTokens.Palette p;
    private final ExecutorService executor;
    private final GameProfileStore store;

    private final ScrollView rootScroll;
    private LinearLayout gamesListContainer;

    public GameSpaceTabView(Context ctx, AppPrefs prefs, ThemeTokens.Palette palette, ExecutorService executor) {
        this.ctx = ctx;
        this.prefs = prefs;
        this.p = palette;
        this.executor = executor;
        this.store = new GameProfileStore(new File(ctx.getFilesDir(), "gamespace_profiles.json"));

        this.rootScroll = new ScrollView(ctx);
        this.rootScroll.setFillViewport(true);
        buildContent();
    }

    public View getView() {
        return rootScroll;
    }

    public void reloadGames() {
        gamesListContainer.removeAllViews();
        List<GameModels.GameProfile> profiles = store.loadAll();
        if (profiles.isEmpty()) {
            gamesListContainer.addView(UiComponents.makeNoticeBanner(
                    ctx, p,
                    "Список игр пуст. Нажмите «Добавить игру», чтобы настроить профили CPU, частоту экрана, авто-HUD и паузу HyperCool.",
                    false
            ));
            return;
        }
        PackageManager pm = ctx.getPackageManager();
        for (GameModels.GameProfile gp : profiles) {
            LinearLayout card = UiComponents.makeSurfaceSection(ctx, p);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            lp.bottomMargin = ThemeTokens.dp(ctx, 8);
            card.setLayoutParams(lp);

            LinearLayout topRow = new LinearLayout(ctx);
            topRow.setOrientation(LinearLayout.HORIZONTAL);
            topRow.setGravity(Gravity.CENTER_VERTICAL);

            ImageView iconView = new ImageView(ctx);
            int iconSize = ThemeTokens.dp(ctx, 38);
            LinearLayout.LayoutParams iLp = new LinearLayout.LayoutParams(iconSize, iconSize);
            iLp.rightMargin = ThemeTokens.dp(ctx, 10);
            try {
                Drawable d = pm.getApplicationIcon(gp.packageName);
                iconView.setImageDrawable(d);
            } catch (Exception ignored) {
                iconView.setVisibility(View.GONE);
            }
            topRow.addView(iconView, iLp);

            LinearLayout textCol = new LinearLayout(ctx);
            textCol.setOrientation(LinearLayout.VERTICAL);

            TextView title = new TextView(ctx);
            title.setText(gp.label);
            title.setTextColor(p.textPrimary);
            title.setTextSize(15f);
            title.setTypeface(Typeface.DEFAULT_BOLD);
            textCol.addView(title);

            String hz = gp.refreshRateHz > 0 ? (gp.refreshRateHz + " Гц") : "Авто Гц";
            String subText = gp.perfPreset.name()
                    + " · GPU " + gp.gpuMode.name()
                    + " · " + hz
                    + (gp.pauseHyperCool ? " · Пауза HyperCool" : "")
                    + (gp.autoHud ? " · Авто-HUD" : "")
                    + (gp.bypassCharging ? " · Обход зарядки" : "");
            TextView sub = new TextView(ctx);
            sub.setText(subText);
            sub.setTextColor(p.textSecondary);
            sub.setTextSize(11f);
            sub.setTypeface(Typeface.MONOSPACE);
            sub.setPadding(0, ThemeTokens.dp(ctx, 3), 0, 0);
            textCol.addView(sub);

            topRow.addView(textCol, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
            card.addView(topRow);

            LinearLayout btnRow = new LinearLayout(ctx);
            btnRow.setOrientation(LinearLayout.HORIZONTAL);
            btnRow.setPadding(0, ThemeTokens.dp(ctx, 10), 0, 0);

            TextView launchBtn = UiComponents.makeButton(ctx, p, "Запустить", true, v -> launchGame(gp.packageName));
            TextView editBtn = UiComponents.makeButton(ctx, p, "Настроить", false, v -> showEditProfileDialog(gp, false));

            LinearLayout.LayoutParams b1 = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
            b1.rightMargin = ThemeTokens.dp(ctx, 8);
            btnRow.addView(launchBtn, b1);
            btnRow.addView(editBtn, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
            card.addView(btnRow);

            gamesListContainer.addView(card);
        }
    }

    private void launchGame(String packageName) {
        try {
            Intent launch = ctx.getPackageManager().getLaunchIntentForPackage(packageName);
            if (launch != null) {
                launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                ctx.startActivity(launch);
            } else {
                Toast.makeText(ctx, "Приложение не найдено", Toast.LENGTH_SHORT).show();
            }
        } catch (Exception e) {
            Toast.makeText(ctx, "Не удалось запустить игру", Toast.LENGTH_SHORT).show();
        }
    }

    private void buildContent() {
        LinearLayout content = new LinearLayout(ctx);
        content.setOrientation(LinearLayout.VERTICAL);
        int pad = ThemeTokens.dp(ctx, 16);
        content.setPadding(pad, ThemeTokens.dp(ctx, 8), pad, ThemeTokens.dp(ctx, 24));

        LinearLayout topBox = UiComponents.makeSurfaceSection(ctx, p);
        UiComponents.SwitchRow gsRow = UiComponents.makeSwitchRow(
                ctx, p,
                "Служба Game Space",
                "Событийная детекция без фоновых циклов watchdog",
                prefs.isGameSpaceEnabled()
        );
        gsRow.toggle.setOnCheckedChangeListener((b, checked) -> {
            prefs.setGameSpaceEnabled(checked);
            CoreForegroundService.syncService(ctx);
        });
        topBox.addView(gsRow.root);
        topBox.addView(UiComponents.makeHairlineDivider(ctx, p));

        TextView sideLbl = new TextView(ctx);
        sideLbl.setText("Сторона игровой шторки");
        sideLbl.setTextColor(p.textSecondary);
        sideLbl.setTextSize(12f);
        sideLbl.setPadding(0, 0, 0, ThemeTokens.dp(ctx, 6));
        topBox.addView(sideLbl);

        UiComponents.SegmentedBar sideBar = new UiComponents.SegmentedBar(
                ctx, p, new String[]{"Справа", "Слева"}, prefs.isGameDrawerSideLeft() ? 1 : 0,
                idx -> prefs.setGameDrawerSideLeft(idx == 1)
        );
        topBox.addView(sideBar.root);
        content.addView(topBox);

        LinearLayout headerRow = new LinearLayout(ctx);
        headerRow.setOrientation(LinearLayout.HORIZONTAL);
        headerRow.setGravity(Gravity.CENTER_VERTICAL);
        headerRow.setPadding(0, ThemeTokens.dp(ctx, 14), 0, ThemeTokens.dp(ctx, 8));

        TextView sec = new TextView(ctx);
        sec.setText("ДОБАВЛЕННЫЕ ИГРЫ");
        sec.setTextColor(p.textMuted);
        sec.setTextSize(11f);
        sec.setLetterSpacing(0.08f);
        sec.setTypeface(Typeface.DEFAULT_BOLD);
        headerRow.addView(sec, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

        TextView addBtn = UiComponents.makeButton(ctx, p, "+ Добавить игру", true, v -> openAddGameDialog());
        headerRow.addView(addBtn);
        content.addView(headerRow);

        gamesListContainer = new LinearLayout(ctx);
        gamesListContainer.setOrientation(LinearLayout.VERTICAL);
        content.addView(gamesListContainer);

        rootScroll.addView(content);
        reloadGames();
    }

    private void openAddGameDialog() {
        executor.execute(() -> {
            PackageManager pm = ctx.getPackageManager();
            Intent i = new Intent(Intent.ACTION_MAIN, null);
            i.addCategory(Intent.CATEGORY_LAUNCHER);
            List<ResolveInfo> resolved = pm.queryIntentActivities(i, 0);
            List<LauncherFilter.AppEntry> all = new ArrayList<>();
            Set<String> seen = new HashSet<>();
            for (ResolveInfo ri : resolved) {
                if (ri.activityInfo == null) continue;
                String pkg = ri.activityInfo.packageName;
                if (pkg.equals(ctx.getPackageName()) || !seen.add(pkg)) continue;
                String lbl = ri.loadLabel(pm) != null ? ri.loadLabel(pm).toString() : pkg;
                all.add(new LauncherFilter.AppEntry(pkg, lbl));
            }
            List<LauncherFilter.AppEntry> sorted = LauncherFilter.filterAndSort(all, "");

            rootScroll.post(() -> {
                LinearLayout dlgBox = new LinearLayout(ctx);
                dlgBox.setOrientation(LinearLayout.VERTICAL);
                int pad = ThemeTokens.dp(ctx, 16);
                dlgBox.setPadding(pad, pad, pad, pad);

                EditText search = new EditText(ctx);
                search.setHint("Поиск приложения...");
                search.setSingleLine(true);
                dlgBox.addView(search);

                ScrollView listScroll = new ScrollView(ctx);
                LinearLayout listLayout = new LinearLayout(ctx);
                listLayout.setOrientation(LinearLayout.VERTICAL);
                listScroll.addView(listLayout);
                dlgBox.addView(listScroll, new LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT, ThemeTokens.dp(ctx, 340)));

                AlertDialog dialog = new AlertDialog.Builder(ctx)
                        .setTitle("Добавить в Game Space")
                        .setView(dlgBox)
                        .setNegativeButton("Отмена", null)
                        .create();

                Runnable render = () -> {
                    listLayout.removeAllViews();
                    List<LauncherFilter.AppEntry> filtered = LauncherFilter.filterAndSort(sorted, search.getText().toString());
                    int maxShow = Math.min(filtered.size(), 80);
                    for (int idx = 0; idx < maxShow; idx++) {
                        LauncherFilter.AppEntry app = filtered.get(idx);
                        LinearLayout row = new LinearLayout(ctx);
                        row.setOrientation(LinearLayout.HORIZONTAL);
                        row.setGravity(Gravity.CENTER_VERTICAL);
                        row.setMinimumHeight(ThemeTokens.dp(ctx, 50));
                        row.setPadding(ThemeTokens.dp(ctx, 4), ThemeTokens.dp(ctx, 6), ThemeTokens.dp(ctx, 4), ThemeTokens.dp(ctx, 6));

                        ImageView icon = new ImageView(ctx);
                        int iconSz = ThemeTokens.dp(ctx, 32);
                        LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(iconSz, iconSz);
                        ilp.rightMargin = ThemeTokens.dp(ctx, 10);
                        try {
                            icon.setImageDrawable(pm.getApplicationIcon(app.packageName));
                        } catch (Exception ignored) {
                        }
                        row.addView(icon, ilp);

                        TextView item = new TextView(ctx);
                        item.setText(app.label + "\n" + app.packageName);
                        item.setTextSize(13f);
                        row.addView(item, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

                        row.setOnClickListener(v -> {
                            GameModels.GameProfile existing = store.findByPackage(app.packageName);
                            GameModels.GameProfile draft = existing != null
                                    ? existing
                                    : GameModels.GameProfile.defaultFor(app.packageName, app.label);
                            dialog.dismiss();
                            showEditProfileDialog(draft, existing == null);
                        });
                        listLayout.addView(row);
                    }
                };
                render.run();
                search.addTextChangedListener(new TextWatcher() {
                    @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
                    @Override public void onTextChanged(CharSequence s, int start, int before, int count) { render.run(); }
                    @Override public void afterTextChanged(Editable s) {}
                });
                dialog.show();
            });
        });
    }

    private void showEditProfileDialog(GameModels.GameProfile gp, boolean isNew) {
        ScrollView sv = new ScrollView(ctx);
        LinearLayout box = new LinearLayout(ctx);
        box.setOrientation(LinearLayout.VERTICAL);
        int pad = ThemeTokens.dp(ctx, 16);
        box.setPadding(pad, pad, pad, pad);

        final GameModels.PerfPreset[] preset = {gp.perfPreset};
        final GameModels.GpuMode[] gpuMode = {gp.gpuMode};
        final int[] customOpp = {gp.customGpuOpp >= 0 ? gp.customGpuOpp : 16};
        final int[] refreshHz = {gp.refreshRateHz};

        String[] presetLabels = {"Сток", "Баланс", "Макс", "Кастом"};
        int presetIdx = gp.perfPreset.ordinal();
        TextView pLbl = new TextView(ctx);
        pLbl.setText("Профиль производительности");
        pLbl.setTextColor(p.textPrimary);
        box.addView(pLbl);
        UiComponents.SegmentedBar pBar = new UiComponents.SegmentedBar(ctx, p, presetLabels, presetIdx,
                i -> preset[0] = GameModels.PerfPreset.values()[i]);
        box.addView(pBar.root);

        int[] hzVals = {0, 60, 90, 120};
        String[] hzLabels = {"Авто", "60 Гц", "90 Гц", "120 Гц"};
        int hzIdx = 0;
        for (int i = 0; i < hzVals.length; i++) if (hzVals[i] == gp.refreshRateHz) hzIdx = i;
        TextView hLbl = new TextView(ctx);
        hLbl.setText("Частота экрана");
        hLbl.setTextColor(p.textPrimary);
        hLbl.setPadding(0, ThemeTokens.dp(ctx, 10), 0, ThemeTokens.dp(ctx, 4));
        box.addView(hLbl);
        UiComponents.SegmentedBar hBar = new UiComponents.SegmentedBar(ctx, p, hzLabels, hzIdx,
                i -> refreshHz[0] = hzVals[i]);
        box.addView(hBar.root);

        TextView gLbl = new TextView(ctx);
        gLbl.setText("GPU (в режиме Кастом)");
        gLbl.setTextColor(p.textPrimary);
        gLbl.setPadding(0, ThemeTokens.dp(ctx, 10), 0, ThemeTokens.dp(ctx, 4));
        box.addView(gLbl);
        UiComponents.SegmentedBar gBar = new UiComponents.SegmentedBar(
                ctx, p, new String[]{"Авто", "Потолок GED", "Фикс OPP"}, gp.gpuMode.ordinal(),
                i -> gpuMode[0] = GameModels.GpuMode.values()[i]);
        box.addView(gBar.root);

        TextView oppBtn = UiComponents.makeButton(ctx, p, "Индекс OPP GPU: #" + customOpp[0], false, v -> {
            String[] oppItems = {"OPP 0 (Макс)", "OPP 8", "OPP 16", "OPP 24", "OPP 32 (Средн.)", "OPP 48", "OPP 64 (Мин)"};
            int[] oppVals = {0, 8, 16, 24, 32, 48, 64};
            new AlertDialog.Builder(ctx)
                    .setTitle("Выбор OPP GPU")
                    .setItems(oppItems, (dd, wIdx) -> {
                        customOpp[0] = oppVals[wIdx];
                        ((TextView) v).setText("Индекс OPP GPU: #" + customOpp[0]);
                    })
                    .show();
        });
        LinearLayout.LayoutParams oppLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        oppLp.topMargin = ThemeTokens.dp(ctx, 6);
        box.addView(oppBtn, oppLp);

        CheckBox cbHyper = makeCheck("Ставить HyperCool на паузу в игре", gp.pauseHyperCool);
        CheckBox cbHud = makeCheck("Авто-запуск оверлея HUD", gp.autoHud);
        CheckBox cbDnd = makeCheck("Режим «Не беспокоить» (DND)", gp.dnd);
        CheckBox cbRam = makeCheck("Очистить фоновую RAM при старте", gp.clearRam);
        CheckBox cbBypass = makeCheck("Обходная зарядка (Bypass, от 20%)", gp.bypassCharging);

        box.addView(cbHyper);
        box.addView(cbHud);
        box.addView(cbDnd);
        box.addView(cbRam);
        box.addView(cbBypass);
        sv.addView(box);

        AlertDialog.Builder builder = new AlertDialog.Builder(ctx)
                .setTitle(gp.label)
                .setView(sv)
                .setPositiveButton("Сохранить", (d, w) -> {
                    GameModels.GameProfile updated = new GameModels.GameProfile(
                            gp.packageName, gp.label, preset[0], gpuMode[0], customOpp[0], refreshHz[0],
                            cbHyper.isChecked(), cbHud.isChecked(), cbDnd.isChecked(), cbRam.isChecked(), cbBypass.isChecked()
                    );
                    store.save(updated);
                    reloadGames();
                    Toast.makeText(ctx, "Профиль сохранён", Toast.LENGTH_SHORT).show();
                })
                .setNegativeButton("Отмена", null);

        if (!isNew) {
            builder.setNeutralButton("Удалить", (d, w) -> {
                store.remove(gp.packageName);
                reloadGames();
            });
        }
        builder.show();
    }

    private CheckBox makeCheck(String text, boolean checked) {
        CheckBox cb = new CheckBox(ctx);
        cb.setText(text);
        cb.setTextColor(p.textPrimary);
        cb.setChecked(checked);
        cb.setMinHeight(ThemeTokens.dp(ctx, 44));
        return cb;
    }
}
