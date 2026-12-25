package com.dkorablin.quizapp.ui.references

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.dkorablin.quizapp.R
import com.dkorablin.quizapp.databinding.ItemReferenceBinding

/** Строка справочника. */
data class ReferenceItem(val id: Long, val title: String)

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
            binding.tvTitle.text = item.title
            binding.btnDelete.contentDescription = binding.root.context.getString(R.string.reference_delete_description, item.title)
            binding.root.setOnClickListener { onEdit(item) }
            binding.btnDelete.setOnClickListener { onDelete(item) }
        }
    }

    private object Diff : DiffUtil.ItemCallback<ReferenceItem>() {
        override fun areItemsTheSame(oldItem: ReferenceItem, newItem: ReferenceItem): Boolean = oldItem.id == newItem.id

        override fun areContentsTheSame(oldItem: ReferenceItem, newItem: ReferenceItem): Boolean = oldItem == newItem
    }
}
