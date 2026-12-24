# Скриншоты MediaHub

Новый AFTER HOURS: реальные кадры E2E [Android](after-hours/android) и [iOS](after-hours/ios). [Актуальные результаты и ограничения](../docs/verification/2026-12-23-after-hours.md). Старые изображения ниже относятся к предыдущей версии.

## Предыдущая версия — 17 декабря

Снимки сделаны с запущенных Android/iOS-приложений, подключённых к настоящему backend. Прозрачный fault proxy задерживает или обрывает реальный трафик. Пароли на снимках скрыты. Имена и email принадлежат локальным демонстрационным аккаунтам.

| Состояние | Android | iOS |
| --- | --- | --- |
| Доступ к локальной сети | [снимок](android/00-local-network-access.png) | — |
| Системное разрешение | [снимок](android/00-system-permission.png) | — |
| Вход | [снимок](android/01-login.png) | [снимок](ios/01-login.png) |
| Подключение | [снимок](android/02-connection.png) | [снимок](ios/02-connection.png) |
| Ошибки регистрации | [снимок](android/03-registration-validation.png) | [снимок](ios/03-registration-validation.png) |
| Ввод пароля | [снимок](android/03-registration-keyboard.png) | [снимок](ios/03-registration-keyboard.png) |
| Каталог | [снимок](android/04-catalog.png) | [снимок](ios/04-catalog.png) |
| Поиск | [снимок](android/04-catalog-search.png) | [снимок](ios/04-catalog-search.png) |
| Произведение | [снимок](android/05-media-detail.png) | [снимок](ios/05-media-detail.png) |
| Сохранённая запись | [снимок](android/06-entry-saved.png) | [снимок](ios/06-entry-saved.png) |
| Медиатека | [снимок](android/07-library.png) | [снимок](ios/07-library.png) |
| Оценка очищена | [снимок](android/08-rating-cleared.png) | [снимок](ios/08-rating-cleared.png) |
| Выход из черновика | [снимок](android/09-unsaved-confirmation.png) | [снимок](ios/09-unsaved-confirmation.png) |
| Подтверждение удаления | [снимок](android/10-delete-confirmation.png) | [снимок](ios/10-delete-confirmation.png) |
| Пустая медиатека | [снимок](android/11-library-empty.png) | [снимок](ios/11-library-empty.png) |
| Профиль | [снимок](android/12-profile.png) | [снимок](ios/12-profile.png) |
| Подтверждение выхода | [снимок](android/13-logout-confirmation.png) | [снимок](ios/13-logout-confirmation.png) |
| Перезапуск после выхода | [снимок](android/14-logout-persisted.png) | [снимок](ios/14-logout-persisted.png) |
| Долгая настоящая операция | [снимок](android/15-network-loading.png) | [снимок](ios/15-network-loading-real.png) |
| Ошибка, ввод сохранён | [снимок](android/16-network-error-draft.png) | [снимок](ios/16-network-error-draft.png) |
| GET перед повтором | [снимок](android/17-network-reconciled-draft.png) | [снимок](ios/17-network-reconciled-draft.png) |
| Ответ после сохранения потерян | [снимок](android/18-response-lost.png) | [снимок](ios/18-response-lost.png) |
| Сохранение подтверждено GET | [снимок](android/19-response-recovered.png) | [снимок](ios/19-response-recovered.png) |
| Увеличенный шрифт | [снимок](android/20-large-text-keyboard.png) | [снимок](ios/20-large-text-keyboard.png) |
| Пустой поиск | [снимок](android/22-catalog-empty.png) | [снимок](ios/22-catalog-empty.png) |
| Отмена смены сервера | [снимок](android/24-server-change-confirmation.png) | — |

Android: выделенный ARM64 Emulator API 37.0, 1080×2400. iOS: iPhone 17 Pro Simulator, iOS 26.5. Увеличенный шрифт: Android `font_scale=1.3`, iOS `extra-extra-extra-large`; после проверки исходные настройки восстановлены.

Общий интерфейс реализован Compose. Android отдельно показывает системное разрешение локальной сети. Восстановление сессии проверено на обеих платформах: после завершения процесса и нового запуска профиль перечитан с сервера, сохранённое имя сравнено с ожидаемым.

[Дополнительный iOS-снимок фокуса и safe area](ios/21-focused-form-safe-area.png). Внешние рейтинги не выдумываются; оценка сообщества появляется после настоящего события Kafka. [Результаты проверки и команды](../docs/verification/README.md).
