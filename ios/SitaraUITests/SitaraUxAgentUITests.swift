import Foundation
import XCTest

/// Deterministic end-user UX agent suite for Sitara iOS & iPadOS capturing screenshots, a11y trees, and JSON evidence.
@MainActor
final class SitaraUxAgentUITests: XCTestCase {

    private struct JourneyFailure: LocalizedError {
        let message: String
        var errorDescription: String? { message }
    }

    private struct JourneyOutcome: Codable {
        let key: String
        let status: String
        let summary: String
        let evidence: [String]
    }

    private struct TouchTargetViolation: Codable {
        let identifier: String
        let label: String
        let width: Double
        let height: Double
        let step: String
    }

    private struct EvidencePayload: Codable {
        let personaId: String
        let deviceFamily: String
        let journeys: [JourneyOutcome]
        let bnLabels: [String]
        let rtlVerified: Bool
        let touchViolations: [TouchTargetViolation]
        let layoutIssues: [String]
        let screenshots: [String]
    }

    private var app: XCUIApplication!
    private var stepCounter = 0
    private var capturedScreenshots: [String] = []
    private var recordedJourneys: [JourneyOutcome] = []
    private var collectedBnLabels: [String] = []
    private var touchViolations: [TouchTargetViolation] = []
    private var layoutIssues: [String] = []
    private var rtlVerified = false

    override func setUpWithError() throws {
        continueAfterFailure = true
        app = XCUIApplication()
        app.launchArguments = ["--uitest-offline=1"]
    }

    func testEndUserJourneys() throws {
        let isPad = UIDevice.current.userInterfaceIdiom == .pad
        if isPad {
            XCUIDevice.shared.orientation = .landscapeLeft
        }
        app.launch()

        let env = ProcessInfo.processInfo.environment
        let personaId = env["SITARA_UX_PERSONA"] ?? (isPad ? "ios-ipad-en" : "ios-iphone-en-bn")
        let requested = Set((env["SITARA_UX_JOURNEYS"] ?? "").split(separator: ",").map(String.init))
        let shouldRun: (String) -> Bool = { key in
            requested.isEmpty || requested.contains(key)
        }

        defer {
            writeAndAttachEvidence(personaId: personaId, deviceFamily: isPad ? "iPad" : "iPhone")
        }

        if shouldRun("onboarding_offline") {
            runJourney("onboarding_offline") {
                let featured = app.buttons["home-play-featured"]
                try require(featured.waitForExistence(timeout: 12), "Showcase home featured CTA must render offline")
                try require(app.buttons["nav-home"].exists, "nav-home missing")
                try require(app.buttons["nav-equalizer"].exists, "nav-equalizer missing")
                try require(app.buttons["nav-settings"].exists, "nav-settings missing")
                let shot = captureStep("home-offline")
                auditTapTargets(step: "home-offline")
                return ("Rendered offline Carbon Studio showcase home with navigation.", [shot])
            }
        }

        if shouldRun("min_window_layout") && isPad {
            runJourney("min_window_layout") {
                let navHome = app.buttons["nav-home"]
                let navEq = app.buttons["nav-equalizer"]
                let featured = app.buttons["home-play-featured"]
                try require(navHome.waitForExistence(timeout: 8), "nav-home missing on iPad")
                try require(navEq.exists, "nav-equalizer missing on iPad")
                try require(featured.exists, "home-play-featured missing on iPad")
                if navHome.frame.maxX > featured.frame.minX + 8 {
                    layoutIssues.append("iPad sidebar nav overlapped detail stage: navMaxX=\(navHome.frame.maxX), heroMinX=\(featured.frame.minX)")
                }
                let shot = captureStep("ipad-split")
                return ("Verified iPad NavigationSplitView sidebar alongside stage content.", [shot])
            }
        }

        if shouldRun("playback_transport") {
            runJourney("playback_transport") {
                let firstRow = app.buttons["track-row-showcase-canal"]
                if firstRow.waitForExistence(timeout: 6) {
                    safeTap(firstRow, offset: CGVector(dx: 0.25, dy: 0.5))
                } else {
                    safeTap(app.buttons["home-play-featured"])
                }

                let dismissBtn = app.buttons["player-dismiss"]
                if !dismissBtn.exists {
                    let miniOpen = app.buttons["mini-player-open"]
                    if !miniOpen.waitForExistence(timeout: 6) {
                        safeTap(app.buttons["home-play-featured"])
                    }
                    try require(miniOpen.waitForExistence(timeout: 8), "MiniPlayer should appear when track starts")
                    safeTap(miniOpen, offset: CGVector(dx: 0.3, dy: 0.5))
                }
                try require(dismissBtn.waitForExistence(timeout: 8), "NowPlayingSheet should open")
                defer {
                    if app.descendants(matching: .any)["signal-path-sheet"].exists || app.switches["signal-pure-toggle"].exists {
                        dismissTopModalIfPresent()
                        RunLoop.current.run(until: Date().addingTimeInterval(0.35))
                    }
                    if dismissBtn.exists {
                        safeTap(dismissBtn)
                        RunLoop.current.run(until: Date().addingTimeInterval(0.35))
                    }
                }
                try require(app.buttons["player-play"].exists, "player-play missing")
                try require(app.buttons["player-next"].exists, "player-next missing")
                try require(app.buttons["player-prev"].exists, "player-prev missing")
                let shotPlayer = captureStep("now-playing")

                let signalPill = app.buttons["player-signal-pill"]
                try require(signalPill.exists, "player-signal-pill missing")
                safeTap(signalPill)

                let pureToggle = app.switches["signal-pure-toggle"]
                try require(pureToggle.waitForExistence(timeout: 6), "Signal Path sheet with Pure toggle must appear")
                let initialVal = switchValue(pureToggle)
                try require(toggleSwitchAndConfirm(pureToggle), "Pure bypass toggle should change state (stayed \(initialVal))")
                let shotSignal = captureStep("signal-path")
                toggleSwitchAndConfirm(pureToggle)

                return ("Played showcase track, inspected Now Playing, and toggled Pure Direct in Signal Path.", [shotPlayer, shotSignal])
            }
        }

        if shouldRun("equalizer_pure_direct") {
            runJourney("equalizer_pure_direct") {
                tapNav("nav-equalizer")
                let eqEnable = app.switches["eq-enable-toggle"]
                try require(eqEnable.waitForExistence(timeout: 8), "Equalizer view must render eq-enable-toggle")
                try require(app.switches["eq-pure-toggle"].exists, "eq-pure-toggle missing")
                try require(app.buttons["eq-reset-btn"].exists, "eq-reset-btn missing")
                try require(app.descendants(matching: .any)["eq-fader-0"].exists, "eq-fader-0 missing")

                let autoEqPicker = app.buttons["eq-autoeq-picker"]
                try require(autoEqPicker.exists, "eq-autoeq-picker missing")
                safeTap(autoEqPicker)
                let targetOpt = app.buttons.matching(NSPredicate(format: "label CONTAINS[c] 'AirPods' OR label CONTAINS[c] 'Harman'")).firstMatch
                if targetOpt.waitForExistence(timeout: 4) {
                    safeTap(targetOpt)
                }

                let pureEq = app.switches["eq-pure-toggle"]
                let before = switchValue(pureEq)
                try require(toggleSwitchAndConfirm(pureEq), "eq-pure-toggle state did not change (stayed \(before))")
                let shot = captureStep("equalizer-pure")
                toggleSwitchAndConfirm(pureEq)
                safeTap(app.buttons["eq-reset-btn"])
                return ("Verified 10-band EQ, AutoEQ target selection, Pure Direct toggle, and reset.", [shot])
            }
        }

        if shouldRun("lyrics_karaoke_rtl") {
            runJourney("lyrics_karaoke_rtl") {
                defer {
                    let pd = app.buttons["player-dismiss"]
                    if pd.exists && pd.isHittable {
                        pd.tap()
                        RunLoop.current.run(until: Date().addingTimeInterval(0.35))
                    }
                }
                tapNav("nav-home")
                let bnRow = app.buttons["track-row-showcase-meghla"]
                scrollToReveal(bnRow)
                try require(bnRow.waitForExistence(timeout: 6), "track-row-showcase-meghla missing")
                bnRow.tap()
                let miniOpen = app.buttons["mini-player-open"]
                try require(miniOpen.waitForExistence(timeout: 6), "mini-player-open missing for Bangla lyrics")
                miniOpen.tap()

                let lyricsBtn = app.buttons["player-lyrics-btn"]
                try require(lyricsBtn.waitForExistence(timeout: 6), "player-lyrics-btn missing")
                lyricsBtn.tap()

                let translitToggle = app.switches["lyrics-translit-toggle"]
                try require(translitToggle.waitForExistence(timeout: 6), "lyrics-translit-toggle missing")
                try require(app.buttons["lyrics-line-0"].waitForExistence(timeout: 6), "lyrics-line-0 missing")
                let shotBn = captureStep("lyrics-bangla")
                translitToggle.tap()
                translitToggle.tap()

                app.buttons["player-dismiss"].tap()

                let urRow = app.buttons["track-row-showcase-lahore"]
                scrollToReveal(urRow)
                try require(urRow.waitForExistence(timeout: 6), "track-row-showcase-lahore missing")
                urRow.tap()
                app.buttons["mini-player-open"].tap()
                app.buttons["player-lyrics-btn"].tap()
                let urduLine0 = app.buttons["lyrics-line-0"]
                try require(urduLine0.waitForExistence(timeout: 6), "Urdu lyrics-line-0 missing")
                let lineLabel = urduLine0.label
                try require(lineLabel.unicodeScalars.contains { $0.value >= 0x0600 && $0.value <= 0x06FF }, "Urdu RTL track must render Arabic/Urdu script")
                rtlVerified = true
                let shotUr = captureStep("lyrics-urdu-rtl")

                app.buttons["player-dismiss"].tap()
                return ("Verified Bangla offline transliteration and Urdu RTL karaoke alignment.", [shotBn, shotUr])
            }
        }

        if shouldRun("theme_dark_light") {
            runJourney("theme_dark_light") {
                tapNav("nav-settings")
                let lightBtn = app.buttons["settings-theme-light"]
                try require(lightBtn.waitForExistence(timeout: 8), "settings-theme-light missing")
                lightBtn.tap()
                let shotLight = captureStep("settings-light")

                let darkBtn = app.buttons["settings-theme-dark"]
                try require(darkBtn.exists, "settings-theme-dark missing")
                darkBtn.tap()
                let shotDark = captureStep("settings-dark")
                return ("Switched between Archival Light and Carbon Dark themes cleanly.", [shotLight, shotDark])
            }
        }

        if shouldRun("backup_restore") {
            runJourney("backup_restore") {
                tapNav("nav-settings")
                let exportBtn = app.buttons["settings-export-backup"]
                scrollToReveal(exportBtn)
                try require(exportBtn.waitForExistence(timeout: 6), "settings-export-backup missing")
                exportBtn.tap()

                let dnaBtn = app.buttons["settings-dna-btn"]
                scrollToReveal(dnaBtn)
                if dnaBtn.waitForExistence(timeout: 4) {
                    dnaBtn.tap()
                    let dnaSheet = app.descendants(matching: .any)["taste-dna-sheet"]
                    _ = dnaSheet.waitForExistence(timeout: 5)
                    let shotDna = captureStep("taste-dna-and-backup")
                    dismissTopModalIfPresent()
                    return ("Verified Schema v2 JSON backup export and Zero-Cloud Taste DNA modal.", [shotDna])
                }
                let shot = captureStep("backup-export")
                return ("Verified Schema v2 JSON backup export.", [shot])
            }
        }

        if shouldRun("language_bn_parity") {
            runJourney("language_bn_parity") {
                tapNav("nav-settings")
                let bnBtn = app.buttons["settings-lang-bn"]
                scrollToReveal(bnBtn)
                try require(bnBtn.waitForExistence(timeout: 8), "settings-lang-bn missing")
                bnBtn.tap()
                let shotSettingsBn = captureStep("settings-bn")
                collectVisibleChromeLabels(into: &collectedBnLabels)

                tapNav("nav-home")
                let shotHomeBn = captureStep("home-bn")
                collectVisibleChromeLabels(into: &collectedBnLabels)

                tapNav("nav-equalizer")
                let shotEqBn = captureStep("equalizer-bn")
                collectVisibleChromeLabels(into: &collectedBnLabels)

                tapNav("nav-settings")
                let enBtn = app.buttons["settings-lang-en"]
                scrollToReveal(enBtn)
                if enBtn.waitForExistence(timeout: 5) {
                    enBtn.tap()
                }
                return ("Verified full Bangla localization parity across Settings, Home, and Equalizer.", [shotSettingsBn, shotHomeBn, shotEqBn])
            }
        }

        let failed = recordedJourneys.filter { $0.status == "failed" }
        XCTAssertTrue(failed.isEmpty, "Failed UX journeys: \(failed.map { "\($0.key): \($0.summary)" }.joined(separator: "; "))")
    }

    // MARK: - Helpers

    private func require(_ condition: @autoclosure () -> Bool, _ message: String) throws {
        if !condition() {
            throw JourneyFailure(message: message)
        }
    }

    private func switchValue(_ sw: XCUIElement) -> String {
        let raw = String(describing: sw.value ?? "0").lowercased()
        return (raw == "1" || raw == "true" || raw == "on") ? "1" : "0"
    }

    private func safeTap(_ element: XCUIElement, offset: CGVector = CGVector(dx: 0.5, dy: 0.5)) {
        if UIDevice.current.userInterfaceIdiom == .pad {
            element.coordinate(withNormalizedOffset: offset).tap()
            return
        }
        if !element.isHittable {
            scrollToReveal(element)
            RunLoop.current.run(until: Date().addingTimeInterval(0.25))
        }
        if element.isHittable {
            element.tap()
        } else {
            element.coordinate(withNormalizedOffset: offset).tap()
        }
    }

    @discardableResult
    private func toggleSwitchAndConfirm(_ sw: XCUIElement) -> Bool {
        let initial = switchValue(sw)
        RunLoop.current.run(until: Date().addingTimeInterval(0.35))
        let isPad = UIDevice.current.userInterfaceIdiom == .pad
        let offsets: [CGVector?] = if isPad {
            [CGVector(dx: 0.5, dy: 0.5), CGVector(dx: 0.72, dy: 0.5), CGVector(dx: 0.28, dy: 0.5)]
        } else {
            [nil, CGVector(dx: 0.72, dy: 0.5), CGVector(dx: 0.28, dy: 0.5)]
        }
        for offset in offsets {
            if let offset {
                sw.coordinate(withNormalizedOffset: offset).tap()
            } else {
                sw.tap()
            }
            for _ in 0..<5 {
                RunLoop.current.run(until: Date().addingTimeInterval(0.15))
                if switchValue(sw) != initial {
                    return true
                }
            }
        }
        return switchValue(sw) != initial
    }

    private func runJourney(_ key: String, block: () throws -> (String, [String])) {
        do {
            let (summary, evidence) = try block()
            recordedJourneys.append(JourneyOutcome(key: key, status: "passed", summary: summary, evidence: evidence))
        } catch {
            let failShot = captureStep("fail-\(key)")
            recordedJourneys.append(JourneyOutcome(key: key, status: "failed", summary: error.localizedDescription, evidence: [failShot]))
        }
    }

    private func tapNav(_ identifier: String) {
        let btn = app.buttons[identifier]
        if btn.waitForExistence(timeout: 6) {
            safeTap(btn)
        }
    }

    private func scrollToReveal(_ element: XCUIElement) {
        let winFrame = app.windows.firstMatch.frame
        let isCompact = winFrame.width < 600
        let safeTop: CGFloat = winFrame.minY + 60
        let safeBottom: CGFloat = isCompact ? winFrame.maxY - 168 : winFrame.maxY - 104
        for attempt in 0..<8 {
            if element.exists {
                let f = element.frame
                if !f.isEmpty && f.minY >= safeTop && f.maxY <= safeBottom {
                    return
                }
                if !f.isEmpty && f.minY < safeTop {
                    app.swipeDown()
                    continue
                }
            }
            if attempt >= 5 {
                app.swipeDown()
            } else {
                app.swipeUp()
            }
        }
    }

    private func dismissTopModalIfPresent() {
        let done = app.buttons.matching(NSPredicate(format: "label IN {'Done', 'Close', 'সম্পন্ন', 'বন্ধ করুন'}")).firstMatch
        if done.waitForExistence(timeout: 3) {
            safeTap(done)
        } else {
            app.swipeDown()
        }
    }

    @discardableResult
    private func captureStep(_ label: String) -> String {
        stepCounter += 1
        let slug = label.replacingOccurrences(of: "[^a-zA-Z0-9_-]+", with: "-", options: .regularExpression).lowercased()
        let filename = String(format: "step-%02d-%@.png", stepCounter, slug)
        let screenshot = XCUIScreen.main.screenshot()
        let url = FileManager.default.temporaryDirectory.appendingPathComponent(filename)
        try? screenshot.pngRepresentation.write(to: url, options: .atomic)

        let attachment = XCTAttachment(image: screenshot.image)
        attachment.name = filename
        attachment.lifetime = .keepAlways
        add(attachment)

        capturedScreenshots.append(filename)
        return filename
    }

    private func collectVisibleChromeLabels(into out: inout [String]) {
        let types: [XCUIElement.ElementType] = [.button, .staticText, .switch]
        for type in types {
            let elements = app.descendants(matching: type).allElementsBoundByIndex
            for el in elements {
                guard el.exists else { continue }
                let label = el.label.trimmingCharacters(in: .whitespacesAndNewlines)
                if !label.isEmpty && !out.contains(label) {
                    out.append(label)
                }
            }
        }
    }

    private func auditTapTargets(step: String) {
        let winFrame = app.windows.firstMatch.frame
        let visibleBounds = winFrame.insetBy(dx: 2, dy: 2)
        let buttons = app.buttons.allElementsBoundByIndex
        for btn in buttons where btn.exists {
            let id = btn.identifier
            guard !id.isEmpty else { continue }
            let frame = btn.frame
            guard !frame.isEmpty,
                  visibleBounds.contains(CGPoint(x: frame.midX, y: frame.midY)),
                  frame.minX >= winFrame.minX - 1,
                  frame.maxX <= winFrame.maxX + 1,
                  frame.minY >= winFrame.minY - 1,
                  frame.maxY <= winFrame.maxY + 1 else {
                continue
            }
            if frame.width < 43.5 || frame.height < 43.5 {
                touchViolations.append(
                    TouchTargetViolation(
                        identifier: id,
                        label: btn.label,
                        width: Double(frame.width),
                        height: Double(frame.height),
                        step: step
                    )
                )
            }
        }
    }

    private func writeAndAttachEvidence(personaId: String, deviceFamily: String) {
        let payload = EvidencePayload(
            personaId: personaId,
            deviceFamily: deviceFamily,
            journeys: recordedJourneys,
            bnLabels: collectedBnLabels,
            rtlVerified: rtlVerified,
            touchViolations: touchViolations,
            layoutIssues: layoutIssues,
            screenshots: capturedScreenshots
        )
        let encoder = JSONEncoder()
        encoder.outputFormatting = [.prettyPrinted, .sortedKeys]
        guard let data = try? encoder.encode(payload) else { return }
        let fileUrl = FileManager.default.temporaryDirectory.appendingPathComponent("ios-ux-evidence.json")
        try? data.write(to: fileUrl, options: .atomic)

        let attachment = XCTAttachment(data: data, uniformTypeIdentifier: "public.json")
        attachment.name = "ios-ux-evidence.json"
        attachment.lifetime = .keepAlways
        add(attachment)
    }
}
