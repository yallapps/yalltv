package com.yallapps.yalltv.feature.sources

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.yallapps.yalltv.domain.model.AddSourceError
import com.yallapps.yalltv.domain.model.AddSourceRequest
import com.yallapps.yalltv.domain.model.AddSourceResult
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

enum class SourceKind { M3U_URL, M3U_FILE, XTREAM, STALKER, JELLYFIN, SMB }

/** Form content. The password lives only in memory (never in SavedStateHandle or logs). */
data class AddSourceForm(
    val kind: SourceKind = SourceKind.M3U_URL,
    val name: String = "",
    val url: String = "",
    val fileUri: String? = null,
    val fileName: String? = null,
    val serverUrl: String = "",
    val username: String = "",
    val password: String = "",
    val portalUrl: String = "",
    /** Kept in memory only, like the password. */
    val mac: String = "",
) {
    override fun toString() = "AddSourceForm(kind=$kind, name=$name)"
}

data class AddSourceUiState(
    val form: AddSourceForm = AddSourceForm(),
    val submitting: Boolean = false,
    val error: AddSourceError? = null,
    val fileMissing: Boolean = false,
    val addedSourceId: Long? = null,
)

@HiltViewModel
class AddSourceViewModel @Inject constructor(
    private val sourceRepository: com.yallapps.yalltv.domain.repository.SourceRepository,
) : ViewModel() {

    private val state = MutableStateFlow(AddSourceUiState())
    val uiState: StateFlow<AddSourceUiState> = state.asStateFlow()

    fun updateForm(transform: (AddSourceForm) -> AddSourceForm) =
        state.update { it.copy(form = transform(it.form), error = null, fileMissing = false) }

    fun onFilePicked(uri: String, displayName: String?) = updateForm { form ->
        form.copy(
            fileUri = uri,
            fileName = displayName,
            name = form.name.ifBlank { displayName?.substringBeforeLast('.').orEmpty() },
        )
    }

    fun submit() {
        val current = state.value
        if (current.submitting) return
        val form = current.form
        val request = when (form.kind) {
            SourceKind.M3U_URL -> AddSourceRequest.M3uUrl(form.name, form.url)
            SourceKind.M3U_FILE -> AddSourceRequest.M3uFile(
                form.name,
                form.fileUri ?: return state.update { it.copy(fileMissing = true) },
            )
            SourceKind.XTREAM -> AddSourceRequest.Xtream(form.name, form.serverUrl, form.username, form.password)
            SourceKind.STALKER -> AddSourceRequest.Stalker(form.name, form.portalUrl, form.mac)
            SourceKind.JELLYFIN -> AddSourceRequest.MediaServer(form.name, form.serverUrl, form.username, form.password)
            SourceKind.SMB -> AddSourceRequest.Share(form.name, form.serverUrl, form.username, form.password)
        }
        state.update { it.copy(submitting = true, error = null) }
        viewModelScope.launch {
            val result = sourceRepository.add(request)
            state.update {
                when (result) {
                    is AddSourceResult.Added -> it.copy(submitting = false, addedSourceId = result.sourceId, form = it.form.copy(password = ""))
                    is AddSourceResult.Invalid -> it.copy(submitting = false, error = result.reason)
                }
            }
        }
    }
}
