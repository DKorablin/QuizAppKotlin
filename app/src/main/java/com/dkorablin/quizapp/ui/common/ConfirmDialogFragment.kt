package com.dkorablin.quizapp.ui.common

import android.app.Dialog
import android.os.Bundle
import androidx.core.os.bundleOf
import androidx.fragment.app.DialogFragment
import androidx.fragment.app.FragmentManager
import com.dkorablin.quizapp.R
import com.google.android.material.dialog.MaterialAlertDialogBuilder

/**
 * Универсальный диалог подтверждения. Результат отправляется через Fragment Result API под ключом [requestKey],
 * поэтому диалог переживает поворот экрана и не держит ссылок на вызывающий фрагмент.
 */
class ConfirmDialogFragment : DialogFragment() {
    override fun onCreateDialog(savedInstanceState: Bundle?): Dialog {
        val args = requireArguments()
        val requestKey = args.getString(ARG_REQUEST_KEY).orEmpty()
        val extras = args.getBundle(ARG_EXTRAS) ?: Bundle.EMPTY
        return MaterialAlertDialogBuilder(requireContext())
            .setTitle(args.getString(ARG_TITLE))
            .setMessage(args.getString(ARG_MESSAGE))
            .setPositiveButton(args.getString(ARG_POSITIVE)) { _, _ -> confirm(requestKey, Bundle(extras)) }
            .setNegativeButton(R.string.action_cancel, null)
            .create()
    }

    /**
     * Убирает диалог из менеджера фрагментов до отправки результата. Получатель на результат обычно уходит на другой экран,
     * и если диалог остаётся в менеджере, он воскресает при возврате назад (его вид уничтожается раньше, чем он успевает закрыться).
     */
    private fun confirm(requestKey: String, result: Bundle) {
        val manager = parentFragmentManager
        dismissNow()
        manager.setFragmentResult(requestKey, result)
    }

    companion object {
        private const val TAG = "ConfirmDialog"
        private const val ARG_REQUEST_KEY = "requestKey"
        private const val ARG_TITLE = "title"
        private const val ARG_MESSAGE = "message"
        private const val ARG_POSITIVE = "positive"
        private const val ARG_EXTRAS = "extras"

        /**
         * Показывает диалог. При нажатии на положительную кнопку вызывающий получает результат с [extras].
         * Повторный вызов при уже открытом диалоге игнорируется.
         */
        fun show(
            manager: FragmentManager,
            requestKey: String,
            title: String,
            message: String,
            positive: String,
            extras: Bundle = Bundle.EMPTY
        ) {
            if (manager.findFragmentByTag(TAG) != null) return
            ConfirmDialogFragment().apply {
                arguments = bundleOf(
                    ARG_REQUEST_KEY to requestKey,
                    ARG_TITLE to title,
                    ARG_MESSAGE to message,
                    ARG_POSITIVE to positive,
                    ARG_EXTRAS to extras
                )
            }.show(manager, TAG)
        }
    }
}
