package id.rak.app.data.files

import id.rak.app.data.db.FolderViewDao
import id.rak.app.data.db.FolderViewEntity
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/** Remembers how each folder is sorted and shown. */
class FolderViews(private val dao: FolderViewDao) {

    fun of(path: String, default: FolderView = FolderView()): Flow<FolderView> = dao.observe(path).map { row ->
        if (row == null) default
        else FolderView(SortBy.entries.firstOrNull { it.name == row.sort } ?: SortBy.Name, row.descending, row.grid)
    }

    suspend fun save(path: String, view: FolderView) = dao.save(FolderViewEntity(path, view.sort.name, view.descending, view.grid))
}
