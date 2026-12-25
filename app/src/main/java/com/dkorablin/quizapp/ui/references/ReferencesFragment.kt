package com.dkorablin.quizapp.ui.references

import android.os.Bundle
import android.view.View
import androidx.fragment.app.Fragment
import androidx.navigation.fragment.findNavController
import com.dkorablin.quizapp.R
import com.dkorablin.quizapp.databinding.FragmentReferencesBinding

/** Экран "Справочники": выбор справочника. */
class ReferencesFragment : Fragment(R.layout.fragment_references) {
    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        FragmentReferencesBinding.bind(view).cardLanguages.setOnClickListener {
            findNavController().navigate(R.id.action_references_to_languages)
        }
    }
}
