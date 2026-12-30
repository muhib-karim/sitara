cask "sitara" do
  version "8.1.1"
  sha256 "2489d5eb40b91ab87126437f7d85f90bbf5c04f52de20f8238a065492cb323b0"

  url "https://github.com/muhib-karim/sitara/releases/download/v#{version}/Sitara-#{version}.dmg"
  name "Sitara"
  desc "Open-source music studio with bundled audio, AutoEQ and karaoke"
  homepage "https://muhib-karim.github.io/sitara/"

  livecheck do
    url :url
    strategy :github_latest
  end

  depends_on macos: :sonoma

  app "Sitara.app"

  caveats <<~EOS
    Sitara is an unsigned build distributed outside the Mac App Store. On first launch,
    allow it under System Settings -> Privacy & Security -> Open Anyway, or run:
      xattr -dr com.apple.quarantine /Applications/Sitara.app
  EOS

  zap trash: [
    "~/Library/Application Support/Sitara",
    "~/Library/Caches/app.sitara.music.desktop",
    "~/Library/Preferences/app.sitara.music.desktop.plist",
    "~/Library/Saved Application State/app.sitara.music.desktop.savedState",
  ]
end
