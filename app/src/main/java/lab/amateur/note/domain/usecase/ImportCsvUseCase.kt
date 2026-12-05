package lab.amateur.note.domain.usecase

import android.net.Uri
import lab.amateur.note.domain.model.ImportSummary
import lab.amateur.note.domain.repository.ImportRepository
import javax.inject.Inject

class ImportCsvUseCase @Inject constructor(
    private val importRepository: ImportRepository,
) {

    suspend operator fun invoke(
        uri: Uri,
        onProgress: (processedGroups: Int, totalGroups: Int) -> Unit = { _, _ -> },
    ): ImportSummary = importRepository.importCsv(uri, onProgress)
}
