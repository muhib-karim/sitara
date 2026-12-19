package app.sitara.music.core.data.scrobble

import android.content.Context
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import app.sitara.music.core.data.library.SitaraDatabase
import app.sitara.music.core.model.Scrobble
import app.sitara.music.core.model.ScrobbleAccount
import app.sitara.music.core.model.ScrobbleService
import app.sitara.music.core.model.ScrobbleSetup
import app.sitara.music.core.model.Track
import app.sitara.music.source.api.ScrobbleClient
import app.sitara.music.source.api.SendOutcome
import java.io.File
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ScrobbleAccountsTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val file = File(context.filesDir, "scrobbling-test.preferences_pb").also { it.delete() }
    private val cipher = object : SecretCipher {
        override fun encrypt(plain: String) = "sealed:" + plain.reversed()
        override fun decrypt(sealed: String) = sealed.removePrefix("sealed:").reversed().takeIf { sealed.startsWith("sealed:") }
    }
    private fun TestScope.accounts() = ScrobbleAccounts(PreferenceDataStoreFactory.create(scope = backgroundScope) { file }, cipher)
    private val lb = ScrobbleService.LISTENBRAINZ

    @Test fun `nothing is connected at first`() = runTest { val a = accounts(); assertEquals(ScrobbleSetup(paused = false, accounts = emptyList()), a.setup.first()); assertNull(a.secret(lb)) }
    @Test fun `a connected service shows its user and keeps its token sealed`() = runTest { val a = accounts(); a.connect(lb, "orchid", "token-1"); assertEquals(listOf(ScrobbleAccount(lb, "orchid")), a.setup.first().accounts); assertEquals("token-1", a.secret(lb)); assertFalse("the token is never written as it is", file.readBytes().decodeToString().contains("token-1")) }
    @Test fun `an ended session is flagged until the listener signs in again`() = runTest { val a = accounts(); a.connect(lb, "orchid", "token-1"); a.signInNeeded(lb); assertEquals(true, a.setup.first().accounts.single().signInNeeded); a.connect(lb, "orchid", "token-2"); assertEquals(false, a.setup.first().accounts.single().signInNeeded); assertEquals("token-2", a.secret(lb)) }
    @Test fun `library only and pause are kept`() = runTest { val a = accounts(); a.connect(lb, "orchid", "token-1"); a.setLibraryOnly(lb, true); a.setPaused(true); assertEquals(ScrobbleSetup(paused = true, accounts = listOf(ScrobbleAccount(lb, "orchid", libraryOnly = true))), a.setup.first()) }
    @Test fun `disconnecting forgets the user and the token`() = runTest { val a = accounts(); a.connect(lb, "orchid", "token-1"); a.setLibraryOnly(lb, true); a.disconnect(lb); assertEquals(emptyList<ScrobbleAccount>(), a.setup.first().accounts); assertNull(a.secret(lb)) }
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ScrobbleOutboxTest {
    private val db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext<Context>(), SitaraDatabase::class.java).allowMainThreadQueries().build()
    private var now = 1_800_000_000_000L
    private val outbox = ScrobbleOutbox(db.scrobbles()) { now }

    private class FakeClient(vararg outcomes: SendOutcome) : ScrobbleClient {
        val batches = mutableListOf<List<Scrobble>>()
        private val outcomes = ArrayDeque(outcomes.toList())
        override suspend fun nowPlaying(track: Track) = SendOutcome.SENT
        override suspend fun submit(scrobbles: List<Scrobble>): SendOutcome { batches += scrobbles; return outcomes.removeFirstOrNull() ?: SendOutcome.SENT }
    }

    private fun play(n: Int, startedAtMs: Long = now - 86_400_000L + n * 300_000L) = Scrobble("t$n", "Song $n", "Artist", "Album", 200_000, startedAtMs)
    private val lb = ScrobbleService.LISTENBRAINZ
    private val lastFm = ScrobbleService.LASTFM

    @After fun close() = db.close()

    @Test fun `the same play reported again is kept once`() = runTest { assertEquals(true, outbox.add(play(1), setOf(lb))); assertEquals("nothing new", false, outbox.add(play(1), setOf(lb))); assertEquals(1, outbox.pendingCount(lb).first()) }
    @Test fun `a song started over is a second play`() = runTest { outbox.add(play(1, 1_000), setOf(lb)); outbox.add(play(1, 201_000), setOf(lb)); assertEquals(2, outbox.pendingCount(lb).first()) }
    @Test fun `each service keeps its own copy`() = runTest { outbox.add(play(1), setOf(lb, lastFm)); outbox.send(lb, FakeClient()); assertEquals(0, outbox.pendingCount(lb).first()); assertEquals("Last.fm has not been sent it", 1, outbox.pendingCount(lastFm).first()) }
    @Test fun `plays go out oldest first in batches of 50`() = runTest { (1..120).forEach { outbox.add(play(it), setOf(lb)) }; val c = FakeClient(); assertEquals(SendOutcome.SENT, outbox.send(lb, c)); assertEquals(listOf(50, 50, 20), c.batches.map { it.size }); assertEquals((1..120).map { "t$it" }, c.batches.flatten().map { it.trackId }); assertEquals(0, outbox.pendingCount(lb).first()); assertEquals(now, outbox.lastSentAt(lb).first()) }
    @Test fun `a play sent is never sent again, even when its play reports more time heard`() = runTest { outbox.add(play(1), setOf(lb)); val c = FakeClient(); outbox.send(lb, c); outbox.add(play(1), setOf(lb)); outbox.send(lb, c); assertEquals(1, c.batches.size) }
    @Test fun `a service that cannot take plays now keeps them for the next try`() = runTest { (1..60).forEach { outbox.add(play(it), setOf(lb)) }; val c = FakeClient(SendOutcome.SENT, SendOutcome.TRY_LATER); assertEquals(SendOutcome.TRY_LATER, outbox.send(lb, c)); assertEquals("the first batch went", 10, outbox.pendingCount(lb).first()); assertEquals(SendOutcome.SENT, outbox.send(lb, c)); assertEquals((51..60).map { "t$it" }, c.batches.last().map { it.trackId }) }
    @Test fun `a session that ended keeps every play for after signing in again`() = runTest { outbox.add(play(1), setOf(lastFm)); assertEquals(SendOutcome.SIGN_IN_AGAIN, outbox.send(lastFm, FakeClient(SendOutcome.SIGN_IN_AGAIN))); assertEquals(1, outbox.pendingCount(lastFm).first()); assertNull(outbox.lastSentAt(lastFm).first()) }
    @Test fun `a refused batch is tried one play at a time, so one bad play does not lose the rest`() = runTest { (1..3).forEach { outbox.add(play(it), setOf(lb)) }; val c = FakeClient(SendOutcome.REFUSED, SendOutcome.SENT, SendOutcome.REFUSED, SendOutcome.SENT); assertEquals(SendOutcome.SENT, outbox.send(lb, c)); assertEquals(listOf(3, 1, 1, 1), c.batches.map { it.size }); assertEquals(0, outbox.pendingCount(lb).first()) }
    @Test fun `plays sent a month ago are let go as new ones arrive`() = runTest { outbox.add(play(1, now), setOf(lb)); outbox.send(lb, FakeClient()); now += 31L * 24 * 60 * 60 * 1_000; outbox.add(play(2, now), setOf(lb)); assertEquals(listOf("t2"), db.query("SELECT track_id FROM scrobble_outbox", null).use { c -> List(c.count) { c.moveToNext(); c.getString(0) } }) }
    @Test fun `disconnecting a service forgets its waiting plays only`() = runTest { outbox.add(play(1), setOf(lb, lastFm)); outbox.forget(lb); assertEquals(0, outbox.pendingCount(lb).first()); assertEquals(1, outbox.pendingCount(lastFm).first()) }
}
