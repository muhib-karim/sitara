import SwiftUI

extension Notification.Name {
    static let sitaraToggleCommandPalette = Notification.Name("app.sitara.ios.toggleCommandPalette")
    static let sitaraOpenNowPlaying = Notification.Name("app.sitara.ios.openNowPlaying")
}
@main
struct SitaraApp: App {
    @State private var store = SitaraStore()
    var body: some Scene {
        WindowGroup {
            SitaraRootView().environment(store)
        }
        .commands {
            CommandGroup(after: .textEditing) {
                Button(store.t("command_palette")) {
                    NotificationCenter.default.post(name: .sitaraToggleCommandPalette, object: nil)
                }.keyboardShortcut("k", modifiers: .command)
            }
            CommandMenu(store.t("playback_menu")) {
                Button(store.t(store.isPlaying ? "action_pause" : "action_play")) { store.togglePlayPause() }.keyboardShortcut(.space, modifiers: [])
                Button(store.t("action_next")) { store.nextTrack() }.keyboardShortcut(.rightArrow, modifiers: .command)
                Button(store.t("action_previous")) { store.previousTrack() }.keyboardShortcut(.leftArrow, modifiers: .command)
                Button(store.l("pure_direct", en: "Toggle Pure Direct", bn: "পিওর ডাইরেক্ট টগল")) { store.togglePureBypass() }.keyboardShortcut("p", modifiers: .command)
            }
        }
    }
}
