package com.armsx2

/**
 * Exact JNI data holder expected by ARMSX2 3.0.4's
 * Java_kr_co_iefriends_pcsx2_NativeApp_getBiosInfoFromFd:
 * ctor signature (IILjava/lang/String;Ljava/lang/String;)V
 */
data class BiosInfo(
    val version: Int,
    val region: Int,
    val description: String,
    val zone: String,
)
