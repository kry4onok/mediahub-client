# iOS с Calf — реальные экраны

Снимки сделаны в iOS Simulator во время XCUITest с настоящим backend. Общая логика и Android-интерфейс остаются в проекте Kotlin Multiplatform; UIKit-панели и диалоги предоставляет Calf.

| Экран | Снимок |
| --- | --- |
| Вход | [login.png](login.png) |
| Каталог и фильтры | [catalog.png](catalog.png) |
| Произведение | [detail.png](detail.png) |
| Системное предупреждение о несохранённых изменениях | [unsaved-alert.png](unsaved-alert.png) |
| Коллекция | [library.png](library.png) |
| Профиль, тёмная тема | [profile-dark.png](profile-dark.png) |
| Светлая тема и увеличенный текст | [profile-light-large-text.png](profile-light-large-text.png) |
| Каталог на физическом iPhone 14 | [phone-catalog.png](phone-catalog.png) |
| Профиль на физическом iPhone 14 | [phone-profile.png](phone-profile.png) |
| Светлая тема на физическом iPhone 14 | [phone-profile-light.png](phone-profile-light.png) |
| Коллекция на физическом iPhone 14 | [phone-library.png](phone-library.png) |

Проверены регистрация, вход, поиск, фильтры, избранное, сохранение оценки и прогресса, отмена выхода из редактора, системные диалоги и восстановление сессии и оформления после перезапуска. [Устройство адаптивного интерфейса и референсы Apple](../../docs/ios-design.md).

Файлы с префиксом `phone-` сняты отдельным XCUITest на физическом iPhone 14 с iOS 27.2.1: каталог, профиль, смена светлой/тёмной темы, системный диалог, коллекция и восстановление сессии после перезапуска прошли без ошибок. Backend подтвердил чтение данных ответами HTTP 200. Тема системных панелей синхронизирована с темой контента приложения.
