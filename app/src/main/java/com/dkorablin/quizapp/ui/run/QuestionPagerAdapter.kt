package com.dkorablin.quizapp.ui.run

import android.text.Editable
import android.text.TextWatcher
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.CompoundButton
import android.widget.RadioButton
import androidx.recyclerview.widget.RecyclerView
import com.dkorablin.quizapp.R
import com.dkorablin.quizapp.core.model.Answer
import com.dkorablin.quizapp.core.model.MultipleChoice
import com.dkorablin.quizapp.core.model.Question
import com.dkorablin.quizapp.core.model.QuizOption
import com.dkorablin.quizapp.core.model.SingleChoice
import com.dkorablin.quizapp.core.model.TextAnswer
import com.dkorablin.quizapp.databinding.ItemQuestionMultipleBinding
import com.dkorablin.quizapp.databinding.ItemQuestionSingleBinding
import com.dkorablin.quizapp.databinding.ItemQuestionTextBinding

/**
 * Страницы вопросов для `ViewPager2`. Элемент ввода выбирается по типу вопроса (FR-10):
 * радиокнопки, флажки или поле ввода. Ответы берутся из сессии при каждой привязке страницы,
 * поэтому при возврате к вопросу ответ восстанавливается (FR-11).
 */
class QuestionPagerAdapter(
    private val questions: List<Question>,
    private val answerProvider: (Int) -> Answer?,
    private val callbacks: Callbacks
) : RecyclerView.Adapter<RecyclerView.ViewHolder>() {
    /** Действия пользователя над ответами. Позиция — номер вопроса в сессии (с 0). */
    interface Callbacks {
        /** Выбран вариант в radioBox. */
        fun onSingleSelected(index: Int, optionNumber: Int)

        /** Флажок в checkBox переключён. */
        fun onOptionToggled(index: Int, optionNumber: Int, checked: Boolean)

        /** Изменён текст в textBox. */
        fun onTextChanged(index: Int, text: String)

        /** Ответ radioBox очищен кнопкой. */
        fun onCleared(index: Int)
    }

    override fun getItemCount(): Int = questions.size

    override fun getItemViewType(position: Int): Int = when (questions[position]) {
        is SingleChoice -> TYPE_SINGLE
        is MultipleChoice -> TYPE_MULTIPLE
        is TextAnswer -> TYPE_TEXT
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder {
        val inflater = LayoutInflater.from(parent.context)
        return when (viewType) {
            TYPE_SINGLE -> SingleHolder(ItemQuestionSingleBinding.inflate(inflater, parent, false))
            TYPE_MULTIPLE -> MultipleHolder(ItemQuestionMultipleBinding.inflate(inflater, parent, false))
            else -> TextHolder(ItemQuestionTextBinding.inflate(inflater, parent, false))
        }
    }

    override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {
        when (val question = questions[position]) {
            is SingleChoice -> (holder as SingleHolder).bind(position, question)
            is MultipleChoice -> (holder as MultipleHolder).bind(position, question)
            is TextAnswer -> (holder as TextHolder).bind(position, question)
        }
    }

    private fun selectedNumbers(index: Int): Set<Int> = (answerProvider(index) as? Answer.Choice)?.optionNumbers.orEmpty()

    /** radioBox: группа радиокнопок и кнопка «Очистить ответ». */
    private inner class SingleHolder(private val binding: ItemQuestionSingleBinding) : RecyclerView.ViewHolder(binding.root) {
        fun bind(index: Int, question: SingleChoice) {
            val group = binding.rgOptions
            group.setOnCheckedChangeListener(null)
            group.removeAllViews()

            binding.tvQuestion.text = question.text
            val selected = selectedNumbers(index)
            val inflater = LayoutInflater.from(group.context)
            for (option in question.options) {
                val button = inflater.inflate(R.layout.view_option_radio, group, false) as RadioButton
                button.id = View.generateViewId()
                button.tag = option.number
                button.text = option.text
                group.addView(button)
                button.isChecked = option.number in selected
            }
            binding.btnClear.isEnabled = selected.isNotEmpty()

            group.setOnCheckedChangeListener { radioGroup, checkedId ->
                val number = radioGroup.findViewById<View>(checkedId)?.tag as? Int
                val position = bindingAdapterPosition
                if (number != null && position != RecyclerView.NO_POSITION) {
                    binding.btnClear.isEnabled = true
                    callbacks.onSingleSelected(position, number)
                }
            }
            binding.btnClear.setOnClickListener {
                group.clearCheck()
                binding.btnClear.isEnabled = false
                val position = bindingAdapterPosition
                if (position != RecyclerView.NO_POSITION) callbacks.onCleared(position)
            }
        }
    }

    /** checkBox: список флажков. Количество правильных ответов не подсказывается. */
    private inner class MultipleHolder(private val binding: ItemQuestionMultipleBinding) : RecyclerView.ViewHolder(binding.root) {
        fun bind(index: Int, question: MultipleChoice) {
            binding.tvQuestion.text = question.text
            val container = binding.llOptions
            container.removeAllViews()

            val selected = selectedNumbers(index)
            val inflater = LayoutInflater.from(container.context)
            for (option in question.options) {
                container.addView(createCheckBox(inflater, container, option, option.number in selected))
            }
        }

        private fun createCheckBox(inflater: LayoutInflater, parent: ViewGroup, option: QuizOption, checked: Boolean): View {
            val box = inflater.inflate(R.layout.view_option_check, parent, false) as CompoundButton
            box.text = option.text
            box.isChecked = checked
            box.setOnCheckedChangeListener { _, isChecked ->
                val position = bindingAdapterPosition
                if (position != RecyclerView.NO_POSITION) callbacks.onOptionToggled(position, option.number, isChecked)
            }
            return box
        }
    }

    /** textBox: поле ввода до 500 символов; `placeholder` показывается в пустом поле. */
    private inner class TextHolder(private val binding: ItemQuestionTextBinding) : RecyclerView.ViewHolder(binding.root) {
        private val watcher = object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit

            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) = Unit

            override fun afterTextChanged(s: Editable?) {
                val position = bindingAdapterPosition
                if (position != RecyclerView.NO_POSITION) callbacks.onTextChanged(position, s?.toString().orEmpty())
            }
        }

        fun bind(index: Int, question: TextAnswer) {
            binding.tvQuestion.text = question.text
            binding.tilAnswer.hint = question.placeholder?.takeIf { it.isNotBlank() }
                ?: binding.root.context.getString(R.string.run_text_hint_default)

            // Слушатель снимается, чтобы восстановление текста не воспринималось как ввод.
            binding.etAnswer.removeTextChangedListener(watcher)
            binding.etAnswer.setText((answerProvider(index) as? Answer.Text)?.text.orEmpty())
            binding.etAnswer.addTextChangedListener(watcher)
        }
    }

    private companion object {
        const val TYPE_SINGLE = 0
        const val TYPE_MULTIPLE = 1
        const val TYPE_TEXT = 2
    }
}
