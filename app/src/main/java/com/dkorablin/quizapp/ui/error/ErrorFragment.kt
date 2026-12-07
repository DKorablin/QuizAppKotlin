package com.dkorablin.quizapp.ui.error

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.core.os.bundleOf
import androidx.fragment.app.Fragment
import androidx.navigation.fragment.findNavController
import com.dkorablin.quizapp.R
import com.dkorablin.quizapp.databinding.FragmentErrorBinding

/** Аргументы экрана ошибки. */
object ErrorArgs {
    /** Ключ аргумента с текстом сообщения; совпадает с `argument` в `nav_graph.xml`. */
    const val KEY_MESSAGE = "message"

    /** Собирает аргументы для перехода на экран ошибки. */
    fun of(message: String): Bundle = bundleOf(KEY_MESSAGE to message)
}

/**
 * Экран ошибки (NFR-4): сообщение и кнопка «К списку тестов». Приложение не падает при сбоях загрузки или подсчёта.
 */
class ErrorFragment : Fragment() {
    private var _binding: FragmentErrorBinding? = null
    private val binding get() = checkNotNull(_binding)

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        _binding = FragmentErrorBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        val message = arguments?.getString(ErrorArgs.KEY_MESSAGE).orEmpty()
        binding.tvMessage.text = message.ifBlank { getString(R.string.error_generic) }
        binding.btnToList.setOnClickListener { findNavController().popBackStack(R.id.testsFragment, false) }
    }

    override fun onDestroyView() {
        _binding = null
        super.onDestroyView()
    }
}
