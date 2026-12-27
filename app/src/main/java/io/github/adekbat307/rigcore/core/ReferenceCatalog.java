package io.github.adekbat307.rigcore.core;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

/**
 * Dual-level built-in Russian technical manual ("man rigcore") documenting every
 * RigCore feature and experimental Linux/Android/MediaTek kernel knob in both
 * plain everyday language and deep kernel/driver internals.
 */
public final class ReferenceCatalog {

    private ReferenceCatalog() {
    }

    public enum DocCategory {
        ALL("Все"),
        OVERVIEW("Обзор"),
        CPU_SCHED("CPU / Планир."),
        GPU_MTK("GPU / MTK"),
        MEMORY_ZRAM("ОЗУ / ZRAM"),
        THERMAL_POWER("Термо / Пит."),
        STORAGE_NET("I/O и Сеть"),
        EXPERIMENTAL("Эксперимент"),
        MODULES("Модули");

        public final String label;

        DocCategory(String label) {
            this.label = label;
        }
    }

    public enum RiskLevel {
        SAFE("[SAFE]", "Безопасно"),
        MODERATE("[MOD]", "Умеренно"),
        EXPERIMENTAL("[EXP]", "Эксперимент");

        public final String tag;
        public final String label;

        RiskLevel(String tag, String label) {
            this.tag = tag;
            this.label = label;
        }
    }

    public static final class DocEntry {
        public final String id;
        public final DocCategory category;
        public final RiskLevel risk;
        public final String title;
        public final String pathOrApi;
        public final String whereInApp;
        public final String simpleText;
        public final String technicalText;
        public final String tips;

        public DocEntry(
                String id,
                DocCategory category,
                RiskLevel risk,
                String title,
                String pathOrApi,
                String whereInApp,
                String simpleText,
                String technicalText,
                String tips) {
            this.id = id;
            this.category = category;
            this.risk = risk;
            this.title = title;
            this.pathOrApi = pathOrApi;
            this.whereInApp = whereInApp;
            this.simpleText = simpleText;
            this.technicalText = technicalText;
            this.tips = tips;
        }
    }

    private static final List<DocEntry> ENTRIES = Collections.unmodifiableList(Arrays.asList(
            // 1. OVERVIEW
            new DocEntry(
                    "monitor_btop_gauge",
                    DocCategory.OVERVIEW,
                    RiskLevel.SAFE,
                    "Системный монитор (btop / Стрелка)",
                    "/proc/stat · /proc/meminfo · /sys/class/power_supply/battery · /sys/kernel/fpsgo/fstb/fpsgo_status",
                    "Обзор -> Системный монитор",
                    "Показывает в реальном времени, насколько загружен телефон прямо сейчас: частоту кадров (FPS), нагрев батареи и процессора, загрузку CPU/GPU, свободную память и потребление энергии в ваттах. Можно переключиться между консольными шкалами (как в Linux btop) и круглым тахометром со стрелкой.",
                    "Один пакетный вызов TelemetryReader раз в секунду собирает срез ядра за один shell-тик: дельта jiffies из /proc/stat даёт точную загрузку CPU, /sys/devices/system/cpu/cpufreq/policy*/scaling_cur_freq — пиковую частоту кластеров, /proc/gpufreqv2/gpufreq_status и /sys/kernel/ged/hal/gpu_utilization — индекс OPP и нагрузку Mali GPU, а power_supply/battery (voltage_now * current_now) — мгновенную мощность со знаком (+/- Вт).",
                    "Отрицательные ватты (-4.2 W) означают разряд батареи, положительные (+28 W) — зарядку, около 0 W при подключённом кабеле — активный Bypass."
            ),
            new DocEntry(
                    "phone_presets_1tap",
                    DocCategory.OVERVIEW,
                    RiskLevel.SAFE,
                    "Профили устройства в 1 тап",
                    "CpuRepository + GpuRepository + ThermalControlEngine + SystemTweaksEngine",
                    "Обзор -> Профили устройства (1 тап)",
                    "Готовые наборы настроек для разных задач: нажал один раз — и телефон сам настроил процессор, герцовку экрана, термолимиты, скорость анимаций и память. Например, «Автономность» экономит заряд (60 Гц + экономный CPU), а «Турбо» снимает все программные ограничения ради максимального FPS.",
                    "Оркестратор SystemTweaksEngine.applyPhonePreset() атомарно применяет связку: глобальный профиль CPU (scaling_min/max_freq + governor), сброс GPU в динамический авторежим, настройки частоты экрана (min/peak_refresh_rate), профиль mi_thermald/sconfig, снятие thermal_max_brightness, масштабы анимаций Android, I/O планировщик + read_ahead_kb, FPSGO, опциональный drop_caches и обходную зарядку.",
                    "Для повседневной работы используйте «Ежедневный баланс», для долгих каток без троттлинга — «Холодный гейминг», а для максимального FPS или тестов — «Турбо»."
            ),
            new DocEntry(
                    "refresh_rate_and_ram",
                    DocCategory.OVERVIEW,
                    RiskLevel.SAFE,
                    "Частота экрана (Гц) и очистка RAM (drop_caches)",
                    "settings put system min_refresh_rate / peak_refresh_rate · /proc/sys/vm/drop_caches",
                    "Обзор -> Экран и память",
                    "Частота экрана задаёт, сколько раз в секунду обновляется картинка: 120 Гц — максимально плавно, 60 Гц заметно экономит батарею. Кнопка «Очистить RAM» сбрасывает неиспользуемый системный файловый кэш и освобождает оперативную память без закрытия важных служб.",
                    "Смена частоты обновляет системные ключи Android system/min_refresh_rate, peak_refresh_rate и user_refresh_rate. Очистка памяти выполняет sync (сбрасывает грязные страницы на UFS-накопитель) и пишет «3» в /proc/sys/vm/drop_caches, заставляя ядро Linux освободить чистый Page Cache, dentries и inodes. Приложения в памяти не убиваются принудительно.",
                    "Не нажимайте drop_caches каждые 5 минут: файловый кэш ускоряет повторное открытие приложений. Используйте его перед запуском тяжёлой игры."
            ),

            // 2. CPU & SCHEDULER
            new DocEntry(
                    "cpu_clusters_profiles",
                    DocCategory.CPU_SCHED,
                    RiskLevel.SAFE,
                    "Кластеры CPU и профили (Эконом / Баланс / Максимум)",
                    "/sys/devices/system/cpu/cpufreq/policy*/scaling_{min,max}_freq",
                    "Железо -> CPU / Обзор -> Профиль CPU",
                    "Современный процессор телефона состоит из нескольких групп ядер (кластеров): слабые экономные для фона, средние для обычных задач и мощные большие для игр. Здесь можно ограничить потолок частоты, чтобы телефон меньше грелся и дольше жил, или поднять минимум ради мгновенного отклика.",
                    "Гетерогенная архитектура ARM big.LITTLE / DynamIQ (на Dimensity 8300-Ultra: policy0 — 4x Cortex-A510, policy4 — 3x Cortex-A715, policy7 — 1x Cortex-A715 Prime) управляется подсистемой Linux cpufreq. Запись в scaling_min_freq и scaling_max_freq задаёт аппаратный коридор DVFS для каждого домена частот, не выходя за пределы cpuinfo_min/max_freq.",
                    "Профиль «Баланс» держит стоковый диапазон; «Эконом» режет потолок больших ядер для автономности; «Максимум» поднимает пол и снимает софт-ограничения."
            ),
            new DocEntry(
                    "cpu_governors",
                    DocCategory.CPU_SCHED,
                    RiskLevel.MODERATE,
                    "Губернаторы CPU (schedutil, sugov_ext, performance)",
                    "/sys/devices/system/cpu/cpufreq/policy*/scaling_governor",
                    "Железо -> CPU -> Губернатор кластера",
                    "Губернатор — это «автопилот» процессора, который решает, когда разогнать частоту, а когда сбросить её в покой. Одни губернаторы (schedutil / sugov_ext) умные и подстраиваются под нагрузку за миллисекунды, а performance держит максимум постоянно.",
                    "schedutil (и расширенный MediaTek sugov_ext) напрямую интегрирован в планировщик ядра Linux (CFS/EEVDF + PELT — Per-Entity Load Tracking) и запрашивает смену частоты мгновенно при росте утилизации потока или подсказке uclamp. performance фиксирует частоту на scaling_max_freq; powersave — на scaling_min_freq; conservative плавно ступенчато поднимает частоту с задержкой.",
                    "Для ежедневного использования и игр лучше оставлять sugov_ext / schedutil. Губернатор performance нужен только для коротких тестов — иначе сильный нагрев и быстрый разряд."
            ),
            new DocEntry(
                    "uclamp_topapp",
                    DocCategory.EXPERIMENTAL,
                    RiskLevel.EXPERIMENTAL,
                    "Top-App Uclamp Min и Latency Sensitive",
                    "/dev/cpuctl/top-app/cpu.uclamp.min · cpu.uclamp.latency_sensitive",
                    "Железо -> Лаб -> Планировщик CPU и EAS",
                    "Умный «минимальный газ» только для того приложения или игры, которая сейчас открыта на экране. В отличие от жёсткой фиксации частоты на 100%, телефон не греется впустую, но активное окно мгновенно получает запас мощности без микрофризов при скролле и в замесах.",
                    "Utilization Clamping (uclamp) в Linux cgroups позволяет задавать нижнюю границу расчётной утилизации (UCLAMP_MIN, 0–100% от шкалы 1024) для группы процессов top-app. Планировщик и schedutil/sugov_ext видят завышенную минимальную нагрузку (даже если PELT ещё не разогнался), сразу поднимают частоту и выбирают ядро достаточной ёмкости. Флаг latency_sensitive=1 отключает задержку подбора энергоэффективного ядра при пробуждении потока.",
                    "Золотая середина для плавного интерфейса и игр: Uclamp Min = 15% или 30% + Latency Sensitive = ВКЛ. 50% — только для тяжёлых игр с охлаждением."
            ),
            new DocEntry(
                    "sched_energy_aware",
                    DocCategory.EXPERIMENTAL,
                    RiskLevel.EXPERIMENTAL,
                    "Energy Aware Scheduling (EAS)",
                    "/proc/sys/kernel/sched_energy_aware",
                    "Железо -> Лаб -> Планировщик CPU и EAS",
                    "Умная система экономии энергии в ядре Linux: она постоянно просчитывает, на какое ядро выгоднее посадить задачу, чтобы потратить меньше милливатт. Если её временно выключить, процессор перестанет «жалеть» батарею и начнёт быстрее кидать задачи на мощные ядра.",
                    "EAS использует таблицу Energy Model (EM) чипсета (кривые потребляемой мощности каждого OPP-состояния кластеров) во время select_task_rq_fair(). При sched_energy_aware=1 планировщик перебирает CPU в поисках минимальной дельты энергии. При значении 0 ядро переключается на классический балансировщик по загрузке (load-balancing), снижая задержку миграции потоков ценой роста энергопотребления в простое и средней нагрузке.",
                    "Держите ВКЛ (1) в обычной жизни. Выключайте (0) только на время бенчмарков или требовательных онлайн-игр на зарядке."
            ),

            // 3. GPU & MEDIATEK
            new DocEntry(
                    "gpu_opp_gpufreqv2",
                    DocCategory.GPU_MTK,
                    RiskLevel.MODERATE,
                    "Управление GPU: MediaTek gpufreqv2 (OPP) и Devfreq",
                    "/proc/gpufreqv2/gpufreq_opp_dump · /sys/kernel/ged/hal/custom_upbound_gpu_freq · /sys/class/devfreq/*",
                    "Железо -> GPU",
                    "Управляет видеочипом (Mali / Immortalis / Adreno). Показывает реальную частоту в МГц, напряжение в милливольтах (мВ) и загрузку GPU. Можно ограничить потолок частоты для меньшего нагрева или временно зафиксировать конкретную ступень (OPP).",
                    "На чипсетах MediaTek Dimensity частотой и питанием видеоядра управляет драйвер gpufreqv2 через таблицу OPP (Operating Performance Points: индекс 0 — максимальная частота и напряжение, максимальный индекс — минимальные). В динамическом режиме GED HAL (custom_upbound_gpu_freq / custom_boost_gpu_freq) задаёт коридор, а gpufreq_fixed_opp_freq фиксирует конкретный OPP напрямую. На Qualcomm/Exynos используется стандартный Linux devfreq.",
                    "В большинстве сценариев лучше «Авто (-1)» или ограничение потолка на 1–2 ступени ниже максимума: FPS почти не падает, а нагрев и жор заметно ниже."
            ),
            new DocEntry(
                    "mtk_fpsgo_main",
                    DocCategory.GPU_MTK,
                    RiskLevel.SAFE,
                    "MediaTek FPSGO (стабилизатор кадров)",
                    "/sys/kernel/fpsgo/common/fpsgo_enable · /sys/kernel/fpsgo/fstb/fpsgo_status",
                    "Железо -> Ядро -> MediaTek FPSGO",
                    "Фирменный игровой оптимизатор внутри чипов MediaTek Dimensity. Он следит за временем отрисовки каждого кадра и заранее подкручивает частоты процессора и видеочипа ровно настолько, чтобы игра держала стабильные 60/90/120 FPS без лишнего нагрева.",
                    "FPSGO (Frames Per Second Graphics Optimizer) состоит из модулей FSTB (Frame Speed Throttling Booster — прогнозирует целевой FPS по очередям BufferQueue/SurfaceFlinger) и FBT (Frame-Based Task — управляет uclamp, привязкой потоков к кластерам CPU и потолком частот). Из fpsgo_status RigCore также читает реальный ядерный счётчик FPS активного окна.",
                    "Всегда держите FPSGO включённым (1). Его отключение на MediaTek почти всегда ухудшает стабильность кадров и повышает расход батареи."
            ),
            new DocEntry(
                    "mtk_ged_boost",
                    DocCategory.EXPERIMENTAL,
                    RiskLevel.EXPERIMENTAL,
                    "MediaTek GED GPU Boost и Frame-Base Optimize",
                    "/sys/kernel/ged/hal/gpu_boost_level · /sys/kernel/ged/hal/frame_base_optimize",
                    "Железо -> Лаб -> MediaTek Dimensity",
                    "Ускоряет «разгон» видеокарты Mali: вместо того чтобы ждать, пока нагрузка вырастет и FPS просядет, видеочип сразу стартует с повышенного уровня производительности. Полезно против резких просадок кадров в тяжёлых сценах.",
                    "GED (GPU Extension Driver) — прослойка ядра MediaTek поверх драйвера ARM Mali. Параметр gpu_boost_level (-1 = авто, 0..100 = процент агрессивности буста) смещает базовый порог DVFS вверх, ускоряя переход на высокие OPP. frame_base_optimize=1 включает покадровую оптимизацию распределения времени GPU между VSync-интервалами.",
                    "Для игр попробуйте gpu_boost_level = 50 или 100. В обычном использовании верните «Авто (-1)», чтобы не расходовать заряд впустую."
            ),
            new DocEntry(
                    "mtk_fpsgo_fbt_boost",
                    DocCategory.EXPERIMENTAL,
                    RiskLevel.EXPERIMENTAL,
                    "FPSGO Boost Top-App, VIP-потоки и Ceiling",
                    "/sys/kernel/fpsgo/fbt/boost_ta · boost_VIP · enable_ceiling",
                    "Железо -> Лаб -> MediaTek Dimensity",
                    "Тонкая настройка игрового планировщика MediaTek: boost_ta даёт приоритет активному приложению и касаниям экрана, boost_VIP выделяет главные рендер-потоки игры как VIP (чтобы фон их не перебивал), а enable_ceiling ограничивает лишние скачки частот выше нужного FPS.",
                    "Подсистема FBT внутри FPSGO управляет планированием рендер-потоков RenderThread и игровых циклов. boost_ta=1 форсирует буст cgroup top-app при касаниях и нагрузке кадра; boost_VIP=1 помечает ключевые потоки рендера VIP-флагом планировщика MTK (минимизируя вытеснение фоновыми демонами); enable_ceiling=1 разрешает FBT жёстко резать потолок частот, если целевой FPS уже достигнут (экономит нагрев).",
                    "Для максимального отклика в шутерах: boost_ta=ВКЛ, boost_VIP=ВКЛ, enable_ceiling=ВЫКЛ. Для прохладной игры с локом 60 FPS: включите enable_ceiling."
            ),
            new DocEntry(
                    "mtk_dvfsrc_dram",
                    DocCategory.EXPERIMENTAL,
                    RiskLevel.EXPERIMENTAL,
                    "DVFSRC — минимальная частота шины памяти (LPDDR5X)",
                    "/sys/class/devfreq/mtk-dvfsrc-devfreq/{available_frequencies,min_freq,cur_freq}",
                    "Железо -> Лаб -> MediaTek Dimensity",
                    "Оперативная память телефона тоже умеет сбрасывать частоту (например, до 800 МГц в простое) и разгоняться до 8533 МГц под нагрузкой. Поднимая минимальный порог частоты шины DRAM, вы убираете микрозадержки подгрузки текстур и улучшаете стабильность 1% low FPS.",
                    "MTK DVFSRC (Dynamic Voltage and Frequency Scaling Resource Controller) — центральный аппаратный арбитр напряжений VCORE и частот контроллера EMI/LPDDR5X. Он собирает запросы пропускной способности от CPU, GPU, ISP и дисплея. Запись в min_freq (из таблицы available_frequencies) запрещает контроллеру памяти опускаться ниже выбранной ступени, устраняя латентность переобучения шины DRAM при резких всплесках трафика.",
                    "В покое держите минимум (800 МГц). В тяжёлых играх (Genshin, Warzone, эмуляторы) попробуйте 3094 или 5500 МГц; 8533 МГц греет контроллер памяти и расходует батарею."
            ),

            // 4. MEMORY & ZRAM
            new DocEntry(
                    "zram_compression",
                    DocCategory.MEMORY_ZRAM,
                    RiskLevel.SAFE,
                    "ZRAM (сжатие оперативной памяти) и алгоритмы",
                    "/sys/block/zram0/{disksize,comp_algorithm,mm_stat}",
                    "Железо -> ZRAM",
                    "Виртуальная «расширялка» оперативной памяти прямо внутри быстрой ОЗУ. Когда фоновых приложений много, телефон не выгружает их на медленную флеш-память и не закрывает, а сжимает как ZIP-архив в 2–3 раза. В RigCore встроена OOM-защита: он не даст выключить ZRAM, если свободной памяти не хватит для распаковки.",
                    "Блочное устройство zram0 создаёт сжатый swap в RAM. Алгоритм lz4 — самый быстрый с минимальной нагрузкой на CPU (коэффициент ~2.0–2.3x); lzo-rle оптимален для нулевых страниц; zstd сжимает плотнее (~2.8–3.5x), но тратит больше циклов процессора. При смене размера RigCore проверяет MemAvailable > orig_data_size + 512 МБ, прежде чем выполнить swapoff -> reset -> disksize -> mkswap -> swapon.",
                    "Оптимальный размер — 4–8 ГБ на устройстве с 8–12 ГБ ОЗУ; алгоритм lz4 для игр и скорости, zstd — если нужно держать в фоне максимум вкладок."
            ),
            new DocEntry(
                    "vm_swappiness",
                    DocCategory.MEMORY_ZRAM,
                    RiskLevel.SAFE,
                    "vm.swappiness (агрессивность ZRAM)",
                    "/proc/sys/vm/swappiness",
                    "Железо -> ZRAM -> Swappiness",
                    "Ползунок приоритета между «сжать старое приложение в ZRAM» и «выбросить файловый кэш». Низкое значение старается держать приложения несжатыми (меньше работы CPU), высокое (100–150) активнее сжимает фон в ZRAM, оставляя больше быстрой памяти под файлы и кэш игр.",
                    "В современных ядрах Linux/Android допустим диапазон 0–200 (где 100 — равный вес анонимных и файловых страниц, а >100 учитывает дешевизну сжатия в ZRAM по сравнению с повторным чтением файлов с UFS). Параметр применяется мгновенно через sysctl без пересоздания swap.",
                    "60–100 — сбалансировано для игр; 120–160 — для агрессивной многозадачности на ZRAM."
            ),
            new DocEntry(
                    "vm_mglru",
                    DocCategory.EXPERIMENTAL,
                    RiskLevel.EXPERIMENTAL,
                    "MGLRU — Multi-Generational LRU (ускорение памяти)",
                    "/sys/kernel/mm/lru_gen/enabled",
                    "Железо -> Лаб -> Память Linux VM",
                    "Новая технология управления памятью от инженеров Google в ядре Linux 6.1+. На многих прошивках она встроена в ядро, но выключена по умолчанию (0x0000). Включение MGLRU заметно снижает подтормаживания при нехватке ОЗУ и уменьшает случайные перезапуски фоновых приложений.",
                    "Классический механизм page reclaim Linux держит всего два списка страниц (Active/Inactive LRU), что плохо работает при большом количестве приложений Android. MGLRU (CONFIG_LRU_GEN) разбивает страницы на несколько поколений и сканирует реальные биты доступа в таблицах страниц (page tables). Битовая маска 7 (0x0007) активирует все три компонента: базовый MGLRU (0x1), обход таблиц страниц (0x2) и очистку битов non-leaf PMD (0x4), снижая нагрузку kswapd и задержки PSI.",
                    "Один из самых полезных и безопасных экспериментов на ядре Linux 6.1+. Если на вашем телефоне было 0x0000 — смело тестируйте ВКЛ (7)."
            ),
            new DocEntry(
                    "vm_tune_thp_dirty",
                    DocCategory.EXPERIMENTAL,
                    RiskLevel.EXPERIMENTAL,
                    "VM: Page-Cluster, VFS Cache, Dirty Ratio и THP",
                    "/proc/sys/vm/{page-cluster,vfs_cache_pressure,dirty_ratio,dirty_background_ratio} · transparent_hugepage",
                    "Железо -> Лаб -> Память Linux VM",
                    "Четыре тонких регулятора памяти Linux. Page-Cluster = 0 отключает лишнее чтение соседних блоков из ZRAM. VFS Cache Pressure решает, как быстро очищать кэш имён файлов. Dirty Ratio ограничивает размер «недописанных» данных в ОЗУ, чтобы телефон не подвисал при сохранении видео или загрузках. THP объединяет мелкие блоки ОЗУ в крупные страницы по 2 МБ.",
                    "vm.page-cluster задаёт чтение 2^N соседних swap-страниц при page fault (для ZRAM без механики HDD оптимально 0). vfs_cache_pressure (сток 80–100) регулирует приоритет очистки slab-кэшей dentry/inode. dirty_background_ratio/dirty_ratio (сток 20/40%) определяют пороги фонового и синхронного сброса грязных страниц на UFS; снижение до 5/15% убирает I/O-фризы. Transparent HugePages (THP: never / madvise / always) сокращает промахи TLB в крупных приложениях, но always может увеличить расход RAM из-за фрагментации.",
                    "Для плавности без фризов: page-cluster = 0, Dirty = «Плавный (15/5)», THP = «madvise» или «never», VFS = 80–100."
            ),

            // 5. THERMAL & POWER
            new DocEntry(
                    "thermal_mi_sconfig",
                    DocCategory.THERMAL_POWER,
                    RiskLevel.MODERATE,
                    "Термоконтроль Xiaomi: mi_thermald, sconfig и яркость",
                    "/sys/class/thermal/thermal_message/{sconfig,balance_mode,thermal_max_brightness} · init.svc.mi_thermald",
                    "Железо -> Термо -> Термоконтроль",
                    "По умолчанию прошивка Xiaomi/HyperOS очень рано «душит» процессор и затемняет экран, как только телефон чуть нагрелся. Режим «Игровой» мягко отодвигает пороги и убирает затемнение экрана, «Без лимитов» включает профиль максимальной мощности, а «Стоп демонов» полностью останавливает программную службу троттлинга до перезагрузки.",
                    "Демон mi_thermald читает зашифрованные профили (/odm/etc/thermal-*.conf) в зависимости от числового сценария sconfig: 0/7 — штатный, 10 — игровой (mgame), 20 — nolimits. Запись 0 в thermal_max_brightness снимает ограничение подсветки дисплея. Профиль DISABLE_DAEMONS останавливает службы init.svc.mi_thermald и thermald и снимает программные крышки scaling_max_freq. Аппаратные trip-точки кремния (~119°C) в ядре не затрагиваются.",
                    "Для повседневных игр обычно хватает «Игровой (sconfig 10)» или «Без лимитов (20)». При «Стоп демонов» следите за температурой батареи или используйте кулер."
            ),
            new DocEntry(
                    "thermal_safety_guard",
                    DocCategory.THERMAL_POWER,
                    RiskLevel.SAFE,
                    "Автозащита от перегрева (выбор порога)",
                    "ThermalControlEngine.shouldTriggerSafetyFallback() + аппаратная отсечка ядра ~119°C",
                    "Железо -> Термо -> Автозащита от перегрева",
                    "Программный предохранитель RigCore: если вы сняли термолимиты, а батарея нагрелась выше выбранного порога (47°C, 50°C или 54°C) или CPU достиг 96°C, приложение само вернёт термоконтроль в «Сток». Если защита мешает — выберите «Выкл».",
                    "В живом цикле MainActivity (интервал 1 с) проверяются показания /sys/class/power_supply/battery/temp и пиковый датчик CPU. При превышении порога выполняется ThermalControlEngine.applyProfile(STOCK). При выборе «Выкл» (0°C) программный откат отключается полностью; защитой остаётся встроенная в SoC/PMIC аппаратная термальная отсечка (~119°C на кристалле и защита контроллера заряда).",
                    "Если телефон часто достигает 47°C при зарядке, ставьте порог 50°C / 54°C или «Выкл» — и включайте «Обходную зарядку (Bypass)»."
            ),
            new DocEntry(
                    "bypass_charging",
                    DocCategory.THERMAL_POWER,
                    RiskLevel.SAFE,
                    "Обходная зарядка (Bypass Charging)",
                    "/sys/class/power_supply/battery/input_suspend (или charging_enabled)",
                    "Железо -> Термо -> Питание и обходная зарядка",
                    "Позволяет играть от розетки, не заряжая сам аккумулятор: телефон питается от кабеля, а батарея «отдыхает» на текущем проценте. Это резко снижает нагрев смартфона (на 5–10°C!) и продлевает срок жизни батареи. Работает только при подключённом кабеле и заряде от 20%.",
                    "При активации RigCore записывает 1 в sysfs-узел input_suspend (или 0 в charging_enabled), отключая цепь заряда BMS/PMIC, при этом шина VSYS продолжает получать питание от адаптера. В телеметрии ток батареи падает к ~0 mA, а статус меняется на «От сети / Bypass». Режим временный и сбрасывается при отключении кабеля или перезагрузке.",
                    "Идеально для долгих игровых сессий дома: подключите зарядку при заряде 50–80% и включите Bypass."
            ),
            new DocEntry(
                    "cpu_stress_throttling",
                    DocCategory.THERMAL_POWER,
                    RiskLevel.SAFE,
                    "Стресс-тест CPU и замер троттлинга (30 с)",
                    "Многопоточная нагрузка (4–8 потоков) + опрос cpufreq и thermal_zone",
                    "Железо -> Термо -> Стресс-тест CPU",
                    "Нагружает процессор математическими вычислениями на 30 секунд и показывает, насколько сильно падает его частота от нагрева (троттлинг в процентах). Так можно наглядно проверить, сработал ли выбранный термопрофиль или внешний кулер.",
                    "ThermalStressEngine запускает пул рабочих потоков (до 8 тредов) с вычислениями без блокировок I/O и ежесекундно снимает пиковую частоту scaling_cur_freq и температуру SoC. По итогам рассчитывается стартовая, удержанная и минимальная частота, пиковый нагрев и процент просадки (throttleDropPct).",
                    "Сделайте замер на «Сток», затем на «Игровой» или «Без лимитов» и сравните процент просадки частоты."
            ),
            new DocEntry(
                    "thermal_hal_override",
                    DocCategory.EXPERIMENTAL,
                    RiskLevel.EXPERIMENTAL,
                    "Thermal HAL Override (скрыть перегрев от игр)",
                    "cmd thermalservice override-status 0 / cmd thermalservice reset",
                    "Железо -> Лаб -> Android Framework",
                    "Многие современные игры сами спрашивают у Android «не жарко ли телефону?», и если система отвечает «тепло», игра сама режет FPS с 120 до 60 и мылит графику — даже если mi_thermald отключён! Эта настройка заставляет Android отвечать приложениям, что телефон «холодный».",
                    "Команда Android Framework cmd thermalservice override-status 0 фиксирует возвращаемое значение PowerManager.getCurrentThermalStatus() на THERMAL_STATUS_NONE (0 из шкалы 0..6) и подавляет рассылку ThermalStatusListener (ADPF Thermal Headroom). При этом реальные датчики ядра и аппаратные термозащиты продолжают работать штатно. Отмена — cmd thermalservice reset.",
                    "Полезно в паре с кулером и профилем «Без лимитов», если игра сама сбрасывает лимит FPS. После игры лучше сбросить обратно."
            ),

            // 6. STORAGE, NETWORK & GRAPHICS
            new DocEntry(
                    "io_schedulers_readahead",
                    DocCategory.STORAGE_NET,
                    RiskLevel.SAFE,
                    "I/O планировщики накопителя и Read-Ahead",
                    "/sys/block/sdc/queue/{scheduler,read_ahead_kb}",
                    "Железо -> Ядро -> Хранилище и I/O",
                    "Управляет очередью чтения и записи во внутреннюю память (UFS). Планировщик решает, в каком порядке выполнять запросы приложений, а Read-Ahead — сколько килобайт файла подгружать заранее наперёд.",
                    "Подсистема blk-mq поддерживает планировщики: none (FIFO без программной сортировки — минимальные накладные расходы CPU для быстрой флеш-памяти UFS), kyber (ориентирован на целевые задержки чтения/записи), mq-deadline (гарантирует отсутствие голодания запросов), bfq (справедливое квотирование пропускной способности для отзывчивости при фоновой записи), cpq (проприетарная очередь Xiaomi/MTK). read_ahead_kb: 128–256 КБ лучше для случайного чтения БД/ОС, 512–1024 КБ — для потокового чтения больших игровых ассетов.",
                    "Для UFS 4.0 на современных смартфонах отлично подходят none или kyber с буфером 256–512 КБ."
            ),
            new DocEntry(
                    "ufs_iostats_nomerges_trim",
                    DocCategory.EXPERIMENTAL,
                    RiskLevel.EXPERIMENTAL,
                    "UFS: I/O Stats, NoMerges и TRIM (sm fstrim)",
                    "/sys/block/sdc/queue/{iostats,nomerges} · sm fstrim",
                    "Железо -> Лаб -> Сеть и UFS",
                    "Отключение iostats экономит мелкие затраты процессора на подсчёт статистики диска. NoMerges отключает попытки ядра склеивать соседние запросы (флеш-память UFS и так быстрая). Кнопка TRIM запускает очистку пустых блоков накопителя, чтобы память со временем не замедлялась.",
                    "iostats=0 отключает обновление счётчиков /sys/block/.../stat на каждый BIO-запрос. nomerges: 0 — полное слияние запросов (сток), 1 — только простые слияния, 2 — отключение слияний (снижает CPU-латентность на чистом случайном I/O). Команда Android StorageManager sm fstrim вызывает ioctl FITRIM на смонтированных разделах f2fs/ext4, передавая контроллеру UFS карту неиспользуемых LBA-блоков для фоновой сборки мусора.",
                    "Запускать UFS TRIM достаточно 1 раз в 1–2 недели; iostats=0 безопасен и полезен всегда."
            ),
            new DocEntry(
                    "tcp_stack_experimental",
                    DocCategory.STORAGE_NET,
                    RiskLevel.EXPERIMENTAL,
                    "Сетевой стек TCP: Cubic/Reno, Fast Open, ECN, Low Latency",
                    "/proc/sys/net/ipv4/{tcp_congestion_control,tcp_fastopen,tcp_ecn,tcp_low_latency}",
                    "Железо -> Ядро / Железо -> Лаб -> Сеть TCP",
                    "Настройки того, как телефон передаёт пакеты по Wi-Fi и мобильной сети. Cubic — современный быстрый алгоритм по умолчанию. TCP Fast Open ускоряет открытие сайтов и серверов, отправляя данные уже в первом пакете. Low Latency просит ядро отдавать приоритет минимальному пингу, а не максимальному объёму трафика.",
                    "TCP CUBIC масштабирует окно перегрузки (cwnd) по кубической функции времени с последней потери пакета (эффективнее устаревшего Reno на сетях с высоким BDP). tcp_fastopen=3 включает TFO для клиента и сервера (экономит 1 RTT через крипто-cookie в SYN). tcp_ecn (2 — пассивный, 1 — активный) позволяет маршрутизаторам сигнализировать о перегрузке без дропа пакетов. tcp_low_latency=1 подсказывает стеку предпочитать быструю доставку пакетов буферизации.",
                    "Оптимально: congestion = cubic, TCP Fast Open = 3, ECN = 2 (пассивный), Low Latency = ВКЛ."
            ),
            new DocEntry(
                    "android_anim_fixed_hwc",
                    DocCategory.EXPERIMENTAL,
                    RiskLevel.EXPERIMENTAL,
                    "Анимации, Fixed Performance Mode и HW Overlays",
                    "settings animation_scale · cmd power set-fixed-performance-mode-enabled · SurfaceFlinger 1008",
                    "Железо -> Ядро / Железо -> Лаб -> Android Framework",
                    "Масштаб анимаций (0.5x) делает интерфейс визуально вдвое быстрее. Fixed Performance Mode — официальный режим Android для стабильных частот в тестах без рывков. Отключение HW Overlays заставляет видеокарту рисовать все слои экрана напрямую (помогает, если мерцают оверлеи, но сажает батарею).",
                    "cmd power set-fixed-performance-mode-enabled true (Android 11+ PowerHAL) фиксирует частоты CPU/GPU в стабильном воспроизводимом коридоре для A/B-профилирования (термотроттлинг при этом остаётся). service call SurfaceFlinger 1008 i32 1 отключает Hardware Composer (HWC) overlays и переводит всю композицию слоёв на GPU (GL/Skia), что полезно при отладке графических артефактов, но повышает энергопотребление и нагрузку GPU.",
                    "Для повседневной отзывчивости ставьте анимации 0.5x–0.75x. Fixed Perf и Отключение HWC включайте только для тестов или отладки артефактов экрана."
            ),

            // 7. MODULES
            new DocEntry(
                    "touch_boost_display_latency",
                    DocCategory.EXPERIMENTAL,
                    RiskLevel.EXPERIMENTAL,
                    "Тач-буст и ускорение отклика экрана",
                    "/dev/cpuctl/{touch,display}/cpu.uclamp.* · touch_dev/touch_doze_analysis · cloud_turbo_sched_enable_speed_touch · long_press_timeout",
                    "Железо -> Лаб -> Тач-буст / Обзор -> Экран и память",
                    "Убирает задержку между касанием пальца и реакцией картинки на экране (touch-to-photon). Полезно в шутерах, ритм-играх и для мгновенного скролла: телефон заранее держит запас мощности для обработки касаний и отрисовки кадра, отключает «засыпание» контроллера тача и ускоряет долгое нажатие.",
                    "В Android/HyperOS потоки InputReader/InputDispatcher и SurfaceFlinger вынесены в отдельные cgroups /dev/cpuctl/touch и /dev/cpuctl/display. Повышение cpu.uclamp.min (например 40% для touch и 25% для display) + latency_sensitive=1 гарантирует мгновенный выход ядер из простоя при касании. Дополнительно отключается touch_doze_analysis в драйвере сенсора Xiaomi, активируется cloud_turbo_sched_enable_speed_touch, FPSGO boost_ta и сокращается secure/long_press_timeout (250 мс вместо 400 мс).",
                    "Включайте «Турбо-тач» в играх или если интерфейс кажется вязким. Для максимальной автономности в обычном режиме верните «Сток»."
            ),
            new DocEntry(
                    "ufs_flash_optimizer",
                    DocCategory.STORAGE_NET,
                    RiskLevel.MODERATE,
                    "Оптимизация UFS 4.0 флеш-памяти (WriteBooster, ClkScale, AH8)",
                    "/sys/devices/platform/soc/*ufshci*/{clkscale_enable,clkgate_enable,auto_hibern8,wb_on,enable_wb_buf_flush} · rq_affinity · nr_requests",
                    "Железо -> Флеш -> Контроллер UFS 4.0",
                    "Ускоряет встроенную флеш-память: игры, уровни, фото и приложения загружаются быстрее и без микроподвисаний. Показывает реальный износ чипа памяти и заполненность скоростного SLC-кэша WriteBooster. В режиме «Турбо UFS» контроллер не сбрасывает частоту шины и не уходит в микросон между чтениями.",
                    "Контроллер UFS 4.0 по умолчанию снижает частоту шины (clkscale_enable=1: 273 -> 458 МГц), отключает тактирование (clkgate_enable=1) и переводит линк M-PHY в сон Auto-Hibern8 через 2 мс простоя (auto_hibern8=2000 мкс). Отключение этих режимов убирает задержку пробуждения на случайных чтениях. WriteBooster (wb_on=1) задействует быстрый SLC-буфер записи; enable_wb_buf_flush=1 ускоряет его фоновый сброс в TLC-массив. В blk-mq параметр rq_affinity=2 возвращает завершение I/O на то же ядро CPU, снижая промахи L1/L2 кэша.",
                    "Держите WriteBooster всегда ВКЛ. «Турбо UFS» отлично подходит для игр и установки тяжёлых файлов; для экономии заряда ночью верните «Сток UFS»."
            ),
            new DocEntry(
                    "f2fs_filesystem_tuning",
                    DocCategory.STORAGE_NET,
                    RiskLevel.MODERATE,
                    "Файловая система F2FS (/data): GC, Discard, Checkpoint и ART",
                    "/sys/fs/f2fs/dm-*/{gc_urgent,discard_granularity,cp_interval} · sm fstrim · cmd package bg-dexopt-job",
                    "Железо -> Флеш -> Файловая система F2FS и обслуживание",
                    "Раздел /data на современных Android работает на F2FS — специальной файловой системе для флеш-памяти. Со временем она фрагментируется, и телефон начинает медленнее записывать файлы. Срочная сборка мусора (GC Urgent), TRIM и перекомпиляция ART возвращают заводскую скорость открытия приложений.",
                    "F2FS — лог-структурированная ФС: все записи идут последовательно в новые сегменты, а старые очищает сборщик мусора (GC). gc_urgent=1 форсирует немедленную очистку грязных сегментов; discard_granularity (16–64 блока по 4 КБ) укрупняет команды TRIM, снижая нагрузку на контроллер и износ NAND; cp_interval (30–120 с) задаёт период сброса метаданных checkpoint. Кнопка ART запускает cmd package bg-dexopt-job, компилируя горячие методы приложений в нативный ARM64-код.",
                    "Включайте gc_urgent=1 на 2–3 минуты на зарядке раз в неделю (затем возвращайте в 0), а discard_granularity=64 и cp_interval=60 берегут флеш-память."
            ),
            new DocEntry(
                    "ram_advanced_compaction_lmkd",
                    DocCategory.MEMORY_ZRAM,
                    RiskLevel.MODERATE,
                    "Оптимизация ОЗУ: Дефрагментация, MGLRU TTL, Watermark и LMKD",
                    "/proc/sys/vm/{compact_memory,watermark_scale_factor,min_free_kbytes} · lru_gen/min_ttl_ms · device_config max_cached_processes",
                    "Железо -> ОЗУ",
                    "Расширенное управление оперативной памятью. «Дефрагментация ОЗУ» (compact_memory) собирает разрозненные куски свободной памяти в цельные блоки — исчезают тормоза камеры и игр. MGLRU min_ttl_ms защищает открытые приложения от преждевременного вытеснения, а лимит фоновых процессов решает, сколько программ система держит «наготове».",
                    "Запись 1 в /proc/sys/vm/compact_memory запускает миграцию страниц и компактификацию зон памяти (нужно для непрерывных DMA/CMA буферов GPU/ISP). /sys/kernel/mm/lru_gen/min_ttl_ms задаёт минимальное время жизни страниц рабочего набора в миллисекундах до права на вытеснение (защищает от thrashing). watermark_scale_factor (10–150) задаёт зазор между порогами min/low/high для раннего запуска kswapd, min_free_kbytes — аварийный резерв ядра. device_config activity_manager/max_cached_processes ограничивает число фоновых кэшированных процессов в связке с PSI-демоном lmkd.",
                    "Для игр используйте 1-тап профиль «Игры» (MGLRU 1000 мс + watermark 100 + дефрагментация); если часто переключаетесь между мессенджерами и браузером — «Многозадачность»."
            ),
            new DocEntry(
                    "module_smart_island",
                    DocCategory.MODULES,
                    RiskLevel.SAFE,
                    "SmartIsland и совместимость с HyperIsland",
                    "TYPE_ACCESSIBILITY_OVERLAY · NotificationListenerService · DynamicIslandWindow",
                    "Модули -> SmartIsland и HyperIsland",
                    "Интерактивная «пилюля» вокруг фронтальной камеры: показывает музыку с обложкой и эквалайзером, уведомления, таймер, секундомер и мощность зарядки. Умеет автоматически уступать встроенному острову Xiaomi HyperOS, чтобы они не накладывались друг на друга.",
                    "Работает через RigCoreAccessibilityService (окно TYPE_ACCESSIBILITY_OVERLAY позволяет рисовать в области системного выреза без конфликта с защищёнными окнами) и SmartNotificationListener (медиа-сессии, уведомления). Мониторинг окон accessibility определяет появление системного окна HyperIsland (DynamicIslandWindow) и применяет выбранную политику: AUTO_YIELD (временно скрыть RigCore), SUPPRESS_HYPER (подавить системный) или ALWAYS_ON.",
                    "Если встроенный остров Xiaomi мешает — выберите режим «Уступать» (мягко) или «Подавить» (полная замена на SmartIsland)."
            ),
            new DocEntry(
                    "module_hud_gamespace",
                    DocCategory.MODULES,
                    RiskLevel.SAFE,
                    "Оверлей HUD, Game Space и пауза HyperCool",
                    "TYPE_APPLICATION_OVERLAY · ForegroundService · SIGSTOP / SIGCONT",
                    "Игры / Модули -> Оверлей HUD",
                    "HUD выводит поверх игр компактную строку или график: FPS, температуру, ватты, частоты CPU/GPU и ОЗУ (есть режим сквозных касаний, чтобы не мешал нажимать кнопки). Game Space автоматически включает нужный профиль при запуске игры и может ставить сторонний HyperCool на паузу на время игры, а после выхода — возвращать его обратно.",
                    "CoreForegroundService обновляет оверлей с шагом 500–2000 мс. При входе в игру из списка GameProfileStore применяются сохранённые лимиты CPU/GPU/Гц/DND и открывается свайп-шторка. HyperCoolBridge посылает POSIX-сигнал SIGSTOP процессам HyperCool на время игровой сессии (записывая PID в файл для автовосстановления при сбое) и SIGCONT при выходе из игры.",
                    "Для максимального удобства включите «Выдать все разрешения через Root» во вкладке Модули — все доступы для HUD, острова и Game Space подключатся за секунду."
            ),
            new DocEntry(
                    "module_launcher_temproot",
                    DocCategory.MODULES,
                    RiskLevel.SAFE,
                    "Minimal Launcher, темы Linux и временный Root",
                    "ComponentName(MinimalLauncherActivity) · KernelSU / su temp session",
                    "Модули -> Minimal Launcher / Оформление Linux",
                    "Minimal Launcher — сверхлёгкий текстовый рабочий стол в стиле Linux с часами, телеметрией и 8 закреплёнными приложениями (по умолчанию выключен). Все системные настройки RigCore рассчитаны на временный Root: они применяются в оперативной памяти текущей сессии и полностью сбрасываются после обычной перезагрузки телефона.",
                    "Компонент MinimalLauncherActivity объявлен в манифесте с android:enabled=\"false\" и активируется динамически через PackageManager.setComponentEnabledSetting(). Архитектура RigCore намеренно не модифицирует разделы /system, /vendor и boot-скрипты: все записи идут в эфемерные узлы /sys, /proc, /dev/cpuctl и runtime-службы Android, что исключает риск бутлупа при экспериментах.",
                    "Если после экспериментов что-то ведёт себя странно — нажмите «Сбросить все экспериментальные» во вкладке Железо -> Лаб или просто перезагрузите телефон."
            )
    ));

    public static List<DocEntry> allEntries() {
        return ENTRIES;
    }

    public static List<DocEntry> filter(DocCategory category, String query) {
        String q = query != null ? query.trim().toLowerCase(Locale.ROOT) : "";
        List<DocEntry> out = new ArrayList<>();
        for (DocEntry e : ENTRIES) {
            boolean catMatch;
            if (category == null || category == DocCategory.ALL) {
                catMatch = true;
            } else if (category == DocCategory.EXPERIMENTAL) {
                catMatch = (e.category == DocCategory.EXPERIMENTAL || e.risk == RiskLevel.EXPERIMENTAL);
            } else {
                catMatch = (e.category == category);
            }
            if (!catMatch) {
                continue;
            }
            if (q.isEmpty() || matchesQuery(e, q)) {
                out.add(e);
            }
        }
        return out;
    }

    private static boolean matchesQuery(DocEntry e, String q) {
        return e.title.toLowerCase(Locale.ROOT).contains(q)
                || e.pathOrApi.toLowerCase(Locale.ROOT).contains(q)
                || e.whereInApp.toLowerCase(Locale.ROOT).contains(q)
                || e.simpleText.toLowerCase(Locale.ROOT).contains(q)
                || e.technicalText.toLowerCase(Locale.ROOT).contains(q)
                || e.tips.toLowerCase(Locale.ROOT).contains(q);
    }
}
