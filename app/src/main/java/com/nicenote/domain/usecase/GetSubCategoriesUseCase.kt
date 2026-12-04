package com.nicenote.domain.usecase

import com.nicenote.domain.model.SubCategory
import com.nicenote.domain.repository.SubCategoryRepository
import kotlinx.coroutines.flow.Flow
import javax.inject.Inject

class GetSubCategoriesUseCase @Inject constructor(
    private val subCategoryRepository: SubCategoryRepository,
) {

    operator fun invoke(): Flow<List<SubCategory>> =
        subCategoryRepository.observeSubCategories()
}
