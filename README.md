# HereList

**Открытый музыкальный клиент YouTube Music для Windows и Android, разработанный на Kotlin Multiplatform.**

HereList — единое кроссплатформенное приложение для компьютеров и мобильных устройств с выразительным интерфейсом на Material Design 3, офлайн-загрузками, синхронизированными текстами и статистикой прослушиваний.

## Возможности

- **Главная лента и поиск:** Рекомендации YouTube Music, фильтры по настроениям и жанрам (со стрелками прокрутки в ПК-версии), а также быстрый поиск треков через InnerTubeX.
- **Плейлисты и альбомы:** Просмотр подборок YouTube Music и локальных плейлистов, добавление в очередь и кнопка **«Скачать всё»** для сохранения целых альбомов и плейлистов на всех платформах.
- **Мини-плеер и полноэкранный плеер:** Синхронизированный прогресс, перемешивание очереди начиная с текущего трека, повторы, управление скоростью, пресеты эквалайзера, нормализация громкости и таймер сна.
- **Тексты песен (LRC):** Автоматический поиск и синхронизированная подсветка строк из LRCLIB и YouTube Music с перемоткой по нажатию на строку.
- **Аккаунт Google / YouTube Music:** Вход через встроенное окно на Android и WebView / Edge CDP / cookie на Windows для доступа к персональным плейлистам и ленте.
- **Персонализация и статистика:** Динамические палитры Material You / Matugen (ПК) / из обложки трека, еженедельная статистика по артистам, трекам и альбомам, а также сохраняемые настройки и пасхалки.

## Технологии

| Область | Технология |
| --- | --- |
| Язык | Kotlin |
| Общий код | Kotlin Multiplatform |
| Интерфейс | Compose Multiplatform (Material Design 3) |
| Сеть и YouTube Music | Ktor, InnerTubeX |
| Аудио на Android | Media3 ExoPlayer и MediaSessionService |
| Аудио на Windows | FFmpeg / ffplay с локальным range-прокси |
| Сборка | Gradle |

## Структура проекта

- `composeApp` — общий интерфейс, плеер, сетевой клиент, хранилище и платформенные реализации
- `androidApp` — приложение для Android
- `desktopApp` — настольное приложение для Windows

## Сборка и запуск

Для разработки понадобится JDK 17 и Android SDK (для сборки Android-версии). Gradle Wrapper включён в репозиторий.

### Android

Сборка Debug или Release APK:

```powershell
.\gradlew.bat :androidApp:assembleDebug
.\gradlew.bat :androidApp:assembleRelease
```

### Windows и Linux (ПК-версия)

Запуск из исходников или сборка дистрибутива:

```powershell
# Запуск из исходников
.\gradlew.bat :desktopApp:run

# Windows: портативная папка и установщики (.exe, .msi)
.\gradlew.bat :desktopApp:createReleaseDistributable :desktopApp:packageReleaseDistributionForCurrentOS

# Linux (сборка fat JAR с Linux x64 Skiko, работает и на Windows)
.\gradlew.bat :desktopApp:packageReleaseUberJarForCurrentOS -PdesktopTarget=linux-x64
```

Нативной сборкой непосредственно под Linux (`.deb` / `AppImage`) можно собрать командой:

```bash
./gradlew :desktopApp:createReleaseDistributable :desktopApp:packageReleaseDistributionForCurrentOS
```

Для воспроизведения музыки на Windows и Linux требуется `ffmpeg`/`ffplay` (`winget install Gyan.FFmpeg` на Windows или `sudo apt install ffmpeg` на Ubuntu/Debian). Для запуска `HereList-Linux-x64.jar` на Linux требуется Java 17+.

В **Portable-версиях** (рядом с файлом `portable.txt`) настройки, авторизация и скачанные треки автоматически сохраняются в локальную папку `data/` рядом с приложением.

### Тесты

```powershell
.\gradlew.bat :composeApp:desktopTest
```

## Лицензия

Проект распространяется по лицензии [MIT](LICENSE).

## Отказ от ответственности

HereList — независимый проект. Он не связан с Google или YouTube, не одобрен и не спонсируется этими компаниями.

YouTube и YouTube Music являются товарными знаками Google LLC. Использование связанных с ними сервисов и материалов регулируется соответствующими условиями и правилами. Офлайн-загрузка предназначена только для личного воспроизведения в рамках доступных потоков без обхода DRM.
