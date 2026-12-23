import XCTest

/// These tests operate the real native application and the configured REST server.
/// The account is disposable local demonstration data; no credentials enter app saved state.
final class MediaHubUITests: XCTestCase {
    private let email = "lab4.ios.20261217@example.com"
    private let password = "MediaHub_UI_2026!"

    override func setUpWithError() throws {
        continueAfterFailure = false
    }

    private func screenshot(_ app: XCUIApplication, _ name: String) {
        let shot = XCTAttachment(screenshot: XCUIScreen.main.screenshot())
        shot.name = name
        shot.lifetime = .keepAlways
        add(shot)
    }

    private func scrollUp(_ app: XCUIApplication) {
        // Drag the content above the keyboard, using the observed phone viewport.
        let start = app.coordinate(withNormalizedOffset: CGVector(dx: 0.94, dy: 0.44))
        let end = app.coordinate(withNormalizedOffset: CGVector(dx: 0.94, dy: 0.18))
        start.press(forDuration: 0.05, thenDragTo: end)
    }

    private func scrollDown(_ app: XCUIApplication) {
        let start = app.coordinate(withNormalizedOffset: CGVector(dx: 0.94, dy: 0.20))
        let end = app.coordinate(withNormalizedOffset: CGVector(dx: 0.94, dy: 0.44))
        start.press(forDuration: 0.05, thenDragTo: end)
    }

    private func tap(_ app: XCUIApplication, _ label: String) {
        for attempt in 0..<16 {
            let button = app.buttons[label].firstMatch
            if button.exists && button.isHittable { button.tap(); return }
            let text = app.staticTexts[label].firstMatch
            if text.exists && text.isHittable { text.tap(); return }
            if attempt < 8 { scrollUp(app) } else { scrollDown(app) }
        }
        XCTFail("Action is unreachable: \(label)")
    }

    private func field(_ app: XCUIApplication, _ label: String) -> XCUIElement {
        return app.textViews.matching(NSPredicate(format: "label == %@ OR label BEGINSWITH %@", label, label + ",")).firstMatch
    }

    private func fill(_ app: XCUIApplication, _ label: String, _ value: String) {
        // Compose exposes its editable semantics as TextView on iOS (observed in AX probe).
        let field = field(app, label)
        for attempt in 0..<16 {
            if field.waitForExistence(timeout: 1) && field.isHittable { break }
            if attempt < 8 { scrollUp(app) } else { scrollDown(app) }
        }
        XCTAssertTrue(field.exists && field.isHittable, "Missing or unreachable field: \(label)")
        let previous = field.value as? String ?? ""
        field.coordinate(withNormalizedOffset: CGVector(dx: 0.90, dy: 0.50)).tap()
        // A newly launched Compose host can expose AX before the first focus event arrives.
        // Verify the real keyboard before typing instead of sending text to an unfocused field.
        if !app.keyboards.firstMatch.waitForExistence(timeout: 3) {
            field.tap()
            XCTAssertTrue(app.keyboards.firstMatch.waitForExistence(timeout: 5), "Keyboard did not open: \(label)")
        }
        field.typeText(String(repeating: XCUIKeyboardKey.delete.rawValue, count: previous.count) + value)
    }

    private func waitText(_ app: XCUIApplication, _ value: String, timeout: TimeInterval = 20) {
        let exists = app.staticTexts[value].firstMatch.waitForExistence(timeout: timeout)
        if !exists { print("MEDIAHUB_FAILURE_AX\n\(app.debugDescription)") }
        XCTAssertTrue(exists, "Missing text: \(value)")
    }

    private func openCowboy(_ app: XCUIApplication) {
        fill(app, "Поиск по названию", "mediahub-no-such-title")
        waitText(app, "Ничего не найдено")
        screenshot(app, "ios-22-catalog-empty")
        fill(app, "Поиск по названию", "Cowboy")
        let card = app.buttons.matching(NSPredicate(format: "label CONTAINS %@", "Cowboy Bebop")).firstMatch
        for _ in 0..<6 {
            _ = card.waitForExistence(timeout: 2)
            if card.exists && card.isHittable { break }
            scrollUp(app)
        }
        XCTAssertTrue(card.exists && card.isHittable)
        screenshot(app, "ios-04-catalog-search")
        card.tap()
        if !app.staticTexts["Ковбой Бибоп / Cowboy Bebop"].firstMatch.waitForExistence(timeout: 15),
           app.buttons["Повторить загрузку"].exists {
            // The real local backend can exceed its edge timeout on the first cold query.
            screenshot(app, "ios-cold-backend-read-error")
            tap(app, "Повторить загрузку")
        }
        waitText(app, "Ковбой Бибоп / Cowboy Bebop")
    }

    private func control(_ method: String, _ path: String, _ body: [String: Any]? = nil) -> [String: Any] {
        var request = URLRequest(url: URL(string: "http://127.0.0.1:18081" + path)!)
        request.httpMethod = method
        request.timeoutInterval = 5
        if let body {
            request.httpBody = try! JSONSerialization.data(withJSONObject: body)
            request.setValue("application/json", forHTTPHeaderField: "Content-Type")
        }
        let completed = expectation(description: "Local proxy control")
        var result: [String: Any] = [:]
        URLSession.shared.dataTask(with: request) { data, response, error in
            XCTAssertNil(error)
            XCTAssertEqual((response as? HTTPURLResponse)?.statusCode, 200)
            if let data { result = (try? JSONSerialization.jsonObject(with: data)) as? [String: Any] ?? [:] }
            completed.fulfill()
        }.resume()
        wait(for: [completed], timeout: 7)
        return result
    }

    private func openConnection(_ app: XCUIApplication) {
        tap(app, "Помощь со входом")
        tap(app, "Настройки подключения")
    }

    private func openCatalog(_ app: XCUIApplication) {
        XCTAssertTrue(app.buttons["Каталог"].firstMatch.waitForExistence(timeout: 40))
        tap(app, "Каталог")
        waitText(app, "Найдите свою историю")
    }

    private func login(_ app: XCUIApplication) {
        waitText(app, "Рады видеть вас", timeout: 40)
        fill(app, "Email", email)
        fill(app, "Пароль", password)
        tap(app, "Войти")
        if !app.buttons["Каталог"].firstMatch.waitForExistence(timeout: 15) {
            // Explicit user recovery after the real cold backend returns a finite error.
            XCTAssertEqual(app.textViews["Email"].firstMatch.value as? String, email)
            screenshot(app, "ios-cold-login-retained-form")
            tap(app, "Войти")
        }
        openCatalog(app)
    }

    private func useServer(_ app: XCUIApplication, _ origin: String) {
        waitText(app, "Адрес сервера")
        let address = app.textViews.matching(NSPredicate(format: "label BEGINSWITH %@", "Адрес сервера")).firstMatch
        if address.value as? String == origin {
            tap(app, "Назад")
            waitText(app, "Рады видеть вас")
            return
        }
        fill(app, "Адрес сервера", origin)
        tap(app, "Использовать этот сервер")
        waitText(app, "Сменить сервер?")
        tap(app, "Сменить сервер")
        waitText(app, "Рады видеть вас")
    }

    func testAfterHoursFavoritesQuickProgressAndExternalCatalog() throws {
        _ = api("POST", "/api/v1/identity/register", ["email": email, "password": password, "displayName": "Reader iOS"], statuses: [201, 409])
        let token = api("POST", "/api/v1/identity/login", ["email": email, "password": password])["accessToken"] as! String
        let items = apiValue("GET", "/api/v1/catalog/items?query=Cowboy") as! [[String: Any]]
        let mediaID = items.first { ($0["title"] as? String)?.contains("Cowboy Bebop") == true }!["id"] as! String
        let favoritePath = "/api/v1/library/favorites/" + mediaID
        _ = api("DELETE", favoritePath, token: token, statuses: [204])
        let previous = api("GET", "/api/v1/library/items/by-media/" + mediaID, token: token, statuses: [200, 404])
        if let oldID = previous["id"] as? String { _ = api("DELETE", "/api/v1/library/items/" + oldID, token: token, statuses: [204]) }
        let app = XCUIApplication(bundleIdentifier: "io.github.kry4onok.mediahub.client")
        launchAnonymous(app)
        XCTAssertFalse(app.buttons["Сервер"].exists)
        screenshot(app, "after-hours-ios-01-login")
        openConnection(app)
        useServer(app, "http://localhost:8080")
        login(app)
        openCowboy(app)
        tap(app, "♡ В избранное")
        XCTAssertTrue(app.buttons["♥ В избранном · убрать"].waitForExistence(timeout: 20))
        XCTAssertEqual(api("GET", favoritePath, token: token)["favorite"] as? Bool, true)
        tap(app, "Добавить в медиатеку")
        tap(app, "Изменить прогресс и оценку")
        fill(app, "Просмотрено частей", "3")
        fill(app, "Ваша оценка", "8")
        tap(app, "Сохранить изменения")
        waitText(app, "Изменения сохранены")
        tap(app, "Назад")
        tap(app, "Назад")
        tap(app, "Коллекция")
        waitText(app, "Продолжить")
        tap(app, "+1 серия")
        waitText(app, "4 из 26 · осталось 22")
        let entry = api("GET", "/api/v1/library/items/by-media/" + mediaID, token: token)
        XCTAssertEqual(entry["progress"] as? Int, 4)
        screenshot(app, "after-hours-ios-02-collection")
        tap(app, "Фильтры")
        tap(app, "Аниме")
        tap(app, "Смотрю")
        tap(app, "9+")
        waitText(app, "Здесь пока пусто")
        tap(app, "Сбросить фильтры")
        waitText(app, "Ваша оценка: 8")
        tap(app, "♥ Избранное")
        let card = app.buttons.matching(NSPredicate(format: "label CONTAINS %@", "Cowboy Bebop")).firstMatch
        XCTAssertTrue(card.waitForExistence(timeout: 20))
        card.tap()
        tap(app, "Изменить прогресс и оценку")
        tap(app, "Удалить из медиатеки")
        tap(app, "Отмена")
        tap(app, "Удалить из медиатеки")
        tap(app, "Удалить")
        XCTAssertTrue(app.buttons["Добавить в медиатеку"].waitForExistence(timeout: 20))
        XCTAssertEqual(api("GET", favoritePath, token: token)["favorite"] as? Bool, true)
        screenshot(app, "after-hours-ios-03-favorite-without-progress")
        app.terminate()
        app.launch()
        openCatalog(app)
        openCowboy(app)
        XCTAssertTrue(app.buttons["♥ В избранном · убрать"].waitForExistence(timeout: 20))
        tap(app, "♥ В избранном · убрать")
        XCTAssertTrue(app.buttons["♡ В избранное"].waitForExistence(timeout: 20))
        XCTAssertEqual(api("GET", favoritePath, token: token)["favorite"] as? Bool, false)
        tap(app, "Назад")
        tap(app, "Открыть AniList / TMDB")
        fill(app, "Название для внешнего поиска", "Cowboy")
        tap(app, "Найти во внешнем каталоге")
        let imported = app.buttons["Импортировать Cowboy Bebop"].firstMatch
        XCTAssertTrue(imported.waitForExistence(timeout: 25))
        tap(app, "Импортировать Cowboy Bebop")
        waitText(app, "История уже в каталоге. Теперь можно добавить прогресс или избранное")
        screenshot(app, "after-hours-ios-04-live-anilist")
        tap(app, "Открыть импортированную историю")
        waitText(app, "Ковбой Бибоп / Cowboy Bebop")
        tap(app, "Назад")
        tap(app, "Назад")
        tap(app, "Профиль")
        screenshot(app, "after-hours-ios-05-profile")
        tap(app, "Выйти из аккаунта")
        tap(app, "Выйти")
        waitText(app, "Рады видеть вас")
    }

    func testRealBackendJourney() throws {
        let app = XCUIApplication(bundleIdentifier: "io.github.kry4onok.mediahub.client")
        app.launch()
        if app.buttons["Профиль"].waitForExistence(timeout: 5) {
            tap(app, "Профиль")
            tap(app, "Выйти из аккаунта")
            tap(app, "Выйти")
        }
        waitText(app, "Рады видеть вас", timeout: 40)
        openConnection(app)
        waitText(app, "Адрес сервера")
        let address = app.textViews.matching(NSPredicate(format: "label BEGINSWITH %@", "Адрес сервера")).firstMatch
        if address.value as? String != "http://localhost:8080" {
            useServer(app, "http://localhost:8080")
        } else {
            tap(app, "Назад")
        }
        app.terminate()
        try verifyRapidSecureInputKeepsAllCharacters()
        try verifyRegisterUsingRealApi()
        try verifyCompleteLibraryAndProfileFlowUsingRealApi()
        try verifyNetworkFailuresUsingRealApi()
    }

    func testLargeTextFormAccess() throws {
        let app = XCUIApplication(bundleIdentifier: "io.github.kry4onok.mediahub.client")
        app.launch()
        waitText(app, "Рады видеть вас", timeout: 40)
        tap(app, "Создать аккаунт")
        waitText(app, "Ваша следующая история")
        fill(app, "Имя", "Reader iOS")
        fill(app, "Email", email)
        fill(app, "Пароль", password)
        let create = app.buttons["Создать аккаунт"].firstMatch
        for _ in 0..<8 {
            if create.exists && create.isHittable { break }
            scrollUp(app)
        }
        XCTAssertTrue(create.exists && create.isHittable)
        screenshot(app, "ios-20-large-text-keyboard")
    }

    func testFocusedFormKeepsToolbarInsideSafeArea() throws {
        let app = XCUIApplication(bundleIdentifier: "io.github.kry4onok.mediahub.client")
        app.launch()
        waitText(app, "Рады видеть вас", timeout: 40)
        let toolbarTop = app.staticTexts["MediaHub"].firstMatch.frame.minY
        tap(app, "Создать аккаунт")
        tap(app, "Создать аккаунт")
        waitText(app, "Имя должно содержать от 2 до 50 символов")
        screenshot(app, "ios-21-validation-safe-area")
        XCTAssertGreaterThanOrEqual(app.staticTexts["MediaHub"].firstMatch.frame.minY, toolbarTop - 1)
        fill(app, "Имя", "Reader iOS")
        fill(app, "Email", email)
        fill(app, "Пароль", password)
        let create = app.buttons["Создать аккаунт"].firstMatch
        for _ in 0..<8 {
            if create.exists && create.isHittable { break }
            scrollUp(app)
        }
        screenshot(app, "ios-21-focused-form-safe-area")
        // Focusing a field may scroll the form, but must not pan the fixed toolbar.
        XCTAssertGreaterThanOrEqual(app.staticTexts["MediaHub"].firstMatch.frame.minY, toolbarTop - 1)
    }

    private func apiValue(_ method: String, _ path: String, _ body: [String: Any]? = nil, token: String? = nil, statuses: Set<Int> = [200]) -> Any {
        var request = URLRequest(url: URL(string: "http://localhost:8080" + path)!)
        request.httpMethod = method
        request.timeoutInterval = 12
        if let token { request.setValue("Bearer " + token, forHTTPHeaderField: "Authorization") }
        if let body {
            request.httpBody = try! JSONSerialization.data(withJSONObject: body)
            request.setValue("application/json", forHTTPHeaderField: "Content-Type")
        }
        let completed = expectation(description: "Real backend fixture request")
        var result: Any = [:]
        URLSession.shared.dataTask(with: request) { data, response, error in
            XCTAssertNil(error)
            XCTAssertTrue(statuses.contains((response as? HTTPURLResponse)?.statusCode ?? 0))
            if let data { result = (try? JSONSerialization.jsonObject(with: data)) ?? [:] }
            completed.fulfill()
        }.resume()
        wait(for: [completed], timeout: 15)
        return result
    }

    private func api(_ method: String, _ path: String, _ body: [String: Any]? = nil, token: String? = nil, statuses: Set<Int> = [200]) -> [String: Any] {
        return apiValue(method, path, body, token: token, statuses: statuses) as? [String: Any] ?? [:]
    }

    private func launchAnonymous(_ app: XCUIApplication) {
        app.launch()
        if app.buttons["Профиль"].waitForExistence(timeout: 15) {
            tap(app, "Профиль")
            if !app.staticTexts["Твои истории.\nТвои правила."].firstMatch.waitForExistence(timeout: 3) { tap(app, "Профиль") }
            tap(app, "Выйти из аккаунта")
            tap(app, "Выйти")
        } else if app.buttons["Войти в другой аккаунт"].exists {
            tap(app, "Войти в другой аккаунт")
        }
        waitText(app, "Рады видеть вас", timeout: 40)
    }

    func testEditorConflictWithRealApi() throws {
        let fixture = api("POST", "/api/v1/identity/register", ["email": email, "password": password, "displayName": "Reader iOS"], statuses: [201, 409])
        if let code = fixture["code"] as? String { XCTAssertEqual(code, "email_already_exists") }
        let token = api("POST", "/api/v1/identity/login", ["email": email, "password": password])["accessToken"] as! String
        let items = apiValue("GET", "/api/v1/catalog/items?query=Cowboy") as! [[String: Any]]
        let mediaID = items.first { ($0["title"] as? String)?.contains("Cowboy Bebop") == true }!["id"] as! String
        let previous = api("GET", "/api/v1/library/items/by-media/" + mediaID, token: token, statuses: [200, 404])
        if let oldID = previous["id"] as? String {
            _ = api("DELETE", "/api/v1/library/items/" + oldID, token: token, statuses: [204])
        } else {
            XCTAssertEqual(previous["code"] as? String, "library_entry_not_found")
        }
        _ = api("POST", "/api/v1/library/items", ["mediaId": mediaID], token: token, statuses: [201])
        let app = XCUIApplication(bundleIdentifier: "io.github.kry4onok.mediahub.client")
        launchAnonymous(app)
        openConnection(app)
        // The freshly launched simulator can expose AX before the first touch is delivered.
        // Retry only navigation after observing that the original login screen remains.
        if !app.staticTexts["Адрес сервера"].firstMatch.waitForExistence(timeout: 3) {
            openConnection(app)
        }
        useServer(app, "http://localhost:18080")
        login(app)
        openCowboy(app)
        XCTAssertTrue(app.buttons["Изменить прогресс и оценку"].waitForExistence(timeout: 20))
        tap(app, "Изменить прогресс и оценку")
        waitText(app, "Ваш прогресс и личная оценка")
        fill(app, "Ваша оценка", "8")
        // Read the ID from real proxy traffic; the parallel client writes directly to the real API.
        let events = control("GET", "/state")["events"] as? [[String: Any]] ?? []
        let path = events.compactMap { $0["path"] as? String }.last { $0.hasPrefix("/api/v1/library/items/") && !$0.contains("by-media") }!
        let base = api("GET", path, token: token)
        _ = api("PATCH", path, ["version": base["version"]!, "status": "IN_PROGRESS", "progress": 4], token: token)
        let before = events.count
        tap(app, "Сохранить изменения")
        waitText(app, "Кто-то изменил запись. Загрузите актуальную версию — ваш ввод сохранится")
        screenshot(app, "ios-25-version-conflict")
        XCTAssertEqual(field(app, "Ваша оценка").value as? String, "8")
        tap(app, "Проверить изменения")
        waitText(app, "Загружена актуальная версия. Ваши изменённые поля сохранены; проверьте и сохраните ещё раз")
        XCTAssertEqual(field(app, "Ваша оценка").value as? String, "8")
        XCTAssertEqual(field(app, "Просмотрено частей").value as? String, "4")
        screenshot(app, "ios-26-conflict-rebased-draft")
        let checked = control("GET", "/state")["events"] as? [[String: Any]] ?? []
        XCTAssertEqual(checked.dropFirst(before).filter { $0["method"] as? String == "PATCH" }.count, 1)
        tap(app, "Сохранить изменения")
        waitText(app, "Изменения сохранены")
        let after = control("GET", "/state")["events"] as? [[String: Any]] ?? []
        XCTAssertEqual(after.dropFirst(before).filter { $0["method"] as? String == "PATCH" }.count, 2)
        let fresh = api("GET", path, token: token)
        XCTAssertEqual(fresh["progress"] as? Int, 4)
        XCTAssertEqual(fresh["rating"] as? Int, 8)
        screenshot(app, "ios-27-conflict-saved")
        // A second client removes a conflicted record before reconciliation: keep the draft visible.
        fill(app, "Ваша оценка", "9")
        _ = api("PATCH", path, ["version": fresh["version"]!, "progress": 5], token: token)
        tap(app, "Сохранить изменения")
        waitText(app, "Кто-то изменил запись. Загрузите актуальную версию — ваш ввод сохранится")
        _ = api("DELETE", path, token: token, statuses: [204])
        tap(app, "Проверить изменения")
        waitText(app, "Запись удалена другим клиентом. Ваш черновик сохранён на экране; перепишите его перед выходом")
        XCTAssertEqual(field(app, "Ваша оценка").value as? String, "9")
        screenshot(app, "ios-29-remote-delete-draft")
        tap(app, "Назад")
        waitText(app, "Несохранённые изменения")
        tap(app, "Отмена")
        XCTAssertEqual(field(app, "Ваша оценка").value as? String, "9")
        tap(app, "Назад")
        tap(app, "Выйти без сохранения")
        waitText(app, "Ковбой Бибоп / Cowboy Bebop")
        tap(app, "Назад")
        tap(app, "Профиль")
        tap(app, "Настройки подключения")
        useServer(app, "http://localhost:8080")
    }

    func testUnknownRegistrationCanBeExplicitlyRetriedAfterRejectedLogin() throws {
        let app = XCUIApplication(bundleIdentifier: "io.github.kry4onok.mediahub.client")
        launchAnonymous(app)
        openConnection(app)
        useServer(app, "http://localhost:18080")
        tap(app, "Создать аккаунт")
        let newEmail = "lab4.recovery.ios." + UUID().uuidString.lowercased() + "@example.com"
        fill(app, "Имя", "Recovery iOS")
        fill(app, "Email", newEmail)
        fill(app, "Пароль", password)
        let initial = (control("GET", "/state")["events"] as? [[String: Any]] ?? []).count
        _ = control("POST", "/rule", ["mode": "slow-drop", "method": "POST", "path": "/api/v1/identity/register", "delay": 8])
        tap(app, "Создать аккаунт")
        waitText(app, "Ответ о регистрации потерян. Попробуйте войти с этими данными", timeout: 25)
        tap(app, "Войти с этими данными")
        waitText(app, "Вход не выполнен. Проверьте данные или явно повторите регистрацию; предыдущий результат неизвестен")
        XCTAssertEqual(app.textViews["Email"].firstMatch.value as? String, newEmail)
        XCTAssertEqual(app.textViews["Имя"].firstMatch.value as? String, "Recovery iOS")
        screenshot(app, "ios-28-registration-recovery")
        let before = control("GET", "/state")["events"] as? [[String: Any]] ?? []
        XCTAssertEqual(before.dropFirst(initial).filter { ($0["path"] as? String) == "/api/v1/identity/register" }.count, 1)
        tap(app, "Создать аккаунт")
        openCatalog(app)
        let after = control("GET", "/state")["events"] as? [[String: Any]] ?? []
        XCTAssertEqual(after.dropFirst(initial).filter { ($0["path"] as? String) == "/api/v1/identity/register" }.count, 2)
        tap(app, "Профиль")
        tap(app, "Настройки подключения")
        useServer(app, "http://localhost:8080")
    }

    private func verifyNetworkFailuresUsingRealApi() throws {
        let app = XCUIApplication(bundleIdentifier: "io.github.kry4onok.mediahub.client")
        app.launch()
        waitText(app, "Рады видеть вас", timeout: 40)
        openConnection(app)
        useServer(app, "http://localhost:18080")
        login(app)
        tap(app, "Профиль")
        waitText(app, "Твои истории.\nТвои правила.")
        let name = "Network iOS " + String(UUID().uuidString.prefix(6))
        fill(app, "Имя", name)
        let initial = (control("GET", "/state")["events"] as? [[String: Any]] ?? []).count
        _ = control("POST", "/rule", ["mode": "slow-drop", "method": "PATCH", "path": "/api/v1/identity/me", "delay": 8])
        // Two real rapid taps while the first write is deliberately slow must produce one PATCH.
        app.buttons["Сохранить имя"].doubleTap()
        screenshot(app, "ios-15-network-loading")
        waitText(app, "Ответ о сохранении потерян. Сначала проверим имя на сервере", timeout: 25)
        screenshot(app, "ios-16-network-error-draft")
        XCTAssertEqual(app.textViews["Имя"].firstMatch.value as? String, name)
        let events = control("GET", "/state")["events"] as? [[String: Any]] ?? []
        XCTAssertEqual(events.dropFirst(initial).filter { $0["method"] as? String == "PATCH" }.count, 1)
        tap(app, "Проверить изменения")
        let message = app.staticTexts.matching(NSPredicate(format: "label BEGINSWITH %@", "На сервере:")).firstMatch
        XCTAssertTrue(message.waitForExistence(timeout: 20))
        screenshot(app, "ios-17-network-reconciled-draft")
        tap(app, "Сохранить имя")
        waitText(app, "Имя сохранено")
        let committedName = "Lost iOS " + String(UUID().uuidString.prefix(6))
        fill(app, "Имя", committedName)
        let before = (control("GET", "/state")["events"] as? [[String: Any]] ?? []).count
        _ = control("POST", "/rule", ["mode": "drop-response", "method": "PATCH", "path": "/api/v1/identity/me"])
        tap(app, "Сохранить имя")
        waitText(app, "Ответ о сохранении потерян. Сначала проверим имя на сервере")
        screenshot(app, "ios-18-response-lost")
        tap(app, "Проверить изменения")
        waitText(app, "Сервер подтвердил сохранённое имя")
        screenshot(app, "ios-19-response-recovered")
        let after = control("GET", "/state")["events"] as? [[String: Any]] ?? []
        XCTAssertEqual(after.dropFirst(before).filter { $0["method"] as? String == "PATCH" }.count, 1)
        XCTAssertEqual(app.textViews["Имя"].firstMatch.value as? String, committedName)
        tap(app, "Настройки подключения")
        useServer(app, "http://localhost:8080")
    }

    private func verifyRapidSecureInputKeepsAllCharacters() throws {
        let app = XCUIApplication(bundleIdentifier: "io.github.kry4onok.mediahub.client")
        for attempt in 1...3 {
            app.terminate()
            app.launch()
            waitText(app, "Рады видеть вас", timeout: 40)
            fill(app, "Пароль", password)
            let field = app.textViews.matching(NSPredicate(format: "label BEGINSWITH %@", "Пароль")).firstMatch
            XCTAssertEqual(field.value as? String, password, "Secure input lost characters on attempt \(attempt)")
        }
    }

    private func verifyRegisterUsingRealApi() throws {
        let app = XCUIApplication(bundleIdentifier: "io.github.kry4onok.mediahub.client")
        app.launch()
        waitText(app, "Рады видеть вас", timeout: 40)
        screenshot(app, "ios-01-login")
        openConnection(app)
        waitText(app, "Адрес сервера")
        screenshot(app, "ios-02-connection")
        tap(app, "Проверить соединение")
        waitText(app, "Соединение установлено. Каталог доступен")
        tap(app, "Назад")
        tap(app, "Создать аккаунт")
        waitText(app, "Ваша следующая история")
        tap(app, "Создать аккаунт")
        waitText(app, "Имя должно содержать от 2 до 50 символов")
        screenshot(app, "ios-03-registration-validation")
        fill(app, "Имя", "Reader iOS")
        fill(app, "Email", email)
        fill(app, "Пароль", password)
        screenshot(app, "ios-03-registration-keyboard")
        tap(app, "Создать аккаунт")
        let catalog = app.buttons["Каталог"].firstMatch
        if !catalog.waitForExistence(timeout: 20) {
            let existing = app.staticTexts["Этот email уже зарегистрирован — войдите"].firstMatch
            if existing.exists {
                tap(app, "Уже есть аккаунт? Войти")
                tap(app, "Войти")
            }
        }
        openCatalog(app)
        print("MEDIAHUB_CATALOG_ACCESSIBILITY_BEGIN\n\(app.debugDescription)\nMEDIAHUB_CATALOG_ACCESSIBILITY_END")
        screenshot(app, "ios-04-catalog")
    }

    private func verifyCompleteLibraryAndProfileFlowUsingRealApi() throws {
        let app = XCUIApplication(bundleIdentifier: "io.github.kry4onok.mediahub.client")
        app.launch()
        if app.staticTexts["Рады видеть вас"].waitForExistence(timeout: 3) {
            fill(app, "Email", email)
            fill(app, "Пароль", password)
            tap(app, "Войти")
        }
        openCatalog(app)
        openCowboy(app)
        screenshot(app, "ios-05-media-detail")
        if app.buttons["Добавить в медиатеку"].exists {
            tap(app, "Добавить в медиатеку")
            if !app.buttons["Изменить прогресс и оценку"].waitForExistence(timeout: 8),
               app.buttons["Проверить изменения"].exists {
                screenshot(app, "ios-cold-add-uncertain")
                tap(app, "Проверить изменения")
                if app.buttons["Добавить в медиатеку"].waitForExistence(timeout: 10) {
                    // A real GET has confirmed absence. This is an explicit user retry.
                    tap(app, "Добавить в медиатеку")
                }
            }
        }
        XCTAssertTrue(app.buttons["Изменить прогресс и оценку"].waitForExistence(timeout: 20))
        tap(app, "Изменить прогресс и оценку")
        waitText(app, "Ваш прогресс и личная оценка")
        fill(app, "Просмотрено частей", "3")
        fill(app, "Ваша оценка", "8")
        tap(app, "Сохранить изменения")
        waitText(app, "Изменения сохранены")
        screenshot(app, "ios-06-entry-saved")
        tap(app, "Назад")
        waitText(app, "Прогресс: 3 из 26 · ваша оценка: 8")
        tap(app, "Назад")
        tap(app, "Коллекция")
        waitText(app, "Твоя следующая\nлюбимая серия.")
        waitText(app, "Ваша оценка: 8")
        screenshot(app, "ios-07-library")
        let card = app.buttons.matching(NSPredicate(format: "label CONTAINS %@", "Cowboy Bebop")).firstMatch
        XCTAssertTrue(card.waitForExistence(timeout: 20))
        card.tap()
        tap(app, "Убрать оценку")
        tap(app, "Сохранить изменения")
        waitText(app, "Изменения сохранены")
        screenshot(app, "ios-08-rating-cleared")
        fill(app, "Ваша оценка", "6")
        tap(app, "Назад")
        waitText(app, "Несохранённые изменения")
        screenshot(app, "ios-09-unsaved-confirmation")
        tap(app, "Отмена")
        tap(app, "Назад")
        tap(app, "Сохранить и выйти")
        waitText(app, "Ваша оценка: 6")
        card.tap()
        tap(app, "Удалить из медиатеки")
        waitText(app, "Удалить запись?")
        screenshot(app, "ios-10-delete-confirmation")
        tap(app, "Отмена")
        waitText(app, "Ваш прогресс и личная оценка")
        tap(app, "Удалить из медиатеки")
        tap(app, "Удалить")
        waitText(app, "Здесь пока пусто")
        screenshot(app, "ios-11-library-empty")
        tap(app, "Профиль")
        waitText(app, "Твои истории.\nТвои правила.")
        let updatedName = "Reader iOS " + String(UUID().uuidString.prefix(6))
        fill(app, "Имя", updatedName)
        tap(app, "Сохранить имя")
        waitText(app, "Имя сохранено")
        screenshot(app, "ios-12-profile")
        app.terminate()
        app.launch()
        openCatalog(app)
        tap(app, "Профиль")
        let name = app.textViews["Имя"].firstMatch
        XCTAssertTrue(name.waitForExistence(timeout: 20))
        XCTAssertEqual(name.value as? String, updatedName)
        tap(app, "Выйти из аккаунта")
        waitText(app, "Выйти из аккаунта?")
        screenshot(app, "ios-13-logout-confirmation")
        tap(app, "Отмена")
        tap(app, "Выйти из аккаунта")
        tap(app, "Выйти")
        waitText(app, "Рады видеть вас")
        app.terminate()
        app.launch()
        waitText(app, "Рады видеть вас", timeout: 40)
        screenshot(app, "ios-14-logout-persisted")
    }
}
