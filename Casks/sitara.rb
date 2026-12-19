cask "sitara" do
  version "8.1.0"
  sha256 :no_check

  url "https://github.com/muhib-karim/sitara/releases/download/v#{version}/Sitara-#{version}.dmg",
      verified: "github.com/muhib-karim/sitara/"
  name "Sitara"
  desc "Open-source music studio with bundled static ffmpeg + Rust DSP, AutoEQ, and 6-script karaoke"
  homepage "https://muhib-karim.github.io/sitara/"

  livecheck do
    url :url
    strategy :github_latest
  end

  depends_on macos: ">= :sonoma"

  app "Sitara.app"

  zap trash: [
    "~/Library/Application Support/Sitara",
    "~/Library/Caches/app.sitara.music.desktop",
    "~/Library/Preferences/app.sitara.music.desktop.plist",
    "~/Library/Saved Application State/app.sitara.music.desktop.savedState",
  ]
end
