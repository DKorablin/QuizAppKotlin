package com.dkorablin.quizapp.ui.manage

import android.content.ActivityNotFoundException
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.StringRes
import androidx.core.os.bundleOf
import androidx.core.view.isVisible
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.navigation.fragment.findNavController
import com.dkorablin.quizapp.R
import com.dkorablin.quizapp.data.repository.ChangeResult
import com.dkorablin.quizapp.data.repository.ImportFile
import com.dkorablin.quizapp.databinding.FragmentTestImportBinding
import com.dkorablin.quizapp.ui.common.failureMessage
import com.dkorablin.quizapp.ui.common.toMessage
import com.dkorablin.quizapp.ui.common.topicTitles
import com.google.android.material.snackbar.Snackbar
import kotlinx.coroutines.launch

/** Экран "Импорт из файла": выбор файла JSON, результат его проверки, тема и импорт. */
class TestImportFragment : Fragment() {
    private var _binding: FragmentTestImportBinding? = null
    private val binding get() = checkNotNull(_binding)

    private val viewModel: TestImportViewModel by viewModels { TestImportViewModel.Factory }

    /** Регистрируется вместе с фрагментом: результат приходит и после пересоздания экрана. */
    private val pickFile = registerForActivityResult(ActivityResultContracts.OpenDocument()) { viewModel.onFilePicked(it) }

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        _binding = FragmentTestImportBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        binding.btnPick.setOnClickListener { openPicker() }
        binding.btnImport.setOnClickListener { viewModel.import() }
        binding.etTopic.setOnItemClickListener { _, _, position, _ ->
            viewModel.setTopic(viewModel.state.value.topics.getOrNull(position)?.topic?.id)
        }

        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                launch { viewModel.state.collect(::render) }
                launch { viewModel.results.collect(::handleResult) }
            }
        }
    }

    private fun render(state: TestImportState) {
        val ready = state.file as? ImportFile.Ready
        val error = errorText(state.file)
        binding.btnPick.isEnabled = !state.isBusy
        binding.btnPick.setText(if (state.file == null) R.string.import_pick else R.string.import_pick_other)
        binding.tvError.isVisible = error != null
        binding.tvError.text = error
        binding.tvTitle.isVisible = ready != null
        binding.tvTitle.text = ready?.test?.title
        binding.tvDetails.isVisible = ready != null
        binding.tvDetails.text = ready?.let { getString(R.string.import_question_count, it.test.questionCount) }
        binding.tvNote.isVisible = ready != null
        binding.tvNote.text = ready?.let(::noteText)
        renderTopics(state)
        binding.btnImport.isVisible = ready != null
        binding.btnImport.isEnabled = !state.isBusy
        binding.btnImport.setText(if (state.needsTopic) R.string.import_confirm else R.string.import_replace)
    }

    private fun errorText(file: ImportFile?): String? = when (file) {
        is ImportFile.Invalid -> getString(R.string.import_invalid, file.error.toMessage(requireContext()))
        ImportFile.Foreign -> getString(R.string.import_foreign)
        is ImportFile.Ready, null -> null
    }

    private fun noteText(file: ImportFile.Ready): String {
        val replaced = file.replacedTitle ?: return getString(R.string.import_note_new)
        return getString(R.string.import_note_replace, replaced)
    }

    private fun renderTopics(state: TestImportState) {
        val names = requireContext().topicTitles(state.topics)
        binding.tilTopic.isVisible = state.needsTopic
        binding.tilTopic.error = getString(R.string.test_error_topic).takeIf { state.showTopicError && state.topicId == null }
        if (binding.etTopic.adapter?.count != names.size) binding.etTopic.setSimpleItems(names.toTypedArray())
        // Без фильтрации, иначе в раскрытом списке осталась бы только выбранная строка.
        binding.etTopic.setText(names.getOrNull(state.topics.indexOfFirst { it.topic.id == state.topicId }).orEmpty(), false)
    }

    /** Тип не ограничен: многие приложения не знают JSON и отдают такие файлы как двоичные. Содержимое проверяет импорт. */
    private fun openPicker() = try {
        pickFile.launch(arrayOf("*/*"))
    } catch (e: ActivityNotFoundException) {
        showMessage(R.string.cover_no_picker)
    }

    private fun handleResult(result: ChangeResult) {
        if (result == ChangeResult.DONE) {
            val isNew = viewModel.state.value.needsTopic
            parentFragmentManager.setFragmentResult(REQUEST_IMPORTED, bundleOf(KEY_IS_NEW to isNew))
            findNavController().popBackStack()
        } else {
            showMessage(result.failureMessage)
        }
    }

    private fun showMessage(@StringRes message: Int) = Snackbar.make(binding.root, message, Snackbar.LENGTH_LONG).show()

    override fun onDestroyView() {
        _binding = null
        super.onDestroyView()
    }

    companion object {
        /** Ключ результата: тест импортирован, экран закрыт. */
        const val REQUEST_IMPORTED = "test_imported"

        /** `true` в результате, если тест новый, `false`, если заменён существующий. */
        const val KEY_IS_NEW = "isNew"
    }
}
