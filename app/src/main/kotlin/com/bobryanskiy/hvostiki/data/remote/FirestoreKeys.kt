package com.bobryanskiy.hvostiki.data.remote

object PetKeys {
    const val PETS = "pets"

    const val PROFILE = "profile"
    const val PROFILE_NAME = "name"
    const val PROFILE_OWNER_USER_ID = "owner_user_id"
    const val PROFILE_CURRENT_PAIR_ID = "current_pair_id"
    const val PROFILE_CREATED_AT = "created_at"
    const val PROFILE_ABANDONED_AT = "abandoned_at"

    const val STATS = "stats"
    const val STATS_HUNGER = "hunger"
    const val STATS_ENERGY = "energy"
    const val STATS_CLEANLINESS = "cleanliness"
    const val STATS_HAPPINESS = "happiness"
    const val STATS_UPDATED_AT = "updated_at"
    const val STATS_VERSION = "version"
    const val STATS_HUNGER_ANCHOR = "hunger_anchor"
    const val STATS_ENERGY_ANCHOR = "energy_anchor"
    const val STATS_CLEANLINESS_ANCHOR = "cleanliness_anchor"
    const val STATS_HAPPINESS_ANCHOR = "happiness_anchor"

    const val LIFE_STATE = "life_state"
    const val LIFE_STATE_STATUS = "life_status"
    const val LIFE_STATE_DEATH_CAUSE = "death_cause"
    const val LIFE_STATE_DIED_AT = "died_at"
}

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

    const val INVITE_KEY = "invite_key"
    const val INVITE_KEY_CODE = "code"
    const val INVITE_KEY_EXPIRES_AT = "expires_at"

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
