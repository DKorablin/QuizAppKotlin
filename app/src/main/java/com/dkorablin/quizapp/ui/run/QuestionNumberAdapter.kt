package com.dkorablin.quizapp.ui.run

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.core.widget.TextViewCompat
import androidx.recyclerview.widget.RecyclerView
import com.dkorablin.quizapp.R
import com.dkorablin.quizapp.databinding.ItemQuestionNumberBinding

/**
 * Горизонтальная панель номеров вопросов (FR-9).
 *
 * Статус «отвечен» передаётся заливкой и галочкой, «не отвечен» — контуром без заливки,
 * текущий вопрос — рамкой. Статус дублируется описанием для TalkBack, а не только цветом (NFR-5).
 */
class QuestionNumberAdapter(private val onClick: (Int) -> Unit) : RecyclerView.Adapter<QuestionNumberAdapter.Holder>() {
    private var answered: List<Boolean> = emptyList()
    private var current: Int = -1

    /** Обновляет панель, перерисовывая только изменившиеся номера. */
    fun submit(progress: RunProgress) {
        val oldAnswered = answered
        val oldCurrent = current
        answered = progress.answered
        current = progress.currentIndex

        if (oldAnswered.size != answered.size) {
            @Suppress("NotifyDataSetChanged")
            notifyDataSetChanged()
            return
        }
        for (index in answered.indices) {
            if (answered[index] != oldAnswered[index]) notifyItemChanged(index)
        }
        if (oldCurrent != current) {
            if (oldCurrent in answered.indices) notifyItemChanged(oldCurrent)
            notifyItemChanged(current)
        }
    }

    override fun getItemCount(): Int = answered.size

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): Holder =
        Holder(ItemQuestionNumberBinding.inflate(LayoutInflater.from(parent.context), parent, false))

    override fun onBindViewHolder(holder: Holder, position: Int) = holder.bind(position)

    inner class Holder(private val binding: ItemQuestionNumberBinding) : RecyclerView.ViewHolder(binding.root) {
        init {
            binding.root.setOnClickListener {
                val position = bindingAdapterPosition
                if (position != RecyclerView.NO_POSITION) onClick(position)
            }
        }

        fun bind(position: Int) {
            val view = binding.root
            val isAnswered = answered[position]
            val isCurrent = position == current
            view.text = view.context.getString(R.string.number_label, position + 1)
            view.isActivated = isAnswered
            view.isSelected = isCurrent
            view.setCompoundDrawablesRelativeWithIntrinsicBounds(0, 0, if (isAnswered) R.drawable.ic_check else 0, 0)
            TextViewCompat.setCompoundDrawableTintList(view, view.textColors)

            val description = view.context.getString(
                if (isAnswered) R.string.number_answered else R.string.number_unanswered,
                position + 1
            )
            view.contentDescription = if (isCurrent) view.context.getString(R.string.number_current_suffix, description) else description
        }
    }
}
