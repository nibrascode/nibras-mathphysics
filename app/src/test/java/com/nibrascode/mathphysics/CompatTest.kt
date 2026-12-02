package com.nibrascode.mathphysics

import com.nibrascode.mathphysics.engine.core.BIG_TWO
import com.nibrascode.mathphysics.engine.core.Rational
import com.nibrascode.mathphysics.engine.core.iroot
import com.nibrascode.mathphysics.engine.core.isqrt
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.math.BigInteger

/** Replacements for Java APIs that Android only has from API 33 (the 1.0.0 crash on Android 9 / HarmonyOS 4). */
class CompatTest {
    @Test fun bigTwo() {
        assertEquals(BigInteger.valueOf(2), BIG_TWO)
        assertEquals("1/2", Rational.HALF.toString())
        assertEquals("2", Rational.TWO.toString())
    }

    @Test fun isqrtMatchesFloorSqrt() {
        for (n in 0L..20_000L) {
            val r = BigInteger.valueOf(n).isqrt().toLong()
            assert(r * r <= n && (r + 1) * (r + 1) > n) { "isqrt($n) = $r" }
        }
        val big = BigInteger.TEN.pow(80).add(BigInteger.valueOf(12345))
        val r = big.isqrt()
        assert(r * r <= big && (r + BigInteger.ONE) * (r + BigInteger.ONE) > big)
        val sq = BigInteger("123456789012345678901234567890")
        assertEquals(sq, (sq * sq).isqrt())
        assertEquals(sq, (sq * sq + sq).isqrt())
    }

    @Test fun irootUsesCompatSqrt() {
        assertEquals(BigInteger.valueOf(12), iroot(BigInteger.valueOf(144), 2))
        assertNull(iroot(BigInteger.valueOf(145), 2))
    }
}
