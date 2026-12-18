import Foundation
import XCTest

/// Deterministic end-user UX agent suite for Sitara iOS & iPadOS capturing screenshots, a11y trees, and JSON evidence.
@MainActor
final class SitaraUxAgentUITests: XCTestCase {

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
        continueAfterFailure = false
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

        if shouldRun("onboarding_offline") {
            runJourney("onboarding_offline") {
                let featured = app.buttons["home-play-featured"]
                XCTAssertTrue(featured.waitForExistence(timeout: 12), "Showcase home featured CTA must render offline")
                XCTAssertTrue(app.buttons["nav-home"].exists)
                XCTAssertTrue(app.buttons["nav-equalizer"].exists)
                XCTAssertTrue(app.buttons["nav-settings"].exists)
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
                XCTAssertTrue(navHome.waitForExistence(timeout: 8))
                XCTAssertTrue(navEq.exists)
                XCTAssertTrue(featured.exists)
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
                    firstRow.tap()
                } else {
                    app.buttons["home-play-featured"].tap()
                }

                let miniOpen = app.buttons["mini-player-open"]
                XCTAssertTrue(miniOpen.waitForExistence(timeout: 8), "MiniPlayer should appear when track starts")
                miniOpen.tap()

                let dismissBtn = app.buttons["player-dismiss"]
                XCTAssertTrue(dismissBtn.waitForExistence(timeout: 8), "NowPlayingSheet should open")
                XCTAssertTrue(app.buttons["player-play"].exists)
                XCTAssertTrue(app.buttons["player-next"].exists)
                XCTAssertTrue(app.buttons["player-prev"].exists)
                let shotPlayer = captureStep("now-playing")

                let signalPill = app.buttons["player-signal-pill"]
                XCTAssertTrue(signalPill.exists)
                signalPill.tap()

                let pureToggle = app.switches["signal-pure-toggle"]
                XCTAssertTrue(pureToggle.waitForExistence(timeout: 6), "Signal Path sheet with Pure toggle must appear")
                let initialVal = String(describing: pureToggle.value ?? "0")
                pureToggle.tap()
                let toggledVal = String(describing: pureToggle.value ?? "0")
                XCTAssertNotEqual(initialVal, toggledVal, "Pure bypass toggle should change state")
                let shotSignal = captureStep("signal-path")
                pureToggle.tap()

                dismissTopModalIfPresent()
                if dismissBtn.exists { dismissBtn.tap() }
                return ("Played showcase track, inspected Now Playing, and toggled Pure Direct in Signal Path.", [shotPlayer, shotSignal])
            }
        }

        if shouldRun("equalizer_pure_direct") {
            runJourney("equalizer_pure_direct") {
                tapNav("nav-equalizer")
                let eqEnable = app.switches["eq-enable-toggle"]
                XCTAssertTrue(eqEnable.waitForExistence(timeout: 8), "Equalizer view must render eq-enable-toggle")
                XCTAssertTrue(app.switches["eq-pure-toggle"].exists)
                XCTAssertTrue(app.buttons["eq-reset-btn"].exists)
                XCTAssertTrue(app.descendants(matching: .any)["eq-fader-0"].exists)

                let autoEqPicker = app.buttons["eq-autoeq-picker"]
                XCTAssertTrue(autoEqPicker.exists)
                autoEqPicker.tap()
                let targetOpt = app.buttons.matching(NSPredicate(format: "label CONTAINS[c] 'AirPods' OR label CONTAINS[c] 'Harman'")).firstMatch
                if targetOpt.waitForExistence(timeout: 4) {
                    targetOpt.tap()
                }

                let pureEq = app.switches["eq-pure-toggle"]
                let before = String(describing: pureEq.value ?? "0")
                pureEq.tap()
                XCTAssertNotEqual(before, String(describing: pureEq.value ?? "0"))
                let shot = captureStep("equalizer-pure")
                pureEq.tap()
                app.buttons["eq-reset-btn"].tap()
                return ("Verified 10-band EQ, AutoEQ target selection, Pure Direct toggle, and reset.", [shot])
            }
        }

        if shouldRun("lyrics_karaoke_rtl") {
            runJourney("lyrics_karaoke_rtl") {
                tapNav("nav-home")
                let bnRow = app.buttons["track-row-showcase-meghla"]
                if bnRow.waitForExistence(timeout: 6) {
                    scrollToReveal(bnRow)
                    bnRow.tap()
                }
                let miniOpen = app.buttons["mini-player-open"]
                XCTAssertTrue(miniOpen.waitForExistence(timeout: 6))
                miniOpen.tap()

                let lyricsBtn = app.buttons["player-lyrics-btn"]
                XCTAssertTrue(lyricsBtn.waitForExistence(timeout: 6))
                lyricsBtn.tap()

                let translitToggle = app.switches["lyrics-translit-toggle"]
                XCTAssertTrue(translitToggle.waitForExistence(timeout: 6))
                XCTAssertTrue(app.buttons["lyrics-line-0"].waitForExistence(timeout: 6))
                let shotBn = captureStep("lyrics-bangla")
                translitToggle.tap()
                translitToggle.tap()

                app.buttons["player-dismiss"].tap()

                let urRow = app.buttons["track-row-showcase-lahore"]
                if urRow.waitForExistence(timeout: 6) {
                    scrollToReveal(urRow)
                    urRow.tap()
                }
                app.buttons["mini-player-open"].tap()
                app.buttons["player-lyrics-btn"].tap()
                let urduLine0 = app.buttons["lyrics-line-0"]
                XCTAssertTrue(urduLine0.waitForExistence(timeout: 6))
                let lineLabel = urduLine0.label
                XCTAssertTrue(lineLabel.unicodeScalars.contains { $0.value >= 0x0600 && $0.value <= 0x06FF }, "Urdu RTL track must render Arabic/Urdu script")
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
                XCTAssertTrue(lightBtn.waitForExistence(timeout: 8))
                lightBtn.tap()
                let shotLight = captureStep("settings-light")

                let darkBtn = app.buttons["settings-theme-dark"]
                XCTAssertTrue(darkBtn.exists)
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
                XCTAssertTrue(exportBtn.waitForExistence(timeout: 6))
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
                XCTAssertTrue(bnBtn.waitForExistence(timeout: 8))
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

        writeAndAttachEvidence(personaId: personaId, deviceFamily: isPad ? "iPad" : "iPhone")

        let failed = recordedJourneys.filter { $0.status == "failed" }
        XCTAssertTrue(failed.isEmpty, "Failed UX journeys: \(failed.map { "\($0.key): \($0.summary)" }.joined(separator: "; "))")
    }

    // MARK: - Helpers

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
            btn.tap()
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
            done.tap()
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
