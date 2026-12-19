package com.isycat.steambans.frontend.state

import kotlinx.browser.document
import kotlinx.browser.localStorage

enum class AppTheme(val storageValue: String) {
    DARK("dark"),
    LIGHT("light"),
}

object ThemeStorage {
    private const val THEME_KEY = "theme"

    fun loadInitialTheme(): AppTheme {
        return try {
            if (localStorage.getItem(THEME_KEY) == AppTheme.LIGHT.storageValue) {
                AppTheme.LIGHT
            } else {
                AppTheme.DARK
            }
        } catch (_: Throwable) {
            AppTheme.DARK
        }
    }

    fun applyTheme(theme: AppTheme) {
        try {
            localStorage.setItem(THEME_KEY, theme.storageValue)
        } catch (_: Throwable) {
            // Ignore storage access errors
        }

        val root = document.documentElement
        val body = document.body
        if (theme == AppTheme.DARK) {
            root?.classList?.remove("light")
            root?.classList?.add("dark")
            body?.classList?.remove("light")
            body?.classList?.add("dark")
        } else {
            root?.classList?.remove("dark")
            root?.classList?.add("light")
            body?.classList?.remove("dark")
            body?.classList?.add("light")
        }
    }
}
