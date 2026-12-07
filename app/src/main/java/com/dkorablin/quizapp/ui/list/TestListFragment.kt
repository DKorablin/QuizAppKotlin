package com.dkorablin.quizapp.ui.list

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.core.os.bundleOf
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.navigation.fragment.findNavController
import androidx.recyclerview.widget.LinearLayoutManager
import com.dkorablin.quizapp.R
import com.dkorablin.quizapp.databinding.FragmentTestListBinding
import com.dkorablin.quizapp.ui.common.ConfirmDialogFragment
import com.dkorablin.quizapp.ui.common.formatDuration
import kotlinx.coroutines.launch

/** Экран «Список тестов» (стартовый). */
class TestListFragment : Fragment() {
    private var _binding: FragmentTestListBinding? = null
    private val binding get() = checkNotNull(_binding)

    private val viewModel: TestListViewModel by viewModels { TestListViewModel.Factory }

    private val adapter = TestListAdapter(
        onStart = ::confirmStart,
        onToggleDescription = { viewModel.toggleDescription(it.fileName) }
    )

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        _binding = FragmentTestListBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        binding.rvTests.layoutManager = LinearLayoutManager(requireContext())
        binding.rvTests.adapter = adapter
        binding.btnRetry.setOnClickListener { viewModel.load() }

        // Диалог подтверждения старта (FR-7) отвечает через Fragment Result API и переживает поворот.
        childFragmentManager.setFragmentResultListener(REQUEST_START, viewLifecycleOwner) { _, result ->
            val fileName = result.getString(KEY_FILE_NAME).orEmpty()
            if (viewModel.startTest(fileName)) {
                findNavController().navigate(R.id.action_tests_to_run)
            }
        }

        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                viewModel.state.collect(::render)
            }
        }
    }

    private fun render(state: TestListUiState) {
        binding.progress.visibility = if (state.isLoading) View.VISIBLE else View.GONE
        binding.tvEmpty.visibility = if (state.isEmpty) View.VISIBLE else View.GONE
        binding.errorGroup.visibility = if (state.loadFailed) View.VISIBLE else View.GONE
        binding.rvTests.visibility = if (state.items.isEmpty()) View.GONE else View.VISIBLE
        adapter.submitList(state.items)
    }

    private fun confirmStart(item: TestListItem.Test) {
        ConfirmDialogFragment.show(
            manager = childFragmentManager,
            requestKey = REQUEST_START,
            title = getString(R.string.start_title),
            message = getString(R.string.start_message, requireContext().formatDuration(item.test.timeLimitSeconds)),
            positive = getString(R.string.start_confirm),
            extras = bundleOf(KEY_FILE_NAME to item.fileName)
        )
    }

    override fun onDestroyView() {
        binding.rvTests.adapter = null
        _binding = null
        super.onDestroyView()
    }

    private companion object {
        const val REQUEST_START = "start_test"
        const val KEY_FILE_NAME = "fileName"
    }
}
