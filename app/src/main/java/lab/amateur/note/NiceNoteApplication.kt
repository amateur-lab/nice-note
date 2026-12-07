package lab.amateur.note

import android.app.Application
import lab.amateur.note.domain.usecase.SeedDefaultDataUseCase
import dagger.hilt.android.HiltAndroidApp
import javax.inject.Inject
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

@HiltAndroidApp
class NiceNoteApplication : Application() {

    @Inject
    lateinit var seedDefaultData: SeedDefaultDataUseCase

    private val applicationScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onCreate() {
        super.onCreate()
        // 首次安装补种默认分类与细项；DataStore 标记保证只执行一次。
        // 分类与细项在同一个事务内写入，顺序由 SeedDefaultDataUseCase 保证。
        applicationScope.launch {
            runCatching { seedDefaultData() }
        }
    }
}
