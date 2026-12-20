package com.kurtflix.tv.data

import com.kurtflix.tv.R

/** Kurtflix's own monster profile pictures (drawn by tools/make_avatars.py). */
object Avatars {
    val ALL = listOf(
        R.drawable.avatar_monster_01, R.drawable.avatar_monster_02, R.drawable.avatar_monster_03,
        R.drawable.avatar_monster_04, R.drawable.avatar_monster_05, R.drawable.avatar_monster_06,
        R.drawable.avatar_monster_07, R.drawable.avatar_monster_08, R.drawable.avatar_monster_09,
        R.drawable.avatar_monster_10, R.drawable.avatar_monster_11, R.drawable.avatar_monster_12,
    )

    /** Drawable chosen for this profile on this TV, or null to use the Jellyfin picture. */
    fun forUser(store: SessionStore, userId: String): Int? = store.avatarIndex(userId)?.let { ALL.getOrNull(it) }
}
