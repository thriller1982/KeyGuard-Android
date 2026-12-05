package com.thriller1982.keyguard.core.crypto

import com.lambdapioneer.argon2kt.Argon2Kt
import com.lambdapioneer.argon2kt.Argon2Mode
import com.lambdapioneer.argon2kt.Argon2Version

interface Argon2Deriver {
    fun deriveRaw32(
        passwordBytes: ByteArray,
        salt: ByteArray,
        timeCost: Int,
        memoryCostKib: Int,
        parallelism: Int,
    ): ByteArray
}

class AndroidArgon2Deriver : Argon2Deriver {
    private val argon2Kt = Argon2Kt()

    override fun deriveRaw32(
        passwordBytes: ByteArray,
        salt: ByteArray,
        timeCost: Int,
        memoryCostKib: Int,
        parallelism: Int,
    ): ByteArray {
        val result = argon2Kt.hash(
            mode = Argon2Mode.ARGON2_ID,
            password = passwordBytes,
            salt = salt,
            tCostInIterations = timeCost,
            mCostInKibibyte = memoryCostKib,
            parallelism = parallelism,
            hashLengthInBytes = 32,
            version = Argon2Version.V13,
        )
        return result.rawHashAsByteArray()
    }
}
