package com.dkorablin.quizapp.ui.list

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.dkorablin.quizapp.SessionHolder
import com.dkorablin.quizapp.appContainer
import com.dkorablin.quizapp.core.catalog.CatalogEntry
import com.dkorablin.quizapp.core.catalog.TestCatalog
import com.dkorablin.quizapp.core.model.QuizTest
import com.dkorablin.quizapp.core.parsing.TestFormatError
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Элемент списка тестов. */
sealed interface TestListItem {
    /** Идентификатор элемента для DiffUtil. */
    val key: String

    /** Корректный тест. [expanded] — развёрнуто ли описание. */
    data class Test(val fileName: String, val test: QuizTest, val expanded: Boolean) : TestListItem {
        override val key: String get() = fileName
    }

    /** Повреждённый файл: неактивная карточка (FR-5). */
    data class Corrupted(val fileName: String, val error: TestFormatError) : TestListItem {
        override val key: String get() = fileName
    }
}

/** Состояние экрана списка тестов. */
data class TestListUiState(val isLoading: Boolean = true, val loadFailed: Boolean = false, val items: List<TestListItem> = emptyList()) {
    /** Нужно ли показать пустое состояние «Нет доступных тестов» (FR-6). */
    val isEmpty: Boolean get() = !isLoading && !loadFailed && items.isEmpty()
}

/** ViewModel списка тестов: загружает каталог вне главного потока и запускает сессию. */
class TestListViewModel(
    private val catalog: TestCatalog,
    private val sessionHolder: SessionHolder,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO
) : ViewModel() {
    private var entries: List<CatalogEntry> = emptyList()
    private var expandedFiles: Set<String> = emptySet()

    private val _state = MutableStateFlow(TestListUiState())

    /** Состояние экрана. */
    val state: StateFlow<TestListUiState> = _state.asStateFlow()

    init {
        load()
    }

    /** Загружает список тестов. Ошибка чтения не роняет приложение, а показывает кнопку «Повторить» (NFR-4). */
    @Suppress("TooGenericExceptionCaught")
    fun load() {
        _state.update { it.copy(isLoading = true, loadFailed = false) }
        viewModelScope.launch {
            try {
                entries = withContext(ioDispatcher) { catalog.load() }
                publish()
            } catch (e: RuntimeException) {
                _state.update { it.copy(isLoading = false, loadFailed = true) }
            }
        }
    }

    /** Разворачивает или сворачивает описание карточки. */
    fun toggleDescription(fileName: String) {
        expandedFiles = if (fileName in expandedFiles) expandedFiles - fileName else expandedFiles + fileName
        publish()
    }

    /**
     * Создаёт сессию для теста из файла [fileName]. Таймер стартует в момент вызова, то есть после подтверждения (FR-7).
     *
     * @return `true`, если сессия создана и можно открывать экран теста.
     */
    fun startTest(fileName: String): Boolean {
        val entry = entries.firstOrNull { it.fileName == fileName } as? CatalogEntry.Valid ?: return false
        sessionHolder.start(entry.test)
        return true
    }

    private fun publish() {
        val items = entries.map { entry ->
            when (entry) {
                is CatalogEntry.Valid -> TestListItem.Test(entry.fileName, entry.test, entry.fileName in expandedFiles)
                is CatalogEntry.Corrupted -> TestListItem.Corrupted(entry.fileName, entry.error)
            }
        }
        _state.value = TestListUiState(isLoading = false, loadFailed = false, items = items)
    }

    companion object {
        /** Фабрика, берущая зависимости из [com.dkorablin.quizapp.AppContainer]. */
        val Factory: ViewModelProvider.Factory = viewModelFactory {
            initializer { TestListViewModel(appContainer.testCatalog, appContainer.sessionHolder) }
        }
    }
}
