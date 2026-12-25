package com.dkorablin.quizapp.ui.references

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import androidx.core.widget.doAfterTextChanged
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.navigation.fragment.findNavController
import com.dkorablin.quizapp.R
import com.dkorablin.quizapp.data.repository.ChangeResult
import com.dkorablin.quizapp.databinding.FragmentLanguageEditBinding
import com.google.android.material.snackbar.Snackbar
import kotlinx.coroutines.launch

/** Форма добавления и редактирования языка. */
class LanguageEditFragment : Fragment() {
    private var _binding: FragmentLanguageEditBinding? = null
    private val binding get() = checkNotNull(_binding)

    private val viewModel: LanguageEditViewModel by viewModels { LanguageEditViewModel.Factory }

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        _binding = FragmentLanguageEditBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        binding.etName.doAfterTextChanged { viewModel.setName(it.toString()) }
        binding.etName.setOnEditorActionListener { _, actionId, _ ->
            val isDone = actionId == EditorInfo.IME_ACTION_DONE
            if (isDone) viewModel.save()
            isDone
        }
        binding.btnSave.setOnClickListener { viewModel.save() }

        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                launch { viewModel.state.collect(::render) }
                launch { viewModel.results.collect(::handleResult) }
            }
        }
    }

    private fun render(state: LanguageEditState) {
        if (binding.etName.text.toString() != state.name) {
            binding.etName.setText(state.name)
            binding.etName.setSelection(binding.etName.length())
        }
        binding.tilName.error = when (state.nameError) {
            NameError.EMPTY -> getString(R.string.name_error_empty)
            NameError.DUPLICATE -> getString(R.string.language_error_duplicate)
            null -> null
        }
        binding.btnSave.isEnabled = !state.isBusy
    }

    private fun handleResult(result: ChangeResult) {
        val message = when (result) {
            ChangeResult.DONE -> {
                findNavController().popBackStack()
                return
            }
            ChangeResult.NOT_FOUND -> R.string.change_not_found
            ChangeResult.DENIED -> R.string.change_denied
            ChangeResult.DUPLICATE, ChangeResult.IN_USE, ChangeResult.FAILED -> R.string.change_failed
        }
        Snackbar.make(binding.root, message, Snackbar.LENGTH_LONG).show()
    }

    override fun onDestroyView() {
        _binding = null
        super.onDestroyView()
    }
}
