package com.dkorablin.quizapp.ui.references

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.annotation.StringRes
import androidx.core.os.bundleOf
import androidx.core.view.isVisible
import androidx.fragment.app.Fragment
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.recyclerview.widget.LinearLayoutManager
import com.dkorablin.quizapp.R
import com.dkorablin.quizapp.data.repository.ChangeResult
import com.dkorablin.quizapp.databinding.FragmentReferenceListBinding
import com.dkorablin.quizapp.ui.common.ConfirmDialogFragment
import com.dkorablin.quizapp.ui.common.failureMessage
import com.google.android.material.snackbar.Snackbar
import kotlinx.coroutines.launch

/** Тексты списка справочника. */
data class ReferenceTexts(
    @field:StringRes val empty: Int,
    @field:StringRes val add: Int,
    @field:StringRes val deleteTitle: Int,
    @field:StringRes val deleted: Int,
    @field:StringRes val inUse: Int
)

/** Общая часть экранов справочников и списка вопросов: список, переход к форме и удаление с подтверждением. */
abstract class ReferenceListFragment : Fragment() {
    private var _binding: FragmentReferenceListBinding? = null
    private val binding get() = checkNotNull(_binding)

    private val adapter = ReferenceAdapter(onEdit = { openForm(it.id) }, onDelete = ::confirmDelete)

    /** ViewModel списка. */
    protected abstract val viewModel: ReferenceListViewModel

    /** Тексты экрана. */
    protected abstract val texts: ReferenceTexts

    /** Открывает форму записи [id]; 0 означает новую запись. */
    protected abstract fun openForm(id: Long)

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        _binding = FragmentReferenceListBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        binding.rvItems.layoutManager = LinearLayoutManager(requireContext())
        binding.rvItems.adapter = adapter
        binding.tvEmpty.setText(texts.empty)
        binding.btnAdd.contentDescription = getString(texts.add)
        binding.btnAdd.setOnClickListener { openForm(id = 0) }
        binding.btnRetry.setOnClickListener { viewModel.load() }
        childFragmentManager.setFragmentResultListener(REQUEST_DELETE, viewLifecycleOwner) { _, result ->
            viewModel.delete(result.getLong(KEY_ID))
        }

        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                launch { viewModel.state.collect(::render) }
                launch { viewModel.deleteResults.collect(::showResult) }
            }
        }
    }

    private fun render(state: ReferenceListState) {
        binding.progress.isVisible = state.isLoading
        binding.tvEmpty.isVisible = state.isEmpty
        binding.errorGroup.isVisible = state.loadFailed
        adapter.submitList(state.items)
    }

    private fun confirmDelete(item: ReferenceItem) {
        ConfirmDialogFragment.show(
            manager = childFragmentManager,
            requestKey = REQUEST_DELETE,
            title = getString(texts.deleteTitle),
            message = item.title,
            positive = getString(R.string.action_delete),
            extras = bundleOf(KEY_ID to item.id)
        )
    }

    private fun showResult(result: ChangeResult) {
        val message = when (result) {
            ChangeResult.DONE -> texts.deleted
            ChangeResult.IN_USE -> texts.inUse
            else -> result.failureMessage
        }
        Snackbar.make(binding.root, message, Snackbar.LENGTH_LONG).show()
    }

    override fun onDestroyView() {
        binding.rvItems.adapter = null
        _binding = null
        super.onDestroyView()
    }

    private companion object {
        const val REQUEST_DELETE = "delete_reference"
        const val KEY_ID = "id"
    }
}
