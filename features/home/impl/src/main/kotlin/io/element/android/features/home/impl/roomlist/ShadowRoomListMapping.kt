/*
 * Copyright (c) 2026 cybernhl.
 *
 * SPDX-License-Identifier: AGPL-3.0-only OR LicenseRef-Element-Commercial.
 * Please see LICENSE files in the repository root for full details.
 */

package io.element.android.features.home.impl.roomlist

import cybernhl.matrix.shadow.ui.roomlist.RoomListItem
import io.element.android.features.home.impl.components.unreadIndicatorCount
import io.element.android.features.home.impl.model.LatestEvent
import io.element.android.features.home.impl.model.RoomListRoomSummary
import io.element.android.features.home.impl.model.RoomSummaryDisplayType
import io.element.android.libraries.matrix.api.notification.CallIntent
import io.element.android.libraries.matrix.api.room.RoomNotificationMode

/**
 * Maps the fork room summary onto the shadow-ui commonMain row model
 * (Navigation 3 batch 1). Avatar data stays fork-side and is rendered
 * through the RoomListView avatar slot.
 */
internal fun RoomListRoomSummary.toShadowRoomListItem(
    showUnreadCount: Boolean,
    showAllActivity: Boolean,
    isInviteSeen: Boolean,
): RoomListItem = RoomListItem(
    id = id,
    displayType = when (displayType) {
        RoomSummaryDisplayType.ROOM -> RoomListItem.DisplayType.Room
        RoomSummaryDisplayType.INVITE -> RoomListItem.DisplayType.Invite
        RoomSummaryDisplayType.KNOCKED -> RoomListItem.DisplayType.Knocked
        RoomSummaryDisplayType.PLACEHOLDER -> RoomListItem.DisplayType.Placeholder
    },
    name = name,
    timestamp = timestamp,
    latestEventText = latestEvent.content()?.toString(),
    latestEventState = when (latestEvent) {
        LatestEvent.None -> RoomListItem.LatestEventState.None
        is LatestEvent.Synced -> RoomListItem.LatestEventState.Synced
        is LatestEvent.Sending -> RoomListItem.LatestEventState.Sending
        LatestEvent.Error -> RoomListItem.LatestEventState.Error
    },
    unreadIndicatorCount = unreadIndicatorCount(
        showUnreadCount = showUnreadCount,
        showAllActivity = showAllActivity,
    ),
    hasMention = numberOfUnreadMentions > 0,
    isMuted = userDefinedNotificationMode == RoomNotificationMode.MUTE,
    hasRoomCall = hasRoomCall,
    isAudioCall = activeCallIntent == CallIntent.AUDIO,
    isHighlighted = isHighlighted,
    canonicalAlias = canonicalAlias?.value,
    inviteSenderId = inviteSender?.userId?.value,
    isDm = isDm,
    isInviteSeen = isInviteSeen,
    isTombstoned = isTombstoned,
)
