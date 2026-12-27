package com.dkorablin.quizapp.ui.references

import androidx.core.os.bundleOf
import androidx.fragment.app.viewModels
import androidx.navigation.fragment.findNavController
import com.dkorablin.quizapp.R

/** Экран "Темы". */
class TopicsFragment : ReferenceListFragment() {
    override val viewModel: TopicsViewModel by viewModels { TopicsViewModel.Factory }

    override val texts = ReferenceTexts(
        empty = R.string.topics_empty,
        add = R.string.topic_add,
        deleteTitle = R.string.topic_delete_title,
        deleted = R.string.topic_deleted,
        inUse = R.string.topic_in_use
    )

    override fun openForm(id: Long) = findNavController().navigate(R.id.action_topics_to_edit, bundleOf(TopicEditViewModel.KEY_ID to id))
}
