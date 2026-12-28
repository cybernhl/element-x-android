/*
 * Copyright (c) 2026 Element Creations Ltd.
 *
 * SPDX-License-Identifier: AGPL-3.0-only OR LicenseRef-Element-Commercial.
 * Please see LICENSE files in the repository root for full details.
 */

package io.element.android.features.login.impl.servertoken

import cybernhl.matrix.shadow.api.ServerTokenConfig
import cybernhl.matrix.shadow.impl.HttpServerTokenProvider
import dev.zacsweers.metro.Inject
import io.element.android.libraries.matrix.api.auth.MatrixAuthenticationService
import io.element.android.libraries.matrix.api.auth.ServerTokenSession
import io.element.android.libraries.matrix.api.core.SessionId

/**
 * Trigger for server token login: ask our own server for the session it
 * prepared (it logged in to the Matrix server with the user's credentials),
 * then store that session through [MatrixAuthenticationService].
 *
 * The server endpoint is injected via [ServerTokenConfig]; nothing is
 * hardcoded here. UI wiring (a button/screen calling this) comes next;
 * this entry is the minimal shape the login flow will call.
 */
@Inject
class ServerTokenLoginEntry(
    private val authenticationService: MatrixAuthenticationService,
) {
    suspend fun login(
        config: ServerTokenConfig,
        username: String,
        password: String,
    ): Result<SessionId> {
        val session = HttpServerTokenProvider(config)
            .fetchSession(username, password)
            .getOrElse { return Result.failure(it) }
        return authenticationService.loginWithServerToken(
            ServerTokenSession(
                userId = session.userId,
                deviceId = session.deviceId,
                accessToken = session.accessToken,
                refreshToken = session.refreshToken,
                homeserverUrl = session.homeserverUrl,
            )
        )
    }
}
