package app.sitara.music.core.player

import app.sitara.music.core.model.Artwork
import app.sitara.music.core.model.Track
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.IOException

internal object DownloadedTrack {
    private const val VERSION = 1
    private const val MAX_COLORS = 16

    fun encode(track: Track): ByteArray = ByteArrayOutputStream().also { bytes ->
        DataOutputStream(bytes).use { out ->
            out.writeByte(VERSION); out.writeUTF(track.id); out.writeUTF(track.title)
            out.writeUTF(track.artist); out.writeUTF(track.album); out.writeLong(track.durationMs)
            out.writeInt(track.artwork.colors.size); track.artwork.colors.forEach(out::writeInt)
            out.writeOptional(track.artwork.imageUrl); out.writeBoolean(track.explicit); out.writeOptional(track.artistId)
        }
    }.toByteArray()

    fun decode(data: ByteArray): Track? = try {
        DataInputStream(ByteArrayInputStream(data)).use { inp ->
            if (inp.readByte().toInt() != VERSION) return null
            val id = inp.readUTF()
            val title = inp.readUTF()
            val artist = inp.readUTF()
            val album = inp.readUTF()
            val durationMs = inp.readLong()
            val colorCount = inp.readInt()
            if (colorCount !in 1..MAX_COLORS) return null
            val colors = List(colorCount) { inp.readInt() }
            val imageUrl = inp.readOptional()
            Track(id, title, artist, album, durationMs, Artwork(colors, imageUrl), explicit = inp.readBoolean(), artistId = inp.readOptional())
        }
    } catch (_: IOException) {
        null
    }

    private fun DataOutputStream.writeOptional(value: String?) { writeBoolean(value != null); if (value != null) writeUTF(value) }
    private fun DataInputStream.readOptional(): String? = if (readBoolean()) readUTF() else null
}
