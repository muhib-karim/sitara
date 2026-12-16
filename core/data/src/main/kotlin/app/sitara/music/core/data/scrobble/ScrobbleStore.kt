package app.sitara.music.core.data.scrobble

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import app.sitara.music.core.model.Scrobble
import app.sitara.music.core.model.ScrobbleAccount
import app.sitara.music.core.model.ScrobbleService
import app.sitara.music.core.model.ScrobbleSetup
import app.sitara.music.source.api.ScrobbleClient
import app.sitara.music.source.api.SendOutcome
import java.security.GeneralSecurityException
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.scrobblingStore: DataStore<Preferences> by preferencesDataStore(name = "sitara_scrobbling")
private val PAUSED = booleanPreferencesKey("paused")
interface SecretCipher { fun encrypt(plain: String): String; fun decrypt(sealed: String): String? }

class ScrobbleAccounts(private val store: DataStore<Preferences>, private val cipher: SecretCipher) {
    constructor(context: Context) : this(context.applicationContext.scrobblingStore, KeystoreCipher())
    val setup: Flow<ScrobbleSetup> = store.data.map { p -> ScrobbleSetup(p[PAUSED] ?: false, ScrobbleService.entries.mapNotNull { s -> p[userKey(s)]?.let { ScrobbleAccount(s, it, p[boolKey(s, "library_only")] ?: false, p[boolKey(s, "sign_in_needed")] ?: false) } }) }
    suspend fun secret(service: ScrobbleService) = store.data.first()[secretKey(service)]?.let(cipher::decrypt)
    suspend fun connect(service: ScrobbleService, userName: String, secret: String) { val sealed = cipher.encrypt(secret); store.edit { it[userKey(service)] = userName; it[secretKey(service)] = sealed; it.remove(boolKey(service, "sign_in_needed")) } }
    suspend fun disconnect(service: ScrobbleService) {
        store.edit { p ->
            listOf(userKey(service), secretKey(service), boolKey(service, "library_only"), boolKey(service, "sign_in_needed")).forEach { p.remove(it) }
        }
    }
    suspend fun signInNeeded(service: ScrobbleService) { store.edit { it[boolKey(service, "sign_in_needed")] = true } }
    suspend fun setLibraryOnly(service: ScrobbleService, libraryOnly: Boolean) { store.edit { it[boolKey(service, "library_only")] = libraryOnly } }
    suspend fun setPaused(paused: Boolean) { store.edit { it[PAUSED] = paused } }
    private fun userKey(s: ScrobbleService) = stringPreferencesKey("${s.name.lowercase()}_user")
    private fun secretKey(s: ScrobbleService) = stringPreferencesKey("${s.name.lowercase()}_secret")
    private fun boolKey(s: ScrobbleService, suffix: String) = booleanPreferencesKey("${s.name.lowercase()}_$suffix")
}

internal class KeystoreCipher : SecretCipher {
    override fun encrypt(plain: String): String { val c = Cipher.getInstance(TRANSFORMATION).apply { init(Cipher.ENCRYPT_MODE, key()) }; return Base64.encodeToString(c.iv + c.doFinal(plain.encodeToByteArray()), Base64.NO_WRAP) }
    override fun decrypt(sealed: String): String? = try { val b = Base64.decode(sealed, Base64.NO_WRAP); Cipher.getInstance(TRANSFORMATION).apply { init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, b, 0, 12)) }.doFinal(b, 12, b.size - 12).decodeToString() } catch (_: GeneralSecurityException) { null } catch (_: IllegalArgumentException) { null }
    private fun key(): SecretKey {
        val ks = KeyStore.getInstance(KEYSTORE).apply { load(null) }; (ks.getKey(ALIAS, null) as? SecretKey)?.let { return it }
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, KEYSTORE).apply { init(KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT).setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).build()) }.generateKey()
    }
    private companion object { const val KEYSTORE = "AndroidKeyStore"; const val ALIAS = "sitara_scrobbling"; const val TRANSFORMATION = "AES/GCM/NoPadding" }
}

@Entity(tableName = "scrobble_outbox", primaryKeys = ["service", "track_id", "started_at"])
data class ScrobbleEntity(val service: String, @ColumnInfo(name = "track_id") val trackId: String, val title: String, val artist: String, val album: String, @ColumnInfo(name = "duration_ms") val durationMs: Long, @ColumnInfo(name = "started_at") val startedAtMs: Long, @ColumnInfo(name = "sent_at") val sentAtMs: Long? = null)

@Dao interface ScrobbleDao {
    @Insert(onConflict = OnConflictStrategy.IGNORE) suspend fun insert(rows: List<ScrobbleEntity>): List<Long>
    @Query("SELECT * FROM scrobble_outbox WHERE service = :service AND sent_at IS NULL ORDER BY started_at, track_id LIMIT :limit") suspend fun pending(service: String, limit: Int): List<ScrobbleEntity>
    @Query("SELECT COUNT(*) FROM scrobble_outbox WHERE service = :service AND sent_at IS NULL") fun pendingCount(service: String): Flow<Int>
    @Query("SELECT MAX(sent_at) FROM scrobble_outbox WHERE service = :service") fun lastSentAt(service: String): Flow<Long?>
    @Query("UPDATE scrobble_outbox SET sent_at = :sentAtMs WHERE service = :service AND track_id = :trackId AND started_at = :startedAtMs") suspend fun markSent(service: String, trackId: String, startedAtMs: Long, sentAtMs: Long)
    @Query("DELETE FROM scrobble_outbox WHERE service = :service AND track_id = :trackId AND started_at = :startedAtMs") suspend fun delete(service: String, trackId: String, startedAtMs: Long)
    @Query("DELETE FROM scrobble_outbox WHERE sent_at IS NOT NULL AND started_at < :beforeMs") suspend fun deleteSentBefore(beforeMs: Long)
    @Query("DELETE FROM scrobble_outbox WHERE service = :service") suspend fun deleteAll(service: String)
}

class ScrobbleOutbox internal constructor(private val dao: ScrobbleDao, private val clock: () -> Long = System::currentTimeMillis) {
    suspend fun add(scrobble: Scrobble, services: Collection<ScrobbleService>): Boolean {
        dao.deleteSentBefore(clock() - 30L * 24 * 60 * 60 * 1_000)
        return dao.insert(services.map { ScrobbleEntity(it.name, scrobble.trackId, scrobble.title, scrobble.artist, scrobble.album, scrobble.durationMs, scrobble.startedAtMs) }).any { it != -1L }
    }
    fun pendingCount(service: ScrobbleService) = dao.pendingCount(service.name)
    fun lastSentAt(service: ScrobbleService) = dao.lastSentAt(service.name)
    suspend fun send(service: ScrobbleService, client: ScrobbleClient): SendOutcome {
        while (true) {
            val batch = dao.pending(service.name, 50).ifEmpty { return SendOutcome.SENT }
            when (val outcome = client.submit(batch.map { it.toScrobble() })) {
                SendOutcome.SENT -> for (row in batch) markSent(row)
                SendOutcome.REFUSED -> for (row in batch) {
                    when (val alone = if (batch.size == 1) outcome else client.submit(listOf(row.toScrobble()))) {
                        SendOutcome.SENT -> markSent(row); SendOutcome.REFUSED -> dao.delete(row.service, row.trackId, row.startedAtMs); else -> return alone
                    }
                }
                else -> return outcome
            }
        }
    }
    suspend fun forget(service: ScrobbleService) = dao.deleteAll(service.name)
    private suspend fun markSent(row: ScrobbleEntity) = dao.markSent(row.service, row.trackId, row.startedAtMs, clock())
    private fun ScrobbleEntity.toScrobble() = Scrobble(trackId, title, artist, album, durationMs, startedAtMs)
}
