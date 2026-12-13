package io.legado.app.domain.gateway

interface BackupRestoreGateway {
    suspend fun backup(path: String?, mode: String)
    suspend fun restoreLocal(uri: String)
    /** 导出书架布局（分组 + 全部书籍元数据）到 uri。 */
    suspend fun exportShelfLayout(uri: String)
    /** 从 uri 导入书架布局，只恢复分组与书籍两张表。 */
    suspend fun importShelfLayout(uri: String)
}
