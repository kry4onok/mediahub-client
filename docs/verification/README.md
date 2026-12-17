# Фактическая проверка лабораторной №4

Проверки выполняются на настоящих Android/iOS-приложениях с REST backend MediaHub. Тестовые аккаунты локальные и предназначены только для демонстрации. HTTP-контракты в unit-тестах используют Ktor MockEngine; основные пользовательские сценарии работают с реальным сервером.

## Сценарии на обеих платформах

- Регистрация, вход, поиск и чтение каталога.
- Добавление в медиатеку, сохранение прогресса и личной оценки, перечитывание с сервера, очистка оценки.
- Отмена выхода из черновика и «Сохранить и выйти».
- Отмена удаления, подтверждение удаления, пустая медиатека.
- Изменение имени, завершение и новый запуск приложения: настоящий Keychain восстанавливает JWT, GET возвращает сохранённое имя.
- Отмена выхода, подтверждение выхода и ещё один запуск без восстановленной сессии.
- Задержка PATCH восемь секунд и обрыв до передачи серверу: видимая загрузка, конечная ошибка, сохранённый ввод, GET перед явным повтором.
- Потеря ответа после реального PATCH 200: один PATCH, GET подтверждает сохранённое имя. [События прокси](ios-network-events.json) не содержат тел запросов, паролей и токенов.
- Увеличенный системный шрифт `extra-extra-extra-large`: поля и кнопка регистрации достижимы прокруткой. После проверки возвращён исходный `large`.
- Регрессия быстрого ввода полного пароля проверена в трёх новых запусках.

Xcode UI tests находятся в `iosApp/MediaHubUITests/MediaHubUITests.swift`. `testRealBackendJourney` последовательно выполняет сценарии и возвращает обычный origin `http://localhost:8080`; `testLargeTextFormAccess` проверяет доступность формы. Для проверки увеличенного шрифта перед отдельным тестом выполнить `xcrun simctl ui UDID content_size extra-extra-extra-large`, после — `content_size large`.

Перед UI test поднять backend, заполнить каталог через `scripts/seed-demo.py` и запустить `python3 tools/fault_proxy.py`. Используется выделенный Simulator; приложение изменяет только тестовый аккаунт. На холодном backend первое чтение или gRPC-вызов может превысить deadline: тест выполняет доступный пользователю повтор чтения, а при неопределённом добавлении сначала GET-проверку. Таймауты и защита от повторной записи сохраняются.

Общие проверки: 35 host-тестов и 35 тестов iOS Simulator (включая настоящее хранилище Keychain) прошли без ошибок и пропусков. KtLint проверяет также исходники Android launcher, Android APK и iOS `.app` собраны. На Android через настоящие видимые элементы управления также прошли все перечисленные бизнес-сценарии и оба сетевых сбоя. Восстановление сессии проверено завершением процесса и новым запуском; профиль перечитан с сервера. [События Android-прокси](android-network-events.json) подтверждают один PATCH при двух быстрых нажатиях и один PATCH при потере ответа после сохранения. Android-снимки включают системное разрешение локальной сети.


## Команды повторной проверки

Из корня клиента, с уже запущенным выделенным Simulator:

```sh
MEDIAHUB_IOS_DEVICE=YOUR_SIMULATOR_UDID ./gradlew :shared:iosSimulatorArm64Test
xcodebuild -project iosApp/iosApp.xcodeproj -scheme iosApp \
  -sdk iphonesimulator -configuration Debug \
  -destination 'platform=iOS Simulator,id=YOUR_SIMULATOR_UDID' \
  -derivedDataPath build/ios -parallel-testing-enabled NO \
  ARCHS=arm64 ONLY_ACTIVE_ARCH=YES CODE_SIGN_IDENTITY=- CODE_SIGNING_REQUIRED=NO test
```

UI tests требуют работающих backend и fault proxy, а также каталога из `tools/demo-catalog.json`. Все три проверки можно запустить вместе; бизнес-сценарий сам начинает с экрана входа и заканчивает с обычным адресом сервера. Для чистого локального аккаунта регистрация выполняется через UI, существующий демонстрационный аккаунт входит явно.

На Android Emulator, после установки SDK и запуска выбранного устройства:

```sh
./gradlew ktlintCheck :shared:testAndroidHostTest :androidApp:assembleDebug
./gradlew :shared:connectedAndroidDeviceTest
```

JUnit XML и HTML-отчёты находятся в `shared/build/test-results/` и `shared/build/reports/tests/`. Для iOS UI удобно добавить `-resultBundlePath /absolute/path/result.xcresult`; снимки экспортируются `xcrun xcresulttool export attachments --path result.xcresult --output-path exported`.
