package com.dkorablin.quizapp.ui.login

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import androidx.annotation.StringRes
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.isInvisible
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.navigation.fragment.findNavController
import com.dkorablin.quizapp.R
import com.dkorablin.quizapp.databinding.FragmentLoginBinding
import kotlinx.coroutines.launch

/** Экран "Вход" (стартовый): логин и пароль. */
class LoginFragment : Fragment() {
    private var _binding: FragmentLoginBinding? = null
    private val binding get() = checkNotNull(_binding)

    private val viewModel: LoginViewModel by viewModels { LoginViewModel.Factory }

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        _binding = FragmentLoginBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        binding.btnLogin.setOnClickListener { submit() }
        binding.etPassword.setOnEditorActionListener { _, actionId, _ ->
            val isDone = actionId == EditorInfo.IME_ACTION_DONE
            if (isDone) submit()
            isDone
        }
        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                launch { viewModel.state.collect(::render) }
                launch {
                    viewModel.passwordChange.collect { if (it != null) ChangePasswordDialogFragment.show(childFragmentManager) }
                }
                launch { viewModel.loggedIn.collect { findNavController().navigate(R.id.action_login_to_tests) } }
            }
        }
    }

    private fun submit() {
        WindowCompat.getInsetsController(requireActivity().window, binding.root).hide(WindowInsetsCompat.Type.ime())
        viewModel.login(binding.etLogin.text.toString(), binding.etPassword.text.toString())
    }

    private fun render(state: LoginUiState) {
        binding.progress.isInvisible = !state.isLoading
        binding.btnLogin.isEnabled = !state.isLoading

        val message = state.error?.let { getString(messageOf(it)) }
        val isLoginError = state.error == LoginError.EMPTY_LOGIN
        binding.tilLogin.error = message.takeIf { isLoginError }
        binding.tilPassword.error = message.takeIf { !isLoginError }
    }

    @StringRes
    private fun messageOf(error: LoginError): Int = when (error) {
        LoginError.EMPTY_LOGIN -> R.string.login_error_empty_login
        LoginError.EMPTY_PASSWORD -> R.string.login_error_empty_password
        LoginError.WRONG_CREDENTIALS -> R.string.login_error_wrong
        LoginError.BLOCKED -> R.string.login_error_blocked
        LoginError.FAILED -> R.string.login_error_failed
    }

    override fun onDestroyView() {
        _binding = null
        super.onDestroyView()
    }
}
