import XCTest

/// These tests operate the real native application and the configured REST server.
/// The account is disposable local demonstration data; no credentials enter app saved state.
final class MediaHubUITests: XCTestCase {
    private let email = "reader@mediahub.app"
    private let password = "MediaHub_UI_2026!"

    override func setUpWithError() throws {
        continueAfterFailure = false
    }

    private func screenshot(_ app: XCUIApplication, _ name: String) {
        // Let native rendering settle after an observed screen change.
        Thread.sleep(forTimeInterval: 0.7)
        let shot = XCTAttachment(screenshot: app.screenshot())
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

    private func safelyVisible(_ app: XCUIApplication, _ element: XCUIElement) -> Bool {
        guard element.exists && element.isHittable else { return false }
        let keyboard = app.keyboards.firstMatch
        let bottom = keyboard.exists ? min(app.frame.maxY - 48, keyboard.frame.minY - 96) : app.frame.maxY - 48
        return element.frame.midY >= app.frame.minY + 62 && element.frame.midY < bottom && element.frame.midX > app.frame.minX + 8 && element.frame.midX < app.frame.maxX - 8
    }

    private func tap(_ app: XCUIApplication, _ label: String) {
        for attempt in 0..<16 {
            let button = app.buttons[label].firstMatch
            if safelyVisible(app, button) && button.isEnabled {
                let settledFrame = button.frame
                Thread.sleep(forTimeInterval: 0.4)
                if safelyVisible(app, button) && button.isEnabled && button.frame == settledFrame {
                    button.coordinate(withNormalizedOffset: CGVector(dx: 0.5, dy: 0.5)).tap()
                    return
                }
                continue
            }
            if button.exists && !button.isEnabled {
                _ = XCTWaiter.wait(for: [XCTNSPredicateExpectation(predicate: NSPredicate(format: "enabled == true"), object: button)], timeout: 5)
                continue
            }
            let text = app.staticTexts[label].firstMatch
            if safelyVisible(app, text) { text.coordinate(withNormalizedOffset: CGVector(dx: 0.5, dy: 0.5)).tap(); return }
            if button.exists && !button.frame.isEmpty {
                if button.frame.midY < app.frame.minY + 62 { scrollDown(app) } else { scrollUp(app) }
            } else if attempt < 8 { scrollUp(app) } else { scrollDown(app) }
        }
        XCTFail("Action is unreachable: \(label)")
    }

    private func selectChip(_ app: XCUIApplication, _ label: String, options: [String]) {
        var row: XCUIElement?
        for attempt in 0..<16 {
            row = options.map { app.buttons[$0].firstMatch }.first { safelyVisible(app, $0) }
            if row != nil { break }
            if let offscreen = options.map({ app.buttons[$0].firstMatch }).first(where: { $0.exists && !$0.frame.isEmpty }) {
                if offscreen.frame.midY < app.frame.minY + 62 { scrollDown(app) } else { scrollUp(app) }
            } else if attempt < 8 { scrollUp(app) } else { scrollDown(app) }
        }
        XCTAssertNotNil(row, "Chip row is unreachable: \(label)")
        for attempt in 0..<8 {
            if safelyVisible(app, app.buttons[label].firstMatch) {
                tap(app, label)
                let selected = XCTNSPredicateExpectation(predicate: NSPredicate(format: "selected == true"), object: app.buttons[label].firstMatch)
                if XCTWaiter.wait(for: [selected], timeout: 2) != .completed {
                    // A missed navigation/filter gesture is safe to repeat; writes are never replayed here.
                    tap(app, label)
                }
                XCTAssertTrue(app.buttons[label].firstMatch.isSelected, "Chip selection did not change: \(label)")
                return
            }
            let y = row!.frame.midY / app.frame.height
            let start: CGFloat = attempt < 4 ? 0.85 : 0.15
            app.coordinate(withNormalizedOffset: CGVector(dx: start, dy: y))
                .press(forDuration: 0.05, thenDragTo: app.coordinate(withNormalizedOffset: CGVector(dx: 1 - start, dy: y)))
        }
        tap(app, label)
    }

    private func selectMinimumRating(_ app: XCUIApplication, _ value: Int) {
        let first = app.buttons["Любая"].firstMatch
        for _ in 0..<10 {
            if first.exists && first.isHittable { break }
            scrollUp(app)
        }
        XCTAssertTrue(first.exists && first.isHittable, "Rating filter row is unreachable")
        let rowY = first.frame.midY / app.frame.height
        for _ in 0..<4 {
            let target = app.buttons["\(value)+"].firstMatch
            if target.exists && target.isHittable { break }
            app.coordinate(withNormalizedOffset: CGVector(dx: 0.85, dy: rowY))
                .press(forDuration: 0.05, thenDragTo: app.coordinate(withNormalizedOffset: CGVector(dx: 0.15, dy: rowY)))
        }
        tap(app, "\(value)+")
    }

    private func field(_ app: XCUIApplication, _ label: String) -> XCUIElement {
        return app.textViews.matching(NSPredicate(format: "label == %@ OR label BEGINSWITH %@", label, label + ",")).firstMatch
    }

    private func fill(_ app: XCUIApplication, _ label: String, _ value: String) {
        // Compose exposes its editable semantics as TextView on iOS (observed in AX probe).
        let field = field(app, label)
        for attempt in 0..<16 {
            if field.waitForExistence(timeout: 1) && safelyVisible(app, field) { break }
            if field.exists && !field.frame.isEmpty {
                if field.frame.midY < app.frame.minY + 62 { scrollDown(app) } else { scrollUp(app) }
            } else if attempt < 8 { scrollUp(app) } else { scrollDown(app) }
        }
        XCTAssertTrue(safelyVisible(app, field), "Missing or unreachable field: \(label)")
        for attempt in 0..<3 {
            if attempt == 0 { field.coordinate(withNormalizedOffset: CGVector(dx: 0.5, dy: 0.5)).tap() }
            else { field.tap() }
            if app.keyboards.firstMatch.waitForExistence(timeout: 2) { break }
        }
        XCTAssertTrue(app.keyboards.firstMatch.exists, "Keyboard did not open: \(label)")
        // IME changes the viewport. Place the caret only after the focused field settles above it.
        Thread.sleep(forTimeInterval: 0.35)
        for _ in 0..<4 {
            if safelyVisible(app, field) { break }
            if field.frame.midY < app.frame.minY + 62 { scrollDown(app) } else { scrollUp(app) }
        }
        XCTAssertTrue(safelyVisible(app, field))
        let previous = field.value as? String ?? ""
        field.coordinate(withNormalizedOffset: CGVector(dx: 0.9, dy: 0.5)).tap()
        Thread.sleep(forTimeInterval: 0.35)
        app.typeText(String(repeating: XCUIKeyboardKey.delete.rawValue, count: previous.count) + value)
        if label == "Пароль" {
            Thread.sleep(forTimeInterval: 0.4)
            XCTAssertTrue((field.value as? String) != value, "Secure input must not expose the password in accessibility")
        } else {
            let entered = XCTNSPredicateExpectation(predicate: NSPredicate(format: "value == %@", value), object: field)
            XCTAssertEqual(XCTWaiter.wait(for: [entered], timeout: 3), .completed, "Native input did not settle: \(label)")
            XCTAssertEqual(field.value as? String, value, "Native input differs from the requested value: \(label)")
        }
    }

    private func waitText(_ app: XCUIApplication, _ value: String, timeout: TimeInterval = 20) {
        let exists = app.staticTexts[value].firstMatch.waitForExistence(timeout: timeout)
        XCTAssertTrue(exists, "Missing text: \(value)")
    }

    private func revealText(_ app: XCUIApplication, _ value: String) {
        let text = app.staticTexts[value].firstMatch
        for _ in 0..<12 {
            if text.waitForExistence(timeout: 1) && text.isHittable { return }
            scrollUp(app)
        }
        XCTAssertTrue(text.exists && text.isHittable, "Text cannot be revealed by scrolling: \(value)")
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

    private func proxyEvents(after id: Int, in events: [[String: Any]]) -> [[String: Any]] {
        events.filter { ($0["id"] as? Int ?? 0) > id }
    }

    private func lastProxyEventID() -> Int {
        let events = control("GET", "/state")["events"] as? [[String: Any]] ?? []
        return events.compactMap { $0["id"] as? Int }.max() ?? 0
    }

    func testProxyEventCursorSurvivesRollingBuffer() {
        let rolling = (6...205).map { ["id": $0, "method": "PATCH"] as [String: Any] }
        XCTAssertEqual(proxyEvents(after: 201, in: rolling).count, 4)
        XCTAssertEqual(proxyEvents(after: 5, in: rolling).count, 200)
        XCTAssertEqual(proxyEvents(after: 205, in: rolling).count, 0)
    }

    private func openConnection(_ app: XCUIApplication) {
        tap(app, "Подключение")
        waitText(app, "Адрес сервера")
    }

    private func openCatalog(_ app: XCUIApplication) {
        XCTAssertTrue(app.buttons["Каталог"].firstMatch.waitForExistence(timeout: 40))
        tap(app, "Каталог")
        XCTAssertTrue(field(app, "Поиск по названию").waitForExistence(timeout: 20))
    }

    private func login(_ app: XCUIApplication) {
        waitText(app, "Вход в MediaHub", timeout: 40)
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
            waitText(app, "Вход в MediaHub")
            return
        }
        fill(app, "Адрес сервера", origin)
        tap(app, "Использовать этот сервер")
        waitText(app, "Сменить сервер?")
        tap(app, "Сменить сервер")
        waitText(app, "Вход в MediaHub")
    }

    func testProfileAppearancePreferencesSurviveRelaunch() throws {
        let app = XCUIApplication(bundleIdentifier: "io.github.kry4onok.mediahub.client")
        launchAnonymous(app)
        openConnection(app)
        useServer(app, "http://localhost:8080")
        login(app)
        tap(app, "Профиль")
        waitText(app, "Настройки приложения")
        XCTAssertFalse(app.staticTexts["Твои истории.\nТвои правила."].firstMatch.exists)
        tap(app, "Сбросить оформление")
        selectChip(app, "Светлая", options: ["Системная", "Светлая", "Тёмная"])
        let largeText = app.switches["Увеличить текст"].firstMatch
        for _ in 0..<8 {
            if largeText.exists && largeText.isHittable { break }
            scrollUp(app)
        }
        if !largeText.exists {
            print("APPLE_SWITCH_AX_START\n" + app.debugDescription + "\nAPPLE_SWITCH_AX_END")
            screenshot(app, "apple-switch-accessibility-diagnostic")
        }
        XCTAssertTrue(largeText.exists && largeText.isHittable)
        largeText.tap()
        let enabled = XCTNSPredicateExpectation(predicate: NSPredicate(format: "value == 'On'"), object: largeText)
        XCTAssertEqual(XCTWaiter.wait(for: [enabled], timeout: 5), .completed)
        screenshot(app, "profile-ios-light-large-text")
        app.terminate()
        app.launch()
        XCTAssertTrue(app.buttons["Профиль"].firstMatch.waitForExistence(timeout: 40))
        tap(app, "Профиль")
        XCTAssertTrue(app.buttons["Светлая"].firstMatch.waitForExistence(timeout: 10))
        XCTAssertTrue(app.buttons["Светлая"].firstMatch.isSelected)
        XCTAssertEqual(app.switches["Увеличить текст"].firstMatch.value as? String, "On")
        selectChip(app, "Системная", options: ["Системная", "Светлая", "Тёмная"])
        tap(app, "Сбросить оформление")
        XCTAssertTrue(app.buttons["Тёмная"].firstMatch.isSelected)
        XCTAssertEqual(app.switches["Увеличить текст"].firstMatch.value as? String, "Off")
        tap(app, "Об приложении")
        XCTAssertTrue(app.alerts["Об приложении"].waitForExistence(timeout: 10))
        tap(app, "Понятно")
        for _ in 0..<5 { scrollDown(app) }
        screenshot(app, "profile-ios-compact-dark")
    }

    func testLiveTmdbMovieAndSeriesSearchImport() throws {
        let token = api("POST", "/api/v1/identity/login", ["email": email, "password": password])["accessToken"] as! String
        let app = XCUIApplication(bundleIdentifier: "io.github.kry4onok.mediahub.client")
        launchAnonymous(app)
        openConnection(app)
        useServer(app, "http://localhost:8080")
        login(app)
        tap(app, "Найти новое произведение")
        let options = ["Аниме / AniList", "Фильмы / TMDB", "Сериалы / TMDB"]
        for (kind, label, query) in [("MOVIE", options[1], "Arrival"), ("SERIES", options[2], "Severance")] {
            let results = apiValue("GET", "/api/v1/catalog/external/TMDB?query=" + query + "&type=" + kind, token: token) as! [[String: Any]]
            let expected = results.first!
            let title = expected["title"] as! String
            let externalID = expected["externalId"] as! String
            selectChip(app, label, options: options)
            fill(app, "Название для внешнего поиска", query)
            tap(app, "Найти во внешнем каталоге")
            let importLabel = "Импортировать " + title
            XCTAssertTrue(app.buttons[importLabel].firstMatch.waitForExistence(timeout: 25))
            revealText(app, title)
            screenshot(app, "tmdb-ios-" + kind.lowercased() + "-search")
            tap(app, importLabel)
            waitText(app, "История уже в каталоге. Теперь можно добавить прогресс или избранное", timeout: 25)
            let encodedTitle = title.addingPercentEncoding(withAllowedCharacters: .urlQueryAllowed)!
            let saved = (apiValue("GET", "/api/v1/catalog/items?query=" + encodedTitle) as! [[String: Any]]).first {
                $0["provider"] as? String == "TMDB" && $0["type"] as? String == kind && ($0["externalId"] as? String)?.split(separator: ":").last == externalID.split(separator: ":").last
            }!
            tap(app, "Открыть импортированную историю")
            waitText(app, saved["title"] as! String)
            screenshot(app, "tmdb-ios-" + kind.lowercased() + "-detail")
            if kind == "MOVIE" { XCTAssertEqual(saved["totalUnits"] as? Int, 1) }
            else { XCTAssertGreaterThan(saved["totalUnits"] as! Int, 0) }
            tap(app, "Назад")
        }
        tap(app, "Назад")
        tap(app, "Коллекция")
    }

    func testExternalSearchInvalidationAndPlansShortcut() throws {
        let token = api("POST", "/api/v1/identity/login", ["email": email, "password": password])["accessToken"] as! String
        let movies = apiValue("GET", "/api/v1/catalog/items?query=Interstellar") as! [[String: Any]]
        let id = movies.first!["id"] as! String
        var entry = api("GET", "/api/v1/library/items/by-media/" + id, token: token, statuses: [200, 404])
        if entry["id"] == nil { entry = api("POST", "/api/v1/library/items", ["mediaId": id], token: token, statuses: [201]) }
        _ = api("PATCH", "/api/v1/library/items/" + (entry["id"] as! String), ["version": entry["version"]!, "status": "PLANNED", "progress": 0], token: token)
        let app = XCUIApplication(bundleIdentifier: "io.github.kry4onok.mediahub.client")
        launchAnonymous(app)
        openConnection(app)
        useServer(app, "http://localhost:8080")
        login(app)
        tap(app, "Коллекция")
        tap(app, "В планах")
        waitText(app, "Фильтры: все типы · В планах · оценка любая")
        screenshot(app, "remaining-ios-01-plans-shortcut")
        tap(app, "Фильтры")
        tap(app, "Аниме")
        tap(app, "Скрыть фильтры")
        waitText(app, "Фильтры: Аниме · В планах · оценка любая")
        screenshot(app, "remaining-ios-02-readable-filter")
        tap(app, "Фильтры")
        tap(app, "Сбросить фильтры")
        tap(app, "Каталог")
        tap(app, "Найти новое произведение")
        fill(app, "Название для внешнего поиска", "Cowboy")
        tap(app, "Найти во внешнем каталоге")
        let importCowboy = app.buttons["Импортировать Cowboy Bebop"].firstMatch
        if !importCowboy.waitForExistence(timeout: 12) {
            let providerError = app.staticTexts.matching(NSPredicate(format: "label BEGINSWITH %@", "Внешний каталог")).firstMatch
            XCTAssertTrue(providerError.exists, "Only an observed finite provider error permits explicitly repeating this read")
            XCTAssertEqual(field(app, "Название для внешнего поиска").value as? String, "Cowboy")
            screenshot(app, "remaining-ios-provider-read-error")
            tap(app, "Найти во внешнем каталоге")
        }
        XCTAssertTrue(importCowboy.waitForExistence(timeout: 25))
        fill(app, "Название для внешнего поиска", "Frieren")
        XCTAssertFalse(app.buttons["Импортировать Cowboy Bebop"].firstMatch.exists)
        fill(app, "Название для внешнего поиска", "x")
        tap(app, "Найти во внешнем каталоге")
        waitText(app, "Введите от 2 до 100 символов")
        XCTAssertFalse(app.buttons["Импортировать Cowboy Bebop"].firstMatch.exists)
        fill(app, "Название для внешнего поиска", "Cowboy")
        XCTAssertFalse(app.staticTexts["Введите от 2 до 100 символов"].firstMatch.exists)
        screenshot(app, "remaining-ios-03-external-query-reset")
        tap(app, "Назад")
        tap(app, "Коллекция")
    }

    /// Prepares readable exam data through the real API and leaves the app signed in.
    func testExamPresentationWithPersistedCollection() throws {
        _ = api("POST", "/api/v1/identity/register", ["email": email, "password": password, "displayName": "Artem"], statuses: [201, 409])
        let token = api("POST", "/api/v1/identity/login", ["email": email, "password": password])["accessToken"] as! String
        _ = api("PATCH", "/api/v1/identity/me", ["displayName": "Artem"], token: token)
        let items = apiValue("GET", "/api/v1/catalog/items?limit=100") as! [[String: Any]]
        for (query, progress, status, rating) in [("Cowboy", 3, "IN_PROGRESS", 8), ("Interstellar", 0, "PLANNED", 0), ("Chernobyl", 2, "ON_HOLD", 9)] {
            let media = items.first { ($0["title"] as? String)?.contains(query) == true }!
            let id = media["id"] as! String
            var entry = api("GET", "/api/v1/library/items/by-media/" + id, token: token, statuses: [200, 404])
            if entry["id"] == nil { entry = api("POST", "/api/v1/library/items", ["mediaId": id], token: token, statuses: [201]) }
            var update: [String: Any] = ["version": entry["version"]!, "progress": progress, "status": status]
            if rating > 0 { update["rating"] = rating }
            _ = api("PATCH", "/api/v1/library/items/" + (entry["id"] as! String), update, token: token)
            if query != "Interstellar" { _ = api("PUT", "/api/v1/library/favorites/" + id, token: token) }
        }
        let app = XCUIApplication(bundleIdentifier: "io.github.kry4onok.mediahub.client")
        launchAnonymous(app)
        openConnection(app)
        useServer(app, "http://localhost:8080")
        login(app)
        tap(app, "Коллекция")
        waitText(app, "Продолжить")
        tap(app, "+1 серия")
        waitText(app, "4 из 26 · осталось 22")
        screenshot(app, "after-hours-ios-02-collection")
        tap(app, "Профиль")
        waitText(app, "Настройки приложения")
        XCTAssertFalse(app.staticTexts[email].firstMatch.exists)
        screenshot(app, "after-hours-ios-05-profile")
        tap(app, "Каталог")
        XCTAssertTrue(field(app, "Поиск по названию").waitForExistence(timeout: 20))
        screenshot(app, "after-hours-ios-20-catalog")
        tap(app, "Коллекция")
        waitText(app, "Продолжить")
    }

    func testAfterHoursFavoritesQuickProgressAndExternalCatalog() throws {
        _ = api("POST", "/api/v1/identity/register", ["email": email, "password": password, "displayName": "Artem"], statuses: [201, 409])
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
        waitText(app, "Ваш прогресс и личная оценка")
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
        selectMinimumRating(app, 9)
        waitText(app, "Здесь пока пусто")
        tap(app, "Сбросить фильтры")
        revealText(app, "Ваша оценка: 8")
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
        tap(app, "Найти новое произведение")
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
        waitText(app, "Вход в MediaHub")
    }

    func testAllTypesStatusesAndMovieCompletion() throws {
        _ = api("POST", "/api/v1/identity/register", ["email": email, "password": password, "displayName": "Artem"], statuses: [201, 409])
        let token = api("POST", "/api/v1/identity/login", ["email": email, "password": password])["accessToken"] as! String
        let cowboy = (apiValue("GET", "/api/v1/catalog/items?query=Cowboy") as! [[String: Any]]).first { ($0["title"] as? String)?.contains("Cowboy Bebop") == true }!["id"] as! String
        let movie = (apiValue("GET", "/api/v1/catalog/items?query=Interstellar") as! [[String: Any]]).first { ($0["title"] as? String)?.contains("Interstellar") == true }!["id"] as! String
        func cleanup() {
            for id in [cowboy, movie] {
                let entry = api("GET", "/api/v1/library/items/by-media/" + id, token: token, statuses: [200, 404])
                if let entryID = entry["id"] as? String { _ = api("DELETE", "/api/v1/library/items/" + entryID, token: token, statuses: [204]) }
            }
        }
        cleanup()
        defer { cleanup() }
        let app = XCUIApplication(bundleIdentifier: "io.github.kry4onok.mediahub.client")
        launchAnonymous(app)
        openConnection(app)
        useServer(app, "http://localhost:8080")
        login(app)
        let types = ["Всё", "Фильмы", "Сериалы", "Аниме"]
        for (query, type) in [("Interstellar", "Фильмы"), ("Chernobyl", "Сериалы"), ("Cowboy", "Аниме")] {
            fill(app, "Поиск по названию", query)
            app.typeText("\n")
            selectChip(app, type, options: types)
            let card = app.buttons.matching(NSPredicate(format: "label CONTAINS %@", query)).firstMatch
            for _ in 0..<8 {
                if card.exists && safelyVisible(app, card) { break }
                scrollUp(app)
            }
            XCTAssertTrue(card.exists && safelyVisible(app, card), "Type search failed: \(type)")
        }
        openCowboy(app)
        tap(app, "Добавить в медиатеку")
        tap(app, "Изменить прогресс и оценку")
        waitText(app, "Ваш прогресс и личная оценка")
        let statuses = ["В планах", "Смотрю", "На паузе", "Завершено", "Брошено"]
        for (label, code) in [("Смотрю", "IN_PROGRESS"), ("На паузе", "ON_HOLD"), ("Брошено", "DROPPED"), ("Завершено", "COMPLETED"), ("В планах", "PLANNED")] {
            selectChip(app, label, options: statuses)
            tap(app, "Сохранить изменения")
            waitText(app, "Изменения сохранены")
            XCTAssertEqual(api("GET", "/api/v1/library/items/by-media/" + cowboy, token: token)["status"] as? String, code)
        }
        tap(app, "Назад")
        tap(app, "Назад")
        fill(app, "Поиск по названию", "Interstellar")
        app.typeText("\n")
        selectChip(app, "Фильмы", options: types)
        let card = app.buttons.matching(NSPredicate(format: "label CONTAINS %@", "Interstellar")).firstMatch
        for _ in 0..<8 { if card.exists && safelyVisible(app, card) { break }; scrollUp(app) }
        XCTAssertTrue(card.exists && safelyVisible(app, card))
        card.coordinate(withNormalizedOffset: CGVector(dx: 0.5, dy: 0.5)).tap()
        tap(app, "Добавить в медиатеку")
        XCTAssertTrue(app.buttons["Изменить прогресс и оценку"].waitForExistence(timeout: 20))
        tap(app, "Назад")
        tap(app, "Коллекция")
        tap(app, "Завершить фильм")
        revealText(app, "Завершено · 1 из 1")
        XCTAssertEqual(api("GET", "/api/v1/library/items/by-media/" + movie, token: token)["progress"] as? Int, 1)
        tap(app, "Фильтры")
        let filterStatuses = ["Все статусы"] + statuses
        for label in ["В планах", "Смотрю", "На паузе", "Брошено", "Завершено"] {
            selectChip(app, label, options: filterStatuses)
            if label == "В планах" { revealText(app, "В планах · 0 из 26") }
            else if label == "Завершено" { revealText(app, "Завершено · 1 из 1") }
            else { revealText(app, "Здесь пока пусто") }
        }
        tap(app, "Сбросить фильтры")
        screenshot(app, "after-hours-ios-06-all-filters")
        tap(app, "Профиль")
        tap(app, "Выйти из аккаунта")
        tap(app, "Выйти")
        waitText(app, "Вход в MediaHub")
    }

    func testSearchKeyboardReopensAfterDone() throws {
        let app = XCUIApplication(bundleIdentifier: "io.github.kry4onok.mediahub.client")
        launchAnonymous(app)
        openConnection(app)
        useServer(app, "http://localhost:8080")
        login(app)
        fill(app, "Поиск по названию", "Cowboy")
        app.typeText("\n")
        let hidden = XCTNSPredicateExpectation(predicate: NSPredicate(format: "exists == false"), object: app.keyboards.firstMatch)
        XCTAssertEqual(XCTWaiter.wait(for: [hidden], timeout: 3), .completed)
        screenshot(app, "after-hours-ios-search-done")
        fill(app, "Поиск по названию", "Interstellar")
        XCTAssertTrue(app.keyboards.firstMatch.exists)
        XCTAssertEqual(field(app, "Поиск по названию").value as? String, "Interstellar")
    }

    func testQuickProgressBlocksEditorUntilExactReconciliation() throws {
        _ = api("POST", "/api/v1/identity/register", ["email": email, "password": password, "displayName": "Quick iOS"], statuses: [201, 409])
        let token = api("POST", "/api/v1/identity/login", ["email": email, "password": password])["accessToken"] as! String
        let items = apiValue("GET", "/api/v1/catalog/items?query=Cowboy") as! [[String: Any]]
        let mediaID = items.first { ($0["title"] as? String)?.contains("Cowboy Bebop") == true }!["id"] as! String
        let previous = api("GET", "/api/v1/library/items/by-media/" + mediaID, token: token, statuses: [200, 404])
        if let id = previous["id"] as? String { _ = api("DELETE", "/api/v1/library/items/" + id, token: token, statuses: [204]) }
        let entry = api("POST", "/api/v1/library/items", ["mediaId": mediaID], token: token, statuses: [201])
        let path = "/api/v1/library/items/" + (entry["id"] as! String)
        defer { _ = api("DELETE", path, token: token, statuses: [204]) }
        _ = api("PATCH", path, ["version": entry["version"]!, "progress": 1], token: token)
        let app = XCUIApplication(bundleIdentifier: "io.github.kry4onok.mediahub.client")
        launchAnonymous(app)
        openConnection(app)
        useServer(app, "http://localhost:18080")
        login(app)
        tap(app, "Коллекция")
        waitText(app, "Продолжить")
        _ = control("POST", "/rule", ["mode": "slow-drop", "method": "PATCH", "path": path, "delay": 8])
        tap(app, "+1 серия")
        tap(app, "Каталог")
        openCowboy(app)
        let editLabel = "Изменить прогресс и оценку"
        let edit = app.descendants(matching: .any).matching(NSPredicate(format: "label == %@", editLabel)).firstMatch
        for _ in 0..<12 {
            if edit.exists && !edit.frame.isEmpty && edit.frame.minY >= app.frame.minY + 62 && edit.frame.maxY < app.frame.maxY - 48 { break }
            scrollUp(app)
        }
        XCTAssertTrue(edit.exists, "Disabled editor control must be visible after scrolling")
        XCTAssertGreaterThanOrEqual(edit.frame.minY, app.frame.minY + 62)
        XCTAssertLessThan(edit.frame.maxY, app.frame.maxY - 48)
        let enabledButton = app.buttons[editLabel].firstMatch
        XCTAssertTrue(!enabledButton.exists || !enabledButton.isEnabled, "Same-entry editor must be blocked by pending or unknown quick progress")
        edit.coordinate(withNormalizedOffset: CGVector(dx: 0.5, dy: 0.5)).tap()
        XCTAssertFalse(app.staticTexts["Ваш прогресс и личная оценка"].firstMatch.exists)
        screenshot(app, "after-hours-ios-15-quick-editor-blocked")
        tap(app, "Назад")
        tap(app, "Коллекция")
        tap(app, "Проверить прогресс")
        tap(app, "Изменить запись")
        waitText(app, "Ваш прогресс и личная оценка")
        fill(app, "Ваша оценка", "9")
        tap(app, "Сохранить изменения")
        waitText(app, "Изменения сохранены")
        let fresh = api("GET", path, token: token)
        XCTAssertEqual(fresh["progress"] as? Int, 1)
        XCTAssertEqual(fresh["rating"] as? Int, 9)
        tap(app, "Назад")
        tap(app, "Профиль")
        tap(app, "Настройки подключения")
        useServer(app, "http://localhost:8080")
    }

    func testLibraryMetadataFailurePreservesPersonalProgress() throws {
        _ = api("POST", "/api/v1/identity/register", ["email": email, "password": password, "displayName": "Metadata iOS"], statuses: [201, 409])
        let token = api("POST", "/api/v1/identity/login", ["email": email, "password": password])["accessToken"] as! String
        let items = apiValue("GET", "/api/v1/catalog/items?query=Cowboy") as! [[String: Any]]
        let mediaID = items.first { ($0["title"] as? String)?.contains("Cowboy Bebop") == true }!["id"] as! String
        let previous = api("GET", "/api/v1/library/items/by-media/" + mediaID, token: token, statuses: [200, 404])
        if let id = previous["id"] as? String { _ = api("DELETE", "/api/v1/library/items/" + id, token: token, statuses: [204]) }
        let entry = api("POST", "/api/v1/library/items", ["mediaId": mediaID], token: token, statuses: [201])
        let path = "/api/v1/library/items/" + (entry["id"] as! String)
        defer { _ = api("DELETE", path, token: token, statuses: [204]) }
        _ = api("PATCH", path, ["version": entry["version"]!, "progress": 4, "rating": 8], token: token)
        _ = api("PUT", "/api/v1/library/favorites/" + mediaID, token: token)
        defer { _ = api("DELETE", "/api/v1/library/favorites/" + mediaID, token: token, statuses: [204]) }
        let app = XCUIApplication(bundleIdentifier: "io.github.kry4onok.mediahub.client")
        launchAnonymous(app)
        openConnection(app)
        useServer(app, "http://localhost:18080")
        login(app)
        tap(app, "Коллекция")
        waitText(app, "Продолжить")
        _ = control("POST", "/rule", ["mode": "unavailable", "method": "GET", "path": "/api/v1/catalog/items/" + mediaID])
        tap(app, "Обновить")
        waitText(app, "Смотрю · просмотрено частей: 4", timeout: 25)
        revealText(app, "Ваша оценка: 8")
        screenshot(app, "after-hours-ios-14-metadata-fallback")
        tap(app, "Повторить загрузку названия")
        waitText(app, "Продолжить")
        waitText(app, "4 из 26 · осталось 22")
        tap(app, "♥ Избранное")
        tap(app, "Фильтры")
        tap(app, "Аниме")
        let favorite = app.buttons.matching(NSPredicate(format: "label CONTAINS %@", "Cowboy Bebop")).firstMatch
        XCTAssertTrue(favorite.waitForExistence(timeout: 20))
        _ = control("POST", "/rule", ["mode": "unavailable", "method": "GET", "path": "/api/v1/catalog/items/" + mediaID])
        tap(app, "Обновить")
        waitText(app, "Название пока недоступно", timeout: 25)
        XCTAssertFalse(app.staticTexts["Здесь пока пусто"].firstMatch.exists)
        screenshot(app, "after-hours-ios-16-favorite-metadata-fallback")
        tap(app, "Повторить загрузку названия")
        XCTAssertTrue(favorite.waitForExistence(timeout: 20))
        tap(app, "Профиль")
        tap(app, "Настройки подключения")
        useServer(app, "http://localhost:8080")
    }

    func testPhysicalAppleUiSmoke() throws {
        guard ProcessInfo.processInfo.environment["MEDIAHUB_PHYSICAL_UI_SMOKE"] == "1" else {
            throw XCTSkip("Requires an explicitly selected physical phone with its server already configured")
        }
        let app = XCUIApplication(bundleIdentifier: "io.github.kry4onok.mediahub.client")
        app.launch()
        if !app.tabBars.firstMatch.waitForExistence(timeout: 12) {
            if app.buttons["Войти в другой аккаунт"].firstMatch.exists { tap(app, "Войти в другой аккаунт") }
            login(app)
        }
        openCatalog(app)
        XCTAssertTrue(app.navigationBars["Каталог"].firstMatch.exists)
        screenshot(app, "apple-phone-catalog")
        tap(app, "Профиль")
        waitText(app, "Настройки приложения")
        screenshot(app, "apple-phone-profile")
        selectChip(app, "Светлая", options: ["Системная", "Светлая", "Тёмная"])
        screenshot(app, "apple-phone-light-appearance")
        selectChip(app, "Тёмная", options: ["Системная", "Светлая", "Тёмная"])
        tap(app, "Об приложении")
        XCTAssertTrue(app.alerts["Об приложении"].waitForExistence(timeout: 10))
        tap(app, "Понятно")
        tap(app, "Коллекция")
        screenshot(app, "apple-phone-library")
        app.terminate()
        app.launch()
        XCTAssertTrue(app.tabBars.firstMatch.waitForExistence(timeout: 40))
        XCTAssertTrue(app.navigationBars["Коллекция"].firstMatch.exists)
    }

    func testAppleCatalogFiltersAndPresentation() throws {
        let app = XCUIApplication(bundleIdentifier: "io.github.kry4onok.mediahub.client")
        app.launch()
        if !app.tabBars.firstMatch.waitForExistence(timeout: 10) { login(app) }
        openCatalog(app)
        selectChip(app, "Фильмы", options: ["Всё", "Фильмы", "Сериалы", "Аниме"])
        XCTAssertTrue(app.buttons["Фильмы"].firstMatch.isSelected)
        selectChip(app, "Всё", options: ["Всё", "Фильмы", "Сериалы", "Аниме"])
        screenshot(app, "apple-final-catalog")
        tap(app, "Коллекция")
        XCTAssertTrue(app.navigationBars["Коллекция"].firstMatch.waitForExistence(timeout: 10))
        screenshot(app, "apple-final-library")
        tap(app, "Профиль")
        waitText(app, "Настройки приложения")
    }

    func testAppleNativeNavigationFormsAndLibrary() throws {
        let app = XCUIApplication(bundleIdentifier: "io.github.kry4onok.mediahub.client")
        launchAnonymous(app)
        openConnection(app)
        useServer(app, "http://localhost:8080")
        screenshot(app, "apple-01-login")
        XCTAssertTrue(app.navigationBars["MediaHub"].firstMatch.exists)
        tap(app, "Создать аккаунт")
        fill(app, "Имя", "Artem")
        fill(app, "Email", "native.ios." + UUID().uuidString.lowercased() + "@example.com")
        fill(app, "Пароль", password)
        tap(app, "Создать аккаунт")
        openCatalog(app)
        XCTAssertTrue(app.tabBars.firstMatch.exists, "iOS must expose a real UITabBar")
        XCTAssertTrue(app.navigationBars["Каталог"].firstMatch.exists, "iOS must expose a real UINavigationBar")
        screenshot(app, "apple-02-catalog")
        openCowboy(app)
        XCTAssertTrue(app.tabBars.firstMatch.exists, "Detail keeps the top-level tabs")
        screenshot(app, "apple-03-detail")
        tap(app, "♡ В избранное")
        tap(app, "Добавить в медиатеку")
        tap(app, "Изменить прогресс и оценку")
        fill(app, "Просмотрено частей", "3")
        fill(app, "Ваша оценка", "8")
        tap(app, "Сохранить изменения")
        waitText(app, "Изменения сохранены")
        fill(app, "Ваша оценка", "9")
        tap(app, "Назад")
        XCTAssertTrue(app.alerts["Несохранённые изменения"].waitForExistence(timeout: 10))
        screenshot(app, "apple-04-native-unsaved-alert")
        tap(app, "Отмена")
        XCTAssertEqual(field(app, "Ваша оценка").value as? String, "9")
        tap(app, "Назад")
        tap(app, "Выйти без сохранения")
        tap(app, "Коллекция")
        revealText(app, "Ваша оценка: 8")
        screenshot(app, "apple-05-library")
        app.terminate()
        app.launch()
        XCTAssertTrue(app.tabBars.firstMatch.waitForExistence(timeout: 40))
        revealText(app, "Ваша оценка: 8")
        tap(app, "Профиль")
        XCTAssertTrue(app.navigationBars["Профиль"].firstMatch.exists)
        screenshot(app, "apple-06-profile")
        tap(app, "Об приложении")
        XCTAssertTrue(app.alerts["Об приложении"].waitForExistence(timeout: 10))
        tap(app, "Понятно")
        tap(app, "Выйти из аккаунта")
        XCTAssertTrue(app.alerts["Выйти из аккаунта?"].waitForExistence(timeout: 10))
        tap(app, "Отмена")
        XCTAssertTrue(app.tabBars.firstMatch.exists)
    }

    func testAuthLayoutAndActionsWithKeyboard() throws {
        let app = XCUIApplication(bundleIdentifier: "io.github.kry4onok.mediahub.client")
        launchAnonymous(app)
        screenshot(app, "auth-ios-login")
        let signIn = app.buttons["Войти"].firstMatch
        let signUp = app.buttons["Создать аккаунт"].firstMatch
        XCTAssertTrue(signIn.isHittable && signUp.isHittable)
        XCTAssertEqual(signIn.frame.midX, signUp.frame.midX, accuracy: 1)
        XCTAssertEqual(signIn.frame.width, signUp.frame.width, accuracy: 1)
        XCTAssertFalse(app.buttons["Помощь со входом"].firstMatch.exists)
        tap(app, "Подключение")
        waitText(app, "Адрес сервера")
        tap(app, "Назад")
        tap(app, "Создать аккаунт")
        tap(app, "Создать аккаунт")
        waitText(app, "Имя должно содержать от 2 до 50 символов")
        fill(app, "Имя", "Artem")
        fill(app, "Email", email)
        fill(app, "Пароль", password)
        screenshot(app, "auth-ios-registration-keyboard")
        let header = app.staticTexts["MediaHub"].firstMatch
        XCTAssertGreaterThanOrEqual(header.frame.minY, app.frame.minY)
        XCTAssertLessThan(header.frame.maxY, app.frame.minY + 150)
        tap(app, "Уже есть аккаунт? Войти")
        XCTAssertEqual(field(app, "Email").value as? String, email)
        tap(app, "Войти")
        XCTAssertTrue(app.buttons["Каталог"].firstMatch.waitForExistence(timeout: 30))
        tap(app, "Профиль")
        tap(app, "Выйти из аккаунта")
        tap(app, "Выйти")
        waitText(app, "Вход в MediaHub")
        screenshot(app, "auth-ios-login-final")
    }

    func testSecurePasswordAccessibilityAndRapidLogin() throws {
        let disposableEmail = "secure-ios-" + UUID().uuidString.lowercased() + "@example.com"
        _ = api("POST", "/api/v1/identity/register", ["email": disposableEmail, "password": password, "displayName": "Secure iOS"], statuses: [201])
        let app = XCUIApplication(bundleIdentifier: "io.github.kry4onok.mediahub.client")
        launchAnonymous(app)
        openConnection(app)
        useServer(app, "http://localhost:8080")
        for _ in 0..<3 {
            app.terminate()
            app.launch()
            waitText(app, "Вход в MediaHub", timeout: 40)
            fill(app, "Email", disposableEmail)
            fill(app, "Пароль", password)
            let exposed = field(app, "Пароль").value as? String ?? ""
            XCTAssertTrue(exposed != password, "Password accessibility value must be masked")
            tap(app, "Войти")
            XCTAssertTrue(app.buttons["Каталог"].firstMatch.waitForExistence(timeout: 30))
            tap(app, "Профиль")
            tap(app, "Выйти из аккаунта")
            tap(app, "Выйти")
            waitText(app, "Вход в MediaHub")
        }
    }

    func testRealBackendJourney() throws {
        let app = XCUIApplication(bundleIdentifier: "io.github.kry4onok.mediahub.client")
        app.launch()
        if app.buttons["Профиль"].waitForExistence(timeout: 5) {
            tap(app, "Профиль")
            tap(app, "Выйти из аккаунта")
            tap(app, "Выйти")
        }
        waitText(app, "Вход в MediaHub", timeout: 40)
        openConnection(app)
        waitText(app, "Адрес сервера")
        let address = app.textViews.matching(NSPredicate(format: "label BEGINSWITH %@", "Адрес сервера")).firstMatch
        if address.value as? String != "http://localhost:8080" {
            useServer(app, "http://localhost:8080")
        } else {
            tap(app, "Назад")
        }
        app.terminate()
        try verifySecureInputAccessibilityAcrossLaunches()
        try verifyRegisterUsingRealApi()
        try verifyCompleteLibraryAndProfileFlowUsingRealApi()
        try verifyNetworkFailuresUsingRealApi()
    }

    func testLargeTextFormAccess() throws {
        let app = XCUIApplication(bundleIdentifier: "io.github.kry4onok.mediahub.client")
        app.launch()
        waitText(app, "Вход в MediaHub", timeout: 40)
        tap(app, "Создать аккаунт")
        waitText(app, "Создать аккаунт")
        fill(app, "Имя", "Artem")
        fill(app, "Email", email)
        fill(app, "Пароль", password)
        let create = app.buttons["Создать аккаунт"].firstMatch
        for _ in 0..<8 {
            if safelyVisible(app, create) { break }
            scrollUp(app)
        }
        XCTAssertTrue(safelyVisible(app, create))
        screenshot(app, "ios-20-large-text-keyboard")
    }

    func testFocusedFormKeepsToolbarInsideSafeArea() throws {
        let app = XCUIApplication(bundleIdentifier: "io.github.kry4onok.mediahub.client")
        app.launch()
        waitText(app, "Вход в MediaHub", timeout: 40)
        let toolbarTop = app.staticTexts["MediaHub"].firstMatch.frame.minY
        tap(app, "Создать аккаунт")
        tap(app, "Создать аккаунт")
        waitText(app, "Имя должно содержать от 2 до 50 символов")
        screenshot(app, "ios-21-validation-safe-area")
        XCTAssertGreaterThanOrEqual(app.staticTexts["MediaHub"].firstMatch.frame.minY, toolbarTop - 1)
        fill(app, "Имя", "Artem")
        fill(app, "Email", email)
        fill(app, "Пароль", password)
        let create = app.buttons["Создать аккаунт"].firstMatch
        for _ in 0..<8 {
            if safelyVisible(app, create) { break }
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
            if !app.staticTexts["Настройки приложения"].firstMatch.waitForExistence(timeout: 3) { tap(app, "Профиль") }
            tap(app, "Выйти из аккаунта")
            if !app.staticTexts["Выйти из аккаунта?"].firstMatch.waitForExistence(timeout: 3), app.buttons["Выйти из аккаунта"].firstMatch.exists {
                // Repeat only opening the local dialog after observing the unchanged profile.
                tap(app, "Выйти из аккаунта")
            }
            tap(app, "Выйти")
        } else if app.buttons["Войти в другой аккаунт"].exists {
            tap(app, "Войти в другой аккаунт")
        }
        waitText(app, "Вход в MediaHub", timeout: 40)
    }

    func testEditorConflictWithRealApi() throws {
        let fixture = api("POST", "/api/v1/identity/register", ["email": email, "password": password, "displayName": "Artem"], statuses: [201, 409])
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
        let before = events.compactMap { $0["id"] as? Int }.max() ?? 0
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
        XCTAssertEqual(proxyEvents(after: before, in: checked).filter { $0["method"] as? String == "PATCH" }.count, 1)
        tap(app, "Сохранить изменения")
        waitText(app, "Изменения сохранены")
        let after = control("GET", "/state")["events"] as? [[String: Any]] ?? []
        XCTAssertEqual(proxyEvents(after: before, in: after).filter { $0["method"] as? String == "PATCH" }.count, 2)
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
        let initial = lastProxyEventID()
        _ = control("POST", "/rule", ["mode": "slow-drop", "method": "POST", "path": "/api/v1/identity/register", "delay": 8])
        tap(app, "Создать аккаунт")
        waitText(app, "Ответ о регистрации потерян. Попробуйте войти с этими данными", timeout: 25)
        tap(app, "Войти с этими данными")
        waitText(app, "Вход не выполнен. Проверьте данные или явно повторите регистрацию; предыдущий результат неизвестен")
        XCTAssertEqual(app.textViews["Email"].firstMatch.value as? String, newEmail)
        XCTAssertEqual(app.textViews["Имя"].firstMatch.value as? String, "Recovery iOS")
        screenshot(app, "ios-28-registration-recovery")
        let before = control("GET", "/state")["events"] as? [[String: Any]] ?? []
        XCTAssertEqual(proxyEvents(after: initial, in: before).filter { ($0["path"] as? String) == "/api/v1/identity/register" }.count, 1)
        tap(app, "Создать аккаунт")
        openCatalog(app)
        let after = control("GET", "/state")["events"] as? [[String: Any]] ?? []
        XCTAssertEqual(proxyEvents(after: initial, in: after).filter { ($0["path"] as? String) == "/api/v1/identity/register" }.count, 2)
        tap(app, "Профиль")
        tap(app, "Настройки подключения")
        useServer(app, "http://localhost:8080")
    }

    private func verifyNetworkFailuresUsingRealApi() throws {
        let app = XCUIApplication(bundleIdentifier: "io.github.kry4onok.mediahub.client")
        app.launch()
        waitText(app, "Вход в MediaHub", timeout: 40)
        openConnection(app)
        useServer(app, "http://localhost:18080")
        login(app)
        tap(app, "Профиль")
        waitText(app, "Настройки приложения")
        let name = "Network iOS " + String(UUID().uuidString.prefix(6))
        fill(app, "Имя", name)
        let initial = lastProxyEventID()
        _ = control("POST", "/rule", ["mode": "slow-drop", "method": "PATCH", "path": "/api/v1/identity/me", "delay": 8])
        // Two real rapid taps while the first write is deliberately slow must produce one PATCH.
        app.buttons["Сохранить имя"].doubleTap()
        screenshot(app, "ios-15-network-loading")
        waitText(app, "Ответ о сохранении потерян. Сначала проверим имя на сервере", timeout: 25)
        screenshot(app, "ios-16-network-error-draft")
        XCTAssertEqual(app.textViews["Имя"].firstMatch.value as? String, name)
        let events = control("GET", "/state")["events"] as? [[String: Any]] ?? []
        XCTAssertEqual(proxyEvents(after: initial, in: events).filter { $0["method"] as? String == "PATCH" }.count, 1)
        tap(app, "Проверить изменения")
        let message = app.staticTexts.matching(NSPredicate(format: "label BEGINSWITH %@", "На сервере:")).firstMatch
        XCTAssertTrue(message.waitForExistence(timeout: 20))
        screenshot(app, "ios-17-network-reconciled-draft")
        tap(app, "Сохранить имя")
        waitText(app, "Имя сохранено")
        let committedName = "Lost iOS " + String(UUID().uuidString.prefix(6))
        fill(app, "Имя", committedName)
        let before = lastProxyEventID()
        _ = control("POST", "/rule", ["mode": "drop-response", "method": "PATCH", "path": "/api/v1/identity/me"])
        tap(app, "Сохранить имя")
        waitText(app, "Ответ о сохранении потерян. Сначала проверим имя на сервере")
        screenshot(app, "ios-18-response-lost")
        tap(app, "Проверить изменения")
        waitText(app, "Сервер подтвердил сохранённое имя")
        screenshot(app, "ios-19-response-recovered")
        let after = control("GET", "/state")["events"] as? [[String: Any]] ?? []
        XCTAssertEqual(proxyEvents(after: before, in: after).filter { $0["method"] as? String == "PATCH" }.count, 1)
        XCTAssertEqual(app.textViews["Имя"].firstMatch.value as? String, committedName)
        tap(app, "Настройки подключения")
        useServer(app, "http://localhost:8080")
    }

    private func verifySecureInputAccessibilityAcrossLaunches() throws {
        let app = XCUIApplication(bundleIdentifier: "io.github.kry4onok.mediahub.client")
        for attempt in 1...3 {
            app.terminate()
            app.launch()
            waitText(app, "Вход в MediaHub", timeout: 40)
            fill(app, "Пароль", password)
            let field = app.textViews.matching(NSPredicate(format: "label BEGINSWITH %@", "Пароль")).firstMatch
            XCTAssertTrue((field.value as? String) != password, "Secure input exposed characters on attempt \(attempt)")
        }
    }

    private func verifyRegisterUsingRealApi() throws {
        let app = XCUIApplication(bundleIdentifier: "io.github.kry4onok.mediahub.client")
        app.launch()
        waitText(app, "Вход в MediaHub", timeout: 40)
        screenshot(app, "ios-01-login")
        openConnection(app)
        waitText(app, "Адрес сервера")
        screenshot(app, "ios-02-connection")
        tap(app, "Проверить соединение")
        waitText(app, "Соединение установлено. Каталог доступен")
        tap(app, "Назад")
        tap(app, "Создать аккаунт")
        waitText(app, "Создать аккаунт")
        tap(app, "Создать аккаунт")
        waitText(app, "Имя должно содержать от 2 до 50 символов")
        screenshot(app, "ios-03-registration-validation")
        fill(app, "Имя", "Artem")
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
        screenshot(app, "ios-04-catalog")
    }

    private func verifyCompleteLibraryAndProfileFlowUsingRealApi() throws {
        let app = XCUIApplication(bundleIdentifier: "io.github.kry4onok.mediahub.client")
        app.launch()
        if app.staticTexts["Вход в MediaHub"].waitForExistence(timeout: 3) {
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
        XCTAssertTrue(app.navigationBars["Коллекция"].firstMatch.waitForExistence(timeout: 20))
        revealText(app, "Ваша оценка: 8")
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
        revealText(app, "Ваша оценка: 6")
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
        waitText(app, "Настройки приложения")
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
        waitText(app, "Вход в MediaHub")
        app.terminate()
        app.launch()
        waitText(app, "Вход в MediaHub", timeout: 40)
        screenshot(app, "ios-14-logout-persisted")
    }
}
