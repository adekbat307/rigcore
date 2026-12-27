package io.github.adekbat307.rigcore.ui;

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

import io.github.adekbat307.rigcore.core.AppPrefs;
import io.github.adekbat307.rigcore.core.RootShell;
import io.github.adekbat307.rigcore.core.ThemeTokens;
import io.github.adekbat307.rigcore.hardware.CpuRepository;
import io.github.adekbat307.rigcore.hardware.ExperimentalTweaksEngine;
import io.github.adekbat307.rigcore.hardware.GpuRepository;
import io.github.adekbat307.rigcore.hardware.HardwareModels;
import io.github.adekbat307.rigcore.hardware.StorageMemoryTouchEngine;
import io.github.adekbat307.rigcore.hardware.SystemTweaksEngine;
import io.github.adekbat307.rigcore.hardware.ThermalControlEngine;
import io.github.adekbat307.rigcore.hardware.ThermalStressEngine;
import io.github.adekbat307.rigcore.hardware.ZramRepository;

import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;

public final class HardwareTabView {

    public interface ThermalProfileCallback {
        void onThermalProfileApplied(ThermalControlEngine.ThermalProfile profile);
        void onOpenExperimentalManual();
    }

    private static final int STRESS_DURATION_SEC = 30;

    private final Context ctx;
    private final AppPrefs prefs;
    private final ThemeTokens.Palette p;
    private final ExecutorService executor;
    private final ThermalProfileCallback thermalCallback;

    private final CpuRepository cpuRepo;
    private final GpuRepository gpuRepo;
    private final ZramRepository zramRepo;

    private final LinearLayout root;
    private final LinearLayout subContainer;
    private int activeSubTab = 0; // 0=CPU, 1=GPU, 2=ZRAM, 3=Термо, 4=Ядро, 5=Лаб

    private volatile HardwareModels.TelemetrySnapshot latestSnapshot;
    private ThermalStressEngine.StressSession activeStressSession;
    private TextView stressLiveView;
    private TextView stressActionBtn;
    private TextView thermoPowerView;
    private boolean bindingBypassSwitch = false;
    private boolean sessionThermalHalOverride = false;
    private boolean sessionFixedPerfMode = false;
    private boolean sessionDisableHwOverlays = false;

    public HardwareTabView(
            Context ctx,
            AppPrefs prefs,
            ThemeTokens.Palette palette,
            ExecutorService executor,
            ThermalProfileCallback thermalCallback) {
        this.ctx = ctx;
        this.prefs = prefs;
        this.p = palette;
        this.executor = executor;
        this.thermalCallback = thermalCallback;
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
                ctx, p, new String[]{"CPU", "GPU", "ОЗУ", "Термо", "Флеш", "Лаб"}, 0, idx -> {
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

    public void updateTelemetry(HardwareModels.TelemetrySnapshot snap) {
        this.latestSnapshot = snap;
        if (activeSubTab == 3 && thermoPowerView != null && snap != null) {
            renderPowerLine(thermoPowerView, snap.battery);
        }
    }

    public void cleanup() {
        if (activeStressSession != null) {
            activeStressSession.cancel();
            activeStressSession = null;
        }
    }

    public void reloadActiveSubTab() {
        subContainer.removeAllViews();
        thermoPowerView = null;
        stressLiveView = null;
        stressActionBtn = null;

        if (!RootShell.getInstance().peekRootAvailable()) {
            subContainer.addView(UiComponents.makeNoticeBanner(
                    ctx, p,
                    "Нет Root-доступа. Для управления CPU, GPU, ZRAM и термоконтролем активируйте temp root и нажмите «Перепроверить» во вкладке «Обзор».",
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
        } else if (tab == 2) {
            loadZramTab();
        } else if (tab == 3) {
            loadThermalTab();
        } else if (tab == 4) {
            loadKernelTweaksTab();
        } else {
            loadExperimentalTab();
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
                } else if (st.backend == HardwareModels.GpuBackend.DEVFREQ && !st.devfreqAvailHz.isEmpty()) {
                    subContainer.addView(UiComponents.makeSectionTitle(ctx, p, "Управление частотой Devfreq"));
                    LinearLayout ctrl = UiComponents.makeSurfaceSection(ctx, p);
                    LinearLayout row = new LinearLayout(ctx);
                    row.setOrientation(LinearLayout.HORIZONTAL);
                    TextView minBtn = UiComponents.makeButton(ctx, p, "Min " + st.minFreqMhz + " MHz", false,
                            v -> showDevfreqPicker(st, true));
                    TextView maxBtn = UiComponents.makeButton(ctx, p, "Max " + st.maxFreqMhz + " MHz", false,
                            v -> showDevfreqPicker(st, false));
                    LinearLayout.LayoutParams lp1 = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
                    lp1.rightMargin = ThemeTokens.dp(ctx, 8);
                    row.addView(minBtn, lp1);
                    row.addView(maxBtn, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
                    ctrl.addView(row);
                    subContainer.addView(ctrl);
                }
            });
        });
    }

    private void showDevfreqPicker(HardwareModels.GpuStatus st, boolean pickMin) {
        List<Long> freqs = st.devfreqAvailHz;
        String[] labels = new String[freqs.size()];
        for (int i = 0; i < freqs.size(); i++) {
            long hz = freqs.get(i);
            long mhz = hz > 10_000_000L ? Math.round(hz / 1_000_000.0) : Math.round(hz / 1000.0);
            labels[i] = mhz + " MHz";
        }
        new AlertDialog.Builder(ctx)
                .setTitle(pickMin ? "Min частота GPU (devfreq)" : "Max частота GPU (devfreq)")
                .setItems(labels, (d, which) -> {
                    long chosen = freqs.get(which);
                    long curMin = freqs.get(0);
                    long curMax = freqs.get(freqs.size() - 1);
                    for (long f : freqs) {
                        long mhz = f > 10_000_000L ? Math.round(f / 1_000_000.0) : Math.round(f / 1000.0);
                        if (Math.abs(mhz - st.minFreqMhz) <= 2) curMin = f;
                        if (Math.abs(mhz - st.maxFreqMhz) <= 2) curMax = f;
                    }
                    long newMin = pickMin ? Math.min(chosen, curMax) : Math.min(curMin, chosen);
                    long newMax = pickMin ? Math.max(chosen, curMax) : Math.max(curMin, chosen);
                    executor.execute(() -> {
                        boolean ok = gpuRepo.setDevfreqBounds(st.devfreqPath, newMin, newMax);
                        root.post(() -> {
                            Toast.makeText(ctx, ok ? "Частота GPU применена" : "Ошибка записи devfreq", Toast.LENGTH_SHORT).show();
                            reloadActiveSubTab();
                        });
                    });
                })
                .show();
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
            RootShell shell = RootShell.getInstance();
            HardwareModels.ZramStatus st = zramRepo.readStatus();
            boolean hasConf = zramRepo.hasExternalSettingsConf();
            StorageMemoryTouchEngine.TuningState ramSt = StorageMemoryTouchEngine.readState(shell);
            ExperimentalTweaksEngine.ExperimentalState expSt = ExperimentalTweaksEngine.readState(shell);
            root.post(() -> {
                if (activeSubTab != 2) return;
                subContainer.removeAllViews();

                // 1. Live RAM & ZRAM summary card
                LinearLayout infoBox = UiComponents.makeSurfaceSection(ctx, p);
                TextView headline = new TextView(ctx);
                if (st.available) {
                    headline.setText(String.format(Locale.US, "ZRAM %.1f ГБ · %s · ×%.2f",
                            st.diskSizeMb / 1024.0, st.activeAlgorithm, st.compressionRatio));
                } else {
                    headline.setText("ОЗУ и память Linux VM");
                }
                headline.setTextColor(p.accent);
                headline.setTextSize(17.5f);
                headline.setTypeface(ThemeTokens.monoFont(ctx, true));
                infoBox.addView(headline);

                String ramLine = String.format(
                        Locale.US,
                        "Своб. ОЗУ: %d МБ · MGLRU: %s (TTL %dмс) · WM: %d · Cached: %s",
                        st.memAvailableMb,
                        expSt.mglruEnabled ? "ВКЛ" : "ВЫКЛ",
                        ramSt.lruMinTtlMs,
                        ramSt.watermarkScaleFactor,
                        ramSt.maxCachedProcesses > 0 ? String.valueOf(ramSt.maxCachedProcesses) : "сток"
                );
                TextView sub = new TextView(ctx);
                sub.setText(ramLine);
                sub.setTextColor(p.textSecondary);
                sub.setTextSize(10.5f);
                sub.setTypeface(ThemeTokens.monoFont(ctx, false));
                sub.setPadding(0, ThemeTokens.dp(ctx, 4), 0, 0);
                infoBox.addView(sub);

                if (st.available) {
                    TextView zsub = new TextView(ctx);
                    zsub.setText(String.format(
                            Locale.US,
                            "ZRAM данные: %d МБ -> сжато %d МБ · Swappiness: %d",
                            st.origDataMb, st.comprDataMb, st.swappiness
                    ));
                    zsub.setTextColor(p.textMuted);
                    zsub.setTextSize(10.5f);
                    zsub.setTypeface(ThemeTokens.monoFont(ctx, false));
                    zsub.setPadding(0, ThemeTokens.dp(ctx, 2), 0, 0);
                    infoBox.addView(zsub);
                }
                subContainer.addView(infoBox);

                // 2. 1-Tap RAM Profiles + Defrag / Drop Caches
                subContainer.addView(UiComponents.makeSectionTitle(ctx, p, "Быстрая оптимизация ОЗУ"));
                LinearLayout ramQuickBox = UiComponents.makeSurfaceSection(ctx, p);
                int gap = ThemeTokens.dp(ctx, 6);

                LinearLayout profRow = new LinearLayout(ctx);
                profRow.setOrientation(LinearLayout.HORIZONTAL);
                addRamProfileBtn(profRow, "Игры", "GAMING", true, gap);
                addRamProfileBtn(profRow, "Многозадачн.", "MULTITASK", false, gap);
                addRamProfileBtn(profRow, "Сток ОЗУ", "STOCK", false, 0);
                ramQuickBox.addView(profRow);

                LinearLayout actRow = new LinearLayout(ctx);
                actRow.setOrientation(LinearLayout.HORIZONTAL);
                LinearLayout.LayoutParams actLp = new LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
                actLp.topMargin = ThemeTokens.dp(ctx, 8);

                TextView compactBtn = UiComponents.makeButton(ctx, p, "Дефрагм. ОЗУ", false, v -> {
                    v.setEnabled(false);
                    executor.execute(() -> {
                        StorageMemoryTouchEngine.ActionResult res = StorageMemoryTouchEngine.compactMemory(RootShell.getInstance());
                        root.post(() -> {
                            v.setEnabled(true);
                            Toast.makeText(ctx, res.message, Toast.LENGTH_SHORT).show();
                            reloadActiveSubTab();
                        });
                    });
                });
                LinearLayout.LayoutParams cLp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
                cLp.rightMargin = gap;
                actRow.addView(compactBtn, cLp);

                TextView dropBtn = UiComponents.makeButton(ctx, p, "Сброс кэша", false, v -> {
                    v.setEnabled(false);
                    executor.execute(() -> {
                        ThermalStressEngine.RamCleanResult res = ThermalStressEngine.clearRam(RootShell.getInstance());
                        root.post(() -> {
                            v.setEnabled(true);
                            Toast.makeText(ctx, res.message, Toast.LENGTH_SHORT).show();
                            reloadActiveSubTab();
                        });
                    });
                });
                actRow.addView(dropBtn, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
                ramQuickBox.addView(actRow, actLp);
                subContainer.addView(ramQuickBox);

                // 3. Advanced RAM & Linux VM Controls
                subContainer.addView(UiComponents.makeSectionTitle(ctx, p, "Тонкая настройка ОЗУ (MGLRU / VM / LMKD)"));
                LinearLayout ramTuneBox = UiComponents.makeSurfaceSection(ctx, p);

                if (expSt.hasMglru) {
                    UiComponents.SwitchRow mglruSw = UiComponents.makeSwitchRow(
                            ctx, p,
                            "MGLRU (Multi-Gen LRU)",
                            "Умное вытеснение страниц Linux 6.1+ (снижает фризы ОЗУ и перезапуски приложений)",
                            expSt.mglruEnabled
                    );
                    mglruSw.toggle.setOnCheckedChangeListener((b, checked) -> executor.execute(() -> {
                        boolean ok = ExperimentalTweaksEngine.setMglruEnabled(RootShell.getInstance(), checked);
                        root.post(() -> Toast.makeText(ctx, ok ? ("MGLRU: " + (checked ? "ВКЛ" : "ВЫКЛ")) : "Ошибка", Toast.LENGTH_SHORT).show());
                    }));
                    ramTuneBox.addView(mglruSw.root);
                }

                if (ramSt.hasLruMinTtl) {
                    addExpLabel(ramTuneBox, "MGLRU min_ttl_ms (защита активных страниц от сброса): " + ramSt.lruMinTtlMs + " мс");
                    int[] ttlVals = {0, 1000, 2000, 5000};
                    int ttlIdx = findNearestIdx(ttlVals, ramSt.lruMinTtlMs);
                    UiComponents.SegmentedBar ttlBar = new UiComponents.SegmentedBar(
                            ctx, p, new String[]{"0 Сток", "1000мс", "2000мс", "5000мс"}, ttlIdx, idx -> {
                        int val = ttlVals[idx];
                        executor.execute(() -> {
                            boolean ok = StorageMemoryTouchEngine.setLruMinTtlMs(RootShell.getInstance(), val);
                            root.post(() -> Toast.makeText(ctx, ok ? "min_ttl_ms = " + val + " мс" : "Ошибка записи", Toast.LENGTH_SHORT).show());
                        });
                    });
                    ramTuneBox.addView(ttlBar.root);
                }

                addExpLabel(ramTuneBox, "Watermark Scale Factor (ранний kswapd): " + ramSt.watermarkScaleFactor);
                int[] wmVals = {10, 50, 100, 150};
                UiComponents.SegmentedBar wmBar = new UiComponents.SegmentedBar(
                        ctx, p, new String[]{"10 Макс", "50 Сток", "100 Плавн", "150 Игры"}, findNearestIdx(wmVals, ramSt.watermarkScaleFactor), idx -> {
                    int val = wmVals[idx];
                    executor.execute(() -> {
                        boolean ok = StorageMemoryTouchEngine.setWatermarkScaleFactor(RootShell.getInstance(), val);
                        root.post(() -> Toast.makeText(ctx, ok ? "watermark_scale_factor = " + val : "Ошибка", Toast.LENGTH_SHORT).show());
                    });
                });
                ramTuneBox.addView(wmBar.root);

                addExpLabel(ramTuneBox, "Резерв ядра min_free_kbytes: " + (ramSt.minFreeKbytes / 1024) + " МБ");
                int[] mfVals = {8192, 13533, 32768, 65536};
                UiComponents.SegmentedBar mfBar = new UiComponents.SegmentedBar(
                        ctx, p, new String[]{"8 МБ", "13 Сток", "32 МБ", "64 МБ"}, findNearestIdx(mfVals, ramSt.minFreeKbytes), idx -> {
                    int val = mfVals[idx];
                    executor.execute(() -> {
                        boolean ok = StorageMemoryTouchEngine.setMinFreeKbytes(RootShell.getInstance(), val);
                        root.post(() -> Toast.makeText(ctx, ok ? "min_free_kbytes = " + val + " КБ" : "Ошибка", Toast.LENGTH_SHORT).show());
                    });
                });
                ramTuneBox.addView(mfBar.root);

                addExpLabel(ramTuneBox, "Лимит кэшированных приложений (LMKD / ActivityManager): "
                        + (ramSt.maxCachedProcesses > 0 ? ramSt.maxCachedProcesses : "сток"));
                int[] mcVals = {0, 16, 32, 64, 128};
                int mcIdx = 0;
                if (ramSt.maxCachedProcesses > 0) {
                    mcIdx = ramSt.maxCachedProcesses <= 20 ? 1
                            : (ramSt.maxCachedProcesses <= 44 ? 2
                            : (ramSt.maxCachedProcesses <= 96 ? 3 : 4));
                }
                UiComponents.SegmentedBar mcBar = new UiComponents.SegmentedBar(
                        ctx, p, new String[]{"Сток", "16", "32", "64", "128"}, mcIdx, idx -> {
                    int val = mcVals[idx];
                    executor.execute(() -> {
                        boolean ok = StorageMemoryTouchEngine.setMaxCachedProcesses(RootShell.getInstance(), val);
                        root.post(() -> Toast.makeText(ctx,
                                ok ? (val == 0 ? "max_cached_processes: Сток" : "max_cached_processes = " + val) : "Ошибка device_config",
                                Toast.LENGTH_SHORT).show());
                    });
                });
                ramTuneBox.addView(mcBar.root);

                if (expSt.hasDvfsrc && !expSt.dvfsrcAvailFreqsHz.isEmpty()) {
                    ramTuneBox.addView(UiComponents.makeHairlineDivider(ctx, p));
                    long curMhz = Math.round(expSt.dvfsrcCurFreqHz / 1_000_000.0);
                    long minMhz = Math.round(expSt.dvfsrcMinFreqHz / 1_000_000.0);
                    addExpLabel(ramTuneBox, "Шина ОЗУ LPDDR5X (DVFSRC) · тек. " + curMhz + " MHz · пол " + minMhz + " MHz");
                    TextView dramBtn = UiComponents.makeButton(ctx, p, "Выбрать min частоту ОЗУ (" + minMhz + " MHz)", false, v -> {
                        showDvfsrcPicker(expSt.dvfsrcAvailFreqsHz);
                    });
                    ramTuneBox.addView(dramBtn);
                }
                subContainer.addView(ramTuneBox);

                if (!st.available) {
                    subContainer.addView(UiComponents.makeNoticeBanner(ctx, p, "Устройство /sys/block/zram0 недоступно.", false));
                    return;
                }

                // 4. ZRAM Swappiness
                subContainer.addView(UiComponents.makeSectionTitle(ctx, p, "ZRAM Swappiness (мгновенно, без swapoff)"));
                LinearLayout swapBox = UiComponents.makeSurfaceSection(ctx, p);
                TextView swapLabel = new TextView(ctx);
                swapLabel.setText("vm.swappiness = " + st.swappiness);
                swapLabel.setTextColor(p.textPrimary);
                swapLabel.setTypeface(ThemeTokens.monoFont(ctx, false));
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

                // 5. ZRAM size & algo
                subContainer.addView(UiComponents.makeSectionTitle(ctx, p, "Размер и алгоритм ZRAM (с OOM-защитой)"));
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

    private void addRamProfileBtn(LinearLayout row, String label, String profile, boolean primary, int rightMargin) {
        TextView btn = UiComponents.makeButton(ctx, p, label, primary, v -> executor.execute(() -> {
            StorageMemoryTouchEngine.ActionResult res = StorageMemoryTouchEngine.applyRamProfile(RootShell.getInstance(), profile);
            root.post(() -> {
                Toast.makeText(ctx, res.message, Toast.LENGTH_LONG).show();
                reloadActiveSubTab();
            });
        }));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        lp.rightMargin = rightMargin;
        row.addView(btn, lp);
    }

    private void showDvfsrcPicker(List<Long> freqs) {
        String[] labels = new String[freqs.size()];
        for (int i = 0; i < freqs.size(); i++) {
            long m = Math.round(freqs.get(i) / 1_000_000.0);
            labels[i] = m + " MHz" + (i == 0 ? " (Авто / Сток)" : (i == freqs.size() - 1 ? " (Макс)" : ""));
        }
        new AlertDialog.Builder(ctx)
                .setTitle("Min частота шины DRAM (MTK DVFSRC)")
                .setItems(labels, (d, which) -> {
                    long chosenHz = freqs.get(which);
                    executor.execute(() -> {
                        boolean ok = ExperimentalTweaksEngine.setDvfsrcMinFreq(RootShell.getInstance(), chosenHz);
                        root.post(() -> {
                            Toast.makeText(ctx,
                                    ok ? ("DVFSRC min = " + Math.round(chosenHz / 1_000_000.0) + " MHz") : "Ошибка записи DVFSRC",
                                    Toast.LENGTH_SHORT).show();
                            reloadActiveSubTab();
                        });
                    });
                })
                .show();
    }

    private static int findNearestIdx(int[] values, int current) {
        int best = 0;
        int bestDiff = Integer.MAX_VALUE;
        for (int i = 0; i < values.length; i++) {
            int d = Math.abs(current - values[i]);
            if (d < bestDiff) {
                bestDiff = d;
                best = i;
            }
        }
        return best;
    }

    private void loadThermalTab() {
        executor.execute(() -> {
            RootShell shell = RootShell.getInstance();
            ThermalControlEngine.ThermalState tState = ThermalControlEngine.readState(shell);
            List<ThermalStressEngine.ThermalZone> zones = ThermalStressEngine.readAllThermalZones(shell);
            boolean bypassActive = ThermalStressEngine.readBypassChargingActive(shell);
            root.post(() -> {
                if (activeSubTab != 3) return;
                subContainer.removeAllViews();

                // 1. Thermal Limit Control (mi_thermald / sconfig / brightness cap)
                subContainer.addView(UiComponents.makeSectionTitle(ctx, p, "Термоконтроль и снятие лимитов"));
                LinearLayout tcBox = UiComponents.makeSurfaceSection(ctx, p);

                String daemonLine = String.format(
                        Locale.US,
                        "mi_thermald: %s · thermald: %s · sconfig: %d%s",
                        tState.miThermaldRunning ? "РАБОТАЕТ" : "ОСТАНОВЛЕН",
                        tState.thermaldRunning ? "РАБОТАЕТ" : "ОСТАНОВЛЕН",
                        tState.sconfig,
                        tState.boardTempC > 0f ? String.format(Locale.US, " · Плата: %.1f°C", tState.boardTempC) : ""
                );
                TextView statusTv = new TextView(ctx);
                statusTv.setText(daemonLine);
                statusTv.setTextColor(tState.inferredProfile == ThermalControlEngine.ThermalProfile.STOCK ? p.ok : p.warn);
                statusTv.setTextSize(11f);
                statusTv.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
                statusTv.setPadding(0, 0, 0, ThemeTokens.dp(ctx, 8));
                tcBox.addView(statusTv);

                TextView activeDesc = new TextView(ctx);
                activeDesc.setText("Режим: " + tState.inferredProfile.displayName + " — " + tState.inferredProfile.description);
                activeDesc.setTextColor(p.textSecondary);
                activeDesc.setTextSize(12f);
                activeDesc.setPadding(0, 0, 0, ThemeTokens.dp(ctx, 10));
                tcBox.addView(activeDesc);

                int gap = ThemeTokens.dp(ctx, 8);
                LinearLayout rowA = new LinearLayout(ctx);
                rowA.setOrientation(LinearLayout.HORIZONTAL);
                addThermalProfileBtn(rowA, ThermalControlEngine.ThermalProfile.STOCK, tState.inferredProfile, gap);
                addThermalProfileBtn(rowA, ThermalControlEngine.ThermalProfile.GAMING, tState.inferredProfile, 0);
                tcBox.addView(rowA);

                LinearLayout rowB = new LinearLayout(ctx);
                rowB.setOrientation(LinearLayout.HORIZONTAL);
                LinearLayout.LayoutParams rbLp = new LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
                rbLp.topMargin = gap;
                addThermalProfileBtn(rowB, ThermalControlEngine.ThermalProfile.NO_LIMITS, tState.inferredProfile, gap);
                addThermalProfileBtn(rowB, ThermalControlEngine.ThermalProfile.DISABLE_DAEMONS, tState.inferredProfile, 0);
                tcBox.addView(rowB, rbLp);

                TextView brightBtn = UiComponents.makeButton(ctx, p, "Снять термо-лимит яркости экрана", false, v -> {
                    executor.execute(() -> {
                        boolean ok = ThermalControlEngine.clearBrightnessThermalCap(RootShell.getInstance());
                        root.post(() -> Toast.makeText(ctx,
                                ok ? "Лимит яркости снят (thermal_max_brightness=0)" : "Узел недоступен",
                                Toast.LENGTH_SHORT).show());
                    });
                });
                LinearLayout.LayoutParams brLp = new LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
                brLp.topMargin = ThemeTokens.dp(ctx, 10);
                tcBox.addView(brightBtn, brLp);

                tcBox.addView(UiComponents.makeHairlineDivider(ctx, p));

                TextView guardTitle = new TextView(ctx);
                guardTitle.setText("Автозащита от перегрева (порог АКБ)");
                guardTitle.setTextColor(p.textPrimary);
                guardTitle.setTextSize(13f);
                guardTitle.setTypeface(ThemeTokens.uiFont(ctx, p, true));
                tcBox.addView(guardTitle);

                final TextView guardDesc = new TextView(ctx);
                guardDesc.setTextColor(p.textSecondary);
                guardDesc.setTextSize(11f);
                guardDesc.setTypeface(ThemeTokens.uiFont(ctx, p, false));
                guardDesc.setPadding(0, ThemeTokens.dp(ctx, 2), 0, ThemeTokens.dp(ctx, 8));
                int curLimit = prefs.getThermalSafetyBatteryLimitC();
                guardDesc.setText(formatGuardDescription(curLimit));
                tcBox.addView(guardDesc);

                int[] guardLimits = {0, 47, 50, 54};
                int guardIdx = 0;
                for (int i = 0; i < guardLimits.length; i++) {
                    if (guardLimits[i] == curLimit) {
                        guardIdx = i;
                        break;
                    }
                }
                UiComponents.SegmentedBar guardBar = new UiComponents.SegmentedBar(
                        ctx, p, new String[]{"Выкл", "47°C", "50°C", "54°C"}, guardIdx, idx -> {
                    int chosen = guardLimits[idx];
                    prefs.setThermalSafetyBatteryLimitC(chosen);
                    guardDesc.setText(formatGuardDescription(chosen));
                    Toast.makeText(ctx,
                            chosen == 0 ? "Автозащита выключена" : ("Автозащита: возврат в Сток при АКБ >= " + chosen + "°C"),
                            Toast.LENGTH_SHORT).show();
                });
                tcBox.addView(guardBar.root);

                subContainer.addView(tcBox);

                // 2. Power & Manual Bypass Charging card
                subContainer.addView(UiComponents.makeSectionTitle(ctx, p, "Питание и обходная зарядка"));
                LinearLayout powerBox = UiComponents.makeSurfaceSection(ctx, p);

                thermoPowerView = new TextView(ctx);
                thermoPowerView.setTextColor(p.textPrimary);
                thermoPowerView.setTextSize(13f);
                thermoPowerView.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
                thermoPowerView.setPadding(0, ThemeTokens.dp(ctx, 2), 0, ThemeTokens.dp(ctx, 8));
                if (latestSnapshot != null) {
                    renderPowerLine(thermoPowerView, latestSnapshot.battery);
                } else {
                    thermoPowerView.setText("Чтение питания...");
                }
                powerBox.addView(thermoPowerView);
                powerBox.addView(UiComponents.makeHairlineDivider(ctx, p));

                UiComponents.SwitchRow bypassRow = UiComponents.makeSwitchRow(
                        ctx, p,
                        "Обходная зарядка (Bypass)",
                        "Питание от кабеля без нагрева АКБ (от 20% заряда, input_suspend)",
                        bypassActive
                );
                bypassRow.toggle.setOnCheckedChangeListener((btn, checked) -> {
                    if (bindingBypassSwitch) return;
                    HardwareModels.BatteryThermalStatus bat = latestSnapshot != null ? latestSnapshot.battery : null;
                    executor.execute(() -> {
                        ThermalStressEngine.BypassResult res = ThermalStressEngine.setManualBypassCharging(
                                RootShell.getInstance(), checked, bat
                        );
                        root.post(() -> {
                            bindingBypassSwitch = true;
                            btn.setChecked(res.active);
                            bindingBypassSwitch = false;
                            Toast.makeText(ctx, res.message, Toast.LENGTH_LONG).show();
                        });
                    });
                });
                powerBox.addView(bypassRow.root);
                subContainer.addView(powerBox);

                // 3. CPU Stress / Throttling Test (30s)
                subContainer.addView(UiComponents.makeSectionTitle(ctx, p, "Стресс-тест CPU и троттлинг"));
                LinearLayout stressBox = UiComponents.makeSurfaceSection(ctx, p);

                stressLiveView = new TextView(ctx);
                stressLiveView.setTextColor(p.textSecondary);
                stressLiveView.setTextSize(12f);
                stressLiveView.setTypeface(Typeface.MONOSPACE);
                stressLiveView.setText("30-секундная многопоточная нагрузка CPU с замером падения частоты и пика температуры.");
                stressLiveView.setPadding(0, 0, 0, ThemeTokens.dp(ctx, 10));
                stressBox.addView(stressLiveView);

                boolean runningNow = activeStressSession != null && activeStressSession.isRunning();
                stressActionBtn = UiComponents.makeButton(
                        ctx, p,
                        runningNow ? "Остановить стресс-тест" : "Запустить стресс-тест (30 с)",
                        !runningNow,
                        v -> toggleStressTest()
                );
                stressBox.addView(stressActionBtn);
                subContainer.addView(stressBox);

                // 4. Live thermal sensors sorted hottest first
                LinearLayout zHeader = new LinearLayout(ctx);
                zHeader.setOrientation(LinearLayout.HORIZONTAL);
                zHeader.setGravity(Gravity.CENTER_VERTICAL);
                zHeader.setPadding(0, ThemeTokens.dp(ctx, 14), 0, ThemeTokens.dp(ctx, 6));

                TextView zTitle = new TextView(ctx);
                zTitle.setText("Датчики температуры (" + zones.size() + ")");
                zTitle.setTextColor(p.textMuted);
                zTitle.setTextSize(12f);
                zTitle.setTypeface(Typeface.DEFAULT_BOLD);
                zHeader.addView(zTitle, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

                TextView refreshBtn = UiComponents.makeButton(ctx, p, "Обновить", false, v -> reloadActiveSubTab());
                zHeader.addView(refreshBtn);
                subContainer.addView(zHeader);

                LinearLayout listBox = UiComponents.makeSurfaceSection(ctx, p);
                if (zones.isEmpty()) {
                    TextView empty = new TextView(ctx);
                    empty.setText("Датчики thermal_zone не прочитаны.");
                    empty.setTextColor(p.textSecondary);
                    listBox.addView(empty);
                } else {
                    int maxShow = Math.min(24, zones.size());
                    for (int i = 0; i < maxShow; i++) {
                        ThermalStressEngine.ThermalZone z = zones.get(i);
                        LinearLayout row = new LinearLayout(ctx);
                        row.setOrientation(LinearLayout.HORIZONTAL);
                        row.setGravity(Gravity.CENTER_VERTICAL);
                        row.setPadding(0, ThemeTokens.dp(ctx, 5), 0, ThemeTokens.dp(ctx, 5));

                        TextView nameTv = new TextView(ctx);
                        nameTv.setText(z.name);
                        nameTv.setTextColor(p.textPrimary);
                        nameTv.setTextSize(12f);
                        nameTv.setTypeface(Typeface.MONOSPACE);
                        row.addView(nameTv, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

                        TextView valTv = new TextView(ctx);
                        valTv.setText(String.format(Locale.US, "%.1f°C", z.tempC));
                        valTv.setTextSize(13f);
                        valTv.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
                        valTv.setTextColor(z.tempC >= 75f ? p.danger : (z.tempC >= 55f ? p.warn : p.ok));
                        row.addView(valTv);

                        listBox.addView(row);
                        if (i < maxShow - 1) {
                            View div = new View(ctx);
                            div.setBackgroundColor(p.border);
                            listBox.addView(div, new LinearLayout.LayoutParams(
                                    LinearLayout.LayoutParams.MATCH_PARENT, Math.max(1, ThemeTokens.dp(ctx, 1))));
                        }
                    }
                }
                subContainer.addView(listBox);
            });
        });
    }

    private void addThermalProfileBtn(
            LinearLayout row,
            ThermalControlEngine.ThermalProfile profile,
            ThermalControlEngine.ThermalProfile current,
            int rightMargin) {
        boolean active = (profile == current);
        TextView btn = UiComponents.makeButton(ctx, p, profile.displayName, active, v -> {
            executor.execute(() -> {
                ThermalControlEngine.ApplyResult res = ThermalControlEngine.applyProfile(RootShell.getInstance(), profile);
                root.post(() -> {
                    if (res.success && thermalCallback != null) {
                        thermalCallback.onThermalProfileApplied(res.profile);
                    }
                    Toast.makeText(ctx, res.message, Toast.LENGTH_LONG).show();
                    reloadActiveSubTab();
                });
            });
        });
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        lp.rightMargin = rightMargin;
        row.addView(btn, lp);
    }

    private void renderPowerLine(TextView tv, HardwareModels.BatteryThermalStatus bat) {
        if (bat == null) return;
        String src = bat.pluggedIn ? (bat.charging ? "Зарядка" : "От сети / Bypass") : "От батареи";
        tv.setText(String.format(
                Locale.US,
                "%d%% · %.1f°C · %.2f В · %+d mA · %+.1f Вт\nСтатус: %s",
                bat.levelPct, bat.batteryTempC, bat.voltageV, bat.currentMa, bat.watts, src
        ));
    }

    private void toggleStressTest() {
        if (activeStressSession != null && activeStressSession.isRunning()) {
            activeStressSession.cancel();
            activeStressSession = null;
            if (stressActionBtn != null) {
                stressActionBtn.setText("Запустить стресс-тест (30 с)");
            }
            return;
        }
        int threads = Math.max(4, Math.min(8, Runtime.getRuntime().availableProcessors()));
        if (stressActionBtn != null) {
            stressActionBtn.setText("Остановить стресс-тест");
        }
        if (stressLiveView != null) {
            stressLiveView.setTextColor(p.accent);
            stressLiveView.setText("Запуск " + threads + " потоков CPU...");
        }
        activeStressSession = ThermalStressEngine.startCpuStress(
                RootShell.getInstance(),
                STRESS_DURATION_SEC,
                threads,
                new ThermalStressEngine.StressListener() {
                    @Override
                    public void onSample(ThermalStressEngine.StressSample sample, ThermalStressEngine.StressSummary running) {
                        root.post(() -> {
                            if (stressLiveView != null) {
                                stressLiveView.setTextColor(running.throttleDropPct >= 20 ? p.danger : p.accent);
                                stressLiveView.setText(String.format(
                                        Locale.US,
                                        "Прогресс: %d / %d с\nЧастота: %d MHz (старт %d · мин %d)\nCPU: %.1f°C (пик %.1f°C) · Троттлинг: %d%%",
                                        sample.elapsedSec, STRESS_DURATION_SEC,
                                        sample.peakCpuMhz, running.initialMhz, running.minMhz,
                                        sample.cpuTempC, running.peakTempC, running.throttleDropPct
                                ));
                            }
                        });
                    }

                    @Override
                    public void onComplete(ThermalStressEngine.StressSummary sum, boolean cancelled) {
                        root.post(() -> {
                            activeStressSession = null;
                            if (stressActionBtn != null) {
                                stressActionBtn.setText("Запустить стресс-тест (30 с)");
                            }
                            if (stressLiveView != null) {
                                stressLiveView.setTextColor(sum.throttleDropPct >= 20 ? p.danger : (sum.throttleDropPct >= 8 ? p.warn : p.ok));
                                stressLiveView.setText(String.format(
                                        Locale.US,
                                        "%s: %s\nСтарт %d MHz -> Удержание %d MHz (падение %d%%)\nТемп CPU: %.1f°C -> пик %.1f°C (%d замеров)",
                                        cancelled ? "Остановлено" : "Итог теста",
                                        sum.verdict,
                                        sum.initialMhz, sum.sustainedMhz, sum.throttleDropPct,
                                        sum.startTempC, sum.peakTempC, sum.sampleCount
                                ));
                            }
                        });
                    }
                }
        );
    }

    private void loadKernelTweaksTab() {
        executor.execute(() -> {
            RootShell shell = RootShell.getInstance();
            SystemTweaksEngine.TweaksState st = SystemTweaksEngine.readState(shell);
            StorageMemoryTouchEngine.TuningState flashSt = StorageMemoryTouchEngine.readState(shell);
            ExperimentalTweaksEngine.ExperimentalState expSt = ExperimentalTweaksEngine.readState(shell);
            root.post(() -> {
                if (activeSubTab != 4) return;
                subContainer.removeAllViews();

                int gap = ThemeTokens.dp(ctx, 8);

                // 1. UFS 4.0 Flash Controller Status & 1-Tap Turbo
                if (!flashSt.ufsDir.isEmpty()) {
                    subContainer.addView(UiComponents.makeSectionTitle(ctx, p, "Флеш-память UFS (контроллер и кэш)"));
                    LinearLayout ufsBox = UiComponents.makeSurfaceSection(ctx, p);

                    TextView ufsHdr = new TextView(ctx);
                    ufsHdr.setText(String.format(
                            Locale.US,
                            "UFS: %d / %d MHz · SLC WriteBooster: %d%% · %s",
                            flashSt.ufsCurMhz, flashSt.ufsMaxMhz, flashSt.ufsWbAvailPct, flashSt.formatUfsHealthLabel()
                    ));
                    ufsHdr.setTextColor(flashSt.isUfsTurboActive() ? p.warn : p.ok);
                    ufsHdr.setTextSize(11f);
                    ufsHdr.setTypeface(ThemeTokens.monoFont(ctx, true));
                    ufsHdr.setPadding(0, 0, 0, ThemeTokens.dp(ctx, 8));
                    ufsBox.addView(ufsHdr);

                    LinearLayout ufsPresetRow = new LinearLayout(ctx);
                    ufsPresetRow.setOrientation(LinearLayout.HORIZONTAL);
                    TextView turboBtn = UiComponents.makeButton(ctx, p, "Турбо UFS (Макс)", flashSt.isUfsTurboActive(), v -> {
                        executor.execute(() -> {
                            StorageMemoryTouchEngine.ActionResult res = StorageMemoryTouchEngine.applyUfsTurboPreset(
                                    RootShell.getInstance(), flashSt.ufsDir, flashSt.f2fsDir, st.blockDevicePath, true);
                            root.post(() -> {
                                Toast.makeText(ctx, res.message, Toast.LENGTH_LONG).show();
                                reloadActiveSubTab();
                            });
                        });
                    });
                    LinearLayout.LayoutParams tLp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
                    tLp.rightMargin = gap;
                    ufsPresetRow.addView(turboBtn, tLp);

                    TextView stockUfsBtn = UiComponents.makeButton(ctx, p, "Сток UFS", !flashSt.isUfsTurboActive(), v -> {
                        executor.execute(() -> {
                            StorageMemoryTouchEngine.ActionResult res = StorageMemoryTouchEngine.applyUfsTurboPreset(
                                    RootShell.getInstance(), flashSt.ufsDir, flashSt.f2fsDir, st.blockDevicePath, false);
                            root.post(() -> {
                                Toast.makeText(ctx, res.message, Toast.LENGTH_LONG).show();
                                reloadActiveSubTab();
                            });
                        });
                    });
                    ufsPresetRow.addView(stockUfsBtn, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
                    ufsBox.addView(ufsPresetRow);

                    ufsBox.addView(UiComponents.makeHairlineDivider(ctx, p));

                    UiComponents.SwitchRow clkScaleSw = UiComponents.makeSwitchRow(
                            ctx, p,
                            "UFS Clock Scaling (экономия шины)",
                            "ВЫКЛ фиксирует контроллер флеш-памяти на максимальной частоте (" + flashSt.ufsMaxMhz + " MHz)",
                            flashSt.ufsClkScale
                    );
                    clkScaleSw.toggle.setOnCheckedChangeListener((b, checked) -> executor.execute(() -> {
                        boolean ok = StorageMemoryTouchEngine.setUfsClkScale(RootShell.getInstance(), flashSt.ufsDir, checked);
                        root.post(() -> Toast.makeText(ctx, ok ? "clkscale_enable = " + (checked ? 1 : 0) : "Ошибка записи UFS", Toast.LENGTH_SHORT).show());
                    }));
                    ufsBox.addView(clkScaleSw.root);

                    UiComponents.SwitchRow clkGateSw = UiComponents.makeSwitchRow(
                            ctx, p,
                            "UFS Clock Gating (усыпление такта)",
                            "ВЫКЛ убирает задержку пробуждения контроллера флеш-памяти",
                            flashSt.ufsClkGate
                    );
                    clkGateSw.toggle.setOnCheckedChangeListener((b, checked) -> executor.execute(() -> {
                        boolean ok = StorageMemoryTouchEngine.setUfsClkGate(RootShell.getInstance(), flashSt.ufsDir, checked);
                        root.post(() -> Toast.makeText(ctx, ok ? "clkgate_enable = " + (checked ? 1 : 0) : "Ошибка записи UFS", Toast.LENGTH_SHORT).show());
                    }));
                    ufsBox.addView(clkGateSw.root);

                    addExpLabel(ufsBox, "UFS Auto-Hibern8 (микросон шины, 0 = мгновенный отклик): " + flashSt.ufsAutoHibern8Us + " мкс");
                    int[] ahVals = {0, 2000, 5000, 10000};
                    UiComponents.SegmentedBar ahBar = new UiComponents.SegmentedBar(
                            ctx, p, new String[]{"0 Выкл", "2мс Сток", "5мс", "10мс"}, findNearestIdx(ahVals, flashSt.ufsAutoHibern8Us), idx -> {
                        int us = ahVals[idx];
                        executor.execute(() -> {
                            boolean ok = StorageMemoryTouchEngine.setUfsAutoHibern8(RootShell.getInstance(), flashSt.ufsDir, us);
                            root.post(() -> Toast.makeText(ctx, ok ? "auto_hibern8 = " + us + " мкс" : "Ошибка UFS", Toast.LENGTH_SHORT).show());
                        });
                    });
                    ufsBox.addView(ahBar.root);
                    ufsBox.addView(UiComponents.makeHairlineDivider(ctx, p));

                    UiComponents.SwitchRow wbSw = UiComponents.makeSwitchRow(
                            ctx, p,
                            "UFS WriteBooster (SLC турбо-кэш)",
                            "Быстрая запись через выделенный SLC-буфер флеш-памяти (рекомендуется ВКЛ)",
                            flashSt.ufsWbOn
                    );
                    wbSw.toggle.setOnCheckedChangeListener((b, checked) -> executor.execute(() -> {
                        boolean ok = StorageMemoryTouchEngine.setUfsWriteBooster(RootShell.getInstance(), flashSt.ufsDir, checked);
                        root.post(() -> Toast.makeText(ctx, ok ? "WriteBooster: " + (checked ? "ВКЛ" : "ВЫКЛ") : "Ошибка UFS", Toast.LENGTH_SHORT).show());
                    }));
                    ufsBox.addView(wbSw.root);

                    UiComponents.SwitchRow wbFlushSw = UiComponents.makeSwitchRow(
                            ctx, p,
                            "Ускоренный сброс SLC WriteBooster",
                            "Проактивно освобождает турбо-кэш записи в простое (enable_wb_buf_flush)",
                            flashSt.ufsWbFlushEn
                    );
                    wbFlushSw.toggle.setOnCheckedChangeListener((b, checked) -> executor.execute(() -> {
                        boolean ok = StorageMemoryTouchEngine.setUfsWbBufFlush(RootShell.getInstance(), flashSt.ufsDir, checked);
                        root.post(() -> Toast.makeText(ctx, ok ? "wb_buf_flush: " + (checked ? "ВКЛ" : "ВЫКЛ") : "Ошибка UFS", Toast.LENGTH_SHORT).show());
                    }));
                    ufsBox.addView(wbFlushSw.root);
                    subContainer.addView(ufsBox);
                }

                // 2. F2FS /data Filesystem Tuning
                if (!flashSt.f2fsDir.isEmpty()) {
                    subContainer.addView(UiComponents.makeSectionTitle(ctx, p, "Файловая система F2FS (/data)"));
                    LinearLayout f2Box = UiComponents.makeSurfaceSection(ctx, p);

                    addExpLabel(f2Box, "Сборка мусора F2FS (gc_urgent): " + flashSt.f2fsGcUrgent);
                    int gcIdx = Math.max(0, Math.min(2, flashSt.f2fsGcUrgent));
                    UiComponents.SegmentedBar gcBar = new UiComponents.SegmentedBar(
                            ctx, p, new String[]{"0 Авто", "1 Срочная", "2 Фон"}, gcIdx, idx -> executor.execute(() -> {
                        boolean ok = StorageMemoryTouchEngine.setF2fsGcUrgent(RootShell.getInstance(), flashSt.f2fsDir, idx);
                        root.post(() -> Toast.makeText(ctx, ok ? "F2FS gc_urgent = " + idx : "Ошибка записи F2FS", Toast.LENGTH_SHORT).show());
                    }));
                    f2Box.addView(gcBar.root);

                    addExpLabel(f2Box, "Пакетный TRIM (discard_granularity, выше = меньше износ): " + flashSt.f2fsDiscardGranularity + " бл.");
                    int[] dgVals = {1, 16, 64};
                    UiComponents.SegmentedBar dgBar = new UiComponents.SegmentedBar(
                            ctx, p, new String[]{"1 (4КБ)", "16 Сток", "64 Ресурс"}, findNearestIdx(dgVals, flashSt.f2fsDiscardGranularity), idx -> {
                        int val = dgVals[idx];
                        executor.execute(() -> {
                            boolean ok = StorageMemoryTouchEngine.setF2fsDiscardGranularity(RootShell.getInstance(), flashSt.f2fsDir, val);
                            root.post(() -> Toast.makeText(ctx, ok ? "discard_granularity = " + val : "Ошибка F2FS", Toast.LENGTH_SHORT).show());
                        });
                    });
                    f2Box.addView(dgBar.root);

                    addExpLabel(f2Box, "Интервал checkpoint F2FS (cp_interval): " + flashSt.f2fsCpIntervalSec + " с");
                    int[] cpVals = {30, 60, 120};
                    UiComponents.SegmentedBar cpBar = new UiComponents.SegmentedBar(
                            ctx, p, new String[]{"30с Сток", "60с", "120с"}, findNearestIdx(cpVals, flashSt.f2fsCpIntervalSec), idx -> {
                        int val = cpVals[idx];
                        executor.execute(() -> {
                            boolean ok = StorageMemoryTouchEngine.setF2fsCpInterval(RootShell.getInstance(), flashSt.f2fsDir, val);
                            root.post(() -> Toast.makeText(ctx, ok ? "F2FS cp_interval = " + val + "с" : "Ошибка F2FS", Toast.LENGTH_SHORT).show());
                        });
                    });
                    f2Box.addView(cpBar.root);
                    subContainer.addView(f2Box);
                }

                // 3. Block I/O Queue & Maintenance (TRIM + ART)
                if (!st.blockDevicePath.isEmpty()) {
                    subContainer.addView(UiComponents.makeSectionTitle(ctx, p, "Очередь blk-mq (" + st.blockDevicePath + ") и TRIM"));
                    LinearLayout ioBox = UiComponents.makeSurfaceSection(ctx, p);

                    TextView ioBtn = UiComponents.makeButton(ctx, p, "I/O планировщик: " + st.activeIoScheduler, false, v -> {
                        if (st.availableIoSchedulers.isEmpty()) return;
                        String[] arr = st.availableIoSchedulers.toArray(new String[0]);
                        new AlertDialog.Builder(ctx)
                                .setTitle("I/O планировщик · " + st.blockDevicePath)
                                .setItems(arr, (d, which) -> {
                                    String chosen = arr[which];
                                    executor.execute(() -> {
                                        boolean ok = SystemTweaksEngine.setIoScheduler(RootShell.getInstance(), st.blockDevicePath, chosen);
                                        root.post(() -> {
                                            Toast.makeText(ctx, ok ? "I/O: " + chosen : "Ошибка записи I/O", Toast.LENGTH_SHORT).show();
                                            reloadActiveSubTab();
                                        });
                                    });
                                })
                                .show();
                    });
                    ioBox.addView(ioBtn);

                    addExpLabel(ioBox, "Упреждающее чтение (read_ahead_kb): " + st.readAheadKb + " КБ");
                    int[] raVals = {128, 256, 512, 1024, 2048};
                    UiComponents.SegmentedBar raBar = new UiComponents.SegmentedBar(
                            ctx, p, new String[]{"128", "256", "512", "1024", "2048"}, findNearestIdx(raVals, st.readAheadKb), idx -> {
                        int targetKb = raVals[idx];
                        executor.execute(() -> {
                            boolean ok = SystemTweaksEngine.setReadAheadKb(RootShell.getInstance(), st.blockDevicePath, targetKb);
                            root.post(() -> Toast.makeText(ctx, ok ? "Read-ahead: " + targetKb + " КБ" : "Ошибка записи", Toast.LENGTH_SHORT).show());
                        });
                    });
                    ioBox.addView(raBar.root);

                    addExpLabel(ioBox, "I/O CPU Affinity (rq_affinity, 2 = ядро-инициатор): " + flashSt.blockRqAffinity);
                    int rqIdx = Math.max(0, Math.min(2, flashSt.blockRqAffinity));
                    UiComponents.SegmentedBar rqBar = new UiComponents.SegmentedBar(
                            ctx, p, new String[]{"0 Выкл", "1 Сток", "2 Макс"}, rqIdx, idx -> executor.execute(() -> {
                        boolean ok = StorageMemoryTouchEngine.setBlockRqAffinity(RootShell.getInstance(), st.blockDevicePath, idx);
                        root.post(() -> Toast.makeText(ctx, ok ? "rq_affinity = " + idx : "Ошибка записи", Toast.LENGTH_SHORT).show());
                    }));
                    ioBox.addView(rqBar.root);

                    addExpLabel(ioBox, "Глубина очереди (nr_requests): " + flashSt.blockNrRequests);
                    int[] nrVals = {32, 63, 128};
                    UiComponents.SegmentedBar nrBar = new UiComponents.SegmentedBar(
                            ctx, p, new String[]{"32", "63 Сток", "128"}, findNearestIdx(nrVals, flashSt.blockNrRequests), idx -> {
                        int depth = nrVals[idx];
                        executor.execute(() -> {
                            boolean ok = StorageMemoryTouchEngine.setBlockNrRequests(RootShell.getInstance(), st.blockDevicePath, depth);
                            root.post(() -> Toast.makeText(ctx, ok ? "nr_requests = " + depth : "Ошибка записи", Toast.LENGTH_SHORT).show());
                        });
                    });
                    ioBox.addView(nrBar.root);

                    ioBox.addView(UiComponents.makeHairlineDivider(ctx, p));

                    UiComponents.SwitchRow ioStatRow = UiComponents.makeSwitchRow(
                            ctx, p,
                            "Block I/O Stats",
                            "ВЫКЛ убирает подсчёт статистики диска на каждый запрос",
                            expSt.blockIoStats
                    );
                    ioStatRow.toggle.setOnCheckedChangeListener((b, checked) -> executor.execute(() -> {
                        boolean ok = ExperimentalTweaksEngine.setBlockIoStats(RootShell.getInstance(), st.blockDevicePath, checked);
                        root.post(() -> Toast.makeText(ctx, ok ? "iostats = " + (checked ? 1 : 0) : "Ошибка", Toast.LENGTH_SHORT).show());
                    }));
                    ioBox.addView(ioStatRow.root);

                    LinearLayout maintRow = new LinearLayout(ctx);
                    maintRow.setOrientation(LinearLayout.HORIZONTAL);
                    LinearLayout.LayoutParams mLp = new LinearLayout.LayoutParams(
                            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
                    mLp.topMargin = ThemeTokens.dp(ctx, 8);

                    TextView trimBtn = UiComponents.makeButton(ctx, p, "UFS TRIM", true, v -> {
                        v.setEnabled(false);
                        Toast.makeText(ctx, "Выполнение sm fstrim...", Toast.LENGTH_SHORT).show();
                        executor.execute(() -> {
                            ExperimentalTweaksEngine.ActionResult res = ExperimentalTweaksEngine.runFstrim(RootShell.getInstance());
                            root.post(() -> {
                                v.setEnabled(true);
                                Toast.makeText(ctx, res.message, Toast.LENGTH_LONG).show();
                            });
                        });
                    });
                    LinearLayout.LayoutParams trLp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
                    trLp.rightMargin = gap;
                    maintRow.addView(trimBtn, trLp);

                    TextView dexBtn = UiComponents.makeButton(ctx, p, "ART Dexopt", false, v -> {
                        v.setEnabled(false);
                        Toast.makeText(ctx, "Запуск bg-dexopt-job (оптимизация приложений)...", Toast.LENGTH_SHORT).show();
                        executor.execute(() -> {
                            StorageMemoryTouchEngine.ActionResult res = StorageMemoryTouchEngine.runBgDexopt(RootShell.getInstance());
                            root.post(() -> {
                                v.setEnabled(true);
                                Toast.makeText(ctx, res.message, Toast.LENGTH_LONG).show();
                            });
                        });
                    });
                    maintRow.addView(dexBtn, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
                    ioBox.addView(maintRow, mLp);
                    subContainer.addView(ioBox);
                }

                // 4. Animations + TCP + FPSGO
                subContainer.addView(UiComponents.makeSectionTitle(ctx, p, "Анимации, сеть TCP и FPSGO"));
                LinearLayout sysBox = UiComponents.makeSurfaceSection(ctx, p);

                addExpLabel(sysBox, "Скорость анимаций интерфейса Android");
                float[] scales = {0.0f, 0.5f, 0.75f, 1.0f};
                int animIdx = 3;
                for (int i = 0; i < scales.length; i++) {
                    if (Math.abs(st.animScale - scales[i]) <= 0.1f) {
                        animIdx = i;
                        break;
                    }
                }
                UiComponents.SegmentedBar animBar = new UiComponents.SegmentedBar(
                        ctx, p, new String[]{"0.0x", "0.5x", "0.75x", "1.0x"}, animIdx, idx -> {
                    float target = scales[idx];
                    executor.execute(() -> {
                        boolean ok = SystemTweaksEngine.setAnimationScale(RootShell.getInstance(), target);
                        root.post(() -> Toast.makeText(ctx,
                                ok ? "Масштаб анимаций: " + target + "x" : "Ошибка записи настроек",
                                Toast.LENGTH_SHORT).show());
                    });
                });
                sysBox.addView(animBar.root);

                if (!st.availableTcp.isEmpty()) {
                    sysBox.addView(UiComponents.makeHairlineDivider(ctx, p));
                    TextView tcpBtn = UiComponents.makeButton(ctx, p, "TCP Congestion: " + st.activeTcp, false, v -> {
                        String[] arr = st.availableTcp.toArray(new String[0]);
                        new AlertDialog.Builder(ctx)
                                .setTitle("TCP алгоритм контроля перегрузок")
                                .setItems(arr, (d, which) -> {
                                    String chosen = arr[which];
                                    executor.execute(() -> {
                                        boolean ok = SystemTweaksEngine.setTcpCongestion(RootShell.getInstance(), chosen);
                                        root.post(() -> {
                                            Toast.makeText(ctx, ok ? "TCP: " + chosen : "Ошибка записи TCP", Toast.LENGTH_SHORT).show();
                                            reloadActiveSubTab();
                                        });
                                    });
                                })
                                .show();
                    });
                    sysBox.addView(tcpBtn);
                }

                if (st.hasFpsgo) {
                    sysBox.addView(UiComponents.makeHairlineDivider(ctx, p));
                    UiComponents.SwitchRow fpsgoRow = UiComponents.makeSwitchRow(
                            ctx, p,
                            "MediaTek FPSGO (стабилизатор кадров)",
                            "Ядерный планировщик кадров /sys/kernel/fpsgo/common/fpsgo_enable",
                            st.fpsgoEnabled
                    );
                    fpsgoRow.toggle.setOnCheckedChangeListener((b, checked) -> executor.execute(() -> {
                        boolean ok = SystemTweaksEngine.setFpsgoEnabled(RootShell.getInstance(), checked);
                        root.post(() -> Toast.makeText(ctx,
                                ok ? ("FPSGO: " + (checked ? "ВКЛ" : "ВЫКЛ")) : "Ошибка записи FPSGO",
                                Toast.LENGTH_SHORT).show());
                    }));
                    sysBox.addView(fpsgoRow.root);
                }
                subContainer.addView(sysBox);
            });
        });
    }

    private String formatGuardDescription(int batLimitC) {
        if (batLimitC <= 0) {
            return "Выключено — профиль держится постоянно (аппаратный отсекатель ядра ~119°C всегда активен)";
        }
        return "Вернёт Сток при АКБ >= " + batLimitC + "°C или CPU >= 96°C (аппаратный отсекатель 119°C всегда активен)";
    }

    private void loadExperimentalTab() {
        executor.execute(() -> {
            RootShell shell = RootShell.getInstance();
            ExperimentalTweaksEngine.ExperimentalState st = ExperimentalTweaksEngine.readState(shell);
            StorageMemoryTouchEngine.TuningState smt = StorageMemoryTouchEngine.readState(shell);
            root.post(() -> {
                if (activeSubTab != 5) return;
                subContainer.removeAllViews();

                subContainer.addView(UiComponents.makeNoticeBanner(
                        ctx, p,
                        "[EXP] Экспериментальные функции ядра (только текущая сессия, сбрасываются после перезагрузки). Подробное описание — во вкладке «Справка».",
                        true
                ));

                // Top actions row: Open manual + Reset all
                LinearLayout topActions = new LinearLayout(ctx);
                topActions.setOrientation(LinearLayout.HORIZONTAL);
                int gap = ThemeTokens.dp(ctx, 8);

                TextView docBtn = UiComponents.makeButton(ctx, p, "Справка [EXP]", false, v -> {
                    if (thermalCallback != null) {
                        thermalCallback.onOpenExperimentalManual();
                    }
                });
                LinearLayout.LayoutParams dLp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
                dLp.rightMargin = gap;
                topActions.addView(docBtn, dLp);

                long lowestDvfsrc = st.dvfsrcAvailFreqsHz.isEmpty() ? 0L : st.dvfsrcAvailFreqsHz.get(0);
                TextView resetBtn = UiComponents.makeButton(ctx, p, "Сбросить всё", true, v -> {
                    executor.execute(() -> {
                        ExperimentalTweaksEngine.ActionResult res = ExperimentalTweaksEngine.resetAllToStock(
                                RootShell.getInstance(), st.blockDevPath, lowestDvfsrc);
                        StorageMemoryTouchEngine.applyTouchTurboPreset(RootShell.getInstance(), false);
                        StorageMemoryTouchEngine.applyUfsTurboPreset(
                                RootShell.getInstance(), smt.ufsDir, smt.f2fsDir, smt.blockDevPath, false);
                        root.post(() -> {
                            if (res.success) {
                                sessionThermalHalOverride = false;
                                sessionFixedPerfMode = false;
                                sessionDisableHwOverlays = false;
                            }
                            Toast.makeText(ctx, res.message, Toast.LENGTH_LONG).show();
                            reloadActiveSubTab();
                        });
                    });
                });
                topActions.addView(resetBtn, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
                subContainer.addView(topActions);

                // 0. Touch Boost & Screen Responsiveness
                subContainer.addView(UiComponents.makeSectionTitle(ctx, p, "Тач-буст и отклик экрана"));
                LinearLayout touchBox = UiComponents.makeSurfaceSection(ctx, p);

                TextView touchHdr = new TextView(ctx);
                touchHdr.setText(String.format(
                        Locale.US,
                        "touch_boost: %s · touch uclamp: %d%% · disp: %d%% · long_press: %dмс",
                        smt.touchBoostDaemonRunning ? "RUN" : "OFF",
                        smt.touchUclampMinPct, smt.displayUclampMinPct, smt.longPressTimeoutMs
                ));
                touchHdr.setTextColor(smt.isTouchTurboActive() ? p.accent : p.textSecondary);
                touchHdr.setTextSize(10.5f);
                touchHdr.setTypeface(ThemeTokens.monoFont(ctx, true));
                touchHdr.setPadding(0, 0, 0, ThemeTokens.dp(ctx, 8));
                touchBox.addView(touchHdr);

                LinearLayout touchPresetRow = new LinearLayout(ctx);
                touchPresetRow.setOrientation(LinearLayout.HORIZONTAL);
                TextView tOnBtn = UiComponents.makeButton(ctx, p, "Турбо-тач (ВКЛ)", smt.isTouchTurboActive(), v -> {
                    executor.execute(() -> {
                        StorageMemoryTouchEngine.ActionResult res = StorageMemoryTouchEngine.applyTouchTurboPreset(RootShell.getInstance(), true);
                        root.post(() -> {
                            Toast.makeText(ctx, res.message, Toast.LENGTH_LONG).show();
                            reloadActiveSubTab();
                        });
                    });
                });
                LinearLayout.LayoutParams toLp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
                toLp.rightMargin = gap;
                touchPresetRow.addView(tOnBtn, toLp);

                TextView tOffBtn = UiComponents.makeButton(ctx, p, "Сток тача", !smt.isTouchTurboActive(), v -> {
                    executor.execute(() -> {
                        StorageMemoryTouchEngine.ActionResult res = StorageMemoryTouchEngine.applyTouchTurboPreset(RootShell.getInstance(), false);
                        root.post(() -> {
                            Toast.makeText(ctx, res.message, Toast.LENGTH_SHORT).show();
                            reloadActiveSubTab();
                        });
                    });
                });
                touchPresetRow.addView(tOffBtn, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
                touchBox.addView(touchPresetRow);
                touchBox.addView(UiComponents.makeHairlineDivider(ctx, p));

                if (smt.hasTouchUclamp) {
                    addExpLabel(touchBox, "Touch cgroup uclamp.min (буст обработки касаний): " + smt.touchUclampMinPct + "%");
                    int[] tuVals = {0, 20, 40, 60};
                    UiComponents.SegmentedBar tuBar = new UiComponents.SegmentedBar(
                            ctx, p, new String[]{"0% Сток", "20%", "40%", "60%"}, findNearestIdx(tuVals, smt.touchUclampMinPct), idx -> {
                        int pct = tuVals[idx];
                        executor.execute(() -> {
                            boolean ok = StorageMemoryTouchEngine.setTouchUclampMin(RootShell.getInstance(), pct);
                            root.post(() -> Toast.makeText(ctx, ok ? "touch uclamp.min = " + pct + "%" : "Ошибка uclamp", Toast.LENGTH_SHORT).show());
                        });
                    });
                    touchBox.addView(tuBar.root);

                    UiComponents.SwitchRow tLatSw = UiComponents.makeSwitchRow(
                            ctx, p,
                            "Touch Latency Sensitive",
                            "Мгновенный вывод ядер из сна при касании экрана (/dev/cpuctl/touch)",
                            smt.touchLatencySensitive
                    );
                    tLatSw.toggle.setOnCheckedChangeListener((b, checked) -> executor.execute(() -> {
                        boolean ok = StorageMemoryTouchEngine.setTouchLatencySensitive(RootShell.getInstance(), checked);
                        root.post(() -> Toast.makeText(ctx, ok ? "touch latency: " + (checked ? "ВКЛ" : "ВЫКЛ") : "Ошибка", Toast.LENGTH_SHORT).show());
                    }));
                    touchBox.addView(tLatSw.root);
                }

                if (smt.hasDisplayUclamp) {
                    touchBox.addView(UiComponents.makeHairlineDivider(ctx, p));
                    addExpLabel(touchBox, "Display / SurfaceFlinger uclamp.min (отклик кадра): " + smt.displayUclampMinPct + "%");
                    int[] duVals = {0, 15, 25, 45};
                    UiComponents.SegmentedBar duBar = new UiComponents.SegmentedBar(
                            ctx, p, new String[]{"0% Сток", "15%", "25%", "45%"}, findNearestIdx(duVals, smt.displayUclampMinPct), idx -> {
                        int pct = duVals[idx];
                        executor.execute(() -> {
                            boolean ok = StorageMemoryTouchEngine.setDisplayUclampMin(RootShell.getInstance(), pct);
                            root.post(() -> Toast.makeText(ctx, ok ? "display uclamp.min = " + pct + "%" : "Ошибка", Toast.LENGTH_SHORT).show());
                        });
                    });
                    touchBox.addView(duBar.root);

                    UiComponents.SwitchRow dLatSw = UiComponents.makeSwitchRow(
                            ctx, p,
                            "Display Latency Sensitive",
                            "Приоритет отрисовки кадра сразу после касания (/dev/cpuctl/display)",
                            smt.displayLatencySensitive
                    );
                    dLatSw.toggle.setOnCheckedChangeListener((b, checked) -> executor.execute(() -> {
                        boolean ok = StorageMemoryTouchEngine.setDisplayLatencySensitive(RootShell.getInstance(), checked);
                        root.post(() -> Toast.makeText(ctx, ok ? "display latency: " + (checked ? "ВКЛ" : "ВЫКЛ") : "Ошибка", Toast.LENGTH_SHORT).show());
                    }));
                    touchBox.addView(dLatSw.root);
                }

                touchBox.addView(UiComponents.makeHairlineDivider(ctx, p));
                UiComponents.SwitchRow speedTouchSw = UiComponents.makeSwitchRow(
                        ctx, p,
                        "HyperOS Speed Touch (cloud_turbo_sched)",
                        "Ускоренный планировщик касаний прошивки Xiaomi/HyperOS",
                        smt.miSpeedTouch
                );
                speedTouchSw.toggle.setOnCheckedChangeListener((b, checked) -> executor.execute(() -> {
                    boolean ok = StorageMemoryTouchEngine.setMiSpeedTouch(RootShell.getInstance(), checked);
                    root.post(() -> Toast.makeText(ctx, ok ? "Speed Touch: " + (checked ? "ВКЛ" : "ВЫКЛ") : "Ошибка", Toast.LENGTH_SHORT).show());
                }));
                touchBox.addView(speedTouchSw.root);

                if (smt.hasTouchDev) {
                    UiComponents.SwitchRow dozeSw = UiComponents.makeSwitchRow(
                            ctx, p,
                            "Touch Doze (экономия контроллера тача)",
                            "ВЫКЛ не даёт контроллеру сенсора засыпать между касаниями (touch_doze_analysis)",
                            smt.touchDozeAnalysis
                    );
                    dozeSw.toggle.setOnCheckedChangeListener((b, checked) -> executor.execute(() -> {
                        boolean ok = StorageMemoryTouchEngine.setTouchDozeAnalysis(RootShell.getInstance(), checked);
                        root.post(() -> Toast.makeText(ctx, ok ? "touch_doze = " + (checked ? 1 : 0) : "Ошибка", Toast.LENGTH_SHORT).show());
                    }));
                    touchBox.addView(dozeSw.root);
                }

                addExpLabel(touchBox, "Задержка долгого нажатия (long_press_timeout): " + smt.longPressTimeoutMs + " мс");
                int[] lpVals = {200, 250, 300, 400};
                UiComponents.SegmentedBar lpBar = new UiComponents.SegmentedBar(
                        ctx, p, new String[]{"200мс", "250мс", "300мс", "400 Сток"}, findNearestIdx(lpVals, smt.longPressTimeoutMs), idx -> {
                    int ms = lpVals[idx];
                    executor.execute(() -> {
                        boolean ok = StorageMemoryTouchEngine.setLongPressTimeoutMs(RootShell.getInstance(), ms);
                        root.post(() -> Toast.makeText(ctx, ok ? "long_press_timeout = " + ms + " мс" : "Ошибка", Toast.LENGTH_SHORT).show());
                    });
                });
                touchBox.addView(lpBar.root);
                subContainer.addView(touchBox);

                // 1. Scheduler: Uclamp + EAS
                if (st.hasTopAppUclamp || st.hasEas) {
                    subContainer.addView(UiComponents.makeSectionTitle(ctx, p, "Планировщик CPU и EAS"));
                    LinearLayout schedBox = UiComponents.makeSurfaceSection(ctx, p);

                    if (st.hasTopAppUclamp) {
                        addExpLabel(schedBox, "Top-App Uclamp Min (гарантированный буст активного окна): " + st.topAppUclampMinPct + "%");
                        int[] uVals = {0, 15, 30, 50};
                        int uIdx = 0;
                        int bestDiff = Integer.MAX_VALUE;
                        for (int i = 0; i < uVals.length; i++) {
                            int d = Math.abs(st.topAppUclampMinPct - uVals[i]);
                            if (d < bestDiff) {
                                bestDiff = d;
                                uIdx = i;
                            }
                        }
                        UiComponents.SegmentedBar uBar = new UiComponents.SegmentedBar(
                                ctx, p, new String[]{"0% Сток", "15%", "30%", "50%"}, uIdx, idx -> {
                            int pct = uVals[idx];
                            executor.execute(() -> {
                                boolean ok = ExperimentalTweaksEngine.setTopAppUclampMin(RootShell.getInstance(), pct);
                                root.post(() -> Toast.makeText(ctx,
                                        ok ? "top-app uclamp.min = " + pct + "%" : "Ошибка записи uclamp",
                                        Toast.LENGTH_SHORT).show());
                            });
                        });
                        schedBox.addView(uBar.root);
                        schedBox.addView(UiComponents.makeHairlineDivider(ctx, p));

                        UiComponents.SwitchRow latRow = UiComponents.makeSwitchRow(
                                ctx, p,
                                "Top-App Latency Sensitive",
                                "Приоритетное пробуждение потоков активной игры/приложения без задержки EAS",
                                st.topAppLatencySensitive
                        );
                        latRow.toggle.setOnCheckedChangeListener((b, checked) -> executor.execute(() -> {
                            boolean ok = ExperimentalTweaksEngine.setTopAppLatencySensitive(RootShell.getInstance(), checked);
                            root.post(() -> Toast.makeText(ctx,
                                    ok ? ("latency_sensitive: " + (checked ? "ВКЛ" : "ВЫКЛ")) : "Узел недоступен",
                                    Toast.LENGTH_SHORT).show());
                        }));
                        schedBox.addView(latRow.root);
                    }

                    if (st.hasEas) {
                        if (st.hasTopAppUclamp) schedBox.addView(UiComponents.makeHairlineDivider(ctx, p));
                        UiComponents.SwitchRow easRow = UiComponents.makeSwitchRow(
                                ctx, p,
                                "Energy Aware Scheduling (EAS)",
                                "ВКЛ — экономия заряда по энергомодели; ВЫКЛ — быстрый переход на мощные ядра",
                                st.easEnabled
                        );
                        easRow.toggle.setOnCheckedChangeListener((b, checked) -> executor.execute(() -> {
                            boolean ok = ExperimentalTweaksEngine.setEnergyAwareScheduling(RootShell.getInstance(), checked);
                            root.post(() -> Toast.makeText(ctx,
                                    ok ? ("EAS: " + (checked ? "ВКЛ (сток)" : "ВЫКЛ (макс. отклик)")) : "Ошибка записи EAS",
                                    Toast.LENGTH_SHORT).show());
                        }));
                        schedBox.addView(easRow.root);
                    }
                    subContainer.addView(schedBox);
                }

                // 2. Linux VM: MGLRU, THP, Dirty ratios, VFS, Page-Cluster
                subContainer.addView(UiComponents.makeSectionTitle(ctx, p, "Память Linux VM и MGLRU"));
                LinearLayout vmBox = UiComponents.makeSurfaceSection(ctx, p);

                if (st.hasMglru) {
                    UiComponents.SwitchRow mglruRow = UiComponents.makeSwitchRow(
                            ctx, p,
                            "MGLRU (Multi-Generational LRU)",
                            "Современный алгоритм Linux 6.1+ (/sys/kernel/mm/lru_gen/enabled = 7) против фризов ОЗУ",
                            st.mglruEnabled
                    );
                    mglruRow.toggle.setOnCheckedChangeListener((b, checked) -> executor.execute(() -> {
                        boolean ok = ExperimentalTweaksEngine.setMglruEnabled(RootShell.getInstance(), checked);
                        root.post(() -> Toast.makeText(ctx,
                                ok ? ("MGLRU: " + (checked ? "ВКЛ (0x7)" : "ВЫКЛ (0x0)")) : "Ошибка записи MGLRU",
                                Toast.LENGTH_SHORT).show());
                    }));
                    vmBox.addView(mglruRow.root);
                    vmBox.addView(UiComponents.makeHairlineDivider(ctx, p));
                }

                if (st.hasThp) {
                    addExpLabel(vmBox, "Transparent HugePages (THP): " + st.thpMode);
                    String[] thpModes = {"never", "madvise", "always"};
                    int thpIdx = "madvise".equals(st.thpMode) ? 1 : ("always".equals(st.thpMode) ? 2 : 0);
                    UiComponents.SegmentedBar thpBar = new UiComponents.SegmentedBar(
                            ctx, p, new String[]{"never", "madvise", "always"}, thpIdx, idx -> {
                        String m = thpModes[idx];
                        executor.execute(() -> {
                            boolean ok = ExperimentalTweaksEngine.setThpMode(RootShell.getInstance(), m);
                            root.post(() -> Toast.makeText(ctx, ok ? "THP: " + m : "Ошибка записи THP", Toast.LENGTH_SHORT).show());
                        });
                    });
                    vmBox.addView(thpBar.root);
                    vmBox.addView(UiComponents.makeHairlineDivider(ctx, p));
                }

                addExpLabel(vmBox, "Буфер записи Dirty Ratio (текущ. " + st.dirtyRatio + "/" + st.dirtyBackgroundRatio + "%)");
                int dirtyIdx = st.dirtyRatio <= 18 ? 0 : (st.dirtyRatio <= 30 ? 1 : 2);
                int[][] dirtyPairs = {{15, 5}, {25, 10}, {40, 20}};
                UiComponents.SegmentedBar dirtyBar = new UiComponents.SegmentedBar(
                        ctx, p, new String[]{"Плавн. 15/5", "Баланс 25/10", "Сток 40/20"}, dirtyIdx, idx -> {
                    int d = dirtyPairs[idx][0];
                    int bg = dirtyPairs[idx][1];
                    executor.execute(() -> {
                        boolean ok = ExperimentalTweaksEngine.setDirtyRatios(RootShell.getInstance(), d, bg);
                        root.post(() -> Toast.makeText(ctx,
                                ok ? ("Dirty Ratio: " + d + "% / bg " + bg + "%") : "Ошибка записи VM",
                                Toast.LENGTH_SHORT).show());
                    });
                });
                vmBox.addView(dirtyBar.root);

                addExpLabel(vmBox, "VFS Cache Pressure (кэш файловой системы): " + st.vfsCachePressure);
                int[] vfsVals = {50, 80, 100, 150};
                int vfsIdx = 1;
                int vDiff = Integer.MAX_VALUE;
                for (int i = 0; i < vfsVals.length; i++) {
                    int diff = Math.abs(st.vfsCachePressure - vfsVals[i]);
                    if (diff < vDiff) {
                        vDiff = diff;
                        vfsIdx = i;
                    }
                }
                UiComponents.SegmentedBar vfsBar = new UiComponents.SegmentedBar(
                        ctx, p, new String[]{"50", "80", "100", "150"}, vfsIdx, idx -> {
                    int val = vfsVals[idx];
                    executor.execute(() -> {
                        boolean ok = ExperimentalTweaksEngine.setVfsCachePressure(RootShell.getInstance(), val);
                        root.post(() -> Toast.makeText(ctx, ok ? "vfs_cache_pressure = " + val : "Ошибка записи", Toast.LENGTH_SHORT).show());
                    });
                });
                vmBox.addView(vfsBar.root);

                addExpLabel(vmBox, "VM Page-Cluster (упреждение ZRAM, 0 = лучше для ZRAM): " + st.pageCluster);
                int[] clVals = {0, 1, 3};
                int clIdx = st.pageCluster == 1 ? 1 : (st.pageCluster >= 2 ? 2 : 0);
                UiComponents.SegmentedBar clBar = new UiComponents.SegmentedBar(
                        ctx, p, new String[]{"0 (ZRAM)", "1", "3 (HDD)"}, clIdx, idx -> {
                    int val = clVals[idx];
                    executor.execute(() -> {
                        boolean ok = ExperimentalTweaksEngine.setVmPageCluster(RootShell.getInstance(), val);
                        root.post(() -> Toast.makeText(ctx, ok ? "vm.page-cluster = " + val : "Ошибка записи", Toast.LENGTH_SHORT).show());
                    });
                });
                vmBox.addView(clBar.root);
                subContainer.addView(vmBox);

                // 3. MediaTek Dimensity (GED / FPSGO / DVFSRC DRAM)
                if (st.hasGedBoost || st.hasFpsgoBoostTa || st.hasDvfsrc) {
                    subContainer.addView(UiComponents.makeSectionTitle(ctx, p, "MediaTek Dimensity (GED / FPSGO / DRAM)"));
                    LinearLayout mtkBox = UiComponents.makeSurfaceSection(ctx, p);

                    if (st.hasGedBoost) {
                        addExpLabel(mtkBox, "GED GPU Boost Level (ускорение разгона Mali): " + st.gedGpuBoostLevel);
                        int[] gVals = {-1, 50, 100};
                        int gIdx = st.gedGpuBoostLevel >= 75 ? 2 : (st.gedGpuBoostLevel >= 20 ? 1 : 0);
                        UiComponents.SegmentedBar gedBar = new UiComponents.SegmentedBar(
                                ctx, p, new String[]{"Авто (-1)", "Средний (50)", "Макс (100)"}, gIdx, idx -> {
                            int lvl = gVals[idx];
                            executor.execute(() -> {
                                boolean ok = ExperimentalTweaksEngine.setGedGpuBoostLevel(RootShell.getInstance(), lvl);
                                root.post(() -> Toast.makeText(ctx, ok ? "GED gpu_boost_level = " + lvl : "Ошибка записи GED", Toast.LENGTH_SHORT).show());
                            });
                        });
                        mtkBox.addView(gedBar.root);
                        mtkBox.addView(UiComponents.makeHairlineDivider(ctx, p));
                    }

                    if (st.hasGedFrameBaseOpt) {
                        UiComponents.SwitchRow fboRow = UiComponents.makeSwitchRow(
                                ctx, p,
                                "GED Frame-Base Optimize",
                                "Покадровая оптимизация распределения времени GPU",
                                st.gedFrameBaseOpt
                        );
                        fboRow.toggle.setOnCheckedChangeListener((b, checked) -> executor.execute(() -> {
                            boolean ok = ExperimentalTweaksEngine.setGedFrameBaseOptimize(RootShell.getInstance(), checked);
                            root.post(() -> Toast.makeText(ctx, ok ? "frame_base_optimize: " + (checked ? "ВКЛ" : "ВЫКЛ") : "Ошибка", Toast.LENGTH_SHORT).show());
                        }));
                        mtkBox.addView(fboRow.root);
                    }

                    if (st.hasFpsgoBoostTa) {
                        UiComponents.SwitchRow taRow = UiComponents.makeSwitchRow(
                                ctx, p,
                                "FPSGO Boost Top-App (boost_ta)",
                                "Приоритет активному окну и отклику касаний в планировщике FPSGO",
                                st.fpsgoBoostTa
                        );
                        taRow.toggle.setOnCheckedChangeListener((b, checked) -> executor.execute(() -> {
                            boolean ok = ExperimentalTweaksEngine.setFpsgoBoostTa(RootShell.getInstance(), checked);
                            root.post(() -> Toast.makeText(ctx, ok ? "FPSGO boost_ta: " + (checked ? "ВКЛ" : "ВЫКЛ") : "Ошибка", Toast.LENGTH_SHORT).show());
                        }));
                        mtkBox.addView(taRow.root);
                    }

                    if (st.hasFpsgoBoostVip) {
                        UiComponents.SwitchRow vipRow = UiComponents.makeSwitchRow(
                                ctx, p,
                                "FPSGO VIP Render Threads (boost_VIP)",
                                "Выделенный VIP-приоритет главным потокам рендера игры",
                                st.fpsgoBoostVip
                        );
                        vipRow.toggle.setOnCheckedChangeListener((b, checked) -> executor.execute(() -> {
                            boolean ok = ExperimentalTweaksEngine.setFpsgoBoostVip(RootShell.getInstance(), checked);
                            root.post(() -> Toast.makeText(ctx, ok ? "FPSGO boost_VIP: " + (checked ? "ВКЛ" : "ВЫКЛ") : "Ошибка", Toast.LENGTH_SHORT).show());
                        }));
                        mtkBox.addView(vipRow.root);
                    }

                    if (st.hasFpsgoCeiling) {
                        UiComponents.SwitchRow ceilRow = UiComponents.makeSwitchRow(
                                ctx, p,
                                "FPSGO Frequency Ceiling",
                                "Ограничивать пики частот, когда целевой FPS стабильно достигнут (меньше нагрев)",
                                st.fpsgoCeiling
                        );
                        ceilRow.toggle.setOnCheckedChangeListener((b, checked) -> executor.execute(() -> {
                            boolean ok = ExperimentalTweaksEngine.setFpsgoCeiling(RootShell.getInstance(), checked);
                            root.post(() -> Toast.makeText(ctx, ok ? "FPSGO ceiling: " + (checked ? "ВКЛ" : "ВЫКЛ") : "Ошибка", Toast.LENGTH_SHORT).show());
                        }));
                        mtkBox.addView(ceilRow.root);
                    }

                    if (st.hasDvfsrc && !st.dvfsrcAvailFreqsHz.isEmpty()) {
                        mtkBox.addView(UiComponents.makeHairlineDivider(ctx, p));
                        long curMhz = Math.round(st.dvfsrcCurFreqHz / 1_000_000.0);
                        long minMhz = Math.round(st.dvfsrcMinFreqHz / 1_000_000.0);
                        addExpLabel(mtkBox, "DRAM / LPDDR5X (DVFSRC) · текущ. " + curMhz + " MHz · пол " + minMhz + " MHz");

                        TextView dramBtn = UiComponents.makeButton(ctx, p, "Выбрать min частоту шины DRAM (" + minMhz + " MHz)", false, v -> {
                            List<Long> freqs = st.dvfsrcAvailFreqsHz;
                            String[] labels = new String[freqs.size()];
                            for (int i = 0; i < freqs.size(); i++) {
                                long m = Math.round(freqs.get(i) / 1_000_000.0);
                                labels[i] = m + " MHz" + (i == 0 ? " (Авто / Сток)" : (i == freqs.size() - 1 ? " (Макс)" : ""));
                            }
                            new AlertDialog.Builder(ctx)
                                    .setTitle("Min частота шины DRAM (MTK DVFSRC)")
                                    .setItems(labels, (d, which) -> {
                                        long chosenHz = freqs.get(which);
                                        executor.execute(() -> {
                                            boolean ok = ExperimentalTweaksEngine.setDvfsrcMinFreq(RootShell.getInstance(), chosenHz);
                                            root.post(() -> {
                                                Toast.makeText(ctx,
                                                        ok ? ("DVFSRC min = " + Math.round(chosenHz / 1_000_000.0) + " MHz") : "Ошибка записи DVFSRC",
                                                        Toast.LENGTH_SHORT).show();
                                                reloadActiveSubTab();
                                            });
                                        });
                                    })
                                    .show();
                        });
                        mtkBox.addView(dramBtn);
                    }
                    subContainer.addView(mtkBox);
                }

                // 4. Network TCP & UFS Storage
                subContainer.addView(UiComponents.makeSectionTitle(ctx, p, "Сеть TCP и накопитель UFS"));
                LinearLayout ioNetBox = UiComponents.makeSurfaceSection(ctx, p);

                addExpLabel(ioNetBox, "TCP Fast Open (TFO): " + st.tcpFastOpen);
                UiComponents.SegmentedBar tfoBar = new UiComponents.SegmentedBar(
                        ctx, p, new String[]{"Выкл (0)", "Клиент+Серв (3)"}, st.tcpFastOpen > 0 ? 1 : 0, idx -> {
                    int mode = idx == 1 ? 3 : 0;
                    executor.execute(() -> {
                        boolean ok = ExperimentalTweaksEngine.setTcpFastOpen(RootShell.getInstance(), mode);
                        root.post(() -> Toast.makeText(ctx, ok ? "tcp_fastopen = " + mode : "Ошибка", Toast.LENGTH_SHORT).show());
                    });
                });
                ioNetBox.addView(tfoBar.root);

                addExpLabel(ioNetBox, "TCP ECN (сигнал перегрузки без потерь): " + st.tcpEcn);
                int ecnIdx = st.tcpEcn == 1 ? 2 : (st.tcpEcn == 2 ? 1 : 0);
                int[] ecnModes = {0, 2, 1};
                UiComponents.SegmentedBar ecnBar = new UiComponents.SegmentedBar(
                        ctx, p, new String[]{"Выкл (0)", "Пассив (2)", "Актив (1)"}, ecnIdx, idx -> {
                    int mode = ecnModes[idx];
                    executor.execute(() -> {
                        boolean ok = ExperimentalTweaksEngine.setTcpEcn(RootShell.getInstance(), mode);
                        root.post(() -> Toast.makeText(ctx, ok ? "tcp_ecn = " + mode : "Ошибка", Toast.LENGTH_SHORT).show());
                    });
                });
                ioNetBox.addView(ecnBar.root);

                UiComponents.SwitchRow llRow = UiComponents.makeSwitchRow(
                        ctx, p,
                        "TCP Low Latency",
                        "Приоритет минимальному пингу вместо буферизации пакетов",
                        st.tcpLowLatency
                );
                llRow.toggle.setOnCheckedChangeListener((b, checked) -> executor.execute(() -> {
                    boolean ok = ExperimentalTweaksEngine.setTcpLowLatency(RootShell.getInstance(), checked);
                    root.post(() -> Toast.makeText(ctx, ok ? "tcp_low_latency: " + (checked ? "ВКЛ" : "ВЫКЛ") : "Ошибка", Toast.LENGTH_SHORT).show());
                }));
                ioNetBox.addView(llRow.root);

                if (!st.blockDevPath.isEmpty()) {
                    ioNetBox.addView(UiComponents.makeHairlineDivider(ctx, p));
                    UiComponents.SwitchRow ioStatRow = UiComponents.makeSwitchRow(
                            ctx, p,
                            "Block I/O Stats (" + st.blockDevPath + ")",
                            "ВЫКЛ убирает лишний подсчёт статистики диска на каждый запрос",
                            st.blockIoStats
                    );
                    ioStatRow.toggle.setOnCheckedChangeListener((b, checked) -> executor.execute(() -> {
                        boolean ok = ExperimentalTweaksEngine.setBlockIoStats(RootShell.getInstance(), st.blockDevPath, checked);
                        root.post(() -> Toast.makeText(ctx, ok ? "iostats: " + (checked ? "1" : "0") : "Ошибка", Toast.LENGTH_SHORT).show());
                    }));
                    ioNetBox.addView(ioStatRow.root);

                    addExpLabel(ioNetBox, "Block NoMerges (слияние I/O запросов): " + st.blockNoMerges);
                    int nmIdx = Math.max(0, Math.min(2, st.blockNoMerges));
                    UiComponents.SegmentedBar nmBar = new UiComponents.SegmentedBar(
                            ctx, p, new String[]{"0 Сток", "1 Прост.", "2 Выкл"}, nmIdx, idx -> executor.execute(() -> {
                        boolean ok = ExperimentalTweaksEngine.setBlockNoMerges(RootShell.getInstance(), st.blockDevPath, idx);
                        root.post(() -> Toast.makeText(ctx, ok ? "nomerges = " + idx : "Ошибка", Toast.LENGTH_SHORT).show());
                    }));
                    ioNetBox.addView(nmBar.root);
                }

                TextView trimBtn = UiComponents.makeButton(ctx, p, "Запустить UFS TRIM (sm fstrim)", false, v -> {
                    v.setEnabled(false);
                    Toast.makeText(ctx, "Выполнение sm fstrim...", Toast.LENGTH_SHORT).show();
                    executor.execute(() -> {
                        ExperimentalTweaksEngine.ActionResult res = ExperimentalTweaksEngine.runFstrim(RootShell.getInstance());
                        root.post(() -> {
                            v.setEnabled(true);
                            Toast.makeText(ctx, res.message, Toast.LENGTH_LONG).show();
                        });
                    });
                });
                LinearLayout.LayoutParams trLp = new LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
                trLp.topMargin = ThemeTokens.dp(ctx, 10);
                ioNetBox.addView(trimBtn, trLp);
                subContainer.addView(ioNetBox);

                // 5. Android Framework & SurfaceFlinger (Runtime)
                subContainer.addView(UiComponents.makeSectionTitle(ctx, p, "Android Framework и графика (Runtime)"));
                LinearLayout fwBox = UiComponents.makeSurfaceSection(ctx, p);

                UiComponents.SwitchRow thHalRow = UiComponents.makeSwitchRow(
                        ctx, p,
                        "Thermal HAL Override (статус 0)",
                        "Скрывает статус нагрева от игр (cmd thermalservice override-status 0), чтобы они не резали FPS",
                        sessionThermalHalOverride
                );
                thHalRow.toggle.setOnCheckedChangeListener((b, checked) -> executor.execute(() -> {
                    boolean ok = ExperimentalTweaksEngine.setThermalHalOverride(RootShell.getInstance(), checked);
                    root.post(() -> {
                        if (ok) sessionThermalHalOverride = checked;
                        Toast.makeText(ctx,
                                ok ? (checked ? "Thermal HAL = NONE (0)" : "Thermal HAL сброшен в Сток") : "Ошибка thermalservice",
                                Toast.LENGTH_SHORT).show();
                    });
                }));
                fwBox.addView(thHalRow.root);
                fwBox.addView(UiComponents.makeHairlineDivider(ctx, p));

                UiComponents.SwitchRow fpRow = UiComponents.makeSwitchRow(
                        ctx, p,
                        "Fixed Performance Mode",
                        "Стабильные частоты для бенчмарков и замеров (cmd power set-fixed-performance-mode-enabled)",
                        sessionFixedPerfMode
                );
                fpRow.toggle.setOnCheckedChangeListener((b, checked) -> executor.execute(() -> {
                    boolean ok = ExperimentalTweaksEngine.setFixedPerformanceMode(RootShell.getInstance(), checked);
                    root.post(() -> {
                        if (ok) sessionFixedPerfMode = checked;
                        Toast.makeText(ctx,
                                ok ? ("Fixed Performance: " + (checked ? "ВКЛ" : "ВЫКЛ")) : "Не поддерживается PowerHAL",
                                Toast.LENGTH_SHORT).show();
                    });
                }));
                fwBox.addView(fpRow.root);
                fwBox.addView(UiComponents.makeHairlineDivider(ctx, p));

                UiComponents.SwitchRow hwcRow = UiComponents.makeSwitchRow(
                        ctx, p,
                        "Отключить аппаратные оверлеи (HWC)",
                        "Вся композиция через GPU (SurfaceFlinger 1008) — для отладки мерцаний, выше расход заряда",
                        sessionDisableHwOverlays
                );
                hwcRow.toggle.setOnCheckedChangeListener((b, checked) -> executor.execute(() -> {
                    boolean ok = ExperimentalTweaksEngine.setDisableHwOverlays(RootShell.getInstance(), checked);
                    root.post(() -> {
                        if (ok) sessionDisableHwOverlays = checked;
                        Toast.makeText(ctx,
                                ok ? (checked ? "HW Overlays отключены (только GPU)" : "HW Overlays включены (Сток)") : "Ошибка SurfaceFlinger",
                                Toast.LENGTH_SHORT).show();
                    });
                }));
                fwBox.addView(hwcRow.root);
                subContainer.addView(fwBox);
            });
        });
    }

    private void addExpLabel(LinearLayout parent, String text) {
        TextView tv = new TextView(ctx);
        tv.setText(text);
        tv.setTextColor(p.textSecondary);
        tv.setTextSize(11f);
        tv.setTypeface(ThemeTokens.monoFont(ctx, false));
        tv.setPadding(0, ThemeTokens.dp(ctx, 8), 0, ThemeTokens.dp(ctx, 5));
        parent.addView(tv);
    }
}
