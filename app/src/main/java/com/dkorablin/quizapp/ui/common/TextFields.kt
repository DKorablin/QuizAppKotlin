package com.dkorablin.quizapp.ui.common

import android.widget.EditText

/** Показывает значение из ViewModel. Если оно не изменилось, поле не трогается, чтобы курсор не прыгал при вводе. */
fun EditText.showText(value: String) {
    if (text.toString() == value) return
    setText(value)
    setSelection(length())
}
