package com.bobryanskiy.hvostiki.core.domain.model

sealed class PetAction {
    data object Feed : PetAction()
    data object Rest : PetAction()
    data object Clean : PetAction()
    data object Play : PetAction()
}
