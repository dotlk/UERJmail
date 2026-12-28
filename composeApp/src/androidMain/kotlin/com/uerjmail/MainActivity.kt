package com.uerjmail

import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import android.os.Bundle
import com.uerjmail.data.session.AndroidLoginSessionStore

class MainActivity : ComponentActivity() {
    private lateinit var sessionStore: AndroidLoginSessionStore

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        sessionStore = AndroidLoginSessionStore(applicationContext)

        setContent {
            App(sessionStore = sessionStore)
        }
    }
}
