# Запуск MediaHub на настоящем iPhone

Нужны Mac с Xcode, iPhone с iOS 16 или новее и Apple Account. Первая установка выполняется через Xcode по USB. Готовая сборка для Simulator не предназначена для телефона: Xcode соберёт вариант `iosArm64` и подпишет приложение.

1. Подключить разблокированный iPhone к Mac и подтвердить доверие компьютеру на телефоне.
2. Открыть `iosApp/iosApp.xcodeproj`. В Xcode → Settings → Apple Accounts добавить Apple Account. В target `iosApp` → Signing & Capabilities включить Automatically manage signing и выбрать свою Team / Personal Team. Если bundle identifier занят, задать уникальный идентификатор приложения. Не использовать `CODE_SIGNING_REQUIRED=NO` или глобальный `CODE_SIGN_IDENTITY=-` для телефона: проект выбирает Apple Development для устройства и ad hoc только для Simulator.
3. Выбрать физический iPhone в списке устройств Xcode; если его нет, открыть Manage Devices / Device Hub и выполнить сопряжение. На телефоне включить Settings → Privacy & Security → Developer Mode, перезагрузить и подтвердить включение. Этот пункт появляется после начала сопряжения с Mac.
4. Выбрать схему `iosApp` и нажать Run / Cmd+R. Используется Debug: он разрешает HTTP для локального backend. Для production используется HTTPS. На Mac с 8 GB RAM перед сборкой закрыть эмуляторы.
5. Запустить backend на Mac через `server/scripts/dev-up.sh` из корня серверного репозитория. Mac и iPhone должны быть доступны друг другу по локальной сети. Узнать Wi-Fi адрес Mac: `ipconfig getifaddr en0`. В Safari на iPhone открыть `http://АДРЕС_МАКА:8080/health` — ожидается HTTP 200.
6. В MediaHub открыть «Подключение» в верхней панели экрана входа, ввести `http://АДРЕС_МАКА:8080`, проверить соединение и подтвердить использование сервера. Разрешить доступ к локальной сети. `localhost` на физическом iPhone обозначает сам телефон; `10.0.2.2` используется только Android Emulator.
7. Войти в свой или демонстрационный аккаунт. Данные находятся на backend, поэтому iPhone покажет ту же коллекцию.

Если Safari не открывает health endpoint, сначала проверить доступность Mac, Docker, firewall и ограничения гостевой Wi-Fi сети. Это отдельная проверка от подписи и установки приложения. IP Mac может измениться при смене сети. Для работы с локальным backend Mac и Docker должны оставаться включёнными.

Официальные инструкции Apple: [запуск и подпись](https://developer.apple.com/documentation/xcode/running-your-app-on-simulated-or-physical-devices), [Developer Mode](https://developer.apple.com/documentation/xcode/enabling-developer-mode-on-a-device).
