package net.ecofighter.ecometronome.data

import androidx.datastore.core.CorruptionException
import androidx.datastore.core.Serializer
import java.io.InputStream
import java.io.OutputStream
import kotlinx.serialization.json.Json

internal object SettingsSerializer : Serializer<Settings> {
    override val defaultValue = Settings()

    override suspend fun readFrom(input: InputStream): Settings {
        val text = input.readBytes().decodeToString()
        return try {
            Json.decodeFromString<Settings>(text)
        } catch (e: IllegalArgumentException) {
            // 形式の不一致(SerializationException)と、モデルのrequire違反の両方がここに来る。
            throw CorruptionException("設定を読み込めません", e)
        }
    }

    override suspend fun writeTo(t: Settings, output: OutputStream) {
        output.write(Json.encodeToString(t).encodeToByteArray())
    }
}
