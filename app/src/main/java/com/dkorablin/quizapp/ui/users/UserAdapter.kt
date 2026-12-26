package com.dkorablin.quizapp.ui.users

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.annotation.StringRes
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.dkorablin.quizapp.R
import com.dkorablin.quizapp.data.db.entity.UserRole
import com.dkorablin.quizapp.data.repository.UserSummary
import com.dkorablin.quizapp.databinding.ItemUserBinding

/** Название роли на экране. */
@get:StringRes
val UserRole.title: Int
    get() = when (this) {
        UserRole.STUDENT -> R.string.role_student
        UserRole.TEACHER -> R.string.role_teacher
        UserRole.ADMIN -> R.string.role_admin
    }

/**
 * Адаптер списка пользователей.
 *
 * @param onClick нажатие на строку (открывает карточку).
 */
class UserAdapter(private val onClick: (UserSummary) -> Unit) : ListAdapter<UserSummary, UserAdapter.UserHolder>(Diff) {
    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): UserHolder =
        UserHolder(ItemUserBinding.inflate(LayoutInflater.from(parent.context), parent, false))

    override fun onBindViewHolder(holder: UserHolder, position: Int) = holder.bind(getItem(position))

    /** Строка списка. */
    inner class UserHolder(private val binding: ItemUserBinding) : RecyclerView.ViewHolder(binding.root) {
        /** Показывает пользователя [user]. */
        fun bind(user: UserSummary) {
            val context = binding.root.context
            binding.tvFullName.text = user.fullName
            val details = if (user.isBlocked) R.string.user_details_blocked else R.string.user_details
            binding.tvDetails.text = context.getString(details, user.login, context.getString(user.role.title))
            binding.root.setOnClickListener { onClick(user) }
        }
    }

    private object Diff : DiffUtil.ItemCallback<UserSummary>() {
        override fun areItemsTheSame(oldItem: UserSummary, newItem: UserSummary): Boolean = oldItem.id == newItem.id

        override fun areContentsTheSame(oldItem: UserSummary, newItem: UserSummary): Boolean = oldItem == newItem
    }
}
