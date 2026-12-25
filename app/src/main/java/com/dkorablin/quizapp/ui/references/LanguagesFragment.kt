package com.dkorablin.quizapp.ui.references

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
import com.dkorablin.quizapp.data.repository.ChangeResult
import com.dkorablin.quizapp.databinding.FragmentReferenceListBinding
import com.dkorablin.quizapp.ui.common.ConfirmDialogFragment
import com.google.android.material.snackbar.Snackbar
import kotlinx.coroutines.launch

/** Экран "Языки": список, переход к форме и удаление с подтверждением. */
class LanguagesFragment : Fragment() {
    private var _binding: FragmentReferenceListBinding? = null
    private val binding get() = checkNotNull(_binding)

    private val viewModel: LanguagesViewModel by viewModels { LanguagesViewModel.Factory }
    private val adapter = ReferenceAdapter(onEdit = { openForm(it.id) }, onDelete = ::confirmDelete)

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        _binding = FragmentReferenceListBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        binding.rvItems.layoutManager = LinearLayoutManager(requireContext())
        binding.rvItems.adapter = adapter
        binding.tvEmpty.setText(R.string.languages_empty)
        binding.btnAdd.contentDescription = getString(R.string.language_add)
        binding.btnAdd.setOnClickListener { openForm(id = 0) }
        binding.btnRetry.setOnClickListener { viewModel.load() }
        childFragmentManager.setFragmentResultListener(REQUEST_DELETE, viewLifecycleOwner) { _, result ->
            viewModel.delete(result.getLong(KEY_ID))
        }

        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                launch { viewModel.state.collect(::render) }
                launch { viewModel.deleteResults.collect { showMessage(messageOf(it)) } }
            }
        }
    }

    private fun render(state: ReferenceListState) {
        binding.progress.isVisible = state.isLoading
        binding.tvEmpty.isVisible = state.isEmpty
        binding.errorGroup.isVisible = state.loadFailed
        adapter.submitList(state.items)
    }

    private fun openForm(id: Long) =
        findNavController().navigate(R.id.action_languages_to_edit, bundleOf(LanguageEditViewModel.KEY_ID to id))

    private fun confirmDelete(item: ReferenceItem) {
        ConfirmDialogFragment.show(
            manager = childFragmentManager,
            requestKey = REQUEST_DELETE,
            title = getString(R.string.language_delete_title),
            message = item.title,
            positive = getString(R.string.action_delete),
            extras = bundleOf(KEY_ID to item.id)
        )
    }

    private fun showMessage(@StringRes message: Int) = Snackbar.make(binding.root, message, Snackbar.LENGTH_LONG).show()

    @StringRes
    private fun messageOf(result: ChangeResult): Int = when (result) {
        ChangeResult.DONE -> R.string.language_deleted
        ChangeResult.IN_USE -> R.string.language_in_use
        ChangeResult.NOT_FOUND -> R.string.change_not_found
        ChangeResult.DENIED -> R.string.change_denied
        ChangeResult.DUPLICATE, ChangeResult.FAILED -> R.string.change_failed
    }

    override fun onDestroyView() {
        binding.rvItems.adapter = null
        _binding = null
        super.onDestroyView()
    }

    private companion object {
        const val REQUEST_DELETE = "delete_language"
        const val KEY_ID = "id"
    }
}
