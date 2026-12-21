package com.isycat.steambans.frontend

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.isycat.steambans.frontend.components.Header
import com.isycat.steambans.frontend.components.Menu
import com.isycat.steambans.frontend.components.ProfileSection
import com.isycat.steambans.frontend.components.SearchForm
import com.isycat.steambans.frontend.components.StatusKind
import com.isycat.steambans.frontend.components.StatusMessage
import com.isycat.steambans.frontend.pages.NetworkPage
import com.isycat.steambans.frontend.state.AppTheme
import com.isycat.steambans.frontend.state.ThemeStorage
import com.isycat.steambans.frontend.state.rememberM3ResponsiveState
import com.isycat.steambans.shared.logic.SteamInputParser
import com.isycat.steambans.shared.model.FriendData
import com.isycat.steambans.shared.model.ProfileSummary
import kotlinx.browser.window
import kotlinx.coroutines.delay
import org.jetbrains.compose.web.dom.Div
import org.jetbrains.compose.web.dom.Main
import org.jetbrains.compose.web.dom.Text

private external fun encodeURIComponent(str: String): String

@Composable
fun App() {
    val isNetworkPage = window.location.pathname.startsWith("/network/")
    val initialDeepLink = remember {
        if (isNetworkPage) null else SteamInputParser.extractSteamIdFromPath(window.location.pathname)
    }
    val initialDeepLinkPath = remember {
        if (isNetworkPage || initialDeepLink == null) null else window.location.pathname
    }

    var theme by remember { mutableStateOf(ThemeStorage.loadInitialTheme()) }
    var status by remember {
        mutableStateOf(
            if (initialDeepLink != null) StatusMessage("Fetching profile...", StatusKind.INFO)
            else StatusMessage("", StatusKind.INFO),
        )
    }
    var profileSummary by remember { mutableStateOf<ProfileSummary?>(null) }
    var friends by remember { mutableStateOf<List<FriendData>>(emptyList()) }
    var friendsEmptyMessage by remember { mutableStateOf<String?>(null) }
    var isLoading by remember { mutableStateOf(initialDeepLink != null) }
    var toastMessage by remember { mutableStateOf<String?>(null) }
    var navigateRequest by remember { mutableStateOf<Pair<Int, String>?>(null) }
    val responsive = rememberM3ResponsiveState()

    LaunchedEffect(theme) {
        ThemeStorage.applyTheme(theme)
    }

    LaunchedEffect(toastMessage) {
        if (toastMessage != null) {
            delay(2600L)
            toastMessage = null
        }
    }

    Menu(
        theme = theme,
        responsive = responsive,
        onToggleTheme = {
            theme = if (theme == AppTheme.DARK) AppTheme.LIGHT else AppTheme.DARK
        },
        onToast = { toastMessage = it },
    )

    if (isNetworkPage) {
        NetworkPage(responsive = responsive)
    } else {
        Main(attrs = { classes("m3-main") }) {
            Header()

            SearchForm(
                initialSteamId = initialDeepLink,
                initialPath = initialDeepLinkPath,
                navigateRequest = navigateRequest,
                status = status,
                responsive = responsive,
                onStatusChange = { status = it },
                onProfileLoad = { summary ->
                    profileSummary = summary
                    if (summary != null) {
                        try {
                            val newPath = "/${encodeURIComponent(summary.id64)}"
                            if (window.location.pathname != newPath) {
                                window.history.pushState(summary.id64, "", newPath)
                            }
                        } catch (_: Throwable) {
                            // Ignore History API errors
                        }
                    }
                },
                onFriendsLoad = { loadedFriends, emptyMsg ->
                    friends = loadedFriends
                    friendsEmptyMessage = emptyMsg
                    isLoading = false
                },
                onLoadingStart = {
                    profileSummary = null
                    friends = emptyList()
                    friendsEmptyMessage = null
                    isLoading = true
                },
            )

            if (profileSummary != null || isLoading) {
                ProfileSection(
                    summary = profileSummary,
                    friends = friends,
                    friendsEmptyMessage = friendsEmptyMessage,
                    isLoading = isLoading,
                    responsive = responsive,
                    onToast = { toastMessage = it },
                    onSelectFriend = { steamId64 ->
                        navigateRequest = ((navigateRequest?.first ?: 0) + 1) to steamId64
                        window.scrollTo(0.0, 0.0)
                    },
                )
            }
        }
    }

    toastMessage?.let { msg ->
        Div(attrs = { classes("m3-snackbar") }) {
            Text(msg)
        }
    }
}
