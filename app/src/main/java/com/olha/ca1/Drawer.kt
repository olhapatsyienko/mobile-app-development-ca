package com.olha.ca1

import android.app.ActivityOptions
import android.content.Intent
import android.view.View
import android.widget.TextView
import androidx.appcompat.app.ActionBarDrawerToggle
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.widget.Toolbar
import androidx.core.view.GravityCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.drawerlayout.widget.DrawerLayout
import com.google.android.material.navigation.NavigationView
import com.google.firebase.auth.FirebaseAuth
import java.util.Locale

fun AppCompatActivity.attachDrawer() {
    val drawerLayout = findViewById<DrawerLayout>(R.id.drawerLayout)
    val toolbar = findViewById<Toolbar>(R.id.toolbar)
    setSupportActionBar(toolbar)
    supportActionBar?.setDisplayShowTitleEnabled(false)

    val toggle = ActionBarDrawerToggle(
        this,
        drawerLayout,
        toolbar,
        R.string.drawer_open,
        R.string.drawer_close
    )
    // listen for open and close so the icon can animate between a hamburger and an arrow
    drawerLayout.addDrawerListener(toggle)
    toggle.syncState()
    drawerLayout.post { toggle.syncState() }

    val content = toolbar.parent as View
    ViewCompat.setOnApplyWindowInsetsListener(content) { view, insets ->
        val systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
        view.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom)
        insets
    }
    ViewCompat.requestApplyInsets(content)

    val navigationView = findViewById<NavigationView>(R.id.navView)
    showSignedInAccount(navigationView)
    // runs when Home, List of trails, Trail map, Add a trail or Sign out is tapped
    navigationView.setNavigationItemSelectedListener { item ->
        drawerLayout.closeDrawer(GravityCompat.START)
        when (item.itemId) {
            R.id.nav_home -> openDrawerPage(MainActivity::class.java)
            R.id.nav_trail_list -> openDrawerPage(TrailListActivity::class.java)
            R.id.nav_trail_map -> openDrawerPage(TrailMapActivity::class.java)
            R.id.nav_add_trail -> openAddTrailPage()
            R.id.nav_sign_out -> signOut()
        }
        true
    }
}

// the account has an email, not a separate name, so the part before @ stands in for one
fun signedInName(): String {
    val user = try {
        FirebaseAuth.getInstance().currentUser
    } catch (_: Exception) {
        null
    }
    val display = user?.displayName?.trim().orEmpty()
    if (display.isNotEmpty()) return display
    val local = user?.email?.substringBefore("@")?.trim().orEmpty()
    if (local.isEmpty()) return ""
    return local.split('.', '_', '-')
        .filter { it.isNotBlank() }
        .joinToString(" ") { part ->
            part.replaceFirstChar { char ->
                if (char.isLowerCase()) char.titlecase(Locale.getDefault()) else char.toString()
            }
        }
}

private fun showSignedInAccount(navigationView: NavigationView) {
    val header = navigationView.getHeaderView(0)
    val email = try {
        FirebaseAuth.getInstance().currentUser?.email.orEmpty()
    } catch (_: Exception) {
        ""
    }
    header.findViewById<TextView>(R.id.navAccountName).text = signedInName()
    header.findViewById<TextView>(R.id.navAccountEmail).apply {
        text = email
        visibility = if (email.isBlank()) View.GONE else View.VISIBLE
    }
}

// drops this account and the screens above login, so Back cannot reopen the list
private fun AppCompatActivity.signOut() {
    FirebaseAuth.getInstance().signOut()
    TrailRoutes.cancelInFlight()
    AppData.trails.restore(emptyList())
    AppData.loadedFromCloud = false
    AppData.loadedFromApi = false
    startFaded(
        Intent(this, LoginActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
        }
    )
}

// opens Home or the trail list without stacking a second copy of a screen that is already open
private fun AppCompatActivity.openDrawerPage(destination: Class<out AppCompatActivity>) {
    // this::class.java is the screen currently showing. destination is the screen the menu asked for.
    if (this::class.java == destination) {
        return
    }
    startFaded(
        Intent(this, destination).apply {
            // CLEAR_TOP removes every screen stacked above an existing copy of the destination
            // SINGLE_TOP reuses that destination instead of creating another one
            addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        }
    )
}

// add and edit are the same activity, so "Add a trail" has to avoid reopening an edit form
private fun AppCompatActivity.openAddTrailPage() {
    val editingExistingTrail = this is AddEditActivity && intent.getLongExtra("id", -1L) != -1L
    if (this is AddEditActivity && !editingExistingTrail) {
        return
    }
    startFaded(
        Intent(this, AddEditActivity::class.java).apply {
            addFlags(
                if (editingExistingTrail) {
                    Intent.FLAG_ACTIVITY_CLEAR_TOP
                } else {
                    Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
                }
            )
        }
    )
}

// drawer screens fade. the trail photo uses a shared-element move instead.
private fun AppCompatActivity.startFaded(intent: Intent) {
    startActivity(
        intent,
        ActivityOptions.makeCustomAnimation(
            this,
            R.anim.fade_in_short,
            R.anim.fade_out_short
        ).toBundle()
    )
}