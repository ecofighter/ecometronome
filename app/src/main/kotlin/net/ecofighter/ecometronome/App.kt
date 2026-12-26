package net.ecofighter.ecometronome

import android.app.Application
import net.ecofighter.ecometronome.audio.Metronome
import net.ecofighter.ecometronome.data.SettingsRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

class App : Application() {
    /** プロセスと同じ寿命のスコープ。 */
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    lateinit var settings: SettingsRepository
        private set

    override fun onCreate() {
        super.onCreate()
        settings = SettingsRepository(this, scope)
        // 楽譜の変更は、画面の有無に関係なくメトロノームへ流す。
        scope.launch {
            settings.settings.filterNotNull().map { it.performance }.distinctUntilChanged().collect(Metronome::load)
        }
    }
}
