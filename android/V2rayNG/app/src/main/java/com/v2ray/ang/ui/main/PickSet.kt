package com.v2ray.ang.ui.main

/** The servers picked for a check of only them, by guid (pure, see PickSetTest). */
object PickSet {
    fun toggle(picked: Set<String>, guid: String): Set<String> = if (guid in picked) picked - guid else picked + guid
}
