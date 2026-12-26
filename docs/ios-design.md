# iOS: адаптивный интерфейс с Calf

Общая бизнес-логика и ViewModel остаются в `commonMain`. Представление адаптируется к платформе: Android использует Material 3, iOS — Calf и оформление, основанное на Apple Human Interface Guidelines.

## Компоненты

- `ComposeUIViewController` — iOS host общей Compose-навигации. Calf размещает самостоятельные UIKit-панели через `AdaptiveScaffold`; экспериментальный bar host не используется.
- `AdaptiveTopBar` и `AdaptiveNavigationBar` — UIKit navigation bar и tab bar; вкладки используют SF Symbols. На карточке произведения вкладки остаются видимыми. Редактор скрывает их, чтобы выход проходил через проверку несохранённых изменений.
- `AdaptiveButton` — основное действие; `CupertinoButton` — второстепенные действия с обратной связью при нажатии.
- `AdaptiveAlertDialog` / `AdaptiveBasicAlertDialog` — системные подтверждения выхода, удаления, смены сервера и несохранённых изменений. Отмена имеет роль Cancel, опасные действия — Destructive.
- `AdaptiveSwitch` и `AdaptiveCircularProgressIndicator` — адаптивные переключатель и загрузка.
- Поля ввода остаются Compose Foundation: подпись сохраняется при вводе, пароль использует `BasicSecureTextField` и существующий `TextFieldState` без второй копии пароля. Ошибки остаются рядом с полями.

Для iOS заданы нейтральные сгруппированные поверхности, светлая и тёмная палитры, системный шрифт и синий акцент. Сохранены системный масштаб текста и пользовательское увеличение. Кнопки имеют минимальную область взаимодействия 44 pt. Короткие группы сегментов имеют равную ширину; подписи не разбиваются на строки, а при крупном системном масштабе группа прокручивается по горизонтали. Крупные рекламные блоки убраны из каталога и коллекции на iOS.

Тема синхронизируется с `UIWindow.overrideUserInterfaceStyle` после присоединения контроллера к окну. Это сохраняет одинаковое оформление контента и системных Liquid Glass-панелей, даже если тема приложения отличается от темы iOS. Цвет заголовка панели также следует общей палитре.

Calf закреплён на 1.0.0, соответствующем Kotlin 2.5.0 и Compose 1.13.0. Framework экспортирует `calf-ui`, как требует документация библиотеки. Навигацией и состоянием по-прежнему управляет Navigation Compose; адаптеры UI вызывают прежние обработчики.

Для переключателя Calf явно добавлено действие accessibility activation: его gesture-driven реализация iOS 26+ должна быть доступна и для VoiceOver. В XCTest он определяется как Switch со значениями `On` / `Off`. Проверка оформления включает включение, перезапуск, сохранённое состояние и сброс.

Экспериментальный `AdaptiveBarHostUIViewController` был проверен и исключён после сбоя переключения вкладок при холодном запуске. Самостоятельные панели Calf сохраняют UIKit-компоненты и вызывают обработчики общей навигации напрямую.

## Референсы

- [Calf: установка и совместимость](https://mohamedrejeb.github.io/Calf/installation/)
- [Calf: адаптивные панели](https://mohamedrejeb.github.io/Calf/ui/)
- [Apple: Designing for iOS](https://developer.apple.com/design/human-interface-guidelines/designing-for-ios)
- [Apple: Tab bars](https://developer.apple.com/design/human-interface-guidelines/tab-bars)
- [Apple: Buttons](https://developer.apple.com/design/human-interface-guidelines/buttons)
- [Apple: Text fields](https://developer.apple.com/design/human-interface-guidelines/text-fields)
- [Apple: Accessibility](https://developer.apple.com/design/human-interface-guidelines/accessibility)
