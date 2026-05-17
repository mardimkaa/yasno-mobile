package ru.yasno.api.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class AssetLinkStatement(
    val relation: List<String> = listOf("delegate_permission/common.handle_all_urls"),
    val target: AssetLinkTarget,
)

@Serializable
data class AssetLinkTarget(
    val namespace: String = "android_app",
    @SerialName("package_name") val packageName: String,
    @SerialName("sha256_cert_fingerprints") val sha256CertFingerprints: List<String>,
)
