package lab.amateur.note

import android.app.Application
import lab.amateur.note.domain.usecase.SeedDefaultProjectsUseCase
import lab.amateur.note.domain.usecase.SeedDefaultSubCategoriesUseCase
import dagger.hilt.android.HiltAndroidApp
import javax.inject.Inject
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

@HiltAndroidApp
class NiceNoteApplication : Application() {

    @Inject
    lateinit var seedDefaultSubCategories: SeedDefaultSubCategoriesUseCase

    @Inject
    lateinit var seedDefaultProjects: SeedDefaultProjectsUseCase

    private val applicationScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onCreate() {
        super.onCreate()
        // 迁移 3 -> 4 已补种升级数据库；此处覆盖首次安装（表为空）的场景。
        // 小类依赖分类存在，必须按顺序补种。
        applicationScope.launch {
            runCatching {
                seedDefaultSubCategories()
                seedDefaultProjects()
            }
        }
    }
}
