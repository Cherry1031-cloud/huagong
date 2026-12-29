package com.huagong.erp.nativeapp.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import com.huagong.erp.nativeapp.AppGraph

@Composable
fun AppRoot() {
    val session = AppGraph.session
    var editingServer by rememberSaveable { mutableStateOf(false) }

    when {
        editingServer || session.serverUrl.isBlank() -> SetupScreen(
            initial = session.serverUrl,
            onSaved = { editingServer = false }
        )
        !session.isLoggedIn -> LoginScreen(onChangeServer = { editingServer = true })
        session.mustChangePassword -> ChangePasswordScreen(
            forced = true,
            onDone = { session.updateMustChangePassword(false) }
        )
        else -> key(session.companyId) { MainScreen() }
    }
}
