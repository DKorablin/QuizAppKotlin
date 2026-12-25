package com.dkorablin.quizapp.ui.references

import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.dkorablin.quizapp.appContainer
import com.dkorablin.quizapp.data.repository.LanguageRepository
import kotlinx.coroutines.flow.map

/** ViewModel списка языков. */
class LanguagesViewModel(repository: LanguageRepository) :
    ReferenceListViewModel(
        observeItems = { repository.observeAll().map { languages -> languages.map { ReferenceItem(it.id, it.name) } } },
        deleteItem = repository::delete
    ) {
    companion object {
        /** Фабрика, берущая зависимости из [com.dkorablin.quizapp.AppContainer]. */
        val Factory: ViewModelProvider.Factory = viewModelFactory {
            initializer { LanguagesViewModel(appContainer.languageRepository) }
        }
    }
}
