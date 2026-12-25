package com.dkorablin.quizapp.ui.manage

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.core.os.bundleOf
import androidx.core.view.isVisible
import androidx.core.widget.doAfterTextChanged
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.navigation.fragment.findNavController
import com.dkorablin.quizapp.R
import com.dkorablin.quizapp.data.db.dao.TopicDetails
import com.dkorablin.quizapp.data.repository.ChangeResult
import com.dkorablin.quizapp.databinding.FragmentTestEditBinding
import com.dkorablin.quizapp.ui.common.failureMessage
import com.dkorablin.quizapp.ui.common.showText
import com.google.android.material.snackbar.Snackbar
import kotlinx.coroutines.launch

/** Форма теста: тема, название, описание, время, проходной балл, правила показа и переход к вопросам. */
class TestEditFragment : Fragment() {
    private var _binding: FragmentTestEditBinding? = null
    private val binding get() = checkNotNull(_binding)

    private val viewModel: TestEditViewModel by viewModels { TestEditViewModel.Factory }

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        _binding = FragmentTestEditBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        binding.etTopic.setOnItemClickListener { _, _, position, _ ->
            val topicId = viewModel.state.value.topics.getOrNull(position)?.topic?.id
            viewModel.edit { copy(topicId = topicId) }
        }
        binding.etTitle.doAfterTextChanged { viewModel.edit { copy(title = it.toString()) } }
        binding.etDescription.doAfterTextChanged { viewModel.edit { copy(description = it.toString()) } }
        binding.etTime.doAfterTextChanged { viewModel.edit { copy(timeMinutes = it.toString()) } }
        binding.etPassPercent.doAfterTextChanged { viewModel.edit { copy(passPercent = it.toString()) } }
        binding.swShuffleQuestions.setOnCheckedChangeListener { _, isChecked -> viewModel.edit { copy(shuffleQuestions = isChecked) } }
        binding.swShuffleOptions.setOnCheckedChangeListener { _, isChecked -> viewModel.edit { copy(shuffleOptions = isChecked) } }
        binding.swShowCorrect.setOnCheckedChangeListener { _, isChecked -> viewModel.edit { copy(showCorrectAnswers = isChecked) } }
        binding.btnSave.setOnClickListener { viewModel.save() }
        binding.btnQuestions.isVisible = !viewModel.isNew
        binding.tvQuestionsNote.isVisible = viewModel.isNew
        binding.btnQuestions.setOnClickListener {
            findNavController().navigate(R.id.action_test_to_questions, bundleOf(QuestionsViewModel.KEY_TEST_ID to viewModel.testId))
        }

        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                launch { viewModel.state.collect(::render) }
                launch { viewModel.results.collect(::handleResult) }
            }
        }
    }

    private fun render(state: TestEditState) {
        val form = state.form
        renderTopics(state.topics, form.topicId)
        binding.etTitle.showText(form.title)
        binding.etDescription.showText(form.description)
        binding.etTime.showText(form.timeMinutes)
        binding.etPassPercent.showText(form.passPercent)
        binding.swShuffleQuestions.isChecked = form.shuffleQuestions
        binding.swShuffleOptions.isChecked = form.shuffleOptions
        binding.swShowCorrect.isChecked = form.showCorrectAnswers
        renderErrors(state.errors)
        binding.btnSave.isEnabled = !state.isBusy
    }

    private fun renderErrors(errors: Set<TestFormError>) {
        val time = TestForm.TIME_MINUTES
        val percent = TestForm.PASS_PERCENT
        binding.tilTopic.error = getString(R.string.test_error_topic).takeIf { TestFormError.TOPIC in errors }
        binding.tilTitle.error = getString(R.string.name_error_empty).takeIf { TestFormError.TITLE in errors }
        binding.tilTime.error = getString(R.string.test_error_range, time.first, time.last).takeIf { TestFormError.TIME in errors }
        binding.tilPassPercent.error =
            getString(R.string.test_error_range, percent.first, percent.last).takeIf { TestFormError.PASS_PERCENT in errors }
    }

    private fun renderTopics(topics: List<TopicDetails>, selectedId: Long?) {
        val names = topics.map { topic -> topicTitle(topic, topics) }
        if (binding.etTopic.adapter?.count != names.size) binding.etTopic.setSimpleItems(names.toTypedArray())
        // Без фильтрации, иначе в раскрытом списке осталась бы только выбранная строка.
        binding.etTopic.setText(names.getOrNull(topics.indexOfFirst { it.topic.id == selectedId }).orEmpty(), false)
    }

    /** Одинаковые названия бывают у тем разных языков, тогда к названию добавляется язык. */
    private fun topicTitle(item: TopicDetails, all: List<TopicDetails>): String {
        val name = item.topic.name
        if (all.count { it.topic.name == name } == 1) return name
        return getString(R.string.test_topic_with_language, name, item.languageName ?: getString(R.string.topic_no_language))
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
