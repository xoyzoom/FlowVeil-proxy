package com.v2ray.ang.ui.main

import org.junit.Assert.assertEquals
import org.junit.Test

class MainImportMenuTest {

    @Test
    fun regularShareMenuContainsOnlyShareActions() {
        val expected = listOf(
            ServerMenuAction.ShareQRCode,
            ServerMenuAction.ShareClipboard,
            ServerMenuAction.ShareFullContent,
        )
        assertEquals(expected, serverMenuActions(isComplexProfile = false, includeManagementActions = false, developer = true))
    }

    @Test
    fun regularMoreMenuContainsEveryActionInDisplayOrder() {
        assertEquals(
            ServerMenuAction.entries - ServerMenuAction.PickForCheck,
            serverMenuActions(isComplexProfile = false, includeManagementActions = true, developer = true),
        )
    }

    @Test
    fun complexShareMenuContainsOnlyFullContent() {
        assertEquals(
            listOf(ServerMenuAction.ShareFullContent),
            serverMenuActions(isComplexProfile = true, includeManagementActions = false, developer = true),
        )
    }

    @Test
    fun complexMoreMenuRetainsManagementActions() {
        val expected = listOf(
            ServerMenuAction.Favorite,
            ServerMenuAction.ShareFullContent,
            ServerMenuAction.Edit,
            ServerMenuAction.Delete,
        )
        assertEquals(expected, serverMenuActions(isComplexProfile = true, includeManagementActions = true, developer = true))
    }

    @Test
    fun pickOnlyWhereTheScreenSupportsIt() {
        val withPick = serverMenuActions(isComplexProfile = false, includeManagementActions = true, canPick = true, developer = false)
        assertEquals(ServerMenuAction.PickForCheck, withPick[1])
        val share = serverMenuActions(isComplexProfile = false, includeManagementActions = false, canPick = true, developer = false)
        assertEquals(false, ServerMenuAction.PickForCheck in share)
    }
}
