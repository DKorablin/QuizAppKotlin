package com.dkorablin.quizapp.ui.manage

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.core.view.isVisible
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.dkorablin.quizapp.R
import com.dkorablin.quizapp.databinding.ItemAnswerBinding

/** Строка списка ответов: [index] - место ответа в форме. */
data class AnswerRow(val index: Int, val answer: AnswerItem)

/**
 * Адаптер вариантов ответа в форме вопроса.
 *
 * @param onClick нажатие на строку (открывает диалог).
 * @param onDelete нажатие на кнопку удаления.
 */
class AnswerAdapter(private val onClick: (AnswerRow) -> Unit, private val onDelete: (AnswerRow) -> Unit) :
    ListAdapter<AnswerRow, AnswerAdapter.AnswerHolder>(Diff) {
    /** Показывает ответы [answers]. */
    fun submit(answers: List<AnswerItem>) = submitList(answers.mapIndexed(::AnswerRow))

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): AnswerHolder =
        AnswerHolder(ItemAnswerBinding.inflate(LayoutInflater.from(parent.context), parent, false))

    override fun onBindViewHolder(holder: AnswerHolder, position: Int) = holder.bind(getItem(position))

    /** Строка списка. */
    inner class AnswerHolder(private val binding: ItemAnswerBinding) : RecyclerView.ViewHolder(binding.root) {
        /** Показывает ответ [row]. */
        fun bind(row: AnswerRow) {
            binding.tvAnswer.text = row.answer.text
            binding.tvCorrect.isVisible = row.answer.isCorrect
            binding.btnDelete.contentDescription = binding.root.context.getString(R.string.reference_delete_description, row.answer.text)
            binding.root.setOnClickListener { onClick(row) }
            binding.btnDelete.setOnClickListener { onDelete(row) }
        }
    }

    private object Diff : DiffUtil.ItemCallback<AnswerRow>() {
        override fun areItemsTheSame(oldItem: AnswerRow, newItem: AnswerRow): Boolean = oldItem.index == newItem.index

        override fun areContentsTheSame(oldItem: AnswerRow, newItem: AnswerRow): Boolean = oldItem == newItem
    }
}
