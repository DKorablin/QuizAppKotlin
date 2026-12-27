package com.dkorablin.quizapp.ui.references

import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.dkorablin.quizapp.appContainer
import com.dkorablin.quizapp.data.repository.TopicRepository
import kotlinx.coroutines.flow.map

/** ViewModel списка тем. */
class TopicsViewModel(repository: TopicRepository) :
    ReferenceListViewModel(
        observeItems = {
            repository.observeAll().map { topics ->
                topics.map { ReferenceItem(it.topic.id, it.topic.name, TopicInfo(it.languageName, it.testCount)) }
            }
        },
        deleteItem = repository::delete
    ) {
    companion object {
        /** Фабрика, берущая зависимости из [com.dkorablin.quizapp.AppContainer]. */
        val Factory: ViewModelProvider.Factory = viewModelFactory {
            initializer { TopicsViewModel(appContainer.topicRepository) }
        }
    }
}
