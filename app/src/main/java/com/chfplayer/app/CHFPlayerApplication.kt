package com.chfplayer.app

import android.app.Application
import android.content.Context
import com.chfplayer.app.data.local.LocalStore
import com.chfplayer.app.data.remote.FramexClient
import com.chfplayer.app.data.repository.MediaRepository

class CHFPlayerApplication : Application() {
    val container: AppContainer by lazy { AppContainer(this) }
}

class AppContainer(
    context: Context,
) {
    val apiClient = FramexClient()
    val repository = MediaRepository(apiClient)
    val store = LocalStore(context)
}
