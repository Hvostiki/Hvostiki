package com.bobryanskiy.hvostiki.feature.pet.presentation.mapper

import com.bobryanskiy.hvostiki.core.domain.model.PetAction

enum class PetActionType { Feed, Rest, Clean, Play }

fun PetActionType.toDomainAction(): PetAction = when (this) {
    PetActionType.Feed -> PetAction.Feed
    PetActionType.Rest -> PetAction.Rest
    PetActionType.Clean -> PetAction.Clean
    PetActionType.Play -> PetAction.Play
}
