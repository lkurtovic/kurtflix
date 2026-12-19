package com.kurtflix.tv

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import com.kurtflix.tv.screens.BrowseActivity
import com.kurtflix.tv.ui.login.AuthFlow
import com.kurtflix.tv.ui.theme.K

/**
 * Entry point. Signed in → straight to the browsing screens.
 * Not signed in → server address and "Who's watching?".
 */
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (KurtflixApp.instance.sessions.current.value != null) {
            openBrowse()
            return
        }
        setContent {
            Box(Modifier.fillMaxSize().background(K.Background)) {
                val session by KurtflixApp.instance.sessions.current.collectAsState()
                if (session == null) AuthFlow()
                else LaunchedEffect(session?.userId) { openBrowse() }
            }
        }
    }

    private fun openBrowse() {
        startActivity(Intent(this, BrowseActivity::class.java))
        finish()
    }
}
