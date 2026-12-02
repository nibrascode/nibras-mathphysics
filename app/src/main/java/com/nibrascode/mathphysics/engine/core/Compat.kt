package com.nibrascode.mathphysics.engine.core

import java.math.BigInteger

/*
 * Java APIs that Android only added in API 33 (Android 13). The app supports API 26+, and on older devices
 * (for example EMUI 9 / Android 9 and HarmonyOS 4) touching them throws NoSuchFieldError/NoSuchMethodError
 * the moment the engine is first used. Use these replacements instead of:
 *  - BigInteger.TWO      -> [BIG_TWO]
 *  - BigInteger.sqrt()   -> [isqrt]
 * Lint's NewApi check (run in CI) guards against new uses.
 */

/** BigInteger 2 (BigInteger.TWO needs API 33). */
@JvmField val BIG_TWO: BigInteger = BigInteger.valueOf(2)

/** floor(sqrt(n)) for n >= 0 (BigInteger.sqrt() needs API 33). */
fun BigInteger.isqrt(): BigInteger {
    require(signum() >= 0) { "negative" }
    if (this < BIG_TWO) return this
    if (bitLength() < 52) {
        // Fast path: exact for values below 2^52 after a correction step.
        var r = BigInteger.valueOf(Math.sqrt(toDouble()).toLong())
        while (r.multiply(r) > this) r = r.subtract(BigInteger.ONE)
        while ((r + BigInteger.ONE).multiply(r + BigInteger.ONE) <= this) r = r.add(BigInteger.ONE)
        return r
    }
    // Newton iteration from an initial guess that is >= sqrt(n); decreases monotonically to floor(sqrt(n)).
    var x = BigInteger.ONE.shiftLeft((bitLength() + 1) / 2)
    while (true) {
        val y = x.add(this.divide(x)).shiftRight(1)
        if (y >= x) return x
        x = y
    }
}
