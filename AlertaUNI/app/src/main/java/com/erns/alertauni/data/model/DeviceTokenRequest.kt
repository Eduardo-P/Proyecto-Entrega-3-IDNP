package com.erns.alertauni.data.model

import kotlinx.serialization.Serializable

/** Cuerpo de service-device-token. action: "register" o "unregister". */
@Serializable
data class DeviceTokenRequest(
    val token: String,
    val action: String
)
