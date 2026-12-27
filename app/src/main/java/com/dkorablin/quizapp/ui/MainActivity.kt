package com.dkorablin.quizapp.ui

import android.os.Bundle
import android.view.View
import android.widget.TextView
import androidx.activity.OnBackPressedCallback
import androidx.activity.enableEdgeToEdge
import androidx.annotation.IdRes
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.GravityCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.updatePadding
import androidx.drawerlayout.widget.DrawerLayout
import androidx.navigation.NavController
import androidx.navigation.NavDestination
import androidx.navigation.fragment.NavHostFragment
import androidx.navigation.navOptions
import com.dkorablin.quizapp.BuildConfig
import com.dkorablin.quizapp.QuizApplication
import com.dkorablin.quizapp.R
import com.dkorablin.quizapp.databinding.ActivityMainBinding

/**
 * Единственная Activity: контейнер для навигации между экранами и боковое меню.
 *
 * Меню доступно на экранах его разделов ([DrawerMenu]), состав пунктов зависит от роли.
 * На экранах входа, прохождения и результата оно закрыто, чтобы случайно не потерять сессию
 * и не обойти правила кнопки "Назад".
 */
class MainActivity : AppCompatActivity() {
    private lateinit var binding: ActivityMainBinding
    private lateinit var navController: NavController

    private val drawerBackCallback = object : OnBackPressedCallback(false) {
        override fun handleOnBackPressed() {
            binding.drawerLayout.closeDrawer(GravityCompat.START)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        applyWindowInsets()

        val navHost = supportFragmentManager.findFragmentById(R.id.navHost) as NavHostFragment
        navController = navHost.navController

        setupDrawer()
        navController.addOnDestinationChangedListener { _, destination, _ -> onDestinationChanged(destination) }
        onBackPressedDispatcher.addCallback(this, drawerBackCallback)
        requireLogin()
    }

    /**
     * После выгрузки процесса система восстанавливает прежний экран, но пользователь уже не известен.
     * В этом случае вместо восстановленного экрана открывается вход.
     */
    private fun requireLogin() {
        val isLoggedIn = (application as QuizApplication).container.sessionHolder.user.value != null
        if (!isLoggedIn && navController.currentDestination?.id != R.id.loginFragment) {
            navController.navigate(R.id.action_global_login)
        }
    }

    private fun logout() {
        (application as QuizApplication).container.sessionHolder.logout()
        navController.navigate(R.id.action_global_login)
    }

    private fun applyWindowInsets() {
        val header = binding.navigationView.getHeaderView(0)
        val headerPadding = resources.getDimensionPixelSize(R.dimen.screen_padding)
        ViewCompat.setOnApplyWindowInsetsListener(binding.contentRoot) { view, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout())
            val ime = insets.getInsets(WindowInsetsCompat.Type.ime())
            view.updatePadding(bars.left, bars.top, bars.right, maxOf(bars.bottom, ime.bottom))
            // Фон шапки меню заходит под строку состояния, а текст начинается ниже неё.
            header.updatePadding(top = bars.top + headerPadding)
            insets
        }
    }

    private fun setupDrawer() {
        val header = binding.navigationView.getHeaderView(0)
        header.findViewById<TextView>(R.id.tvDrawerVersion).text = getString(R.string.drawer_version, BuildConfig.VERSION_NAME)

        binding.navigationView.setNavigationItemSelectedListener { item ->
            binding.drawerLayout.closeDrawer(GravityCompat.START)
            if (item.itemId == R.id.logout) logout() else openSection(item.itemId)
            // Выбранный пункт отмечает onDestinationChanged: так он верен и после кнопки "Назад".
            false
        }
        binding.drawerLayout.addDrawerListener(object : DrawerLayout.SimpleDrawerListener() {
            override fun onDrawerOpened(drawerView: View) {
                drawerBackCallback.isEnabled = true
            }

            override fun onDrawerClosed(drawerView: View) {
                drawerBackCallback.isEnabled = false
            }
        })
    }

    /** Открывает раздел меню. Под ним в стеке остаётся только список тестов, поэтому "Назад" ведёт к списку. */
    private fun openSection(@IdRes sectionId: Int) {
        when (sectionId) {
            navController.currentDestination?.id -> Unit
            R.id.testsFragment -> navController.popBackStack(R.id.testsFragment, false)
            else -> navController.navigate(sectionId, null, navOptions { popUpTo(R.id.testsFragment) })
        }
    }

    /** Показывает разделы, доступные текущему пользователю, и отмечает раздел [sectionId]. */
    private fun updateMenu(@IdRes sectionId: Int) {
        val available = DrawerMenu.sectionsFor((application as QuizApplication).container.sessionHolder.user.value)
        DrawerMenu.all.forEach { binding.navigationView.menu.findItem(it).isVisible = it in available }
        binding.navigationView.setCheckedItem(sectionId)
    }

    private fun onDestinationChanged(destination: NavDestination) {
        val isSection = DrawerMenu.isSection(destination.id)
        val isRun = destination.id == R.id.runFragment

        binding.toolbar.title = destination.label
        // На экране теста название и таймер показывает сам экран, поэтому панель скрыта и место отдано вопросу.
        binding.toolbar.visibility = if (isRun) View.GONE else View.VISIBLE
        if (isSection) {
            updateMenu(destination.id)
            binding.toolbar.setNavigationIcon(R.drawable.ic_menu)
            binding.toolbar.setNavigationContentDescription(R.string.drawer_open)
            binding.toolbar.setNavigationOnClickListener { binding.drawerLayout.openDrawer(GravityCompat.START) }
        } else if (destination.id in SCREENS_WITHOUT_ARROW) {
            binding.toolbar.navigationIcon = null
        } else {
            binding.toolbar.setNavigationIcon(R.drawable.ic_arrow_back)
            binding.toolbar.setNavigationContentDescription(R.string.navigate_back)
            binding.toolbar.setNavigationOnClickListener { onBackPressedDispatcher.onBackPressed() }
        }

        binding.drawerLayout.closeDrawer(GravityCompat.START, false)
        binding.drawerLayout.setDrawerLockMode(
            if (isSection) DrawerLayout.LOCK_MODE_UNLOCKED else DrawerLayout.LOCK_MODE_LOCKED_CLOSED
        )
    }

    private companion object {
        /** Экраны вне меню, у которых нет кнопки возврата: с них уходят только по собственным кнопкам. */
        val SCREENS_WITHOUT_ARROW = setOf(R.id.loginFragment, R.id.runFragment, R.id.resultFragment, R.id.errorFragment)
    }
}
