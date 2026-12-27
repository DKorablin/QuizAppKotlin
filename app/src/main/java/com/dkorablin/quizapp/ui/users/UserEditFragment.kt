package com.dkorablin.quizapp.ui.users

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.core.view.isVisible
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.navigation.fragment.findNavController
import com.dkorablin.quizapp.R
import com.dkorablin.quizapp.data.db.entity.UserRole
import com.dkorablin.quizapp.databinding.FragmentUserEditBinding
import com.dkorablin.quizapp.ui.common.failureMessage
import com.google.android.material.snackbar.Snackbar
import kotlinx.coroutines.launch

/** Карточка пользователя: смена роли, блокировка и сброс пароля. */
class UserEditFragment : Fragment() {
    private var _binding: FragmentUserEditBinding? = null
    private val binding get() = checkNotNull(_binding)

    private val viewModel: UserEditViewModel by viewModels { UserEditViewModel.Factory }

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        _binding = FragmentUserEditBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        binding.etRole.setSimpleItems(UserRole.entries.map { getString(it.title) }.toTypedArray())
        binding.etRole.setOnItemClickListener { _, _, position, _ -> viewModel.setRole(UserRole.entries[position]) }
        binding.swBlocked.setOnCheckedChangeListener { _, isChecked -> viewModel.setBlocked(isChecked) }
        binding.btnSave.setOnClickListener { viewModel.save() }
        binding.btnResetPassword.setOnClickListener { viewModel.startPasswordReset() }

        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                launch { viewModel.state.collect(::render) }
                launch { viewModel.events.collect(::handleEvent) }
                launch {
                    viewModel.passwordReset.collect { if (it != null) ResetPasswordDialogFragment.show(childFragmentManager) }
                }
            }
        }
    }

    private fun render(state: UserEditState) {
        val canRestrict = viewModel.canRestrict
        binding.tvFullName.text = state.user?.fullName
        binding.tvUserLogin.text = state.user?.login
        // Без фильтрации, иначе в раскрытом списке осталась бы только выбранная роль.
        binding.etRole.setText(getString(state.role.title), false)
        binding.swBlocked.isChecked = state.isBlocked
        binding.tilRole.isEnabled = canRestrict
        binding.swBlocked.isEnabled = canRestrict
        binding.tvOwnAccount.isVisible = !canRestrict
        binding.btnSave.isVisible = canRestrict
        binding.btnSave.isEnabled = !state.isBusy
        binding.btnResetPassword.isEnabled = !state.isBusy
    }

    private fun handleEvent(event: UserEditEvent) {
        when (event) {
            UserEditEvent.Saved -> findNavController().popBackStack()
            UserEditEvent.PasswordReset -> showMessage(R.string.user_password_reset_done)
            is UserEditEvent.Rejected -> showMessage(event.reason.failureMessage)
        }
    }

    private fun showMessage(message: Int) = Snackbar.make(binding.root, message, Snackbar.LENGTH_LONG).show()

    override fun onDestroyView() {
        _binding = null
        super.onDestroyView()
    }
}
