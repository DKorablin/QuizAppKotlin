package com.dkorablin.quizapp.ui.manage

import androidx.core.os.bundleOf
import androidx.fragment.app.viewModels
import androidx.navigation.fragment.findNavController
import com.dkorablin.quizapp.R
import com.dkorablin.quizapp.ui.references.ReferenceListFragment
import com.dkorablin.quizapp.ui.references.ReferenceTexts

/** Экран "Вопросы": вопросы одного теста по порядку, переход к форме и удаление. */
class QuestionsFragment : ReferenceListFragment() {
    override val viewModel: QuestionsViewModel by viewModels { QuestionsViewModel.Factory }

    override val texts = ReferenceTexts(
        empty = R.string.questions_empty,
        add = R.string.question_add,
        deleteTitle = R.string.question_delete_title,
        deleted = R.string.question_deleted,
        inUse = R.string.question_in_use
    )

    override fun openForm(id: Long) {
        val testId = requireArguments().getLong(QuestionsViewModel.KEY_TEST_ID)
        findNavController().navigate(
            R.id.action_questions_to_edit,
            bundleOf(QuestionsViewModel.KEY_TEST_ID to testId, QuestionEditViewModel.KEY_ID to id)
        )
    }
}
