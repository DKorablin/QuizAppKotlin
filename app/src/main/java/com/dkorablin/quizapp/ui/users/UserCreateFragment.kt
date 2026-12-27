package com.dkorablin.quizapp.ui.users

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.widget.EditText
import androidx.core.widget.doAfterTextChanged
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.navigation.fragment.findNavController
import com.dkorablin.quizapp.R
import com.dkorablin.quizapp.auth.PasswordRules
import com.dkorablin.quizapp.data.db.entity.UserRole
import com.dkorablin.quizapp.data.repository.ChangeResult
import com.dkorablin.quizapp.databinding.FragmentUserCreateBinding
import com.dkorablin.quizapp.ui.common.failureMessage
import com.google.android.material.snackbar.Snackbar
import kotlinx.coroutines.launch

/** Форма создания пользователя: логин, имя, роль и начальный пароль. */
class UserCreateFragment : Fragment() {
    private var _binding: FragmentUserCreateBinding? = null
    private val binding get() = checkNotNull(_binding)

    private val viewModel: UserCreateViewModel by viewModels { UserCreateViewModel.Factory }

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        _binding = FragmentUserCreateBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        binding.etUserLogin.doAfterTextChanged { viewModel.setLogin(it.toString()) }
        binding.etFullName.doAfterTextChanged { viewModel.setFullName(it.toString()) }
        binding.etUserPassword.doAfterTextChanged { viewModel.setPassword(it.toString()) }
        binding.etUserPassword.setOnEditorActionListener { _, actionId, _ ->
            val isDone = actionId == EditorInfo.IME_ACTION_DONE
            if (isDone) viewModel.save()
            isDone
        }
        binding.etRole.setSimpleItems(UserRole.entries.map { getString(it.title) }.toTypedArray())
        binding.etRole.setOnItemClickListener { _, _, position, _ -> viewModel.setRole(UserRole.entries[position]) }
        binding.btnSave.setOnClickListener { viewModel.save() }

        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                launch { viewModel.state.collect(::render) }
                launch { viewModel.results.collect(::handleResult) }
            }
        }
    }

    private fun render(state: UserCreateState) {
        binding.etUserLogin.updateText(state.login)
        binding.etFullName.updateText(state.fullName)
        binding.etUserPassword.updateText(state.password)
        // Без фильтрации, иначе в раскрытом списке осталась бы только выбранная роль.
        binding.etRole.setText(getString(state.role.title), false)

        binding.tilUserLogin.error = when {
            UserFormError.LOGIN_INVALID in state.errors -> getString(R.string.user_error_login)
            UserFormError.LOGIN_DUPLICATE in state.errors -> getString(R.string.user_error_duplicate)
            else -> null
        }
        binding.tilFullName.error = getString(R.string.user_error_name).takeIf { UserFormError.NAME_EMPTY in state.errors }
        binding.tilUserPassword.error = getString(R.string.password_error_short, PasswordRules.MIN_LENGTH)
            .takeIf { UserFormError.PASSWORD_SHORT in state.errors }
        binding.btnSave.isEnabled = !state.isBusy
    }

    private fun EditText.updateText(value: String) {
        if (text.toString() == value) return
        setText(value)
        setSelection(length())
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
