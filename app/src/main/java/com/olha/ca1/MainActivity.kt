package com.olha.ca1

import android.os.Bundle
import android.view.View
import androidx.activity.OnBackPressedCallback
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.widget.Toolbar
import androidx.core.os.bundleOf
import androidx.core.view.GravityCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.drawerlayout.widget.DrawerLayout
import androidx.navigation.NavController
import androidx.navigation.NavOptions
import androidx.navigation.fragment.NavHostFragment
import androidx.navigation.navOptions
import androidx.navigation.ui.AppBarConfiguration
import androidx.navigation.ui.NavigationUI
import androidx.navigation.ui.setupActionBarWithNavController
import com.google.android.material.navigation.NavigationView

// one host. the drawer and the graph live here. each screen is a destination in that graph.
class MainActivity : AppCompatActivity() {

    private lateinit var drawerLayout: DrawerLayout
    private lateinit var navController: NavController
    private lateinit var appBarConfiguration: AppBarConfiguration

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContentView(R.layout.activity_main)

        drawerLayout = findViewById(R.id.drawerLayout)
        val toolbar = findViewById<Toolbar>(R.id.toolbar)
        setSupportActionBar(toolbar)
        supportActionBar?.setDisplayShowTitleEnabled(false)

        val navHost = supportFragmentManager.findFragmentById(R.id.navHost) as NavHostFragment
        navController = navHost.navController

        // home, the list, the map and add are drawer screens. trail view and the picker are not.
        appBarConfiguration = AppBarConfiguration(
            setOf(
                R.id.homeFragment,
                R.id.trailListFragment,
                R.id.trailMapFragment,
                R.id.addEditFragment
            ),
            drawerLayout
        )
        setupActionBarWithNavController(navController, appBarConfiguration)

        val navigationView = findViewById<NavigationView>(R.id.navView)
        showSignedInAccount(navigationView)
        // keeps the checked item in step with the destination. the click listener below replaces the default one.
        NavigationUI.setupWithNavController(navigationView, navController)
        navigationView.setNavigationItemSelectedListener { item ->
            val handled = when (item.itemId) {
                R.id.nav_sign_out -> {
                    signOutToLogin()
                    true
                }
                // add and edit share a destination, so a blank form must not reuse an open edit
                R.id.addEditFragment -> openAddForm()
                else -> NavigationUI.onNavDestinationSelected(item, navController)
            }
            if (handled) drawerLayout.closeDrawer(GravityCompat.START)
            handled
        }

        navController.addOnDestinationChangedListener { _, _, _ ->
            supportActionBar?.setDisplayShowTitleEnabled(false)
        }

        val content = findViewById<View>(R.id.hostContent)
        ViewCompat.setOnApplyWindowInsetsListener(content) { view, insets ->
            val systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            view.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom)
            insets
        }
        ViewCompat.requestApplyInsets(content)

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                if (drawerLayout.isDrawerOpen(GravityCompat.START)) {
                    drawerLayout.closeDrawer(GravityCompat.START)
                } else {
                    isEnabled = false
                    onBackPressedDispatcher.onBackPressed()
                    isEnabled = true
                }
            }
        })
    }

    override fun onSupportNavigateUp(): Boolean {
        return NavigationUI.navigateUp(navController, appBarConfiguration) || super.onSupportNavigateUp()
    }

    // already on a blank add form: leave it. an open edit is popped so the new form is empty.
    private fun openAddForm(): Boolean {
        val onForm = navController.currentDestination?.id == R.id.addEditFragment
        val editing = onForm &&
            (navController.currentBackStackEntry?.arguments?.getLong("id", -1L) ?: -1L) != -1L
        if (onForm && !editing) return true
        if (editing) navController.popBackStack(R.id.addEditFragment, true)
        navController.navigate(
            R.id.addEditFragment,
            bundleOf("id" to -1L),
            drawerOptions(restoreForm = false)
        )
        return true
    }

    // same options NavigationUI uses for a drawer item: one copy, and the stack falls back to home
    private fun drawerOptions(restoreForm: Boolean): NavOptions {
        return navOptions {
            launchSingleTop = true
            popUpTo(R.id.homeFragment) { saveState = true }
            restoreState = restoreForm
        }
    }
}
