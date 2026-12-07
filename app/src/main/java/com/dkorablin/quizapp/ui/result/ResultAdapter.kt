package com.dkorablin.quizapp.ui.result

import android.content.Context
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.dkorablin.quizapp.R
import com.dkorablin.quizapp.core.scoring.QuestionResult
import com.dkorablin.quizapp.core.scoring.QuestionStatus
import com.dkorablin.quizapp.core.scoring.TestResult
import com.dkorablin.quizapp.databinding.ItemResultHeaderBinding
import com.dkorablin.quizapp.databinding.ItemResultQuestionBinding
import com.dkorablin.quizapp.ui.common.formatElapsed

/** Элемент списка экрана результата. */
sealed interface ResultListItem {
    /** Сводка: итог, процент, счётчики, время. */
    data class Header(val result: TestResult) : ResultListItem

    /**
     * Строка вопроса со статусом.
     *
     * @property expandable разбор можно раскрыть (в тесте `showCorrectAnswers: true`).
     * @property expanded разбор сейчас раскрыт.
     */
    data class Row(val item: QuestionResult, val expandable: Boolean, val expanded: Boolean) : ResultListItem
}

/** Адаптер экрана результата: сводка сверху и список вопросов со статусами (FR-23, FR-24). */
class ResultAdapter(private val onToggle: (Int) -> Unit) : ListAdapter<ResultListItem, RecyclerView.ViewHolder>(Diff) {
    override fun getItemViewType(position: Int): Int = when (getItem(position)) {
        is ResultListItem.Header -> TYPE_HEADER
        is ResultListItem.Row -> TYPE_ROW
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder {
        val inflater = LayoutInflater.from(parent.context)
        return if (viewType == TYPE_HEADER) {
            HeaderHolder(ItemResultHeaderBinding.inflate(inflater, parent, false))
        } else {
            RowHolder(ItemResultQuestionBinding.inflate(inflater, parent, false))
        }
    }

    override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {
        when (val item = getItem(position)) {
            is ResultListItem.Header -> (holder as HeaderHolder).bind(item.result)
            is ResultListItem.Row -> (holder as RowHolder).bind(item)
        }
    }

    private class HeaderHolder(private val binding: ItemResultHeaderBinding) : RecyclerView.ViewHolder(binding.root) {
        fun bind(result: TestResult) {
            val context = binding.root.context
            binding.tvTestTitle.text = result.testTitle

            // Вердикт передаётся текстом и цветом, а не только цветом (NFR-5).
            binding.tvVerdict.setText(if (result.passed) R.string.result_passed else R.string.result_failed)
            binding.tvVerdict.setTextColor(
                ContextCompat.getColor(context, if (result.passed) R.color.quiz_success else R.color.quiz_failure)
            )
            binding.tvScore.text = context.getString(R.string.result_score, result.percentRounded, result.passPercent)
            binding.tvCorrect.text = context.getString(R.string.result_correct, result.correct)
            binding.tvIncorrect.text = context.getString(R.string.result_incorrect, result.incorrect)
            binding.tvUnanswered.text = context.getString(R.string.result_unanswered, result.unanswered)
            binding.tvElapsed.text = context.getString(R.string.result_elapsed, formatElapsed(result.elapsedMillis))
            binding.tvTimedOut.visibility = if (result.timedOut) View.VISIBLE else View.GONE
        }
    }

    private inner class RowHolder(private val binding: ItemResultQuestionBinding) : RecyclerView.ViewHolder(binding.root) {
        fun bind(row: ResultListItem.Row) {
            val context = binding.root.context
            val item = row.item
            val question = item.question

            binding.tvTitle.text = context.getString(R.string.result_item_title, question.number)
            binding.tvStatus.setText(statusText(item.status))
            binding.tvStatus.setTextColor(ContextCompat.getColor(context, statusColor(item.status)))
            binding.ivStatus.setImageResource(statusIcon(item.status))
            binding.ivStatus.setColorFilter(ContextCompat.getColor(context, statusColor(item.status)))
            binding.tvQuestion.text = question.text
            binding.tvQuestion.maxLines = if (row.expanded) Int.MAX_VALUE else QUESTION_COLLAPSED_LINES

            binding.ivExpand.visibility = if (row.expandable) View.VISIBLE else View.GONE
            binding.ivExpand.setImageResource(if (row.expanded) R.drawable.ic_expand_less else R.drawable.ic_expand_more)
            binding.ivExpand.contentDescription =
                context.getString(if (row.expanded) R.string.result_collapse else R.string.result_expand)

            val showDetails = row.expandable && row.expanded
            binding.llDetails.visibility = if (showDetails) View.VISIBLE else View.GONE
            if (showDetails) bindDetails(context, item)

            binding.root.isClickable = row.expandable
            binding.root.setOnClickListener(
                if (row.expandable) View.OnClickListener { onToggle(item.index) } else null
            )
        }

        private fun bindDetails(context: Context, item: QuestionResult) {
            val noAnswer = context.getString(R.string.result_no_answer)
            binding.tvYourAnswer.text = context.getString(
                R.string.result_details_format,
                context.getString(R.string.result_your_answer),
                formatUserAnswer(item.question, item.answer, noAnswer)
            )
            binding.tvCorrectAnswer.text = context.getString(
                R.string.result_details_format,
                context.getString(R.string.result_correct_answer),
                formatCorrectAnswer(item.question)
            )
            val explanation = item.question.explanation
            binding.tvExplanation.visibility = if (explanation.isNullOrBlank()) View.GONE else View.VISIBLE
            binding.tvExplanation.text = context.getString(
                R.string.result_details_format,
                context.getString(R.string.result_explanation),
                explanation
            )
        }
    }

    private fun statusText(status: QuestionStatus): Int = when (status) {
        QuestionStatus.CORRECT -> R.string.status_correct
        QuestionStatus.INCORRECT -> R.string.status_incorrect
        QuestionStatus.UNANSWERED -> R.string.status_unanswered
    }

    private fun statusColor(status: QuestionStatus): Int = when (status) {
        QuestionStatus.CORRECT -> R.color.quiz_success
        QuestionStatus.INCORRECT -> R.color.quiz_failure
        QuestionStatus.UNANSWERED -> R.color.quiz_neutral
    }

    private fun statusIcon(status: QuestionStatus): Int = when (status) {
        QuestionStatus.CORRECT -> R.drawable.ic_check
        QuestionStatus.INCORRECT -> R.drawable.ic_close
        QuestionStatus.UNANSWERED -> R.drawable.ic_remove
    }

    private object Diff : DiffUtil.ItemCallback<ResultListItem>() {
        override fun areItemsTheSame(oldItem: ResultListItem, newItem: ResultListItem): Boolean = when {
            oldItem is ResultListItem.Header && newItem is ResultListItem.Header -> true
            oldItem is ResultListItem.Row && newItem is ResultListItem.Row -> oldItem.item.index == newItem.item.index
            else -> false
        }

        override fun areContentsTheSame(oldItem: ResultListItem, newItem: ResultListItem): Boolean = oldItem == newItem
    }

    private companion object {
        const val TYPE_HEADER = 0
        const val TYPE_ROW = 1
        const val QUESTION_COLLAPSED_LINES = 2
    }
}
