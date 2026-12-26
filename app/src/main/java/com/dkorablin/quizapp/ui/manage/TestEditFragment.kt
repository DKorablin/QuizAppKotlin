package com.dkorablin.quizapp.ui.manage

import android.content.ActivityNotFoundException
import android.graphics.Rect
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.StringRes
import androidx.core.content.FileProvider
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
import com.dkorablin.quizapp.core.parsing.TestFormatError
import com.dkorablin.quizapp.data.db.dao.TopicDetails
import com.dkorablin.quizapp.data.repository.ChangeResult
import com.dkorablin.quizapp.databinding.FragmentTestEditBinding
import com.dkorablin.quizapp.ui.common.failureMessage
import com.dkorablin.quizapp.ui.common.showText
import com.dkorablin.quizapp.ui.common.toPublishMessage
import com.google.android.material.snackbar.Snackbar
import java.io.File
import kotlinx.coroutines.launch

/** Форма теста: тема, название, описание, обложка, время, проходной балл, правила показа, статус и переход к вопросам. */
class TestEditFragment : Fragment() {
    private var _binding: FragmentTestEditBinding? = null
    private val binding get() = checkNotNull(_binding)

    private val viewModel: TestEditViewModel by viewModels { TestEditViewModel.Factory }

    /** Регистрируется вместе с фрагментом: результат приходит и после пересоздания экрана. */
    private val takePicture = registerForActivityResult(ActivityResultContracts.TakePicture()) { viewModel.onPhotoResult(it) }
    private val pickImage = registerForActivityResult(ActivityResultContracts.OpenDocument()) { viewModel.onImagePicked(it) }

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
        binding.swPublished.setOnCheckedChangeListener { _, isChecked -> viewModel.setPublished(isChecked) }
        binding.btnPhoto.setOnClickListener { viewModel.preparePhoto() }
        binding.btnPick.setOnClickListener { openPicker() }
        binding.btnRemoveCover.setOnClickListener { viewModel.removeCover() }
        binding.btnSave.setOnClickListener { viewModel.save() }
        // Без вопросов тест не опубликовать, а добавить их можно только к сохранённому тесту.
        binding.swPublished.isVisible = !viewModel.isNew
        binding.btnQuestions.isVisible = !viewModel.isNew
        binding.tvQuestionsNote.isVisible = viewModel.isNew
        binding.btnQuestions.setOnClickListener {
            findNavController().navigate(R.id.action_test_to_questions, bundleOf(QuestionsViewModel.KEY_TEST_ID to viewModel.testId))
        }

        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                launch { viewModel.state.collect(::render) }
                launch { viewModel.results.collect(::handleResult) }
                launch { viewModel.photoEvents.collect(::handlePhotoEvent) }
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
        binding.swPublished.isChecked = form.isPublished
        renderErrors(state.errors)
        binding.tvPublishErrors.isVisible = state.publishErrors.isNotEmpty()
        binding.tvPublishErrors.text = publishErrorsText(state.publishErrors)
        binding.ivCover.isVisible = state.cover != null
        binding.ivCover.setImageBitmap(state.cover)
        binding.btnPhoto.setText(if (state.cover == null) R.string.cover_take else R.string.cover_retake)
        binding.btnPhoto.isEnabled = !state.isBusy
        binding.btnPick.isEnabled = !state.isBusy
        // Если файл обложки пропал, изображения нет, но ссылку на него тоже можно убрать.
        binding.btnRemoveCover.isVisible = form.photo != null || form.coverPath != null
        binding.btnRemoveCover.isEnabled = !state.isBusy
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

    /** Список ошибок по строкам. Он ограничен, иначе в большом тесте кнопка "Сохранить" ушла бы далеко вниз. */
    private fun publishErrorsText(errors: List<TestFormatError>): String = buildList {
        add(getString(R.string.test_publish_errors))
        errors.take(MAX_SHOWN_ERRORS).forEach { add(it.toPublishMessage(requireContext())) }
        if (errors.size > MAX_SHOWN_ERRORS) add(getString(R.string.test_publish_more_errors, errors.size - MAX_SHOWN_ERRORS))
    }.joinToString("\n")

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

    private fun handlePhotoEvent(event: PhotoEvent) {
        when (event) {
            is PhotoEvent.Take -> openCamera(event.file)
            PhotoEvent.Failed -> showMessage(R.string.cover_failed)
        }
    }

    private fun openCamera(file: File) {
        val context = requireContext()
        try {
            takePicture.launch(FileProvider.getUriForFile(context, "${context.packageName}.files", file))
        } catch (e: ActivityNotFoundException) {
            viewModel.onPhotoResult(isTaken = false)
            showMessage(R.string.cover_no_camera)
        }
    }

    private fun openPicker() = try {
        pickImage.launch(arrayOf("image/*"))
    } catch (e: ActivityNotFoundException) {
        showMessage(R.string.cover_no_picker)
    }

    private fun showMessage(@StringRes message: Int) = Snackbar.make(binding.root, message, Snackbar.LENGTH_LONG).show()

    private fun handleResult(result: ChangeResult) {
        when (result) {
            ChangeResult.DONE -> findNavController().popBackStack()
            ChangeResult.INVALID -> scrollToPublishErrors()
            else -> showMessage(result.failureMessage)
        }
    }

    /** Причины отказа показаны в форме: всплывающее сообщение закрыло бы кнопку перехода к вопросам. */
    private fun scrollToPublishErrors() {
        val errors = binding.tvPublishErrors
        // Размер текста известен только после разметки.
        errors.post { errors.requestRectangleOnScreen(Rect(0, 0, errors.width, errors.height)) }
    }

    override fun onDestroyView() {
        _binding = null
        super.onDestroyView()
    }

    private companion object {
        const val MAX_SHOWN_ERRORS = 10
    }
}
