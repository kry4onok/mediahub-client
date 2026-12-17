# Настоящие экраны MediaHub

Снимки сделаны с запущенных Android/iOS-приложений, подключённых к настоящему backend. Для сетевых сценариев используется прозрачный прокси; он не подменяет API и данные. Тестовые имена и email относятся к локальным демонстрационным аккаунтам.

## iOS

| Снимок | Состояние |
| --- | --- |
| [01](ios/01-login.png) | Вход |
| [02](ios/02-connection.png) | Настройка адреса сервера |
| [03](ios/03-registration-validation.png) | Регистрация и ошибки полей |
| [Каталог](ios/04-catalog.png) | Реальный каталог |
| [Поиск](ios/04-catalog-search.png) | Поиск Cowboy Bebop |
| [05](ios/05-media-detail.png) | Детальная карточка |
| [06](ios/06-entry-saved.png) | Редактор после сохранения |
| [07](ios/07-library.png) | Медиатека: личная оценка и серверная оценка сообщества |
| [08](ios/08-rating-cleared.png) | Оценка очищена |
| [09](ios/09-unsaved-confirmation.png) | Подтверждение выхода из черновика |
| [10](ios/10-delete-confirmation.png) | Подтверждение удаления |
| [11](ios/11-library-empty.png) | Пустая медиатека |
| [12](ios/12-profile.png) | Профиль после сохранения имени |
| [13](ios/13-logout-confirmation.png) | Подтверждение выхода из аккаунта |
| [14](ios/14-logout-persisted.png) | Новый запуск после выхода |
| [15](ios/15-network-loading-real.png) | Настоящий PATCH в ожидании восьмисекундного обрыва; кнопки недоступны |
| [16](ios/16-network-error-draft.png) | Конечная ошибка, введённое имя сохранено |
| [17](ios/17-network-reconciled-draft.png) | GET проверил прежнее имя, черновик сохранён |
| [18](ios/18-response-lost.png) | Потерян ответ уже выполненного PATCH |
| [19](ios/19-response-recovered.png) | GET подтвердил сохранённое имя; PATCH не повторялся |
| [20](ios/20-large-text-keyboard.png) | Увеличенный системный шрифт, форма прокручена до действия |
| [21](ios/21-focused-form-safe-area.png) | Фокус в форме, панель остаётся в safe area |
| [22](ios/22-catalog-empty.png) | Пустой результат поиска по настоящему API |

Увеличенный шрифт: Simulator `extra-extra-extra-large`. Обычные снимки: iPhone 17 Pro, iOS 26.5. Внешняя оценка отсутствует у демонстрационных произведений и не выдумывается. Оценка сообщества появляется после настоящего события Kafka.

## Android

Комплект Android дополняется после фактического прохождения сценариев на Android Emulator.
