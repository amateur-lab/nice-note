package lab.amateur.note.domain.repository

import android.net.Uri
import lab.amateur.note.domain.model.ImportSummary

interface ImportRepository {

    /**
     * 从 SAF 返回的 [uri] 读取 NiceNote v2 完整备份并整体恢复。
     *
     * 安全约束：
     * - 只接受 v2 完整备份；时间范围导出的部分备份直接拒绝；
     * - 要求当前账本没有交易组、分录或债务，否则整体中止；
     * - 账户、分类、项目、往来对象会被备份内容替换；
     * - 所有写入在同一个 Room 事务内完成，失败全部回滚；
     * - 账户余额、信用卡额度/账期、债务结算状态按快照原样恢复，不做重算。
     *
     * @param onProgress 导入进度回调 (已处理组数, 总组数)
     */
    suspend fun importCsv(
        uri: Uri,
        onProgress: (processedGroups: Int, totalGroups: Int) -> Unit = { _, _ -> },
    ): ImportSummary
}
