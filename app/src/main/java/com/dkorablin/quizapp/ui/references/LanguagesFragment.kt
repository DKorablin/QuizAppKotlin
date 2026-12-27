package com.dkorablin.quizapp.ui.references

import androidx.core.os.bundleOf
import androidx.fragment.app.viewModels
import androidx.navigation.fragment.findNavController
import com.dkorablin.quizapp.R

/** Экран "Языки". */
class LanguagesFragment : ReferenceListFragment() {
    override val viewModel: LanguagesViewModel by viewModels { LanguagesViewModel.Factory }

    override val texts = ReferenceTexts(
        empty = R.string.languages_empty,
        add = R.string.language_add,
        deleteTitle = R.string.language_delete_title,
        deleted = R.string.language_deleted,
        inUse = R.string.language_in_use
    )

    override fun openForm(id: Long) = findNavController().navigate(
        R.id.action_languages_to_edit,
        bundleOf(
            LanguageEditViewModel.KEY_ID to id
        )
    )
}
