package com.mtkai.nativeui.ui;

import android.app.AlertDialog;
import android.content.Context;
import android.graphics.Typeface;
import android.view.Gravity;
import android.view.View;
import android.widget.CheckBox;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.Toast;

import com.mtkai.nativeui.core.RootShell;
import com.mtkai.nativeui.core.ThemeTokens;
import com.mtkai.nativeui.hardware.CpuRepository;
import com.mtkai.nativeui.hardware.GpuRepository;
import com.mtkai.nativeui.hardware.HardwareModels;
import com.mtkai.nativeui.hardware.ZramRepository;

import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;

public final class HardwareTabView {

    private final Context ctx;
    private final ThemeTokens.Palette p;
    private final ExecutorService executor;

    private final CpuRepository cpuRepo;
    private final GpuRepository gpuRepo;
    private final ZramRepository zramRepo;

    private final LinearLayout root;
    private final LinearLayout subContainer;
    private int activeSubTab = 0; // 0=CPU, 1=GPU, 2=ZRAM

    public HardwareTabView(Context ctx, ThemeTokens.Palette palette, ExecutorService executor) {
        this.ctx = ctx;
        this.p = palette;
        this.executor = executor;
        RootShell shell = RootShell.getInstance();
        this.cpuRepo = new CpuRepository(shell);
        this.gpuRepo = new GpuRepository(shell);
        this.zramRepo = new ZramRepository(shell);

        this.root = new LinearLayout(ctx);
        this.root.setOrientation(LinearLayout.VERTICAL);

        LinearLayout headerPad = new LinearLayout(ctx);
        headerPad.setOrientation(LinearLayout.VERTICAL);
        int pad = ThemeTokens.dp(ctx, 16);
        headerPad.setPadding(pad, ThemeTokens.dp(ctx, 8), pad, ThemeTokens.dp(ctx, 8));
        UiComponents.SegmentedBar subBar = new UiComponents.SegmentedBar(
                ctx, p, new String[]{"CPU", "GPU", "ZRAM"}, 0, idx -> {
            activeSubTab = idx;
            reloadActiveSubTab();
        });
        headerPad.addView(subBar.root);
        this.root.addView(headerPad);

        ScrollView scroll = new ScrollView(ctx);
        scroll.setFillViewport(true);
        this.subContainer = new LinearLayout(ctx);
        this.subContainer.setOrientation(LinearLayout.VERTICAL);
        this.subContainer.setPadding(pad, ThemeTokens.dp(ctx, 4), pad, ThemeTokens.dp(ctx, 24));
        scroll.addView(this.subContainer);
        this.root.addView(scroll, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f));
    }

    public View getView() {
        return root;
    }

    public void reloadActiveSubTab() {
        subContainer.removeAllViews();
        if (!RootShell.getInstance().peekRootAvailable()) {
            subContainer.addView(UiComponents.makeNoticeBanner(
                    ctx, p,
                    "Нет Root-доступа. Для управления CPU, GPU и ZRAM активируйте temp root и нажмите «Перепроверить» во вкладке «Обзор».",
                    true
            ));
            return;
        }
        TextView loading = new TextView(ctx);
        loading.setText("Чтение аппаратных узлов...");
        loading.setTextColor(p.textSecondary);
        loading.setTextSize(13f);
        subContainer.addView(loading);

        final int tab = activeSubTab;
        if (tab == 0) {
            loadCpuTab();
        } else if (tab == 1) {
            loadGpuTab();
        } else {
            loadZramTab();
        }
    }

    private void loadCpuTab() {
        executor.execute(() -> {
            List<HardwareModels.CpuCluster> clusters = cpuRepo.readClusters();
            boolean hyperCool = cpuRepo.isHyperCoolActive();
            root.post(() -> {
                if (activeSubTab != 0) return;
                subContainer.removeAllViews();
                if (hyperCool) {
                    subContainer.addView(UiComponents.makeNoticeBanner(
                            ctx, p,
                            "Обнаружен активный HyperCool (cpu_watch/rr_watch). При ручной смене частот права на запись снимаются автоматически; во время игр HyperCool ставится на паузу.",
                            true
                    ));
                }
                if (clusters.isEmpty()) {
                    subContainer.addView(UiComponents.makeNoticeBanner(ctx, p, "Кластеры CPU не найдены.", false));
                    return;
                }
                for (HardwareModels.CpuCluster c : clusters) {
                    subContainer.addView(buildClusterSection(c));
                }
                LinearLayout actions = new LinearLayout(ctx);
                actions.setOrientation(LinearLayout.HORIZONTAL);
                actions.setPadding(0, ThemeTokens.dp(ctx, 12), 0, 0);
                TextView resetBtn = UiComponents.makeButton(ctx, p, "Сбросить к стоку", false, v -> {
                    executor.execute(() -> {
                        boolean ok = cpuRepo.restoreStock();
                        root.post(() -> {
                            Toast.makeText(ctx, ok ? "Частоты CPU сброшены" : "Ошибка сброса", Toast.LENGTH_SHORT).show();
                            reloadActiveSubTab();
                        });
                    });
                });
                TextView refreshBtn = UiComponents.makeButton(ctx, p, "Обновить", false, v -> reloadActiveSubTab());
                LinearLayout.LayoutParams lp1 = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
                lp1.rightMargin = ThemeTokens.dp(ctx, 8);
                actions.addView(resetBtn, lp1);
                actions.addView(refreshBtn, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
                subContainer.addView(actions);
            });
        });
    }

    private View buildClusterSection(HardwareModels.CpuCluster c) {
        LinearLayout box = UiComponents.makeSurfaceSection(ctx, p);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = ThemeTokens.dp(ctx, 10);
        box.setLayoutParams(lp);

        LinearLayout header = new LinearLayout(ctx);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);
        TextView title = new TextView(ctx);
        title.setText(c.displayLabel());
        title.setTextColor(p.textPrimary);
        title.setTextSize(15f);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        header.addView(title, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

        TextView cur = new TextView(ctx);
        cur.setText((c.curFreqKhz / 1000L) + " MHz");
        cur.setTextColor(p.accent);
        cur.setTextSize(14f);
        cur.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
        header.addView(cur);
        box.addView(header);

        TextView limits = new TextView(ctx);
        limits.setText(String.format(
                Locale.US,
                "Текущий: %d–%d MHz  ·  Чип: %d–%d MHz  ·  Gov: %s",
                c.scalingMinKhz / 1000L,
                c.scalingMaxKhz / 1000L,
                c.cpuinfoMinKhz / 1000L,
                c.cpuinfoMaxKhz / 1000L,
                c.governor
        ));
        limits.setTextColor(p.textSecondary);
        limits.setTextSize(11f);
        limits.setTypeface(Typeface.MONOSPACE);
        limits.setPadding(0, ThemeTokens.dp(ctx, 4), 0, ThemeTokens.dp(ctx, 10));
        box.addView(limits);

        LinearLayout btnRow = new LinearLayout(ctx);
        btnRow.setOrientation(LinearLayout.HORIZONTAL);

        TextView govBtn = UiComponents.makeButton(ctx, p, "Gov: " + c.governor, false, v -> showGovernorPicker(c));
        TextView minBtn = UiComponents.makeButton(ctx, p, "Min " + (c.scalingMinKhz / 1000L), false, v -> showFreqPicker(c, true));
        TextView maxBtn = UiComponents.makeButton(ctx, p, "Max " + (c.scalingMaxKhz / 1000L), false, v -> showFreqPicker(c, false));

        int gap = ThemeTokens.dp(ctx, 6);
        LinearLayout.LayoutParams blp1 = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1.2f);
        blp1.rightMargin = gap;
        LinearLayout.LayoutParams blp2 = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        blp2.rightMargin = gap;
        btnRow.addView(govBtn, blp1);
        btnRow.addView(minBtn, blp2);
        btnRow.addView(maxBtn, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        box.addView(btnRow);

        return box;
    }

    private void showGovernorPicker(HardwareModels.CpuCluster c) {
        if (c.availableGovernors.isEmpty()) return;
        String[] items = c.availableGovernors.toArray(new String[0]);
        new AlertDialog.Builder(ctx)
                .setTitle("Governor · " + c.displayLabel())
                .setItems(items, (d, which) -> {
                    String gov = items[which];
                    executor.execute(() -> {
                        boolean ok = cpuRepo.applyCluster(c.policyId, gov, c.scalingMinKhz, c.scalingMaxKhz);
                        root.post(() -> {
                            Toast.makeText(ctx, ok ? "Governor: " + gov : "Не удалось применить", Toast.LENGTH_SHORT).show();
                            reloadActiveSubTab();
                        });
                    });
                })
                .show();
    }

    private void showFreqPicker(HardwareModels.CpuCluster c, boolean pickMin) {
        if (c.availableFreqsKhz.isEmpty()) return;
        String[] labels = new String[c.availableFreqsKhz.size()];
        for (int i = 0; i < c.availableFreqsKhz.size(); i++) {
            labels[i] = (c.availableFreqsKhz.get(i) / 1000L) + " MHz";
        }
        new AlertDialog.Builder(ctx)
                .setTitle((pickMin ? "Min частота · " : "Max частота · ") + c.displayLabel())
                .setItems(labels, (d, which) -> {
                    long chosen = c.availableFreqsKhz.get(which);
                    long newMin = pickMin ? Math.min(chosen, c.scalingMaxKhz) : Math.min(c.scalingMinKhz, chosen);
                    long newMax = pickMin ? Math.max(chosen, c.scalingMaxKhz) : Math.max(c.scalingMinKhz, chosen);
                    executor.execute(() -> {
                        boolean ok = cpuRepo.applyCluster(c.policyId, c.governor, newMin, newMax);
                        root.post(() -> {
                            Toast.makeText(ctx, ok ? "Частота применена" : "Ошибка записи частоты", Toast.LENGTH_SHORT).show();
                            reloadActiveSubTab();
                        });
                    });
                })
                .show();
    }

    private void loadGpuTab() {
        executor.execute(() -> {
            HardwareModels.GpuStatus st = gpuRepo.readGpuStatus();
            List<HardwareModels.GpuOppEntry> oppTable = st.backend == HardwareModels.GpuBackend.MTK_GPUFREQ_V2
                    ? gpuRepo.readOppTable()
                    : java.util.Collections.emptyList();
            boolean maliGov = gpuRepo.isMaliGovernorModuleActive();
            root.post(() -> {
                if (activeSubTab != 1) return;
                subContainer.removeAllViews();
                if (maliGov) {
                    subContainer.addView(UiComponents.makeNoticeBanner(
                            ctx, p,
                            "Обнаружен модуль Mediatek_Mali_GPU_Governor. Рекомендуем оставлять режим «Авто» или мягкий динамический потолок GED, чтобы не конфликтовать с внешним регулятором.",
                            true
                    ));
                }
                if (!st.available) {
                    subContainer.addView(UiComponents.makeNoticeBanner(ctx, p, "Узлы управления GPU не обнаружены.", false));
                    return;
                }

                LinearLayout infoBox = UiComponents.makeSurfaceSection(ctx, p);
                TextView headline = new TextView(ctx);
                headline.setText(st.currentFreqMhz + " MHz  ·  " + st.utilizationPct + "%");
                headline.setTextColor(p.accent);
                headline.setTextSize(22f);
                headline.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
                infoBox.addView(headline);

                String detail = st.backend == HardwareModels.GpuBackend.MTK_GPUFREQ_V2
                        ? String.format(Locale.US, "MTK gpufreqv2 · OPP #%d · %d mV · Fix=%d · Потолок=%d · Пол=%d",
                        st.currentOppIndex, st.voltageMv, st.fixedOpp, st.upboundOpp, st.boostOpp)
                        : String.format(Locale.US, "Devfreq · %d–%d MHz · Gov: %s", st.minFreqMhz, st.maxFreqMhz, st.governor);
                TextView sub = new TextView(ctx);
                sub.setText(detail);
                sub.setTextColor(p.textSecondary);
                sub.setTextSize(11f);
                sub.setTypeface(Typeface.MONOSPACE);
                sub.setPadding(0, ThemeTokens.dp(ctx, 4), 0, 0);
                infoBox.addView(sub);
                subContainer.addView(infoBox);

                if (st.backend == HardwareModels.GpuBackend.MTK_GPUFREQ_V2 && !oppTable.isEmpty()) {
                    subContainer.addView(UiComponents.makeSectionTitle(ctx, p, "Управление частотой MTK gpufreqv2"));
                    LinearLayout ctrl = UiComponents.makeSurfaceSection(ctx, p);

                    TextView ceilBtn = UiComponents.makeButton(ctx, p, "Динамический потолок (GED, сохраняет простой)", false,
                            v -> showGpuOppPicker(oppTable, false));
                    ctrl.addView(ceilBtn);

                    TextView fixBtn = UiComponents.makeButton(ctx, p, "Жёсткая фиксация OPP (тест / бенчмарк)", false,
                            v -> showGpuOppPicker(oppTable, true));
                    LinearLayout.LayoutParams flp = new LinearLayout.LayoutParams(
                            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
                    flp.topMargin = ThemeTokens.dp(ctx, 8);
                    ctrl.addView(fixBtn, flp);

                    TextView autoBtn = UiComponents.makeButton(ctx, p, "Сбросить в Авто (-1)", true, v -> {
                        executor.execute(() -> {
                            boolean ok = gpuRepo.resetAuto();
                            root.post(() -> {
                                Toast.makeText(ctx, ok ? "GPU возвращён в Авто" : "Ошибка сброса GPU", Toast.LENGTH_SHORT).show();
                                reloadActiveSubTab();
                            });
                        });
                    });
                    LinearLayout.LayoutParams alp = new LinearLayout.LayoutParams(
                            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
                    alp.topMargin = ThemeTokens.dp(ctx, 8);
                    ctrl.addView(autoBtn, alp);

                    subContainer.addView(ctrl);
                }
            });
        });
    }

    private void showGpuOppPicker(List<HardwareModels.GpuOppEntry> table, boolean fixedMode) {
        String[] labels = new String[table.size()];
        for (int i = 0; i < table.size(); i++) {
            HardwareModels.GpuOppEntry e = table.get(i);
            labels[i] = String.format(Locale.US, "OPP %02d · %d MHz (%d mV)", e.index, e.freqMhz, e.voltageMv);
        }
        new AlertDialog.Builder(ctx)
                .setTitle(fixedMode ? "Фиксированный OPP GPU" : "Динамический потолок GPU (GED)")
                .setItems(labels, (d, which) -> {
                    HardwareModels.GpuOppEntry chosen = table.get(which);
                    executor.execute(() -> {
                        boolean ok = fixedMode
                                ? gpuRepo.setFixedOpp(chosen.index)
                                : gpuRepo.setDynamicBounds(chosen.index, gpuRepo.getMaxOppIndex());
                        root.post(() -> {
                            Toast.makeText(ctx, ok ? "Применено: " + chosen.freqMhz + " MHz" : "Ошибка записи GPU", Toast.LENGTH_SHORT).show();
                            reloadActiveSubTab();
                        });
                    });
                })
                .show();
    }

    private void loadZramTab() {
        executor.execute(() -> {
            HardwareModels.ZramStatus st = zramRepo.readStatus();
            boolean hasConf = zramRepo.hasExternalSettingsConf();
            root.post(() -> {
                if (activeSubTab != 2) return;
                subContainer.removeAllViews();
                if (!st.available) {
                    subContainer.addView(UiComponents.makeNoticeBanner(ctx, p, "Устройство /sys/block/zram0 недоступно.", false));
                    return;
                }

                LinearLayout infoBox = UiComponents.makeSurfaceSection(ctx, p);
                TextView headline = new TextView(ctx);
                headline.setText(String.format(Locale.US, "%.1f ГБ  ·  %s  ·  ×%.2f",
                        st.diskSizeMb / 1024.0, st.activeAlgorithm, st.compressionRatio));
                headline.setTextColor(p.accent);
                headline.setTextSize(20f);
                headline.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
                infoBox.addView(headline);

                TextView sub = new TextView(ctx);
                sub.setText(String.format(
                        Locale.US,
                        "Данные: %d МБ -> сжато %d МБ · Свободная ОЗУ: %d МБ · Swappiness: %d",
                        st.origDataMb, st.comprDataMb, st.memAvailableMb, st.swappiness
                ));
                sub.setTextColor(p.textSecondary);
                sub.setTextSize(11f);
                sub.setTypeface(Typeface.MONOSPACE);
                sub.setPadding(0, ThemeTokens.dp(ctx, 4), 0, 0);
                infoBox.addView(sub);
                subContainer.addView(infoBox);

                // Instant swappiness card (no swapoff needed)
                subContainer.addView(UiComponents.makeSectionTitle(ctx, p, "Swappiness (мгновенно, без swapoff)"));
                LinearLayout swapBox = UiComponents.makeSurfaceSection(ctx, p);
                TextView swapLabel = new TextView(ctx);
                swapLabel.setText("vm.swappiness = " + st.swappiness);
                swapLabel.setTextColor(p.textPrimary);
                swapLabel.setTypeface(Typeface.MONOSPACE);
                swapBox.addView(swapLabel);

                SeekBar swapSeek = new SeekBar(ctx);
                swapSeek.setMax(200);
                swapSeek.setProgress(st.swappiness);
                swapSeek.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
                    @Override public void onProgressChanged(SeekBar sb, int progress, boolean fromUser) {
                        swapLabel.setText("vm.swappiness = " + progress);
                    }
                    @Override public void onStartTrackingTouch(SeekBar sb) {}
                    @Override public void onStopTrackingTouch(SeekBar sb) {
                        int val = sb.getProgress();
                        executor.execute(() -> {
                            boolean ok = zramRepo.setSwappiness(val);
                            root.post(() -> Toast.makeText(ctx, ok ? "Swappiness = " + val : "Ошибка записи", Toast.LENGTH_SHORT).show());
                        });
                    }
                });
                swapBox.addView(swapSeek);
                subContainer.addView(swapBox);

                // Resize & algorithm card with OOM guard
                subContainer.addView(UiComponents.makeSectionTitle(ctx, p, "Размер и алгоритм (с OOM-защитой)"));
                LinearLayout cfgBox = UiComponents.makeSurfaceSection(ctx, p);
                final long[] selectedBytes = {st.diskSizeBytes};
                final String[] selectedAlgo = {st.activeAlgorithm};

                TextView sizeBtn = UiComponents.makeButton(ctx, p, "Размер: " + (st.diskSizeMb / 1024L) + " ГБ", false, v -> {
                    long[] gbOptions = {0, 2, 4, 6, 8, 12, 16};
                    String[] labels = {"Отключить (0 ГБ)", "2 ГБ", "4 ГБ", "6 ГБ", "8 ГБ", "12 ГБ", "16 ГБ"};
                    new AlertDialog.Builder(ctx)
                            .setTitle("Размер ZRAM")
                            .setItems(labels, (d, which) -> {
                                selectedBytes[0] = gbOptions[which] * 1024L * 1024L * 1024L;
                                ((TextView) v).setText("Размер: " + labels[which]);
                            })
                            .show();
                });
                cfgBox.addView(sizeBtn);

                TextView algoBtn = UiComponents.makeButton(ctx, p, "Алгоритм: " + st.activeAlgorithm, false, v -> {
                    String[] algos = st.availableAlgorithms.toArray(new String[0]);
                    new AlertDialog.Builder(ctx)
                            .setTitle("Алгоритм сжатия ZRAM")
                            .setItems(algos, (d, which) -> {
                                selectedAlgo[0] = algos[which];
                                ((TextView) v).setText("Алгоритм: " + algos[which]);
                            })
                            .show();
                });
                LinearLayout.LayoutParams alp = new LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
                alp.topMargin = ThemeTokens.dp(ctx, 8);
                cfgBox.addView(algoBtn, alp);

                final CheckBox syncCheck = new CheckBox(ctx);
                syncCheck.setText("Также обновить /data/adb/zram_config/settings.conf");
                syncCheck.setTextColor(p.textSecondary);
                syncCheck.setTextSize(12f);
                syncCheck.setVisibility(hasConf ? View.VISIBLE : View.GONE);
                cfgBox.addView(syncCheck);

                TextView applyBtn = UiComponents.makeButton(ctx, p, "Применить ZRAM", true, v -> {
                    int sw = swapSeek.getProgress();
                    boolean sync = hasConf && syncCheck.isChecked();
                    executor.execute(() -> {
                        HardwareModels.ZramApplyResult res = zramRepo.applyZramConfig(selectedBytes[0], selectedAlgo[0], sw, sync);
                        root.post(() -> {
                            Toast.makeText(ctx, res.message, Toast.LENGTH_LONG).show();
                            reloadActiveSubTab();
                        });
                    });
                });
                LinearLayout.LayoutParams applyLp = new LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
                applyLp.topMargin = ThemeTokens.dp(ctx, 10);
                cfgBox.addView(applyBtn, applyLp);
                subContainer.addView(cfgBox);
            });
        });
    }
}
