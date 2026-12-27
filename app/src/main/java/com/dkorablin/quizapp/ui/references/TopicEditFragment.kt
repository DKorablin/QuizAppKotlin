package com.dkorablin.quizapp.ui.references

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import androidx.core.widget.doAfterTextChanged
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.navigation.fragment.findNavController
import com.dkorablin.quizapp.R
import com.dkorablin.quizapp.data.db.entity.LanguageEntity
import com.dkorablin.quizapp.data.repository.ChangeResult
import com.dkorablin.quizapp.databinding.FragmentTopicEditBinding
import com.dkorablin.quizapp.ui.common.NameError
import com.dkorablin.quizapp.ui.common.failureMessage
import com.google.android.material.snackbar.Snackbar
import kotlinx.coroutines.launch

/** Форма добавления и редактирования темы: название и язык из справочника. */
class TopicEditFragment : Fragment() {
    private var _binding: FragmentTopicEditBinding? = null
    private val binding get() = checkNotNull(_binding)

    private val viewModel: TopicEditViewModel by viewModels { TopicEditViewModel.Factory }

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        _binding = FragmentTopicEditBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        binding.etName.doAfterTextChanged { viewModel.setName(it.toString()) }
        binding.etName.setOnEditorActionListener { _, actionId, _ ->
            val isDone = actionId == EditorInfo.IME_ACTION_DONE
            if (isDone) viewModel.save()
            isDone
        }
        // Первая строка списка - "Без языка", дальше языки по порядку.
        binding.etLanguage.setOnItemClickListener { _, _, position, _ ->
            viewModel.setLanguage(viewModel.state.value.languages.getOrNull(position - 1)?.id)
        }
        binding.btnSave.setOnClickListener { viewModel.save() }

        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                launch { viewModel.state.collect(::render) }
                launch { viewModel.results.collect(::handleResult) }
            }
        }
    }

    private fun render(state: TopicEditState) {
        if (binding.etName.text.toString() != state.name) {
            binding.etName.setText(state.name)
            binding.etName.setSelection(binding.etName.length())
        }
        binding.tilName.error = when (state.nameError) {
            NameError.EMPTY -> getString(R.string.name_error_empty)
            NameError.DUPLICATE -> getString(R.string.topic_error_duplicate)
            null -> null
        }
        renderLanguages(state.languages, state.languageId)
        binding.btnSave.isEnabled = !state.isBusy
    }

    private fun renderLanguages(languages: List<LanguageEntity>, selectedId: Long?) {
        val noLanguage = getString(R.string.topic_no_language)
        val names = listOf(noLanguage) + languages.map { it.name }
        if (binding.etLanguage.adapter?.count != names.size) binding.etLanguage.setSimpleItems(names.toTypedArray())
        // Без фильтрации, иначе в раскрытом списке осталась бы только выбранная строка.
        binding.etLanguage.setText(languages.find { it.id == selectedId }?.name ?: noLanguage, false)
    }

    private fun handleResult(result: ChangeResult) {
        if (result == ChangeResult.DONE) {
            findNavController().popBackStack()
        } else {
            Snackbar.make(binding.root, result.failureMessage, Snackbar.LENGTH_LONG).show()
        }
    }

    override fun onDestroyView() {
        _binding = null
        super.onDestroyView()
    }
}
