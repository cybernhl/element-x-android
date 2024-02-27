/*
 * Copyright (c) 2023 New Vector Ltd
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package io.element.android.features.roomdetails.impl.members

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import dagger.assisted.Assisted
import dagger.assisted.AssistedFactory
import dagger.assisted.AssistedInject
import io.element.android.libraries.architecture.AsyncAction
import io.element.android.libraries.architecture.AsyncData
import io.element.android.libraries.architecture.Presenter
import io.element.android.libraries.architecture.runCatchingUpdatingState
import io.element.android.libraries.architecture.runUpdatingState
import io.element.android.libraries.core.bool.orFalse
import io.element.android.libraries.core.coroutine.CoroutineDispatchers
import io.element.android.libraries.designsystem.theme.components.SearchBarResultState
import io.element.android.libraries.matrix.api.core.UserId
import io.element.android.libraries.matrix.api.room.MatrixRoom
import io.element.android.libraries.matrix.api.room.MatrixRoomMembersState
import io.element.android.libraries.matrix.api.room.RoomMember
import io.element.android.libraries.matrix.api.room.RoomMembershipState
import io.element.android.libraries.matrix.api.room.powerlevels.canBan
import io.element.android.libraries.matrix.api.room.powerlevels.canInvite
import io.element.android.libraries.matrix.api.room.powerlevels.canKick
import io.element.android.libraries.matrix.api.room.roomMembers
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import kotlinx.collections.immutable.toPersistentList
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class RoomMemberListPresenter @AssistedInject constructor(
    private val room: MatrixRoom,
    private val roomMemberListDataSource: RoomMemberListDataSource,
    private val coroutineDispatchers: CoroutineDispatchers,
    @Assisted private val navigator: RoomMemberListNavigator,
) : Presenter<RoomMemberListState> {
    @AssistedFactory
    interface Factory {
        fun create(navigator: RoomMemberListNavigator): RoomMemberListPresenter
    }

    @Composable
    override fun present(): RoomMemberListState {
        val coroutineScope = rememberCoroutineScope()
        var roomMembers by remember { mutableStateOf<AsyncData<RoomMembers>>(AsyncData.Loading()) }
        var searchQuery by rememberSaveable { mutableStateOf("") }
        var searchResults by remember {
            mutableStateOf<SearchBarResultState<RoomMembers>>(SearchBarResultState.Initial())
        }
        var isSearchActive by rememberSaveable { mutableStateOf(false) }

        val membersState by room.membersStateFlow.collectAsState()
        val canInvite by produceState(initialValue = false, key1 = membersState) {
            value = room.canInvite().getOrElse { false }
        }
        var memberActions by remember { mutableStateOf<SelectedMemberActions?>(null) }
        val kickOrBanUserAsyncAction = remember { mutableStateOf(AsyncAction.Uninitialized as AsyncAction<Unit>) }
        val unbanUserAsyncAction = remember { mutableStateOf(AsyncAction.Uninitialized as AsyncAction<Unit>) }

        val canDisplayBannedUsers by produceState(initialValue = false) {
            val roomIsNotDmAndUserCanBan = !room.isDm && room.canBan().getOrElse { false }
            if (roomIsNotDmAndUserCanBan) {
                room.membersStateFlow
                    .onEach { members ->
                        val hasBannedUsers = members.roomMembers()?.any { it.membership == RoomMembershipState.BAN }.orFalse()
                        value = hasBannedUsers
                    }
                    .collect()
            } else {
                value = false
            }
        }

        LaunchedEffect(membersState) {
            if (membersState is MatrixRoomMembersState.Unknown) {
                return@LaunchedEffect
            }
            withContext(coroutineDispatchers.io) {
                val members = membersState.roomMembers().orEmpty().groupBy { it.membership }
                roomMembers = AsyncData.Success(
                    RoomMembers(
                        invited = members.getOrDefault(RoomMembershipState.INVITE, emptyList()).toImmutableList(),
                        joined = members.getOrDefault(RoomMembershipState.JOIN, emptyList())
                            .sortedWith(PowerLevelRoomMemberComparator())
                            .toImmutableList(),
                        banned = members.getOrDefault(RoomMembershipState.BAN, emptyList()).sortedBy { it.userId.value }.toImmutableList(),
                    )
                )
            }
        }

        LaunchedEffect(searchQuery) {
            withContext(coroutineDispatchers.io) {
                searchResults = if (searchQuery.isEmpty()) {
                    SearchBarResultState.Initial()
                } else {
                    val results = roomMemberListDataSource.search(searchQuery).groupBy { it.membership }
                    if (results.isEmpty()) {
                        SearchBarResultState.NoResultsFound()
                    } else {
                        SearchBarResultState.Results(
                            RoomMembers(
                                invited = results.getOrDefault(RoomMembershipState.INVITE, emptyList()).toImmutableList(),
                                joined = results.getOrDefault(RoomMembershipState.JOIN, emptyList())
                                    .sortedWith(PowerLevelRoomMemberComparator())
                                    .toImmutableList(),
                                banned = results.getOrDefault(RoomMembershipState.BAN, emptyList()).sortedBy { it.userId.value }.toImmutableList(),
                            )
                        )
                    }
                }
            }
        }

        fun handleEvents(event: RoomMemberListEvents) {
            when (event) {
                is RoomMemberListEvents.OnSearchActiveChanged -> isSearchActive = event.active
                is RoomMemberListEvents.UpdateSearchQuery -> searchQuery = event.query
                is RoomMemberListEvents.RoomMemberSelected -> coroutineScope.launch {
                    val isDm = room.isDm && room.isEncrypted
                    val canBan = suspend { room.canBan().getOrDefault(false) }
                    val canKick = suspend { room.canKick().getOrDefault(false) }
                    when {
                        event.roomMember.membership == RoomMembershipState.BAN && canBan() -> {
                            memberActions = SelectedMemberActions(roomMember = event.roomMember, actions = persistentListOf())
                            unbanUserAsyncAction.value = AsyncAction.Confirming
                        }
                        isDm && (canKick() || canBan()) -> {
                            val removeActions = if (event.roomMember.role == RoomMember.Role.ADMIN) {
                                persistentListOf()
                            } else {
                                buildList {
                                    if (canBan()) {
                                        add(RemoveUserAction.BAN)
                                    }
                                    if (canKick()) {
                                        add(RemoveUserAction.KICK)
                                    }
                                }.toPersistentList()
                            }
                            memberActions = SelectedMemberActions(
                                roomMember = event.roomMember,
                                actions = buildList {
                                    add(MemberAction.DisplayProfile(event.roomMember.userId))
                                    if (removeActions.isNotEmpty()) {
                                        add(MemberAction.RemoveUser(event.roomMember.userId, removeActions))
                                    }
                                }.toPersistentList()
                            )
                        }
                        else -> navigator.openRoomMemberDetails(event.roomMember.userId)
                    }
                }
                is RoomMemberListEvents.SelectedRoomMemberCleared -> memberActions = null
                is RoomMemberListEvents.CancelPendingAction -> {
                    unbanUserAsyncAction.value = AsyncAction.Uninitialized
                    memberActions = null
                }
                is RoomMemberListEvents.RemoveUser -> {
                    kickOrBanUserAsyncAction.value = AsyncAction.Confirming
                }
                is RoomMemberListEvents.KickUser -> {
                    memberActions = null
                    coroutineScope.kickUser(event.userId, kickOrBanUserAsyncAction)
                }
                is RoomMemberListEvents.BanUser -> {
                    memberActions = null
                    coroutineScope.banUser(event.userId, kickOrBanUserAsyncAction)
                }
                is RoomMemberListEvents.UnbanUser -> coroutineScope.unbanUser(event.userId, unbanUserAsyncAction)
            }
        }

        return RoomMemberListState(
            roomMembers = roomMembers,
            searchQuery = searchQuery,
            searchResults = searchResults,
            isSearchActive = isSearchActive,
            canInvite = canInvite,
            canDisplayBannedUsers = canDisplayBannedUsers,
            selectedMemberActions = memberActions,
            kickOrBanUserAsyncAction = kickOrBanUserAsyncAction.value,
            unbanUserAsyncAction = unbanUserAsyncAction.value,
            eventSink = ::handleEvents,
        )
    }

    private fun CoroutineScope.kickUser(
        userId: UserId,
        unbanUserAction: MutableState<AsyncAction<Unit>>
    ) = launch {
        unbanUserAction.runCatchingUpdatingState {
            room.kickUser(userId)
        }
    }

    private fun CoroutineScope.banUser(
        userId: UserId,
        unbanUserAction: MutableState<AsyncAction<Unit>>
    ) = launch {
        unbanUserAction.runCatchingUpdatingState {
            room.banUser(userId)
        }
    }

    private fun CoroutineScope.unbanUser(
        userId: UserId,
        unbanUserAction: MutableState<AsyncAction<Unit>>
    ) = launch {
        unbanUserAction.runCatchingUpdatingState {
            room.unbanUser(userId)
        }
    }
}
