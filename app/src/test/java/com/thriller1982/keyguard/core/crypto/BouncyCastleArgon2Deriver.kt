package com.thriller1982.keyguard.core.crypto

import org.bouncycastle.crypto.generators.Argon2BytesGenerator
import org.bouncycastle.crypto.params.Argon2Parameters

class BouncyCastleArgon2Deriver : Argon2Deriver {
    override fun deriveRaw32(
        passwordBytes: ByteArray,
        salt: ByteArray,
        timeCost: Int,
        memoryCostKib: Int,
        parallelism: Int,
    ): ByteArray {
        val params = Argon2Parameters.Builder(Argon2Parameters.ARGON2_id)
            .withVersion(Argon2Parameters.ARGON2_VERSION_13)
            .withIterations(timeCost)
            .withMemoryAsKB(memoryCostKib)
            .withParallelism(parallelism)
            .withSalt(salt)
            .build()
        val generator = Argon2BytesGenerator()
        generator.init(params)
        val out = ByteArray(32)
        generator.generateBytes(passwordBytes, out)
        return out
    }
}
