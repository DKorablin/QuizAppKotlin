package com.dkorablin.quizapp.ui.users

import android.app.Dialog
import android.os.Bundle
import android.view.inputmethod.EditorInfo
import androidx.appcompat.app.AlertDialog
import androidx.fragment.app.DialogFragment
import androidx.fragment.app.FragmentManager
import androidx.fragment.app.viewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.dkorablin.quizapp.R
import com.dkorablin.quizapp.auth.PasswordRules
import com.dkorablin.quizapp.databinding.DialogResetPasswordBinding
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import kotlinx.coroutines.launch

/**
 * Диалог сброса пароля: администратор задаёт временный пароль.
 *
 * Состояние хранит [UserEditViewModel] родительского экрана. Когда оно пустое, диалог закрывается сам.
 */
class ResetPasswordDialogFragment : DialogFragment() {
    private lateinit var binding: DialogResetPasswordBinding

    private val viewModel: UserEditViewModel by viewModels({ requireParentFragment() }) { UserEditViewModel.Factory }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        isCancelable = false
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                viewModel.passwordReset.collect { state -> if (state == null) dismiss() else render(state) }
            }
        }
    }

    override fun onCreateDialog(savedInstanceState: Bundle?): Dialog {
        binding = DialogResetPasswordBinding.inflate(layoutInflater)
        binding.etTemporaryPassword.setOnEditorActionListener { _, actionId, _ ->
            val isDone = actionId == EditorInfo.IME_ACTION_DONE
            if (isDone) submit()
            isDone
        }
        return MaterialAlertDialogBuilder(requireContext())
            .setTitle(R.string.user_password_reset)
            .setView(binding.root)
            .setPositiveButton(R.string.action_save, null)
            .setNegativeButton(R.string.action_cancel, null)
            .create()
    }

    override fun onStart() {
        super.onStart()
        // Обработчики задаются здесь, а не в построителе: иначе диалог закрывался бы и при ошибке ввода.
        button(AlertDialog.BUTTON_POSITIVE).setOnClickListener { submit() }
        button(AlertDialog.BUTTON_NEGATIVE).setOnClickListener { viewModel.cancelPasswordReset() }
    }

    private fun submit() = viewModel.resetPassword(binding.etTemporaryPassword.text.toString())

    private fun render(state: PasswordResetState) {
        button(AlertDialog.BUTTON_POSITIVE).isEnabled = !state.isSaving
        button(AlertDialog.BUTTON_NEGATIVE).isEnabled = !state.isSaving
        binding.tilTemporaryPassword.error =
            getString(R.string.password_error_short, PasswordRules.MIN_LENGTH).takeIf { state.isTooShort }
    }

    private fun button(which: Int) = (requireDialog() as AlertDialog).getButton(which)

    companion object {
        private const val TAG = "ResetPasswordDialog"

        /** Показывает диалог. Повторный вызов при уже открытом диалоге игнорируется. */
        fun show(manager: FragmentManager) {
            if (manager.findFragmentByTag(TAG) == null) ResetPasswordDialogFragment().showNow(manager, TAG)
        }
    }
}
