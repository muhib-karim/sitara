package app.sitara.music.source.youtube

import java.util.concurrent.TimeUnit
import okhttp3.OkHttpClient
import org.schabi.newpipe.extractor.NewPipe

fun installNewPipe() = NewPipe.init(OkHttpDownloader(OkHttpClient.Builder().readTimeout(30, TimeUnit.SECONDS).build()))
