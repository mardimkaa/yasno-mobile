package ru.yasno.app.domain.sno

import ru.yasno.app.ui.screen.sno.SnoListUiState
import ru.yasno.app.ui.screen.sno.SnoSortOrder
import javax.inject.Inject

class FilterSnoListUseCase
    @Inject
    constructor() {
        operator fun invoke(
            allSnoList: List<Sno>,
            state: SnoListUiState,
        ): List<Sno> {
            var filtered = allSnoList

            if (state.searchQuery.isNotBlank()) {
                val q = state.searchQuery.lowercase()
                filtered =
                    filtered.filter {
                        it.name.lowercase().contains(q) ||
                            it.description.lowercase().contains(q) ||
                            it.category.lowercase().contains(q)
                    }
            }

            state.selectedUniversity?.let { uni ->
                filtered = filtered.filter { it.university == uni }
            }

            state.selectedCategory?.let { cat ->
                filtered = filtered.filter { it.category == cat }
            }

            filtered =
                when (state.sortOrder) {
                    SnoSortOrder.POPULAR -> filtered.sortedByDescending { it.membersCount }
                    SnoSortOrder.ALPHABETICAL -> filtered.sortedBy { it.name }
                    SnoSortOrder.NEWEST -> filtered.sortedByDescending { it.createdAt }
                }

            return filtered
        }
    }
