package com.dkorablin.quizapp.ui.users

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.core.os.bundleOf
import androidx.core.view.isVisible
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.navigation.fragment.findNavController
import androidx.recyclerview.widget.LinearLayoutManager
import com.dkorablin.quizapp.R
import com.dkorablin.quizapp.databinding.FragmentReferenceListBinding
import kotlinx.coroutines.launch

/** Экран "Пользователи": список учётных записей переход к карточке и созданию. Доступен администратору. */
class UsersFragment : Fragment() {
    private var _binding: FragmentReferenceListBinding? = null
    private val binding get() = checkNotNull(_binding)

    private val viewModel: UsersViewModel by viewModels { UsersViewModel.Factory }
    private val adapter = UserAdapter {
        findNavController().navigate(R.id.action_users_to_edit, bundleOf(UserEditViewModel.KEY_ID to it.id))
    }

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        _binding = FragmentReferenceListBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        binding.rvItems.layoutManager = LinearLayoutManager(requireContext())
        binding.rvItems.adapter = adapter
        binding.btnAdd.contentDescription = getString(R.string.user_add)
        binding.btnAdd.setOnClickListener { findNavController().navigate(R.id.action_users_to_create) }
        binding.btnRetry.setOnClickListener { viewModel.load() }

        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) { viewModel.state.collect(::render) }
        }
    }

    private fun render(state: UsersState) {
        binding.progress.isVisible = state.isLoading
        binding.errorGroup.isVisible = state.loadFailed
        adapter.submitList(state.users)
    }

    override fun onDestroyView() {
        binding.rvItems.adapter = null
        _binding = null
        super.onDestroyView()
    }
}
