package com.kurtflix.tv.data

import com.kurtflix.tv.R

/** Kurtflix's own dog profile pictures (drawn by tools/make_avatars.py). */
object Avatars {
    val ALL = listOf(
        R.drawable.avatar_dog_01, R.drawable.avatar_dog_02, R.drawable.avatar_dog_03,
        R.drawable.avatar_dog_04, R.drawable.avatar_dog_05, R.drawable.avatar_dog_06,
        R.drawable.avatar_dog_07, R.drawable.avatar_dog_08, R.drawable.avatar_dog_09,
        R.drawable.avatar_dog_10, R.drawable.avatar_dog_11, R.drawable.avatar_dog_12,
    )

    /** Drawable chosen for this profile on this TV, or null to use the Jellyfin picture. */
    fun forUser(store: SessionStore, userId: String): Int? = store.avatarIndex(userId)?.let { ALL.getOrNull(it) }
}
