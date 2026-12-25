package com.dkorablin.quizapp.ui.login

import android.app.Dialog
import android.os.Bundle
import android.view.inputmethod.EditorInfo
import androidx.annotation.StringRes
import androidx.appcompat.app.AlertDialog
import androidx.fragment.app.DialogFragment
import androidx.fragment.app.FragmentManager
import androidx.fragment.app.viewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.dkorablin.quizapp.R
import com.dkorablin.quizapp.auth.PasswordRules
import com.dkorablin.quizapp.databinding.DialogChangePasswordBinding
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import kotlinx.coroutines.launch

/**
 * Диалог обязательной смены пароля с полями ввода. Открывается поверх экрана входа.
 *
 * Состояние хранит [LoginViewModel] родительского экрана. Если смена больше не ожидается (пароль сохранён,
 * нажата "Отмена" или процесс был выгружен), диалог закрывается сам.
 */
class ChangePasswordDialogFragment : DialogFragment() {
    private lateinit var binding: DialogChangePasswordBinding

    private val viewModel: LoginViewModel by viewModels({ requireParentFragment() }) { LoginViewModel.Factory }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Случайное нажатие мимо диалога не должно стирать введённый пароль.
        isCancelable = false
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                viewModel.passwordChange.collect { state -> if (state == null) dismiss() else render(state) }
            }
        }
    }

    override fun onCreateDialog(savedInstanceState: Bundle?): Dialog {
        binding = DialogChangePasswordBinding.inflate(layoutInflater)
        binding.etRepeatPassword.setOnEditorActionListener { _, actionId, _ ->
            val isDone = actionId == EditorInfo.IME_ACTION_DONE
            if (isDone) submit()
            isDone
        }
        return MaterialAlertDialogBuilder(requireContext())
            .setTitle(R.string.password_title)
            .setView(binding.root)
            .setPositiveButton(R.string.password_save, null)
            .setNegativeButton(R.string.action_cancel, null)
            .create()
    }

    override fun onStart() {
        super.onStart()
        // Обработчики задаются здесь, а не в построителе: иначе диалог закрывался бы и при ошибке ввода.
        button(AlertDialog.BUTTON_POSITIVE).setOnClickListener { submit() }
        button(AlertDialog.BUTTON_NEGATIVE).setOnClickListener { viewModel.cancelPasswordChange() }
    }

    private fun submit() = viewModel.changePassword(binding.etNewPassword.text.toString(), binding.etRepeatPassword.text.toString())

    private fun render(state: PasswordChangeState) {
        button(AlertDialog.BUTTON_POSITIVE).isEnabled = !state.isSaving
        button(AlertDialog.BUTTON_NEGATIVE).isEnabled = !state.isSaving

        val message = state.error?.let { getString(messageOf(it), PasswordRules.MIN_LENGTH) }
        val isRepeatError = state.error == PasswordChangeError.MISMATCH
        binding.tilNewPassword.error = message.takeIf { !isRepeatError }
        binding.tilRepeatPassword.error = message.takeIf { isRepeatError }
    }

    private fun button(which: Int) = (requireDialog() as AlertDialog).getButton(which)

    @StringRes
    private fun messageOf(error: PasswordChangeError): Int = when (error) {
        PasswordChangeError.TOO_SHORT -> R.string.password_error_short
        PasswordChangeError.MISMATCH -> R.string.password_error_mismatch
        PasswordChangeError.SAME_AS_CURRENT -> R.string.password_error_same
        PasswordChangeError.FAILED -> R.string.password_error_failed
    }

    companion object {
        private const val TAG = "ChangePasswordDialog"

        /** Показывает диалог. Повторный вызов при уже открытом диалоге игнорируется. */
        fun show(manager: FragmentManager) {
            if (manager.findFragmentByTag(TAG) == null) ChangePasswordDialogFragment().showNow(manager, TAG)
        }
    }
}
