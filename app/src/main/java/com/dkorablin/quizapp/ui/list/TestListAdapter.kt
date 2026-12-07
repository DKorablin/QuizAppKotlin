package com.dkorablin.quizapp.ui.list

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.dkorablin.quizapp.R
import com.dkorablin.quizapp.databinding.ItemTestBinding
import com.dkorablin.quizapp.databinding.ItemTestCorruptedBinding
import com.dkorablin.quizapp.ui.common.formatDuration
import com.dkorablin.quizapp.ui.common.toMessage

/**
 * Адаптер списка тестов с двумя типами карточек: обычная и повреждённая (неактивная).
 *
 * @param onStart нажатие на карточку (открывает диалог подтверждения старта, FR-7).
 * @param onToggleDescription нажатие на описание (разворачивает или сворачивает, FR-2).
 */
class TestListAdapter(private val onStart: (TestListItem.Test) -> Unit, private val onToggleDescription: (TestListItem.Test) -> Unit) :
    ListAdapter<TestListItem, RecyclerView.ViewHolder>(Diff) {
    override fun getItemViewType(position: Int): Int = when (getItem(position)) {
        is TestListItem.Test -> TYPE_TEST
        is TestListItem.Corrupted -> TYPE_CORRUPTED
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder {
        val inflater = LayoutInflater.from(parent.context)
        return if (viewType == TYPE_TEST) {
            TestHolder(ItemTestBinding.inflate(inflater, parent, false))
        } else {
            CorruptedHolder(ItemTestCorruptedBinding.inflate(inflater, parent, false))
        }
    }

    override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {
        when (val item = getItem(position)) {
            is TestListItem.Test -> (holder as TestHolder).bind(item)
            is TestListItem.Corrupted -> (holder as CorruptedHolder).bind(item)
        }
    }

    private inner class TestHolder(private val binding: ItemTestBinding) : RecyclerView.ViewHolder(binding.root) {
        fun bind(item: TestListItem.Test) {
            val context = binding.root.context
            val test = item.test
            binding.tvTitle.text = test.title
            binding.tvMeta.text = context.getString(
                R.string.test_meta,
                test.questionCount,
                context.formatDuration(test.timeLimitSeconds),
                test.passPercent
            )

            val description = test.description
            binding.tvDescription.visibility = if (description.isNullOrBlank()) View.GONE else View.VISIBLE
            binding.tvDescription.text = description
            binding.tvDescription.maxLines = if (item.expanded) Int.MAX_VALUE else DESCRIPTION_COLLAPSED_LINES
            binding.tvDescription.contentDescription = description?.let { "${context.getString(R.string.test_description_toggle)}. $it" }

            binding.root.setOnClickListener { onStart(item) }
            binding.tvDescription.setOnClickListener { onToggleDescription(item) }
        }
    }

    private class CorruptedHolder(private val binding: ItemTestCorruptedBinding) : RecyclerView.ViewHolder(binding.root) {
        fun bind(item: TestListItem.Corrupted) {
            val context = binding.root.context
            binding.tvDetails.text = context.getString(R.string.test_corrupted_details, item.fileName, item.error.toMessage(context))
        }
    }

    private object Diff : DiffUtil.ItemCallback<TestListItem>() {
        override fun areItemsTheSame(oldItem: TestListItem, newItem: TestListItem): Boolean = oldItem.key == newItem.key

        override fun areContentsTheSame(oldItem: TestListItem, newItem: TestListItem): Boolean = oldItem == newItem
    }

    private companion object {
        const val TYPE_TEST = 0
        const val TYPE_CORRUPTED = 1
        const val DESCRIPTION_COLLAPSED_LINES = 3
    }
}
