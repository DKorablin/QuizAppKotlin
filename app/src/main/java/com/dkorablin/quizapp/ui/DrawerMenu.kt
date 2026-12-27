package com.dkorablin.quizapp.ui

import androidx.annotation.IdRes
import com.dkorablin.quizapp.R
import com.dkorablin.quizapp.auth.AccessPolicy
import com.dkorablin.quizapp.auth.CurrentUser

/**
 * Разделы бокового меню и правила их видимости.
 *
 * Идентификатор пункта в `res/menu/drawer_menu.xml` совпадает с идентификатором экрана в `res/navigation/nav_graph.xml`.
 * Чтобы добавить раздел, нужны пункт меню, экран и строка здесь. Пункт "Выход" не раздел и виден всегда.
 */
object DrawerMenu {
    private val sections: Map<Int, (CurrentUser?) -> Boolean> = mapOf(
        R.id.testsFragment to AccessPolicy::canRunTests,
        R.id.historyFragment to AccessPolicy::canRunTests,
        R.id.referencesFragment to AccessPolicy::canManageReferences,
        R.id.importFragment to AccessPolicy::canManageReferences,
        R.id.usersFragment to AccessPolicy::canManageUsers,
        R.id.helpFragment to AccessPolicy::canRunTests
    )

    /** Является ли экран [destinationId] разделом меню: на таких экранах меню можно открыть. */
    fun isSection(@IdRes destinationId: Int): Boolean = destinationId in sections

    /** Разделы, доступные пользователю [user], в порядке пунктов меню. */
    fun sectionsFor(user: CurrentUser?): Set<Int> = sections.filterValues { isAllowed -> isAllowed(user) }.keys

    /** Все разделы меню независимо от прав. */
    val all: Set<Int> get() = sections.keys
}
