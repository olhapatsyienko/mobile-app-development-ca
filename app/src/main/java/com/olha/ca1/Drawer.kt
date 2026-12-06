package com.olha.ca1

import android.app.ActivityOptions
import android.content.Intent
import android.view.View
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import com.google.android.material.navigation.NavigationView
import com.google.firebase.auth.FirebaseAuth
import java.util.Locale

fun signedInUid(): String {
    return try {
        FirebaseAuth.getInstance().currentUser?.uid.orEmpty()
    } catch (_: Exception) {
        ""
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

internal fun showSignedInAccount(navigationView: NavigationView) {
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
fun AppCompatActivity.signOutToLogin() {
    FirebaseAuth.getInstance().signOut()
    TrailRoutes.cancelInFlight()
    AppData.trails.restore(emptyList())
    AppData.loadedFromCloud = false
    AppData.loadedFromApi = false
    startActivity(
        Intent(this, LoginActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
        },
        ActivityOptions.makeCustomAnimation(
            this,
            R.anim.fade_in_short,
            R.anim.fade_out_short
        ).toBundle()
    )
}
