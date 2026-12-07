package com.dkorablin.quizapp.ui.result

import android.content.ActivityNotFoundException
import android.content.Intent
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Toast
import androidx.activity.addCallback
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.navigation.fragment.findNavController
import androidx.recyclerview.widget.LinearLayoutManager
import com.dkorablin.quizapp.R
import com.dkorablin.quizapp.core.scoring.TestResult
import com.dkorablin.quizapp.databinding.FragmentResultBinding
import com.dkorablin.quizapp.ui.error.ErrorArgs
import kotlinx.coroutines.launch

/**
 * Экран «Результат»: итог, счётчики, время и разбор вопросов (FR-23…FR-25).
 *
 * Любой выход с экрана (обе кнопки и системная «Назад») уничтожает сессию и результат.
 * Вернуться на экран теста отсюда нельзя.
 */
class ResultFragment : Fragment() {
    private var _binding: FragmentResultBinding? = null
    private val binding get() = checkNotNull(_binding)

    private val viewModel: ResultViewModel by viewModels { ResultViewModel.Factory }
    private val adapter = ResultAdapter { viewModel.toggle(it) }

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        _binding = FragmentResultBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        when (val outcome = viewModel.outcome) {
            ResultOutcome.NoSession -> view.post { findNavController().popBackStack(R.id.testsFragment, false) }
            ResultOutcome.Failed -> view.post { openError() }
            is ResultOutcome.Ready -> showResult(outcome.result)
        }
    }

    private fun showResult(result: TestResult) {
        binding.rvResult.layoutManager = LinearLayoutManager(requireContext())
        binding.rvResult.adapter = adapter

        binding.btnToList.setOnClickListener { leaveToList() }
        binding.btnShare.setOnClickListener { shareResult(result) }
        binding.btnRetry.setOnClickListener {
            if (viewModel.restart()) {
                findNavController().navigate(R.id.action_result_to_run)
            } else {
                leaveToList()
            }
        }
        // Системная «Назад» ведёт к списку и тоже уничтожает результат.
        requireActivity().onBackPressedDispatcher.addCallback(viewLifecycleOwner) { leaveToList() }

        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                viewModel.expanded.collect { expanded -> adapter.submitList(buildItems(result, expanded)) }
            }
        }
    }

    private fun buildItems(result: TestResult, expanded: Set<Int>): List<ResultListItem> {
        val rows = result.items.map { ResultListItem.Row(it, result.showCorrectAnswers, it.index in expanded) }
        return listOf<ResultListItem>(ResultListItem.Header(result)) + rows
    }

    /** Отправляет текст результата в выбранное приложение. */
    private fun shareResult(result: TestResult) {
        val context = requireContext()
        val send = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, result.shareSubject(context))
            putExtra(Intent.EXTRA_TEXT, result.shareText(context))
        }
        try {
            startActivity(Intent.createChooser(send, getString(R.string.result_share_chooser)))
        } catch (e: ActivityNotFoundException) {
            Toast.makeText(context, R.string.result_share_no_app, Toast.LENGTH_SHORT).show()
        }
    }

    private fun leaveToList() {
        viewModel.leave()
        findNavController().popBackStack(R.id.testsFragment, false)
    }

    private fun openError() {
        viewModel.leave()
        findNavController().navigate(R.id.action_global_error, ErrorArgs.of(getString(R.string.error_generic)))
    }

    override fun onDestroyView() {
        _binding?.rvResult?.adapter = null
        _binding = null
        super.onDestroyView()
    }
}