![RigCore 0.1-beta Banner](docs/banner.jpg)

# RigCore (`0.1-beta`)

Нативная системная Linux-утилита для Android (MediaTek / HyperOS и устройства с Root / temp root) в стиле **Arch Linux / Linux Mint / `btop`** — без рекламы, трекеров, сторонних SDK и лишней визуальной мишуры. Собирается напрямую инструментами Android SDK (`aapt2`, `javac`, `d8`, `zipalign`, `apksigner`) без Gradle.

> Native Linux-inspired Android hardware & telemetry suite (`btop` meters, thermal limit control, UFS 4.0 / F2FS flash optimization, RAM/MGLRU tuning, Touch Boost, Game Space, SmartIsland, HUD, Minimal Launcher, built-in `man` reference) — zero external dependencies, licensed under **GPL-3.0**.

**Скачать APK:** [GitHub Releases (`v0.1-beta`)](https://github.com/adekbat307/rigcore/releases/latest)

## Возможности

- **Системный монитор (`Обзор`)**
  - Два режима: **`btop / Шкалы`** (24-сегментные шкалы `CPU`, `GPU`, `MEM`, `BAT` + плитки `FPS` и `THERMAL`) и аналоговый **«Режим Стрелка»** (260° тахометр с плавной интерполяцией).
  - **6 готовых профилей телефона (1 тап):** `Автономность`, `Ежедневный баланс`, `Холодный гейминг`, `Турбо / Бенчмарк`, `Ночной / Эко`, `Холодная зарядка (Bypass)`.
  - Профили CPU, выбор частоты экрана (`30 / 60 / 90 / 120 Гц`), очистка кэша/RAM (`drop_caches`).
- **Управление железом (`CPU | GPU | ОЗУ | Термо | Флеш | Лаб`)**
  - **CPU:** покластерные governor и `scaling_min/max`, сброс к стоку.
  - **GPU:** MediaTek `gpufreqv2` + `GED` (динамический потолок / фикс OPP) + fallback `devfreq`.
  - **ОЗУ:** профили ОЗУ (`Игры / Многозадачность / Сток`), дефрагментация `compact_memory`, `MGLRU` + `min_ttl_ms`, `watermark_scale_factor`, `min_free_kbytes`, лимит кэша `LMKD` (`max_cached_processes`), шина `LPDDR5X DVFSRC`, а также `ZRAM` (`swappiness`, размер, алгоритм с OOM-защитой).
  - **Термо:** управление `mi_thermald` / `thermald` / `sconfig` (`Сток`, `Игровой`, `Без лимитов`, `Стоп демонов`), снятие лимита яркости, настраиваемая автозащита от перегрева (`Выкл / 47°C / 50°C / 54°C`), 30-секундный стресс-тест CPU, датчики `thermal_zone*` и ручной **Bypass Charging (`input_suspend`)**.
  - **Флеш:** оптимизация **UFS 4.0** (мониторинг износа и SLC-буфера WriteBooster, `Турбо UFS`, `clkscale_enable`, `clkgate_enable`, `auto_hibern8`, `wb_on`, `enable_wb_buf_flush`), **F2FS `/data`** (`gc_urgent`, `discard_granularity`, `cp_interval`), `blk-mq` (`scheduler`, `read_ahead_kb`, `rq_affinity`, `nr_requests`, `iostats`), `UFS TRIM`, `ART bg-dexopt-job`, анимации Android, TCP и FPSGO.
  - **Лаб (Тач-буст и эксперименты ядра, runtime-only):** **Тач-буст / отклик экрана** (`Турбо-тач`, `/dev/cpuctl/touch` и `/dev/cpuctl/display` `uclamp`/`latency_sensitive`, `HyperOS Speed Touch`, `touch_doze_analysis`, `long_press_timeout`), `Top-App uclamp`, `EAS`, `MGLRU`, `THP`, `dirty_ratio`, MediaTek `GED / FPSGO / DVFSRC`, `TCP Fast Open / ECN / Low Latency`, `Thermal HAL Override`, `Fixed Performance Mode`, `SurfaceFlinger HW Overlays` и сброс в 1 тап.
- **Встроенный справочник (`Справка` / `man rigcore`)**
  - Подробная документация по всем функциям приложения и экспериментальным узлам ядра на двух уровнях: **«Просто»** (понятным языком) и **«Подробно / Ядро»** (архитектура Linux, Android Framework и MediaTek) с мгновенным поиском и фильтром по категориям.
- **SmartIsland и HyperIsland**
  - 5 готовых шаблонов острова, сосуществование с Xiaomi `DynamicIslandWindow` (`Уступать` / `Подавить` / `Всегда`), сплит вокруг камеры, пружинные анимации морфинга, скруглённые обложки, 5-полосный эквалайзер, фильтр уведомлений, таймер/секундомер и быстрый термопрофиль.
- **Оверлей HUD, Game Space и Minimal Launcher**
  - Перетаскиваемый HUD (`Компакт` / `Две строки` / `График`), Game Space с паузой `HyperCool` и шторкой, опциональный текстовый HOME-лаунчер.
- **Оформление Linux (6 тем + 2 компоновки)**
  - Темы: **Arch Linux**, **Linux Mint-Y**, **Gruvbox Dark**, **Nord**, **Catppuccin Mocha**, **TTY / OLED**.
  - Компоновки: **Arch / TUI** (`3dp` `1px`-рамки, `JetBrains Mono`) и **Mint / GTK** (`7dp`, `Inter` + `JetBrains Mono`).

## Сборка и тестирование

Требования: **JDK 17+**, **Python 3**, **Android SDK Platform 35** и **Build-Tools**.

```bash
# Юнит- и аудит-тесты (66 тестов)
bash ./run-tests.sh

# Сборка APK (dist/RigCore-0.1-beta.apk)
ANDROID_SDK_ROOT=/path/to/android-sdk bash ./build.sh
```

## Лицензия

Copyright (C) 2026 [adekbat307](https://github.com/adekbat307) — **GNU General Public License v3.0 (GPL-3.0)** ([LICENSE](LICENSE)).
