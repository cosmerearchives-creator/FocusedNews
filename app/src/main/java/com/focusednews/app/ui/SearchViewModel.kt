package com.focusednews.app.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.focusednews.app.BuildConfig
import com.focusednews.core.Article
import com.focusednews.core.GdeltSource
import com.focusednews.core.GoogleNewsRssSource
import com.focusednews.core.GuardianSource
import com.focusednews.core.NewsSearcher
import com.focusednews.core.NewsSource
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class SearchUiState(
    val query: String = "",
    val strict: Boolean = true,
    val loading: Boolean = false,
    val articles: List<Article> = emptyList(),
    val errors: Map<String, String> = emptyMap(),
    val searched: Boolean = false,
)

class SearchViewModel(
    private val searcher: NewsSearcher = NewsSearcher(defaultSources()),
) : ViewModel() {
    private val _state = MutableStateFlow(SearchUiState())
    val state: StateFlow<SearchUiState> = _state.asStateFlow()
    private var job: Job? = null

    fun onQueryChange(value: String) = _state.update { it.copy(query = value) }

    fun onStrictChange(value: Boolean) {
        _state.update { it.copy(strict = value) }
        if (_state.value.searched) search()
    }

    fun search() {
        val current = _state.value
        if (current.query.isBlank()) return
        job?.cancel()
        _state.update { it.copy(loading = true, errors = emptyMap()) }
        job = viewModelScope.launch {
            val result = searcher.search(current.query, strict = current.strict)
            _state.update {
                it.copy(loading = false, articles = result.articles, errors = result.errors, searched = true)
            }
        }
    }

    companion object {
        fun defaultSources(): List<NewsSource> = buildList {
            add(GoogleNewsRssSource())
            add(GdeltSource())
            if (BuildConfig.GUARDIAN_API_KEY.isNotBlank()) add(GuardianSource(BuildConfig.GUARDIAN_API_KEY))
        }
    }
}
