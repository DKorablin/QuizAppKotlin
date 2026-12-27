package com.dkorablin.quizapp.ui.list

import android.graphics.Bitmap
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.core.view.isVisible
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.dkorablin.quizapp.R
import com.dkorablin.quizapp.databinding.ItemTestBinding
import com.dkorablin.quizapp.ui.common.formatDuration
import kotlinx.coroutines.Job

/**
 * Адаптер списка тестов.
 *
 * @param onStart нажатие на карточку (открывает диалог подтверждения старта).
 * @param onToggleDescription нажатие на описание (разворачивает или сворачивает).
 * @param loadCover читает обложку по пути из `Tests.CoverPath` и передаёт её в функцию; чтение можно отменить.
 */
class TestListAdapter(
    private val onStart: (TestListItem) -> Unit,
    private val onToggleDescription: (TestListItem) -> Unit,
    private val loadCover: (path: String, onLoaded: (Bitmap?) -> Unit) -> Job
) : ListAdapter<TestListItem, TestListAdapter.TestHolder>(Diff) {
    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): TestHolder =
        TestHolder(ItemTestBinding.inflate(LayoutInflater.from(parent.context), parent, false))

    override fun onBindViewHolder(holder: TestHolder, position: Int) = holder.bind(getItem(position))

    /** Карточка теста. */
    inner class TestHolder(private val binding: ItemTestBinding) : RecyclerView.ViewHolder(binding.root) {
        private var coverPath: String? = null
        private var coverLoading: Job? = null

        /** Показывает [item] в карточке. */
        fun bind(item: TestListItem) {
            val context = binding.root.context
            val test = item.summary.test
            bindCover(test.coverPath)
            binding.tvTitle.text = test.title
            binding.tvMeta.text = context.getString(
                R.string.test_meta,
                item.summary.questionCount,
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

        /** Карточка используется повторно: чтение прежней обложки отменяется, чтобы она не попала в другой тест. */
        private fun bindCover(path: String?) {
            if (path == coverPath) return
            coverPath = path
            coverLoading?.cancel()
            binding.ivCover.setImageDrawable(null)
            // Место занято сразу, чтобы список не прыгал после чтения файла.
            binding.ivCover.isVisible = path != null
            coverLoading = path?.let {
                loadCover(it) { cover ->
                    binding.ivCover.setImageBitmap(cover)
                    binding.ivCover.isVisible = cover != null
                }
            }
        }
    }

    private object Diff : DiffUtil.ItemCallback<TestListItem>() {
        override fun areItemsTheSame(oldItem: TestListItem, newItem: TestListItem): Boolean = oldItem.id == newItem.id

        override fun areContentsTheSame(oldItem: TestListItem, newItem: TestListItem): Boolean = oldItem == newItem
    }

    private companion object {
        const val DESCRIPTION_COLLAPSED_LINES = 3
    }
}
