package com.dkorablin.quizapp.ui.manage

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.annotation.StringRes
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
import com.dkorablin.quizapp.data.db.dao.TestSummary
import com.dkorablin.quizapp.data.repository.ChangeResult
import com.dkorablin.quizapp.databinding.FragmentManagedTestsBinding
import com.dkorablin.quizapp.ui.common.ConfirmDialogFragment
import com.dkorablin.quizapp.ui.common.failureMessage
import com.google.android.material.snackbar.Snackbar
import kotlinx.coroutines.launch

/**
 * Экран "Ведение тестов": тесты со статусами, фильтр по теме, переход к форме и импорту, удаление.
 * Преподаватель видит свои тесты, администратор все.
 */
class ManagedTestsFragment : Fragment() {
    private var _binding: FragmentManagedTestsBinding? = null
    private val binding get() = checkNotNull(_binding)

    private val viewModel: ManagedTestsViewModel by viewModels { ManagedTestsViewModel.Factory }
    private val adapter = ManagedTestAdapter(onClick = { openForm(it.test.id) }, onDelete = ::confirmDelete)

    /** Темы, которые сейчас показаны в выпадающем списке. */
    private var shownTopics: List<TopicFilter>? = null

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        _binding = FragmentManagedTestsBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        shownTopics = null
        binding.rvItems.layoutManager = LinearLayoutManager(requireContext())
        binding.rvItems.adapter = adapter
        binding.btnAdd.setOnClickListener { openForm(id = 0) }
        binding.btnImport.setOnClickListener { findNavController().navigate(R.id.action_managed_to_import) }
        binding.btnRetry.setOnClickListener { viewModel.load() }
        // Первая строка списка - "Все темы".
        binding.etTopic.setOnItemClickListener { _, _, position, _ -> viewModel.setTopic(shownTopics?.getOrNull(position - 1)?.id) }
        childFragmentManager.setFragmentResultListener(REQUEST_DELETE, viewLifecycleOwner) { _, result ->
            viewModel.delete(result.getLong(KEY_ID))
        }
        parentFragmentManager.setFragmentResultListener(TestImportFragment.REQUEST_IMPORTED, viewLifecycleOwner) { _, result ->
            val isNew = result.getBoolean(TestImportFragment.KEY_IS_NEW)
            showMessage(if (isNew) R.string.import_done_new else R.string.import_done_replaced)
        }

        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                launch { viewModel.state.collect(::render) }
                launch { viewModel.deleteResults.collect(::showResult) }
            }
        }
    }

    private fun render(state: ManagedTestsState) {
        binding.progress.isVisible = state.isLoading
        binding.tvEmpty.isVisible = state.isEmpty
        binding.errorGroup.isVisible = state.loadFailed
        binding.tilTopic.isVisible = state.topics.isNotEmpty()
        renderFilter(state.topics, state.topicId)
        adapter.submitList(state.tests)
    }

    private fun renderFilter(topics: List<TopicFilter>, selectedId: Long?) {
        val allTopics = getString(R.string.filter_all_topics)
        if (shownTopics != topics) {
            shownTopics = topics
            binding.etTopic.setSimpleItems((listOf(allTopics) + topics.map { it.name }).toTypedArray())
        }
        // Без фильтрации, иначе в раскрытом списке осталась бы только выбранная строка.
        binding.etTopic.setText(topics.find { it.id == selectedId }?.name ?: allTopics, false)
    }

    /** Открывает форму теста [id]; 0 означает новый тест. */
    private fun openForm(id: Long) = findNavController().navigate(R.id.action_managed_to_edit, bundleOf(TestEditViewModel.KEY_ID to id))

    private fun confirmDelete(item: TestSummary) {
        ConfirmDialogFragment.show(
            manager = childFragmentManager,
            requestKey = REQUEST_DELETE,
            title = getString(R.string.test_delete_title),
            message = getString(R.string.test_delete_message, item.test.title),
            positive = getString(R.string.action_delete),
            extras = bundleOf(KEY_ID to item.test.id)
        )
    }

    private fun showResult(result: ChangeResult) {
        showMessage(if (result == ChangeResult.DONE) R.string.test_deleted else result.failureMessage)
    }

    private fun showMessage(@StringRes message: Int) = Snackbar.make(binding.root, message, Snackbar.LENGTH_LONG).show()

    override fun onDestroyView() {
        binding.rvItems.adapter = null
        _binding = null
        super.onDestroyView()
    }

    private companion object {
        const val REQUEST_DELETE = "delete_test"
        const val KEY_ID = "id"
    }
}
