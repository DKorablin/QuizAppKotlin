package com.dkorablin.quizapp.ui.list

import android.graphics.Bitmap
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.core.os.bundleOf
import androidx.core.view.isVisible
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.navigation.fragment.findNavController
import androidx.recyclerview.widget.LinearLayoutManager
import com.dkorablin.quizapp.R
import com.dkorablin.quizapp.appContainer
import com.dkorablin.quizapp.databinding.FragmentTestListBinding
import com.dkorablin.quizapp.ui.common.ConfirmDialogFragment
import com.dkorablin.quizapp.ui.common.formatDuration
import com.google.android.material.snackbar.Snackbar
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/** Экран "Список тестов": открывается после входа. */
class TestListFragment : Fragment() {
    private var _binding: FragmentTestListBinding? = null
    private val binding get() = checkNotNull(_binding)

    private val viewModel: TestListViewModel by viewModels { TestListViewModel.Factory }

    private val adapter = TestListAdapter(
        onStart = ::confirmStart,
        onToggleDescription = { viewModel.toggleDescription(it.id) },
        loadCover = ::loadCover
    )

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        _binding = FragmentTestListBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        binding.rvTests.layoutManager = LinearLayoutManager(requireContext())
        binding.rvTests.adapter = adapter
        binding.btnRetry.setOnClickListener { viewModel.load() }
        binding.btnManage.isVisible = viewModel.canManageTests
        binding.btnManage.setOnClickListener { findNavController().navigate(R.id.action_tests_to_managed) }

        // Диалог подтверждения старта отвечает через Fragment Result API и переживает поворот.
        childFragmentManager.setFragmentResultListener(REQUEST_START, viewLifecycleOwner) { _, result ->
            viewModel.startTest(result.getLong(KEY_TEST_ID))
        }

        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                launch { viewModel.state.collect(::render) }
                launch { viewModel.events.collect(::handleEvent) }
            }
        }
    }

    private fun loadCover(path: String, onLoaded: (Bitmap?) -> Unit): Job = viewLifecycleOwner.lifecycleScope.launch {
        val covers = appContainer.coverStorage
        onLoaded(covers.load(covers.find(path), COVER_SIZE))
    }

    private fun render(state: TestListUiState) {
        binding.progress.visibility = if (state.isLoading) View.VISIBLE else View.GONE
        binding.tvEmpty.visibility = if (state.isEmpty) View.VISIBLE else View.GONE
        binding.errorGroup.visibility = if (state.loadFailed) View.VISIBLE else View.GONE
        binding.rvTests.visibility = if (state.items.isEmpty()) View.GONE else View.VISIBLE
        adapter.submitList(state.items)
    }

    private fun handleEvent(event: TestListEvent) {
        when (event) {
            TestListEvent.OpenRun -> findNavController().navigate(R.id.action_tests_to_run)
            TestListEvent.StartFailed -> Snackbar.make(binding.root, R.string.start_failed, Snackbar.LENGTH_LONG).show()
        }
    }

    private fun confirmStart(item: TestListItem) {
        ConfirmDialogFragment.show(
            manager = childFragmentManager,
            requestKey = REQUEST_START,
            title = getString(R.string.start_title),
            message = getString(R.string.start_message, requireContext().formatDuration(item.summary.test.timeLimitSeconds)),
            positive = getString(R.string.start_confirm),
            extras = bundleOf(KEY_TEST_ID to item.id)
        )
    }

    override fun onDestroyView() {
        binding.rvTests.adapter = null
        _binding = null
        super.onDestroyView()
    }

    private companion object {
        const val REQUEST_START = "start_test"
        const val KEY_TEST_ID = "testId"

        /** Размер обложки в карточке в пикселях. */
        const val COVER_SIZE = 1024
    }
}
