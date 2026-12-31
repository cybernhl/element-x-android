/*
 * Copyright (c) 2025 Element Creations Ltd.
 * Copyright 2023-2025 New Vector Ltd.
 *
 * SPDX-License-Identifier: AGPL-3.0-only OR LicenseRef-Element-Commercial.
 * Please see LICENSE files in the repository root for full details.
 */

package io.element.android.features.login.impl.screens.loginpassword

import androidx.activity.compose.BackHandler
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalAutofillManager
import androidx.compose.ui.res.stringResource
import com.bumble.appyx.core.modality.BuildContext
import com.bumble.appyx.core.node.Node
import com.bumble.appyx.core.plugin.Plugin
import cybernhl.matrix.shadow.ui.loginpassword.LoginAction
import cybernhl.matrix.shadow.ui.loginpassword.LoginPasswordLabels
import cybernhl.matrix.shadow.ui.loginpassword.LoginPasswordPresenter
import cybernhl.matrix.shadow.ui.nav.LoginNavHost
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.Assisted
import dev.zacsweers.metro.AssistedInject
import io.element.android.annotations.ContributesNode
import io.element.android.features.login.impl.R
import io.element.android.features.login.impl.accountprovider.AccountProviderDataSource
import io.element.android.features.login.impl.accountprovider.SaveAccountProviderToHistory
import io.element.android.features.login.impl.error.loginError
import io.element.android.libraries.architecture.NodeInputs
import io.element.android.libraries.architecture.inputs
import io.element.android.libraries.matrix.api.auth.MatrixAuthenticationService
import io.element.android.libraries.ui.strings.CommonStrings

/**
 * Appyx shell stays in the fork as the injection point only; the
 * View/Presenter live in shadow-ui commonMain (Compose Multiplatform) and
 * the screen is hosted by Navigation 3 (LoginNavHost) since batch 1 of the
 * Appyx -> Navigation 3 replacement. This node only wires Android
 * resources, autofill/back handling and the authentication service.
 */
@ContributesNode(AppScope::class)
@AssistedInject
class LoginPasswordNode(
    @Assisted buildContext: BuildContext,
    @Assisted plugins: List<Plugin>,
    authenticationService: MatrixAuthenticationService,
    private val accountProviderDataSource: AccountProviderDataSource,
    saveAccountProviderToHistory: SaveAccountProviderToHistory,
) : Node(buildContext, plugins = plugins) {
    data class Inputs(
        val initialLogin: String,
    ) : NodeInputs

    private val inputs: Inputs = inputs()
    private val presenter = LoginPasswordPresenter(
        initialLogin = inputs.initialLogin,
        login = { username, password ->
            val result = authenticationService.login(username, password)
            if (result.isSuccess) {
                saveAccountProviderToHistory()
            }
            result.map { }
        },
    )

    @Composable
    override fun View(modifier: Modifier) {
        val autofillManager = LocalAutofillManager.current
        BackHandler {
            autofillManager?.cancel()
            navigateUp()
        }
        val accountProvider by accountProviderDataSource.flow.collectAsState()
        LoginNavHost(
            presenter = presenter,
            serverName = accountProvider.friendlyServerName(),
            labels = { state ->
                val errorText = (state.loginAction as? LoginAction.Failure)
                    ?.let { stringResource(loginError(it.error)) }
                    ?: stringResource(CommonStrings.error_unknown)
                LoginPasswordLabels(
                    title = stringResource(
                        id = R.string.screen_account_provider_signin_title,
                        state.serverName,
                    ),
                    subtitle = stringResource(id = R.string.screen_login_subtitle),
                    loginHeader = stringResource(R.string.screen_login_form_header),
                    usernamePlaceholder = stringResource(CommonStrings.common_username),
                    passwordPlaceholder = stringResource(CommonStrings.common_password),
                    continueText = stringResource(CommonStrings.action_continue),
                    backText = stringResource(CommonStrings.action_back),
                    clearText = stringResource(CommonStrings.action_clear),
                    showPasswordText = stringResource(CommonStrings.a11y_show_password),
                    hidePasswordText = stringResource(CommonStrings.a11y_hide_password),
                    errorTitle = stringResource(id = CommonStrings.dialog_title_error),
                    errorText = errorText,
                )
            },
            onBack = {
                autofillManager?.cancel()
                navigateUp()
            },
            modifier = modifier,
        )
    }
}
