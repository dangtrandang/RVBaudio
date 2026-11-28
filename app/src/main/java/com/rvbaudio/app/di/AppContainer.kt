package com.rvbaudio.app.di

import android.content.Context

/**
 * Manual DI container scoped to the Application lifecycle.
 * Holds only applicationContext to prevent leaking Activity instances.
 * Data layer dependencies (Room, FileStorageManager, Repositories) will be wired in Task 0.3+.
 */
class AppContainer(context: Context) {
    val appContext: Context = context.applicationContext
}
