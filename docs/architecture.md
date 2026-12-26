# Как устроен клиент

`shared/src/commonMain` содержит DTO, REST-контракты, валидацию, репозитории, управление сессией, ViewModel, навигацию и экраны Compose. Этот код используется Android и iOS. `androidMain` и `iosMain` предоставляют HTTP engine, безопасное хранилище токена, обычную настройку адреса и точку запуска. Android Activity и SwiftUI host запускают один общий интерфейс.

```mermaid
flowchart LR
    UI[Compose Screen] --> VM[ViewModel / StateFlow]
    VM --> R[Repository]
    R --> S[Session lease: origin + token + generation]
    S --> API[Ktor REST API]
    API --> B[Backend: identity / catalog / library]
    S --> K[Keystore Android / Keychain iOS]
```

Например, изменение прогресса начинается в `EntryEditorScreen`: ViewModel проверяет диапазон, фиксирует черновик и версию записи, блокирует повторную отправку и вызывает репозиторий. ApiClient отправляет PATCH с версией. После подтверждения ViewModel принимает серверный ответ и уведомляет медиатеку об изменении. При 409 сначала читается новая версия, изменённые пользователем поля сохраняются; повторная отправка возможна только явным действием. При потере ответа следующий шаг — точный GET записи, поскольку перебор страниц не гарантирует корректную проверку наличия.

Запрос захватывает неизменяемые origin, token и generation сессии. Результат старого запроса после смены сервера или нового входа не меняет текущую сессию. Смена сервера удаляет токены обоих origin и требует нового входа. На диске нет паролей; JWT сохраняется до публикации успешной сессии.

Поиск использует debounce и отмену предыдущей загрузки, данные страниц приходят с сервера. Для медиатеки загрузка метаданных ограничена четырьмя одновременными запросами; небольшой кэш находится только в памяти. Сохранение и удаление не показывают успех до ответа сервера. Общий timeout конечный, скрытых повторов операций записи нет.

Пароль представлен одним `TextFieldState` в UI ViewModel и напрямую связан с `OutlinedSecureTextField`. Дублирование этого текста в StateFlow и обратная синхронизация создавали гонку при быстром вводе; регрессия проверяется общим тестом отправки и настоящим XCUITest. Saver и SavedStateHandle для пароля не используются. Это соответствует [рекомендациям Android по state-based полям](https://developer.android.com/develop/ui/compose/text/migrate-state-based).

UI собирает состояние с учётом lifecycle. ViewModel живёт в navigation entry; смена поколения сессии создаёт новый NavController и закрывает прежние авторизованные экраны. `NonCancellable` используется только для короткого локального удаления учётных данных при выходе, чтобы отмена экрана не оставила токен на диске; сетевые запросы остаются отменяемыми.

Проверки разделены по границам: общие тесты бизнес-состояний и HTTP-контракта; настоящий TCP-тест отсутствия повторной отправки Android engine; Android device tests для Keystore; iOS Simulator test для Keychain; настоящие приложения с реальным API и прозрачным fault proxy. [iOS semantics Compose доступны XCTest](https://kotlinlang.org/docs/multiplatform/compose-ios-accessibility.html), поэтому тест взаимодействует с видимыми контролами без обхода бизнес-логики.

Демо преподавателя [wox-ty/kmp-demo](https://github.com/wox-ty/kmp-demo) использовано как ориентир для состава платформ и материалов сдачи. Сценарии MediaHub используют собственный backend и предметную область медиатеки.

Плагин KtLint закреплён на 14.2.0: поддержка встроенного Kotlin в AGP 9 появилась с 14.1.0, согласно [официальному changelog](https://github.com/JLLeitschuh/ktlint-gradle/blob/main/CHANGELOG.md). Проверка `:androidApp:ktlintMainSourceSetCheck` выполняется для исходников launcher; одного успешного `ktlintCheck` со старым плагином недостаточно, поскольку тот проверял только Gradle scripts этого модуля.

iOS host отключает автоматическое перемещение всего UIViewController при фокусе (`OnFocusBehavior.DoNothing`): отступы клавиатуры обрабатывает общий `Page.imePadding()`. Это сохраняет положение панели навигации и устраняет конкуренцию двух механизмов. Подход описан в [обсуждении JetBrains](https://github.com/JetBrains/compose-multiplatform/issues/4902) и используется в [официальных примерах iOS interop](https://kotlinlang.org/docs/multiplatform/ios-liquid-glass.html).

Редактор инициализирует загруженный серверный снимок один раз на ViewModel: повторный вход в композицию не должен заменять несохранённый черновик. Это соответствует [назначению ViewModel при изменениях конфигурации](https://developer.android.com/topic/libraries/architecture/viewmodel). При неизвестном PATCH или 409 поля блокируются до GET; доменный 404 после PATCH оставляет черновик видимым, после неизвестного DELETE подтверждает удаление.

`ServerAddress` проверяет исходный authority до нормализации, чтобы парсер не подставлял localhost для пустого host. Принимаются ASCII DNS/punycode, корректные IPv4/IPv6 и порт 1–65535; IPv6 хранится с одной парой скобок, как в [синтаксисе URI RFC 3986](https://www.rfc-editor.org/rfc/rfc3986). Пути, учётные данные, query и fragment в origin не допускаются. Android дополнительно обрабатывает исключение при разборе URI; ранее сохранённая неправильная конфигурация заменяется адресом по умолчанию.

Настройки оформления вынесены в общий `AppearanceController`: начальное значение и callback сохранения передают платформенные host-проекты. Android хранит несекретные параметры в SharedPreferences, iOS — в NSUserDefaults. JSON с неизвестными/повреждёнными значениями безопасно заменяется настройками по умолчанию. Изменение публикуется через StateFlow после сохранения; параллельная запись блокируется, ошибка остаётся видимой. Тема задаёт общие Material 3 color roles, увеличенный текст дополняет системный fontScale. Android обновляет контраст системных панелей, iOS — user interface style. См. [MaterialTheme](https://developer.android.com/reference/kotlin/androidx/compose/material3/MaterialTheme.composable).
