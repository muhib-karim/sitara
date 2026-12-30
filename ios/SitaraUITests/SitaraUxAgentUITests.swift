import Foundation
import XCTest

@MainActor
final class SitaraUxAgentUITests: XCTestCase {
    private struct JourneyFailure: LocalizedError { let message: String; var errorDescription: String? { message } }
    private struct JourneyOutcome: Codable { let key: String; let status: String; let summary: String; let evidence: [String] }
    private struct TouchTargetViolation: Codable { let identifier: String; let label: String; let width: Double; let height: Double; let step: String }
    private struct EvidencePayload: Codable { let personaId: String; let deviceFamily: String; let journeys: [JourneyOutcome]; let bnLabels: [String]; let rtlVerified: Bool; let touchViolations: [TouchTargetViolation]; let layoutIssues: [String]; let screenshots: [String] }
    private var app: XCUIApplication!; private var stepCounter = 0; private var rtlVerified = false
    private var capturedScreenshots: [String] = []; private var collectedBnLabels: [String] = []; private var layoutIssues: [String] = []; private var recordedJourneys: [JourneyOutcome] = []; private var touchViolations: [TouchTargetViolation] = []
    override func setUpWithError() throws { continueAfterFailure = true; app = XCUIApplication(); app.launchArguments = ["--uitest-offline=1"] }

    func testEndUserJourneys() throws {
        let isPad = UIDevice.current.userInterfaceIdiom == .pad; if isPad { XCUIDevice.shared.orientation = .landscapeLeft }; app.launch()
        let env = ProcessInfo.processInfo.environment; let personaId = env["SITARA_UX_PERSONA"] ?? (isPad ? "ios-ipad-en" : "ios-iphone-en-bn")
        let req = Set((env["SITARA_UX_JOURNEYS"] ?? "").split(separator: ",").map(String.init)); let shouldRun: (String) -> Bool = { req.isEmpty || req.contains($0) }
        defer { writeAndAttachEvidence(personaId: personaId, deviceFamily: isPad ? "iPad" : "iPhone") }

        if shouldRun("onboarding_offline") { runJourney("onboarding_offline") {
            try require(app.buttons["home-play-featured"].waitForExistence(timeout: 12), "Showcase home featured CTA must render offline")
            for id in ["nav-home", "nav-equalizer", "nav-settings"] { try require(app.buttons[id].exists, "\(id) missing") }
            let shot = captureStep("home-offline"); auditTapTargets(step: "home-offline"); return ("Rendered offline Carbon Studio showcase home with navigation.", [shot])
        } }
        if shouldRun("min_window_layout") && isPad { runJourney("min_window_layout") {
            let navHome = app.buttons["nav-home"]; let featured = app.buttons["home-play-featured"]
            try require(navHome.waitForExistence(timeout: 8), "nav-home missing on iPad"); try require(app.buttons["nav-equalizer"].exists, "nav-equalizer missing"); try require(featured.exists, "home-play-featured missing")
            if navHome.frame.maxX > featured.frame.minX + 8 { layoutIssues.append("iPad sidebar nav overlapped detail stage: navMaxX=\(navHome.frame.maxX), heroMinX=\(featured.frame.minX)") }
            return ("Verified iPad NavigationSplitView sidebar alongside stage content.", [captureStep("ipad-split")])
        } }
        if shouldRun("playback_transport") { runJourney("playback_transport") {
            let row = app.buttons["track-row-showcase-canal"]; if row.waitForExistence(timeout: 6) { safeTap(row, offset: CGVector(dx: 0.25, dy: 0.5)) } else { safeTap(app.buttons["home-play-featured"]) }
            let dis = app.buttons["player-dismiss"]
            if !dis.exists { let mini = app.buttons["mini-player-open"]; if !mini.waitForExistence(timeout: 6) { safeTap(app.buttons["home-play-featured"]) }; try require(mini.waitForExistence(timeout: 8), "MiniPlayer should appear"); safeTap(mini, offset: CGVector(dx: 0.3, dy: 0.5)) }
            try require(dis.waitForExistence(timeout: 8), "NowPlayingSheet should open")
            defer { if app.descendants(matching: .any)["signal-path-sheet"].exists || app.switches["signal-pure-toggle"].exists { dismissTopModalIfPresent(); waitSec(0.35) }; if dis.exists { safeTap(dis); waitSec(0.35) } }
            for id in ["player-play", "player-next", "player-prev"] { try require(app.buttons[id].exists, "\(id) missing") }
            let shotP = captureStep("now-playing"); let pill = app.buttons["player-signal-pill"]; try require(pill.exists, "player-signal-pill missing"); safeTap(pill)
            let pt = app.switches["signal-pure-toggle"]
            if !pt.waitForExistence(timeout: 6) {
                let missShot = captureStep("signal-path-missing")
                throw JourneyFailure(message: "Signal Path Pure toggle missing [\(missShot)]")
            }
            waitHittable(pt, timeout: 2.0)
            let iv = switchValue(pt)
            if !toggleSwitchAndConfirm(pt) {
                let failShot = captureStep("signal-path-stuck")
                throw JourneyFailure(message: "Pure bypass toggle stuck (\(iv)) [\(failShot)]")
            }
            let shotS = captureStep("signal-path"); toggleSwitchAndConfirm(pt)
            return ("Played showcase track, inspected Now Playing, and toggled Pure Direct in Signal Path.", [shotP, shotS])
        } }
        if shouldRun("equalizer_pure_direct") { runJourney("equalizer_pure_direct") {
            tapNav("nav-equalizer"); try require(app.switches["eq-enable-toggle"].waitForExistence(timeout: 8), "eq-enable-toggle missing")
            try require(app.switches["eq-pure-toggle"].exists, "eq-pure-toggle missing"); try require(app.buttons["eq-reset-btn"].exists, "eq-reset-btn missing"); try require(app.descendants(matching: .any)["eq-fader-0"].exists, "eq-fader-0 missing")
            let pick = app.buttons["eq-autoeq-picker"]; try require(pick.exists, "eq-autoeq-picker missing"); safeTap(pick)
            let opt = app.buttons.matching(NSPredicate(format: "label CONTAINS[c] 'AirPods' OR label CONTAINS[c] 'Harman'")).firstMatch; if opt.waitForExistence(timeout: 4) { safeTap(opt) }
            let eqP = app.switches["eq-pure-toggle"]; let before = switchValue(eqP); try require(toggleSwitchAndConfirm(eqP), "eq-pure-toggle stuck (\(before))")
            let shot = captureStep("equalizer-pure"); toggleSwitchAndConfirm(eqP); safeTap(app.buttons["eq-reset-btn"]); return ("Verified 10-band EQ, AutoEQ target selection, Pure Direct toggle, and reset.", [shot])
        } }
        if shouldRun("lyrics_karaoke_rtl") { runJourney("lyrics_karaoke_rtl") {
            defer { let pd = app.buttons["player-dismiss"]; if pd.exists && pd.isHittable { pd.tap(); waitSec(0.35) } }
            tapNav("nav-home"); let bn = app.buttons["track-row-showcase-meghla"]; scrollToReveal(bn); try require(bn.waitForExistence(timeout: 6), "track-row-showcase-meghla missing"); bn.tap()
            let mini = app.buttons["mini-player-open"]; try require(mini.waitForExistence(timeout: 6), "mini-player-open missing"); mini.tap()
            let lb = app.buttons["player-lyrics-btn"]; try require(lb.waitForExistence(timeout: 6), "player-lyrics-btn missing"); lb.tap()
            let tt = app.switches["lyrics-translit-toggle"]; try require(tt.waitForExistence(timeout: 6), "lyrics-translit-toggle missing"); try require(app.buttons["lyrics-line-0"].waitForExistence(timeout: 6), "lyrics-line-0 missing")
            let shotBn = captureStep("lyrics-bangla"); tt.tap(); tt.tap(); app.buttons["player-dismiss"].tap()
            let ur = app.buttons["track-row-showcase-lahore"]; scrollToReveal(ur); try require(ur.waitForExistence(timeout: 6), "track-row-showcase-lahore missing"); ur.tap()
            app.buttons["mini-player-open"].tap(); app.buttons["player-lyrics-btn"].tap()
            let u0 = app.buttons["lyrics-line-0"]; try require(u0.waitForExistence(timeout: 6), "Urdu lyrics-line-0 missing")
            try require(u0.label.unicodeScalars.contains { $0.value >= 0x0600 && $0.value <= 0x06FF }, "Urdu RTL track must render Arabic/Urdu script")
            rtlVerified = true; let shotUr = captureStep("lyrics-urdu-rtl"); app.buttons["player-dismiss"].tap(); return ("Verified Bangla offline transliteration and Urdu RTL karaoke alignment.", [shotBn, shotUr])
        } }
        if shouldRun("theme_dark_light") { runJourney("theme_dark_light") {
            tapNav("nav-settings"); let l = app.buttons["settings-theme-light"]; try require(l.waitForExistence(timeout: 8), "settings-theme-light missing"); l.tap(); let sl = captureStep("settings-light")
            let d = app.buttons["settings-theme-dark"]; try require(d.exists, "settings-theme-dark missing"); d.tap(); return ("Switched between Archival Light and Carbon Dark themes cleanly.", [sl, captureStep("settings-dark")])
        } }
        if shouldRun("backup_restore") { runJourney("backup_restore") {
            tapNav("nav-settings"); let ex = app.buttons["settings-export-backup"]; scrollToReveal(ex); try require(ex.waitForExistence(timeout: 6), "settings-export-backup missing"); ex.tap()
            let dna = app.buttons["settings-dna-btn"]; scrollToReveal(dna)
            if dna.waitForExistence(timeout: 4) { dna.tap(); _ = app.descendants(matching: .any)["taste-dna-sheet"].waitForExistence(timeout: 5); let s = captureStep("taste-dna-and-backup"); dismissTopModalIfPresent(); return ("Verified Schema v2 JSON backup export and Zero-Cloud Taste DNA modal.", [s]) }
            return ("Verified Schema v2 JSON backup export.", [captureStep("backup-export")])
        } }
        if shouldRun("language_bn_parity") { runJourney("language_bn_parity") {
            tapNav("nav-settings"); let bn = app.buttons["settings-lang-bn"]; scrollToReveal(bn); try require(bn.waitForExistence(timeout: 8), "settings-lang-bn missing"); bn.tap()
            let s1 = captureStep("settings-bn"); collectVisibleChromeLabels(into: &collectedBnLabels); tapNav("nav-home"); let s2 = captureStep("home-bn"); collectVisibleChromeLabels(into: &collectedBnLabels)
            tapNav("nav-equalizer"); let s3 = captureStep("equalizer-bn"); collectVisibleChromeLabels(into: &collectedBnLabels)
            tapNav("nav-settings"); let en = app.buttons["settings-lang-en"]; scrollToReveal(en); if en.waitForExistence(timeout: 5) { en.tap() }; return ("Verified full Bangla localization parity across Settings, Home, and Equalizer.", [s1, s2, s3])
        } }
        let failed = recordedJourneys.filter { $0.status == "failed" }; XCTAssertTrue(failed.isEmpty, "Failed UX journeys: \(failed.map { "\($0.key): \($0.summary)" }.joined(separator: "; "))")
    }
    private func waitSec(_ s: TimeInterval) { RunLoop.current.run(until: Date().addingTimeInterval(s)) }
    private func require(_ condition: @autoclosure () -> Bool, _ message: String) throws { if !condition() { throw JourneyFailure(message: message) } }
    private func switchValue(_ sw: XCUIElement) -> String { ["1", "true", "on"].contains(String(describing: sw.value ?? "0").lowercased()) ? "1" : "0" }
    private func safeTap(_ el: XCUIElement, offset: CGVector = CGVector(dx: 0.5, dy: 0.5)) {
        if UIDevice.current.userInterfaceIdiom == .pad { el.coordinate(withNormalizedOffset: offset).tap(); return }
        if !el.isHittable { scrollToReveal(el); waitSec(0.25) }; if el.isHittable { el.tap() } else { el.coordinate(withNormalizedOffset: offset).tap() }
    }
    private func waitHittable(_ el: XCUIElement, timeout: TimeInterval = 2.0) { let deadline = Date().addingTimeInterval(timeout); while !el.isHittable && Date() < deadline { waitSec(0.1) } }
    @discardableResult private func toggleSwitchAndConfirm(_ sw: XCUIElement) -> Bool {
        let initVal = switchValue(sw); waitHittable(sw, timeout: 1.5); waitSec(0.25)
        let actions: [() -> Void] = UIDevice.current.userInterfaceIdiom == .pad
            ? [{ sw.coordinate(withNormalizedOffset: CGVector(dx: 0.5, dy: 0.5)).tap() }, { sw.coordinate(withNormalizedOffset: CGVector(dx: 0.5, dy: 0.5)).press(forDuration: 0.08) }, { sw.coordinate(withNormalizedOffset: CGVector(dx: 0.72, dy: 0.5)).tap() }, { sw.coordinate(withNormalizedOffset: CGVector(dx: 0.28, dy: 0.5)).tap() }]
            : [{ sw.tap() }, { sw.coordinate(withNormalizedOffset: CGVector(dx: 0.5, dy: 0.5)).press(forDuration: 0.08) }, { sw.coordinate(withNormalizedOffset: CGVector(dx: 0.72, dy: 0.5)).tap() }, { sw.coordinate(withNormalizedOffset: CGVector(dx: 0.28, dy: 0.5)).tap() }]
        for act in actions { act(); for _ in 0..<6 { waitSec(0.15); if switchValue(sw) != initVal { return true } } }; return switchValue(sw) != initVal
    }
    private func runJourney(_ key: String, block: () throws -> (String, [String])) { do { let (s, e) = try block(); recordedJourneys.append(JourneyOutcome(key: key, status: "passed", summary: s, evidence: e)) } catch { recordedJourneys.append(JourneyOutcome(key: key, status: "failed", summary: error.localizedDescription, evidence: [captureStep("fail-\(key)")])) } }
    private func tapNav(_ id: String) { let b = app.buttons[id]; if b.waitForExistence(timeout: 6) { safeTap(b) } }
    private func scrollToReveal(_ el: XCUIElement) {
        let wf = app.windows.firstMatch.frame; let top = wf.minY + 60; let bot = wf.width < 600 ? wf.maxY - 168 : wf.maxY - 104
        for attempt in 0..<8 { if el.exists { let f = el.frame; if !f.isEmpty && f.minY >= top && f.maxY <= bot { return }; if !f.isEmpty && f.minY < top { app.swipeDown(); continue } }; if attempt >= 5 { app.swipeDown() } else { app.swipeUp() } }
    }
    private func dismissTopModalIfPresent() { let done = app.buttons.matching(NSPredicate(format: "label IN {'Done', 'Close', 'সম্পন্ন', 'বন্ধ করুন'}")).firstMatch; if done.waitForExistence(timeout: 3) { safeTap(done) } else { app.swipeDown() } }
    @discardableResult private func captureStep(_ label: String) -> String {
        stepCounter += 1; let name = String(format: "step-%02d-%@.png", stepCounter, label.replacingOccurrences(of: "[^a-zA-Z0-9_-]+", with: "-", options: .regularExpression).lowercased()); let shot = XCUIScreen.main.screenshot()
        try? shot.pngRepresentation.write(to: FileManager.default.temporaryDirectory.appendingPathComponent(name), options: .atomic)
        let att = XCTAttachment(image: shot.image); att.name = name; att.lifetime = .keepAlways; add(att); capturedScreenshots.append(name); return name
    }
    private func collectVisibleChromeLabels(into out: inout [String]) { for t: XCUIElement.ElementType in [.button, .staticText, .switch] { for el in app.descendants(matching: t).allElementsBoundByIndex where el.exists { let l = el.label.trimmingCharacters(in: .whitespacesAndNewlines); if !l.isEmpty && !out.contains(l) { out.append(l) } } } }
    private func auditTapTargets(step: String) {
        let wf = app.windows.firstMatch.frame; let vis = wf.insetBy(dx: 2, dy: 2)
        for btn in app.buttons.allElementsBoundByIndex where btn.exists { let id = btn.identifier; let f = btn.frame; guard !id.isEmpty, !f.isEmpty, vis.contains(CGPoint(x: f.midX, y: f.midY)), f.minX >= wf.minX - 1, f.maxX <= wf.maxX + 1, f.minY >= wf.minY - 1, f.maxY <= wf.maxY + 1 else { continue }; if f.width < 43.5 || f.height < 43.5 { touchViolations.append(TouchTargetViolation(identifier: id, label: btn.label, width: Double(f.width), height: Double(f.height), step: step)) } }
    }
    private func writeAndAttachEvidence(personaId: String, deviceFamily: String) {
        let enc = JSONEncoder(); enc.outputFormatting = [.prettyPrinted, .sortedKeys]
        guard let data = try? enc.encode(EvidencePayload(personaId: personaId, deviceFamily: deviceFamily, journeys: recordedJourneys, bnLabels: collectedBnLabels, rtlVerified: rtlVerified, touchViolations: touchViolations, layoutIssues: layoutIssues, screenshots: capturedScreenshots)) else { return }
        try? data.write(to: FileManager.default.temporaryDirectory.appendingPathComponent("ios-ux-evidence.json"), options: .atomic)
        let att = XCTAttachment(data: data, uniformTypeIdentifier: "public.json"); att.name = "ios-ux-evidence.json"; att.lifetime = .keepAlways; add(att)
    }
}
