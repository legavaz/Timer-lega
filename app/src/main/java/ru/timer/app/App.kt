package ru.timer.app

import android.app.Application

/**
 * Точка входа приложения и корень ручного DI.
 */
class App : Application() {

    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
    }
}
