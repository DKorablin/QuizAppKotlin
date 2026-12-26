package com.dkorablin.quizapp.ui.manage

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.annotation.StringRes
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.dkorablin.quizapp.R
import com.dkorablin.quizapp.data.db.dao.TestSummary
import com.dkorablin.quizapp.data.db.entity.TestStatus
import com.dkorablin.quizapp.databinding.ItemManagedTestBinding

/** Название статуса на экране. */
@get:StringRes
val TestStatus.title: Int
    get() = when (this) {
        TestStatus.DRAFT -> R.string.status_draft
        TestStatus.PUBLISHED -> R.string.status_published
    }

/**
 * Адаптер списка тестов преподавателя.
 *
 * @param onClick нажатие на строку (открывает форму).
 * @param onDelete нажатие на кнопку удаления.
 */
class ManagedTestAdapter(private val onClick: (TestSummary) -> Unit, private val onDelete: (TestSummary) -> Unit) :
    ListAdapter<TestSummary, ManagedTestAdapter.TestHolder>(Diff) {
    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): TestHolder =
        TestHolder(ItemManagedTestBinding.inflate(LayoutInflater.from(parent.context), parent, false))

    override fun onBindViewHolder(holder: TestHolder, position: Int) = holder.bind(getItem(position))

    /** Строка списка. */
    inner class TestHolder(private val binding: ItemManagedTestBinding) : RecyclerView.ViewHolder(binding.root) {
        /** Показывает тест [item]. */
        fun bind(item: TestSummary) {
            val context = binding.root.context
            binding.tvTitle.text = item.test.title
            binding.tvDetails.text = context.getString(R.string.managed_test_details, item.topicName, item.questionCount)
            binding.tvStatus.setText(item.test.status.title)
            binding.btnDelete.contentDescription = context.getString(R.string.reference_delete_description, item.test.title)
            binding.root.setOnClickListener { onClick(item) }
            binding.btnDelete.setOnClickListener { onDelete(item) }
        }
    }

    private object Diff : DiffUtil.ItemCallback<TestSummary>() {
        override fun areItemsTheSame(oldItem: TestSummary, newItem: TestSummary): Boolean = oldItem.test.id == newItem.test.id

        override fun areContentsTheSame(oldItem: TestSummary, newItem: TestSummary): Boolean = oldItem == newItem
    }
}
