![RigCore 0.1-beta Banner](docs/banner.jpg)

# RigCore (`0.1-beta`)

[![License: GPL v3](https://img.shields.io/badge/License-GPLv3-1793D1?style=flat-square)](LICENSE)
[![Release](https://img.shields.io/badge/Release-v0.1--beta-4CAF7D?style=flat-square)](https://github.com/adekbat307/rigcore/releases/latest)
[![Platform](https://img.shields.io/badge/Android-9%2B%20(API%2028%E2%80%9335)-282E38?style=flat-square)](app/src/main/AndroidManifest.xml)
[![APK Size](https://img.shields.io/badge/APK-~815%20KB-282E38?style=flat-square)](https://github.com/adekbat307/rigcore/releases/latest)
[![Tests](https://img.shields.io/badge/Tests-66%20passing-4CAF7D?style=flat-square)](run-tests.sh)

Нативная системная Linux-утилита для Android (**MediaTek Dimensity / Xiaomi HyperOS** и любые Android-устройства с **Root / временным Root**) в чистом стиле **Arch Linux / Linux Mint / `btop`**.

Ноль рекламы, ноль трекеров, ноль сторонних SDK и библиотек — чистая Java 17 + Android SDK (`aapt2`, `javac`, `d8`, `zipalign`, `apksigner`) без Gradle. Все системные настройки работают **только в текущей сессии** и полностью сбрасываются после перезагрузки, что безопасно для `temp root` (`KernelSU` / `Magisk`).

> **EN:** Lightweight (~815 KB), zero-dependency Linux-style (`Arch / Mint / btop`) Android hardware, thermal, UFS 4.0 / F2FS flash, RAM / MGLRU, Touch Boost, Game Space, SmartIsland & HUD toolkit with a built-in dual-level (`Simple` + `Kernel`) reference manual. Runtime-only (temp-root safe). Licensed under **GNU GPL-3.0**.

### Скачать

- **Готовый APK:** [GitHub Releases — `RigCore-0.1-beta.apk`](https://github.com/adekbat307/rigcore/releases/latest)
- **Требования:** Android 9+ (`minSdk 28`, `targetSdk 35`); для записи в `sysfs`/`proc` нужен Root (`su` / KernelSU / Magisk), без Root доступен мониторинг через Android SDK.

---

## Обзор модулей

| Раздел | Что внутри |
| :--- | :--- |
| **Обзор (`Dashboard`)** | 24-сегментные шкалы `btop` (`CPU`, `GPU`, `MEM`, `BAT`, `FPS`, `THERMAL`) + аналоговый **«Режим Стрелка»** (260° тахометр), график нагрузки, **6 профилей устройства в 1 тап**, частота экрана (`30/60/90/120 Гц`), быстрый **Тач-буст**, очистка кэша (`drop_caches`). |
| **Железо → `CPU`** | Управление частотами (`scaling_min/max_freq`) и губернаторами (`sugov_ext`, `schedutil`, `performance`, `powersave`, `conservative`) по каждому кластеру ядер + сброс к стоку. |
| **Железо → `GPU`** | MediaTek **`gpufreqv2`** + **`GED`** (таблица OPP с MHz и mV, динамический потолок, фикс OPP, сброс в Авто `-1`) + универсальный fallback `devfreq`. |
| **Железо → `ОЗУ`** | Профили ОЗУ (**`Игры` / `Многозадачность` / `Сток`**), дефрагментация **`compact_memory`**, **`MGLRU`** + **`min_ttl_ms`**, `watermark_scale_factor`, `min_free_kbytes`, лимит фонового кэша **`LMKD`** (`max_cached_processes`), частота шины **`LPDDR5X DVFSRC`**, а также полный контроль **`ZRAM`** (`swappiness`, размер, `lz4 / zstd / lzo-rle`) с OOM-защитой. |
| **Железо → `Термо`** | Управление Xiaomi **`mi_thermald` / `thermald` / `sconfig`** (`Сток`, `Игровой`, `Без лимитов`, `Стоп демонов`), снятие лимита яркости экрана, настраиваемая автозащита от перегрева (**`Выкл / 47°C / 50°C / 54°C`**), ручной **Bypass Charging** (`input_suspend`), 30-секундный стресс-тест CPU и живой список датчиков `thermal_zone*`. |
| **Железо → `Флеш`** | Оптимизация **UFS 4.0** (мониторинг частоты шины, износа чипа и SLC-буфера **WriteBooster**, пресет **«Турбо UFS»**, `clkscale_enable`, `clkgate_enable`, `auto_hibern8`, `wb_on`, `enable_wb_buf_flush`), **F2FS `/data`** (`gc_urgent`, `discard_granularity`, `cp_interval`), очередь **`blk-mq`** (`scheduler`, `read_ahead_kb`, `rq_affinity`, `nr_requests`, `iostats`), **`UFS TRIM`** (`sm fstrim`), **`ART Dexopt`** (`bg-dexopt-job`), анимации Android, TCP и FPSGO. |
| **Железо → `Лаб`** | **Тач-буст и отклик экрана** (`Турбо-тач`, `/dev/cpuctl/{touch,display}` `uclamp` / `latency_sensitive`, `HyperOS Speed Touch`, `touch_doze_analysis`, `long_press_timeout`), `Top-App uclamp`, `EAS` (`sched_energy_aware`), `THP`, `dirty_ratio`, MediaTek `GED gpu_boost_level`, `FPSGO boost_ta / boost_VIP / ceiling`, `TCP Fast Open / ECN / Low Latency`, `Thermal HAL Override`, `Fixed Performance Mode`, `SurfaceFlinger HW Overlays` и сброс всех экспериментов в 1 тап. |
| **Игры (`Game Space`)** | Автоматическое применение игровых профилей (CPU, GPU, Гц, DND, очистка RAM), свайп-шторка с живой телеметрией и автоматическая пауза стороннего `HyperCool` (`SIGSTOP`/`SIGCONT`) на время игровой сессии. |
| **Модули** | **SmartIsland** (5 шаблонов, совместимость с Xiaomi `DynamicIslandWindow`: `Уступать` / `Подавить` / `Всегда`, сплит вокруг камеры, обложки, 5-полосный эквалайзер, таймер/секундомер, быстрая панель), перетаскиваемый **HUD** (11 метрик, график, сквозные касания), опциональный **Minimal Launcher** и 6 тёмных тем Linux (**Arch**, **Mint-Y**, **Gruvbox**, **Nord**, **Catppuccin Mocha**, **TTY OLED**) + 2 компоновки (**Arch / TUI** и **Mint / GTK**). |
| **Справка (`man rigcore`)** | Встроенная база из **30 подробных статей** по каждой функции и экспериментальному узлу ядра в двух режимах — **«Просто»** (понятным языком) и **«Подробно / Ядро»** (архитектура Linux/Android/MediaTek и точные пути `sysfs`), с живым поиском и фильтром по категориям. |

---

## Безопасность и временный Root (`temp root`)

- **Никаких изменений системных разделов:** RigCore не правит `/system`, `/vendor`, `boot` и не ставит boot-скрипты. Все параметры записываются только в runtime-узлы `/sys`, `/proc`, `/dev/cpuctl` и службы текущей сессии — после обычной перезагрузки телефон полностью возвращается в заводское состояние.
- **Аппаратная защита SoC всегда активна:** отключение программной автозащиты или остановка `mi_thermald` не затрагивают встроенную аппаратную отсечку кристалла (~119°C) и контроллера питания PMIC.
- **OOM-защита ZRAM:** перед изменением размера/алгоритма проверяется наличие достаточного запаса `MemAvailable` (+512 МБ), чтобы `swapoff` не повесил систему.
- **Защита от инъекций:** все пути `sysfs`, имена планировщиков, губернаторов и диапазоны значений проходят строгую валидацию (`CommandSanitizer`).

---

## Быстрый старт

1. Скачай и установи `RigCore-0.1-beta.apk` из раздела [Releases](https://github.com/adekbat307/rigcore/releases/latest).
2. Выдай Root-доступ приложению в **KernelSU / Magisk**.
3. Перейди во вкладку **Модули → Разрешения и система** и нажми **«Выдать все разрешения через Root»** (автоматически подключает HUD, SmartIsland, доступ к уведомлениям, статистику и белый список батареи).
4. Открой вкладку **Справка**, если хочешь разобраться, за что отвечает любой параметр ядра — там есть переключение **«Просто / Подробно / Всё сразу»**.

---

## Сборка и тестирование из исходников

Требования: **JDK 17+**, **Python 3**, **Android SDK Platform 35** и **Build-Tools**. Собирается как на ПК (Linux/CI), так и прямо на ARM64 Android.

```bash
# Юнит- и аудит-тесты (66 тестов в 19 классах)
bash ./run-tests.sh

# Сборка и подпись APK (dist/RigCore-0.1-beta.apk)
ANDROID_SDK_ROOT=/path/to/android-sdk bash ./build.sh
```

<p align="center">
  <img src="docs/showcase-card.jpg" alt="RigCore Emblem" width="280" />
</p>

---

## Лицензия

Copyright (C) 2026 [adekbat307](https://github.com/adekbat307).
Распространяется под лицензией **GNU General Public License v3.0 (GPL-3.0)** — см. [LICENSE](LICENSE).
