package com.dkorablin.quizapp.ui.manage

import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.dkorablin.quizapp.appContainer
import com.dkorablin.quizapp.data.db.dao.QuestionWithAnswers
import com.dkorablin.quizapp.data.db.entity.QuestionTypeCode
import com.dkorablin.quizapp.data.repository.QuestionRepository
import com.dkorablin.quizapp.ui.references.QuestionInfo
import com.dkorablin.quizapp.ui.references.ReferenceItem
import com.dkorablin.quizapp.ui.references.ReferenceListViewModel
import kotlinx.coroutines.flow.map

/** ViewModel списка вопросов теста [testId]. */
class QuestionsViewModel(repository: QuestionRepository, testId: Long) :
    ReferenceListViewModel(
        observeItems = { repository.observeByTest(testId).map { questions -> questions.map { it.toItem() } } },
        deleteItem = repository::delete
    ) {
    companion object {
        /** Аргумент экрана с идентификатором теста; совпадает с `argument` в `nav_graph.xml`. */
        const val KEY_TEST_ID = "testId"

        /** Фабрика, берущая зависимости из [com.dkorablin.quizapp.AppContainer]. */
        val Factory: ViewModelProvider.Factory = viewModelFactory {
            initializer { QuestionsViewModel(appContainer.questionRepository, checkNotNull(createSavedStateHandle()[KEY_TEST_ID])) }
        }
    }
}

private fun QuestionWithAnswers.toItem(): ReferenceItem {
    val answerCount = if (type.code == QuestionTypeCode.TEXT_BOX) acceptedAnswers.size else options.size
    return ReferenceItem(question.id, "${question.position}. ${question.text}", question = QuestionInfo(type.code, answerCount))
}
