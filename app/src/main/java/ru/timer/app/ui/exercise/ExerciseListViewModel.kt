package ru.timer.app.ui.exercise

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import ru.timer.app.data.repository.ExerciseDeleteResult
import ru.timer.app.data.repository.ExerciseRepository
import ru.timer.app.domain.model.Exercise

data class ExerciseListUiState(
    val exercises: List<Exercise> = emptyList(),
    val query: String = "",
    val tagSlug: String? = null,
    val deleteInUse: Boolean = false,
)

class ExerciseListViewModel(
    private val repository: ExerciseRepository,
) : ViewModel() {

    private val _query = MutableStateFlow("")
    private val _tag = MutableStateFlow<String?>(null)
    private val _deleteInUse = MutableStateFlow(false)

    val state: StateFlow<ExerciseListUiState> = combine(
        repository.exercises,
        _query,
        _tag,
        _deleteInUse,
    ) { exercises, query, tag, deleteInUse ->
        val normalized = query.trim().lowercase()
        val filtered = exercises.filter { exercise ->
            (normalized.isEmpty() || exercise.name.lowercase().contains(normalized) ||
                exercise.description.lowercase().contains(normalized)) &&
                (tag == null || tag in exercise.tagSlugs)
        }
        ExerciseListUiState(
            exercises = filtered,
            query = query,
            tagSlug = tag,
            deleteInUse = deleteInUse,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = ExerciseListUiState(),
    )

    fun setQuery(value: String) {
        _query.value = value
    }

    fun setTag(slug: String?) {
        _tag.value = slug
    }

    fun dismissDeleteError() {
        _deleteInUse.value = false
    }

    fun delete(exerciseId: Long) {
        viewModelScope.launch {
            when (repository.delete(exerciseId)) {
                is ExerciseDeleteResult.InUse -> _deleteInUse.value = true
                else -> Unit
            }
        }
    }
}
