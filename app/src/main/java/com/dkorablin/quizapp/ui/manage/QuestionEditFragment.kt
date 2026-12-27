package com.dkorablin.quizapp.ui.manage

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.annotation.StringRes
import androidx.core.view.isVisible
import androidx.core.widget.doAfterTextChanged
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.navigation.fragment.findNavController
import androidx.recyclerview.widget.LinearLayoutManager
import com.dkorablin.quizapp.R
import com.dkorablin.quizapp.data.db.entity.QuestionTypeCode
import com.dkorablin.quizapp.data.repository.ChangeResult
import com.dkorablin.quizapp.databinding.FragmentQuestionEditBinding
import com.dkorablin.quizapp.ui.common.failureMessage
import com.dkorablin.quizapp.ui.common.showText
import com.google.android.material.snackbar.Snackbar
import kotlinx.coroutines.launch

/** Форма вопроса: тип, текст, варианты или допустимые ответы, пояснение. */
class QuestionEditFragment : Fragment() {
    private var _binding: FragmentQuestionEditBinding? = null
    private val binding get() = checkNotNull(_binding)

    private val viewModel: QuestionEditViewModel by viewModels { QuestionEditViewModel.Factory }
    private val adapter = AnswerAdapter(
        onClick = { row -> showAnswerDialog(row) },
        onDelete = { row -> viewModel.edit { withoutAnswer(row.index) } }
    )

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        _binding = FragmentQuestionEditBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        binding.rvAnswers.layoutManager = LinearLayoutManager(requireContext())
        binding.rvAnswers.adapter = adapter
        binding.etType.setSimpleItems(QuestionTypeCode.entries.map { getString(it.title) }.toTypedArray())
        binding.etType.setOnItemClickListener { _, _, position, _ -> viewModel.edit { copy(type = QuestionTypeCode.entries[position]) } }
        binding.etText.doAfterTextChanged { viewModel.edit { copy(text = it.toString()) } }
        binding.etExplanation.doAfterTextChanged { viewModel.edit { copy(explanation = it.toString()) } }
        binding.etPlaceholder.doAfterTextChanged { viewModel.edit { copy(placeholder = it.toString()) } }
        binding.swCaseSensitive.setOnCheckedChangeListener { _, isChecked -> viewModel.edit { copy(caseSensitive = isChecked) } }
        binding.btnAddAnswer.setOnClickListener { showAnswerDialog(row = null) }
        binding.btnSave.setOnClickListener { viewModel.save() }

        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                launch { viewModel.state.collect(::render) }
                launch { viewModel.results.collect(::handleResult) }
            }
        }
    }

    private fun showAnswerDialog(row: AnswerRow?) =
        AnswerDialogFragment.show(childFragmentManager, isTextBox = viewModel.state.value.form.isTextBox, row = row)

    private fun render(state: QuestionEditState) {
        val form = state.form
        // Без фильтрации, иначе в раскрытом списке осталась бы только выбранная строка.
        binding.etType.setText(getString(form.type.title), false)
        binding.etText.showText(form.text)
        binding.etExplanation.showText(form.explanation)
        binding.etPlaceholder.showText(form.placeholder)
        binding.swCaseSensitive.isChecked = form.caseSensitive
        binding.textBoxGroup.isVisible = form.isTextBox
        binding.tvAnswersTitle.setText(if (form.isTextBox) R.string.accepted_title else R.string.options_title)
        binding.btnAddAnswer.setText(if (form.isTextBox) R.string.accepted_add else R.string.option_add)
        adapter.submit(form.answers)
        renderErrors(state.errors)
        binding.btnSave.isEnabled = !state.isBusy
    }

    private fun renderErrors(errors: Set<QuestionFormError>) {
        binding.tilText.error = getString(R.string.question_error_text).takeIf { QuestionFormError.TEXT in errors }
        val answersError = errors.firstNotNullOfOrNull { it.answersMessage }
        binding.tvAnswersError.isVisible = answersError != null
        binding.tvAnswersError.text = answersError?.let(::getString)
    }

    /** Текст ошибки в ответах; у ошибки в тексте вопроса своё поле. */
    @get:StringRes
    private val QuestionFormError.answersMessage: Int?
        get() = when (this) {
            QuestionFormError.TEXT -> null
            QuestionFormError.TOO_FEW_OPTIONS -> R.string.error_too_few_options
            QuestionFormError.NOT_ONE_CORRECT -> R.string.question_error_one_correct
            QuestionFormError.TOO_FEW_CORRECT -> R.string.question_error_few_correct
            QuestionFormError.NO_ACCEPTED_ANSWERS -> R.string.question_error_no_accepted
        }

    private fun handleResult(result: ChangeResult) {
        if (result == ChangeResult.DONE) {
            findNavController().popBackStack()
        } else {
            Snackbar.make(binding.root, result.failureMessage, Snackbar.LENGTH_LONG).show()
        }
    }

    override fun onDestroyView() {
        binding.rvAnswers.adapter = null
        _binding = null
        super.onDestroyView()
    }
}
