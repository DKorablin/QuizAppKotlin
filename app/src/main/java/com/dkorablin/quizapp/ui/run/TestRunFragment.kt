package com.dkorablin.quizapp.ui.run

import android.graphics.Typeface
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.activity.addCallback
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.navigation.fragment.findNavController
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.viewpager2.widget.ViewPager2
import com.dkorablin.quizapp.R
import com.dkorablin.quizapp.appContainer
import com.dkorablin.quizapp.databinding.FragmentTestRunBinding
import com.dkorablin.quizapp.ui.common.ConfirmDialogFragment
import com.dkorablin.quizapp.ui.common.formatClock
import com.google.android.material.color.MaterialColors
import kotlin.math.abs
import kotlinx.coroutines.launch

/**
 * Экран «Прохождение теста»: один вопрос на экране, панель номеров, таймер, кнопки навигации (FR-8…FR-15).
 *
 * Состояние живёт в [TestRunViewModel] и сессии, поэтому поворот экрана ничего не сбрасывает (FR-15).
 */
@Suppress("TooManyFunctions") // экран — единая точка связи вью, диалогов и жизненного цикла; логика вынесена в ViewModel
class TestRunFragment :
    Fragment(),
    QuestionPagerAdapter.Callbacks {
    private var _binding: FragmentTestRunBinding? = null
    private val binding get() = checkNotNull(_binding)

    private val viewModel: TestRunViewModel by viewModels { TestRunViewModel.Factory }
    private var sessionMissing = false

    private val numberAdapter = QuestionNumberAdapter { viewModel.goTo(it) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // После выгрузки процесса сессия не восстанавливается (FR-26): вернёмся к списку.
        sessionMissing = appContainer.sessionHolder.current == null
    }

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        _binding = FragmentTestRunBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        if (sessionMissing) {
            view.post { findNavController().popBackStack(R.id.testsFragment, false) }
            return
        }
        view.keepScreenOn = true // FR-15: экран не гаснет во время теста.

        binding.tvTestTitle.text = viewModel.testTitle
        setupPager()
        setupNumbers()
        setupButtons()
        setupDialogResults()
        setupBackHandling()
        collectState()
    }

    private fun setupPager() {
        binding.viewPager.adapter = QuestionPagerAdapter(viewModel.questions, viewModel::answerAt, this)
        binding.viewPager.registerOnPageChangeCallback(object : ViewPager2.OnPageChangeCallback() {
            override fun onPageSelected(position: Int) {
                hideKeyboard()
                viewModel.goTo(position)
            }
        })
        binding.viewPager.setCurrentItem(viewModel.progress.value.currentIndex, false)
    }

    private fun setupNumbers() {
        binding.rvNumbers.layoutManager = LinearLayoutManager(requireContext(), LinearLayoutManager.HORIZONTAL, false)
        binding.rvNumbers.adapter = numberAdapter
    }

    private fun setupButtons() {
        binding.btnPrev.setOnClickListener { viewModel.previous() }
        binding.btnNext.setOnClickListener {
            // На последнем вопросе «Далее» заменяется на «Завершить» (FR-12).
            if (viewModel.progress.value.isLast) requestFinish() else viewModel.next()
        }
        binding.btnFinishTest.setOnClickListener { requestFinish() }
    }

    private fun setupDialogResults() {
        childFragmentManager.setFragmentResultListener(REQUEST_FINISH, viewLifecycleOwner) { _, _ -> viewModel.finish() }
        childFragmentManager.setFragmentResultListener(REQUEST_ABORT, viewLifecycleOwner) { _, _ ->
            viewModel.abort()
            findNavController().popBackStack(R.id.testsFragment, false)
        }
    }

    /** FR-14: на втором и следующих вопросах «Назад» ведёт к предыдущему вопросу, на первом спрашивает о прерывании. */
    private fun setupBackHandling() {
        requireActivity().onBackPressedDispatcher.addCallback(viewLifecycleOwner) {
            if (viewModel.progress.value.currentIndex > 0) viewModel.previous() else requestAbort()
        }
    }

    private fun collectState() {
        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                launch { viewModel.progress.collect(::renderProgress) }
                launch { viewModel.timer.collect(::renderTimer) }
                launch { viewModel.events.collect(::handleEvent) }
                // При каждом возврате в приложение срок проверяется сразу (FR-17).
                launch { viewModel.runTicker() }
            }
        }
    }

    private fun renderProgress(progress: RunProgress) {
        binding.tvQuestionCounter.text = getString(R.string.run_question_counter, progress.currentIndex + 1, progress.answered.size)
        numberAdapter.submit(progress)
        binding.rvNumbers.smoothScrollToPosition(progress.currentIndex)

        binding.btnPrev.isEnabled = progress.currentIndex > 0
        binding.btnNext.setText(if (progress.isLast) R.string.run_finish else R.string.run_next)

        val pagerPosition = binding.viewPager.currentItem
        if (pagerPosition != progress.currentIndex) {
            binding.viewPager.setCurrentItem(progress.currentIndex, abs(pagerPosition - progress.currentIndex) == 1)
        }
    }

    private fun renderTimer(timer: RunTimer) {
        val text = formatClock(timer.remainingSeconds)
        binding.tvTimer.text = text
        binding.tvTimer.contentDescription = getString(R.string.run_timer_description, text)
        // Предупреждение передаётся не только цветом, но и жирным начертанием (NFR-5).
        if (timer.isWarning) {
            binding.tvTimer.setTextColor(ContextCompat.getColor(requireContext(), R.color.quiz_timer_warning))
            binding.tvTimer.setTypeface(null, Typeface.BOLD)
        } else {
            binding.tvTimer.setTextColor(MaterialColors.getColor(binding.tvTimer, com.google.android.material.R.attr.colorOnSurface))
            binding.tvTimer.setTypeface(null, Typeface.NORMAL)
        }
    }

    private fun handleEvent(event: RunEvent) {
        when (event) {
            RunEvent.OpenResult -> {
                val navController = findNavController()
                if (navController.currentDestination?.id == R.id.runFragment) {
                    navController.navigate(R.id.action_run_to_result)
                }
            }
        }
    }

    private fun requestFinish() {
        val unanswered = viewModel.unansweredCount()
        val message = if (unanswered > 0) {
            resources.getQuantityString(R.plurals.finish_message_unanswered, unanswered, unanswered)
        } else {
            getString(R.string.finish_message_all_answered)
        }
        ConfirmDialogFragment.show(
            manager = childFragmentManager,
            requestKey = REQUEST_FINISH,
            title = getString(R.string.finish_title),
            message = message,
            positive = getString(R.string.finish_confirm)
        )
    }

    private fun requestAbort() {
        ConfirmDialogFragment.show(
            manager = childFragmentManager,
            requestKey = REQUEST_ABORT,
            title = getString(R.string.abort_title),
            message = getString(R.string.abort_message),
            positive = getString(R.string.abort_confirm)
        )
    }

    private fun hideKeyboard() {
        val currentBinding = _binding ?: return
        currentBinding.root.findFocus()?.clearFocus()
        WindowCompat.getInsetsController(requireActivity().window, currentBinding.root).hide(WindowInsetsCompat.Type.ime())
    }

    override fun onSingleSelected(index: Int, optionNumber: Int) = viewModel.selectSingle(index, optionNumber)

    override fun onOptionToggled(index: Int, optionNumber: Int, checked: Boolean) = viewModel.toggleOption(index, optionNumber, checked)

    override fun onTextChanged(index: Int, text: String) = viewModel.setText(index, text)

    override fun onCleared(index: Int) = viewModel.clearAnswer(index)

    override fun onDestroyView() {
        _binding?.viewPager?.adapter = null
        _binding?.rvNumbers?.adapter = null
        _binding = null
        super.onDestroyView()
    }

    private companion object {
        const val REQUEST_FINISH = "finish_test"
        const val REQUEST_ABORT = "abort_test"
    }
}
