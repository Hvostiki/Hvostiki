package com.bobryanskiy.hvostiki.data.remote

/**
 * Константы полей Firestore.
 *
 * Как использовать:
 * 1. В DTO (@PropertyName): Используй только ИМЯ ПОЛЯ (без точек).
 *    Пример: @PropertyName(PetFields.PROFILE_NAME)
 *
 * 2. В Repository (update/mapOf): Используй ПОЛНЫЙ ПУТЬ (через точку).
 *    Пример: mapOf(PetKeys.PROFILE_NAME to "Barsik")
 *    или: mapOf(PetKeys.INVITE_KEY_CODE to "123")
 */

//  PET KEYS
object PetKeys {
    const val PETS = "pets"

    // --- Profile ---
    const val PROFILE = "profile"
    const val PROFILE_NAME = "name"
    const val PROFILE_OWNER_USER_ID = "owner_user_id"
    const val PROFILE_CURRENT_PAIR_ID = "current_pair_id"
    const val PROFILE_CREATED_AT = "created_at"
    const val PROFILE_ABANDONED_AT = "abandoned_at"

    // --- Stats ---
    const val STATS = "stats"
    const val STATS_HUNGER = "hunger"
    const val STATS_ENERGY = "energy"
    const val STATS_CLEANLINESS = "cleanliness"
    const val STATS_HAPPINESS = "happiness"
    const val STATS_UPDATED_AT = "updated_at"

    // --- Life State ---
    const val LIFE_STATE = "life_state"
    const val LIFE_STATUS = "life_status"
    const val LIFE_DEATH_CAUSE = "death_cause"

    // --- System / Sync ---
    const val SYNC_STATUS = "sync_status"
}

//  PAIR KEYS
object PairKeys {
    const val PAIRS = "pairs"

    const val NAME = "name"
    const val UPDATED_AT = "updated_at"
    const val USER_ID_1 = "user_id_1"
    const val USER_ID_2 = "user_id_2"
    const val CURRENT_PET_ID = "current_pet_id"
    const val STATUS = "status"
    const val CREATED_AT = "created_at"
    const val ENDED_AT = "ended_at"

    // --- Nested: Invite Key ---
    const val INVITE_KEY = "invite_key"
    const val INVITE_KEY_CODE = "code"
    const val INVITE_KEY_EXPIRES_AT = "expires_at"

    // --- Nested: Pending Request ---
    const val PENDING_REQUEST = "pending_request"
    const val PENDING_REQUEST_GUEST_ID = "guest_id"
    const val PENDING_REQUEST_REQUESTED_AT = "requested_at"
}

object UserKeys {
    const val USERS = "users"

    const val UID = "uid"
    const val NICKNAME = "nickname"
    const val ACTIVE_PET_ID = "active_pet_id"
    const val ACTIVE_PAIR_ID = "active_pair_id"
    const val CREATED_AT = "created_at"
}
