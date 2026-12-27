package com.dkorablin.quizapp.ui.references

import android.content.Context
import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.core.view.isVisible
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.dkorablin.quizapp.R
import com.dkorablin.quizapp.data.db.entity.QuestionTypeCode
import com.dkorablin.quizapp.databinding.ItemReferenceBinding
import com.dkorablin.quizapp.ui.manage.title

/** Подробности темы: язык ([languageName] равен `null`, если тема без языка) и количество тестов. */
data class TopicInfo(val languageName: String?, val testCount: Int)

/** Подробности вопроса: тип и количество вариантов или допустимых ответов. */
data class QuestionInfo(val type: QuestionTypeCode, val answerCount: Int)

/** Строка справочника. [topic] заполнен только у тем, [question] только у вопросов теста. */
data class ReferenceItem(val id: Long, val title: String, val topic: TopicInfo? = null, val question: QuestionInfo? = null)

/**
 * Адаптер списка справочника.
 *
 * @param onEdit нажатие на строку (открывает форму).
 * @param onDelete нажатие на кнопку удаления.
 */
class ReferenceAdapter(private val onEdit: (ReferenceItem) -> Unit, private val onDelete: (ReferenceItem) -> Unit) :
    ListAdapter<ReferenceItem, ReferenceAdapter.ItemHolder>(Diff) {
    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ItemHolder =
        ItemHolder(ItemReferenceBinding.inflate(LayoutInflater.from(parent.context), parent, false))

    override fun onBindViewHolder(holder: ItemHolder, position: Int) = holder.bind(getItem(position))

    /** Строка списка. */
    inner class ItemHolder(private val binding: ItemReferenceBinding) : RecyclerView.ViewHolder(binding.root) {
        /** Показывает [item]. */
        fun bind(item: ReferenceItem) {
            val context = binding.root.context
            binding.tvTitle.text = item.title
            val details = item.topic?.format(context) ?: item.question?.format(context)
            binding.tvDetails.isVisible = details != null
            binding.tvDetails.text = details
            binding.btnDelete.contentDescription = context.getString(R.string.reference_delete_description, item.title)
            binding.root.setOnClickListener { onEdit(item) }
            binding.btnDelete.setOnClickListener { onDelete(item) }
        }

        private fun TopicInfo.format(context: Context): String =
            context.getString(R.string.topic_details, languageName ?: context.getString(R.string.topic_no_language), testCount)

        private fun QuestionInfo.format(context: Context): String {
            val format = if (type == QuestionTypeCode.TEXT_BOX) R.string.question_details_text else R.string.question_details
            return context.getString(format, context.getString(type.title), answerCount)
        }
    }

    private object Diff : DiffUtil.ItemCallback<ReferenceItem>() {
        override fun areItemsTheSame(oldItem: ReferenceItem, newItem: ReferenceItem): Boolean = oldItem.id == newItem.id

        override fun areContentsTheSame(oldItem: ReferenceItem, newItem: ReferenceItem): Boolean = oldItem == newItem
    }
}
