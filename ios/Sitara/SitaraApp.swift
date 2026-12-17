import SwiftUI

extension Notification.Name {
    static let sitaraToggleCommandPalette = Notification.Name("app.sitara.ios.toggleCommandPalette")
    static let sitaraOpenNowPlaying = Notification.Name("app.sitara.ios.openNowPlaying")
}

/// Entry point for Sitara v7.0.0 on iOS & iPadOS.
@main
struct SitaraApp: App {
    @State private var store: SitaraStore

    init() {
        let initialStore = SitaraStore()
        let args = ProcessInfo.processInfo.arguments
        if args.contains("--uitest-offline=1") {
            initialStore.isOfflineMode = true
        }
        if args.contains("--uitest-lang=bn") {
            initialStore.language = .bn
        }
        if args.contains("--uitest-theme=light") {
            initialStore.themeMode = .light
        } else if args.contains("--uitest-theme=dark") {
            initialStore.themeMode = .dark
        }
        _store = State(initialValue: initialStore)
    }

    var body: some Scene {
        WindowGroup {
            SitaraRootView()
                .environment(store)
        }
        .commands {
            CommandGroup(after: .textEditing) {
                Button(store.l("command_palette", en: "Command Palette", bn: "কমান্ড প্যালেট")) {
                    NotificationCenter.default.post(name: .sitaraToggleCommandPalette, object: nil)
                }
                .keyboardShortcut("k", modifiers: .command)
            }
            CommandMenu(store.l("playback_menu", en: "Playback", bn: "প্লেব্যাক")) {
                Button(store.isPlaying ? store.l("action_pause", en: "Pause", bn: "বিরতি") : store.l("action_play", en: "Play", bn: "বাজান")) {
                    store.togglePlayPause()
                }
                .keyboardShortcut(.space, modifiers: [])

                Button(store.l("action_next", en: "Next Track", bn: "পরের গান")) {
                    store.nextTrack()
                }
                .keyboardShortcut(.rightArrow, modifiers: .command)

                Button(store.l("action_previous", en: "Previous Track", bn: "আগের গান")) {
                    store.previousTrack()
                }
                .keyboardShortcut(.leftArrow, modifiers: .command)

                Button(store.l("pure_direct", en: "Toggle Pure Direct", bn: "পিওর ডাইরেক্ট টগল")) {
                    store.togglePureBypass()
                }
                .keyboardShortcut("p", modifiers: .command)
            }
        }
    }
}
