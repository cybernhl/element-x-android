/*
 * Copyright (c) 2026 Element Creations Ltd.
 *
 * SPDX-License-Identifier: AGPL-3.0-only OR LicenseRef-Element-Commercial.
 * Please see LICENSE files in the repository root for full details.
 */

package io.element.android.features.login.impl.servertoken

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import cybernhl.matrix.shadow.api.ServerTokenConfig
import cybernhl.matrix.shadow.ui.ServerTokenLoginView
import kotlinx.coroutines.launch

/**
 * Server token login screen: the CMP form lives in shadow-ui commonMain,
 * this fork-side wrapper connects it to [ServerTokenLoginEntry], which asks
 * Sit's server for the prepared session and stores it via
 * loginWithServerToken. The endpoint comes from [config] (injected, never
 * hardcoded); navigation to this screen is wired once Sit confirms the
 * server interface format.
 */
@Composable
fun ServerTokenLoginScreen(
    entry: ServerTokenLoginEntry,
    config: ServerTokenConfig,
    onLoggedIn: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val coroutineScope = rememberCoroutineScope()
    var isLoading by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    ServerTokenLoginView(
        isLoading = isLoading,
        errorMessage = errorMessage,
        onLoginClick = { username, password ->
            coroutineScope.launch {
                isLoading = true
                errorMessage = null
                entry.login(config, username, password)
                    .onSuccess { onLoggedIn() }
                    .onFailure { errorMessage = it.message ?: "Login failed" }
                isLoading = false
            }
        },
        modifier = modifier,
    )
}
