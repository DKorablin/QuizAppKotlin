package com.dkorablin.quizapp.ui.manage

import android.app.Dialog
import android.os.Bundle
import androidx.appcompat.app.AlertDialog
import androidx.core.os.bundleOf
import androidx.core.view.isVisible
import androidx.core.widget.doAfterTextChanged
import androidx.fragment.app.DialogFragment
import androidx.fragment.app.FragmentManager
import androidx.fragment.app.viewModels
import com.dkorablin.quizapp.R
import com.dkorablin.quizapp.databinding.DialogAnswerBinding
import com.google.android.material.dialog.MaterialAlertDialogBuilder

/**
 * Диалог "Добавить вариант ответа": текст и флажок "Правильный". Он же изменяет существующий вариант.
 *
 * У вопроса со свободным вводом флажка нет: каждый допустимый ответ правильный.
 * Ответ записывается в [QuestionEditViewModel] родительского экрана.
 */
class AnswerDialogFragment : DialogFragment() {
    private lateinit var binding: DialogAnswerBinding

    private val viewModel: QuestionEditViewModel by viewModels({ requireParentFragment() }) { QuestionEditViewModel.Factory }

    /** Индекс изменяемого ответа или `null`, если ответ новый. */
    private val index: Int? get() = requireArguments().getInt(ARG_INDEX).takeIf { it != NEW_ANSWER }

    private val isTextBox: Boolean get() = requireArguments().getBoolean(ARG_IS_TEXT_BOX)

    override fun onCreateDialog(savedInstanceState: Bundle?): Dialog {
        binding = DialogAnswerBinding.inflate(layoutInflater)
        binding.cbCorrect.isVisible = !isTextBox
        // После поворота экрана введённое восстанавливают сами поля.
        if (savedInstanceState == null) {
            binding.etAnswer.setText(requireArguments().getString(ARG_TEXT))
            binding.cbCorrect.isChecked = requireArguments().getBoolean(ARG_IS_CORRECT)
        }
        binding.etAnswer.doAfterTextChanged { binding.tilAnswer.error = null }
        return MaterialAlertDialogBuilder(requireContext())
            .setTitle(title())
            .setView(binding.root)
            .setPositiveButton(if (index == null) R.string.action_add else R.string.action_save, null)
            .setNegativeButton(R.string.action_cancel, null)
            .create()
    }

    private fun title(): Int = when {
        isTextBox -> if (index == null) R.string.accepted_add else R.string.accepted_edit
        else -> if (index == null) R.string.option_add else R.string.option_edit
    }

    override fun onStart() {
        super.onStart()
        // Обработчик задаётся здесь, а не в построителе: иначе диалог закрывался бы и при ошибке ввода.
        (requireDialog() as AlertDialog).getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener { submit() }
    }

    private fun submit() {
        val text = binding.etAnswer.text.toString().trim()
        if (text.isEmpty()) {
            binding.tilAnswer.error = getString(R.string.option_error_empty)
            return
        }
        val answer = AnswerItem(text, isCorrect = isTextBox || binding.cbCorrect.isChecked)
        viewModel.edit { withAnswer(index, answer) }
        dismiss()
    }

    companion object {
        private const val TAG = "AnswerDialog"
        private const val NEW_ANSWER = -1
        private const val ARG_INDEX = "index"
        private const val ARG_TEXT = "text"
        private const val ARG_IS_CORRECT = "isCorrect"
        private const val ARG_IS_TEXT_BOX = "isTextBox"

        /**
         * Показывает диалог. Повторный вызов при уже открытом диалоге игнорируется.
         *
         * @param row изменяемый ответ или `null`, если добавляется новый.
         * @param isTextBox ответ относится к вопросу со свободным вводом.
         */
        fun show(manager: FragmentManager, isTextBox: Boolean, row: AnswerRow? = null) {
            if (manager.findFragmentByTag(TAG) != null) return
            AnswerDialogFragment().apply {
                arguments = bundleOf(
                    ARG_INDEX to (row?.index ?: NEW_ANSWER),
                    ARG_TEXT to row?.answer?.text.orEmpty(),
                    ARG_IS_CORRECT to (row?.answer?.isCorrect ?: false),
                    ARG_IS_TEXT_BOX to isTextBox
                )
            }.showNow(manager, TAG)
        }
    }
}
