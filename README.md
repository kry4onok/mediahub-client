# MediaHub Client

Клиент MediaHub на Kotlin Multiplatform и Compose Multiplatform: Android и iOS. Общие экраны и состояния находятся в `shared/src/commonMain`, платформенные HTTP engines, Keystore/Keychain и запуск — в `androidMain`/`iosMain` и тонких native host-проектах.

Backend: [mediahub-server](https://github.com/kry4onok/mediahub-server). В серверном репозитории этот проект подключается как Git submodule `client/`: Git фиксирует конкретный коммит совместимого клиента. Клиент собирается самостоятельным Gradle build и не включает исходники сервера.

## Интерфейс

Адаптивный интерфейс Android/iOS: Material 3 с сиреневым акцентом на Android; Calf, UIKit-панели, системные диалоги и нейтральное оформление с синим акцентом на iOS. Обе платформы поддерживают светлую и тёмную темы. [Решения по iOS и рекомендации Apple](docs/ios-design.md). Стартовый раздел — коллекция: продолжение просмотра, +1 серия с проверкой версии, завершение фильма, статусы и личные оценки. Избранное хранится на сервере отдельно от прогресса и сохраняется после его удаления. Подключение открывается из верхней панели входа и настроек профиля.

Профиль содержит аккаунт и настройки оформления: системную/светлую/тёмную тему, увеличенный текст и сброс. Выбор сохраняется на устройстве после перезапуска. Второстепенные действия выделены обводкой, удаление и выход — цветом ошибки. После обновления профиля прошли 60 host + 60 Native тестов и проверка сохранения оформления в настоящих приложениях обеих платформ.

Каталог включает реальный серверный поиск/импорт AniList и TMDB. Для TMDB нужен `TMDB_ACCESS_TOKEN` в окружении catalog; без него источник явно недоступен. Пароль и ключ провайдера не сохраняются в клиентском коде. Типографические обложки содержат реальные названия, отсутствующие постеры и рейтинги не выдумываются.

Актуальная проверка редизайна: [прогоны и ограничения](docs/verification/2026-12-23-after-hours.md), [настоящие Android/iOS-снимки](screens/after-hours/README.md). Результаты предыдущей версии приведены ниже отдельно.

Проверка оставшихся замечаний 26 декабря: 56 host + 56 Native/Keychain тестов; Android и iOS сценарии поиска, фильтров и профиля повторно пройдены; живые AniList и TMDB (фильм + сериал) проверены через backend и native UI. [Исправления и результаты](docs/verification/2026-12-26-remaining-fixes.md), [новые реальные снимки](screens/remaining-fixes/README.md).

Историческая проверка 25 декабря: 53 host + 53 Native/Keychain теста, 2 Android Keystore теста, 12 разных iOS UI-сценариев и 7 Android сценариев прошли. Проверялись настоящий REST, сохранение после обновления, конфликты версий, потеря ответа, шрифт и клавиатура. Результаты этой версии и замечания на тот момент — в [историческом отчёте](docs/verification/2026-12-25-final-review.md). [Порядок показа на экзамене](https://github.com/kry4onok/mediahub-server/blob/features/lab-4/docs/exam-demo.md).

[iOS с Calf — реальные экраны и проверенные сценарии](screens/apple-native/README.md). [Результаты проверки](docs/verification/2026-12-26-ios-calf.md).

## Подготовка

Требуются JDK 21, Android SDK (platform 37.1, build-tools 36.0.0) и, на macOS, Xcode с iOS Simulator. Версии Kotlin, Compose, AGP и библиотек закреплены в `gradle/libs.versions.toml`, Gradle wrapper проверяет SHA-256 дистрибутива.

1. Использовать backend из ветки `features/lab-4`, где есть точечные GET-запросы медиатеки. В checkout backend запустить `server/scripts/dev-up.sh` и дождаться готовности сервисов.
2. Затем запускать один мобильный симулятор. На машине с 8 GB RAM холодные сборки и подготовку симуляторов выполнять последовательно.
3. Для Android указать SDK в игнорируемом `local.properties`: `sdk.dir=/absolute/path/to/Android/sdk`.

Адреса Debug по умолчанию: Android Emulator — `http://10.0.2.2:8080`, iOS Simulator — `http://localhost:8080`. Адрес меняется в приложении. Release принимает HTTPS. Android 17 требует разрешения локальной сети; iOS Debug допускает локальный HTTP. Токен хранится в Keystore/Keychain по origin; пароль существует только в памяти формы.


Совместимую пару сервера и клиента можно получить одной командой:

```sh
git clone --branch features/lab-4 --recurse-submodules https://github.com/kry4onok/mediahub-server.git
cd mediahub-server
server/scripts/dev-up.sh
cd client
```

Submodule фиксирует проверенный коммит клиента. При работе напрямую в этом репозитории backend нужно подготовить отдельно из указанной ветки.

## Сборка

Из корня этого репозитория:

```sh
./gradlew ktlintCheck :shared:testAndroidHostTest :androidApp:assembleDebug
```

APK: `androidApp/build/outputs/apk/debug/androidApp-debug.apk`.

На macOS:

```sh
xcodebuild -project iosApp/iosApp.xcodeproj -scheme iosApp \
  -sdk iphonesimulator -configuration Debug \
  -destination 'generic/platform=iOS Simulator' \
  -derivedDataPath build/ios ARCHS=arm64 ONLY_ACTIVE_ARCH=YES \
  CODE_SIGN_IDENTITY=- CODE_SIGNING_REQUIRED=NO build
```

Xcode сам вызывает Gradle для общего framework. Simulator использует ad hoc signing с entitlements для Keychain; платный аккаунт Apple не требуется. Для физического iPhone нужно выбрать собственную signing team в Xcode.

[Обновлённая форма входа и регистрации — реальные экраны Android/iOS](screens/auth-refresh/README.md).

## Сценарии и проверка

[USE_CASES.md](USE_CASES.md) описывает вход, регистрацию, поиск, медиатеку, прогресс и оценку, конфликт версий, удаление, профиль и восстановление после сетевой ошибки. [Условие лабораторной](docs/lab-4/assignment.md). Настоящие снимки экранов хранятся в `screens/`.

На Android и iOS проверены регистрация/вход, поиск, медиатека с прогрессом и оценками, удаление с подтверждением, профиль, восстановление сессии после перезапуска и выход. Долгая операция с обрывом связи и потеря ответа после сохранения показаны в настоящих приложениях на обеих платформах; счётчики подтверждают отсутствие повторной записи.

В предыдущей версии (17 декабря) прошли 41 host-тест, 41 тест iOS Simulator (включая Keychain), KtLint с проверкой исходников Android launcher и сборки APK/`.app`. Два Android device-теста Keystore и четыре теста fault proxy также прошли. Подробные результаты и команды — в [документе проверки](docs/verification/README.md); [индекс снимков обеих платформ](screens/README.md).

Каталог для демонстрации заполняется реальными REST-запросами:

```sh
python3 scripts/seed-demo.py --email reader@mediahub.app
```

Скрипт запросит пароль без отображения ввода. Он не печатает и не сохраняет пароль/токен, не перезаписывает существующие произведения. Шесть исходных записей и ссылки на источники — в `tools/demo-catalog.json`; внешние рейтинги не выдумываются. Для автоматического локального запуска можно указать имя переменной окружения через `--password-env`.


[Запуск на настоящем iPhone: подпись, Developer Mode и подключение к серверу](docs/physical-iphone.md).

## Запуск собранного приложения

Скрипты работают из любой директории; устройство нужно предварительно запустить. Указывается конкретный serial/UDID, чтобы не затронуть другое устройство.

```sh
sh scripts/build.sh android
sh scripts/run.sh android emulator-5556
# На macOS с уже запущенным iOS Simulator:
sh scripts/build.sh ios
sh scripts/run.sh ios YOUR_SIMULATOR_UDID
```

Список устройств: `adb devices` и `xcrun simctl list devices`. Для Apple Silicon используется ARM64 Simulator. Сборка `sh scripts/build.sh all` выполняет платформы последовательно.

[Демонстрация сетевого сбоя](docs/network-demo.md) включает задержку, потерю ответа после реального сохранения и проверку числа PATCH. [Описание архитектуры](docs/architecture.md) объясняет границы общего кода, сессии и путь изменения данных.
