package com.insuranceai.loginsentinel.data

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class LoginStatusResponse(
    val success: Boolean,
    val data: LoginStatusPayload? = null
)

@Serializable
data class LoginStatusPayload(
    val state: String,
    @SerialName("notify_type") val notifyType: Int,
    @SerialName("updated_at") val updatedAt: String
)
