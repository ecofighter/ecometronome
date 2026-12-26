package net.ecofighter.ecometronome.data

import android.content.Context
import android.util.Log
import androidx.datastore.core.DataStoreFactory
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.dataStoreFile
import java.io.IOException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * 設定の唯一の持ち主。変更はすぐメモリに反映し、ファイルには操作が落ち着いてから書く。
 * [scope]はプロセスと同じ寿命であること。画面が破棄されても書き込みは最後まで行われる。
 */
class SettingsRepository(context: Context, private val scope: CoroutineScope) {
    private val store = DataStoreFactory.create(
        serializer = SettingsSerializer,
        // 互換性のない更新をしたときは、古い設定を捨てて初期値に戻す。
        corruptionHandler = ReplaceFileCorruptionHandler {
            Log.w(TAG, "設定を初期化します", it)
            Settings()
        },
        scope = scope,
        produceFile = { context.dataStoreFile("settings.json") },
    )

    private val _settings = MutableStateFlow<Settings?>(null)

    /** 読み込みが終わるまではnull。 */
    val settings: StateFlow<Settings?> = _settings.asStateFlow()

    init {
        scope.launch {
            _settings.value = try {
                store.data.first()
            } catch (e: IOException) {
                Log.e(TAG, "設定を読み込めません", e)
                Settings()
            }
            _settings.collectLatest {
                delay(SAVE_DELAY_MILLIS)
                save()
            }
        }
    }

    fun update(transform: (Settings) -> Settings) = _settings.update { it?.let(transform) }

    /** 画面が隠れるときに呼び、プロセスが終了させられる前に書き込む。 */
    fun flush() {
        scope.launch { save() }
    }

    private suspend fun save() {
        try {
            // 書き込む時点の最新値を使う。内容が同じならDataStoreはファイルに触れない。
            store.updateData { _settings.value ?: it }
        } catch (e: IOException) {
            Log.e(TAG, "設定を保存できません", e)
        }
    }

    private companion object {
        const val TAG = "ecometronome"
        const val SAVE_DELAY_MILLIS = 500L
    }
}
