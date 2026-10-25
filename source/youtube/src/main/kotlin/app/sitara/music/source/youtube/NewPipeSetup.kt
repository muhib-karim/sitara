package app.sitara.music.source.youtube

import java.util.concurrent.TimeUnit
import okhttp3.OkHttpClient
import org.schabi.newpipe.extractor.NewPipe
import org.schabi.newpipe.extractor.services.youtube.extractors.YoutubeStreamExtractor

/**
 * Installs the OkHttp downloader that every NewPipeExtractor call uses, and [challenges] as its token source (none by
 * default, so NewPipe asks exactly as it does without one). Call once at process start.
 */
fun installNewPipe(challenges: ChallengeProvider = NoChallengeProvider) {
    NewPipe.init(OkHttpDownloader(OkHttpClient.Builder().readTimeout(30, TimeUnit.SECONDS).build()))
    YoutubeStreamExtractor.setPoTokenProvider(newPipeTokensFor(challenges))
}
