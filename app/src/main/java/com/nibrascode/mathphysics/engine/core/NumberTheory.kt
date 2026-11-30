package com.nibrascode.mathphysics.engine.core

import java.math.BigInteger

object NumberTheory {
    private val SMALL_LIMIT = 100_000

    fun isPrime(n: BigInteger): Boolean {
        if (n < BigInteger.TWO) return false
        if (n.bitLength() <= 62) return isPrimeLong(n.toLong())
        return n.isProbablePrime(64)
    }

    /** Deterministic Miller–Rabin for 64-bit values. */
    fun isPrimeLong(n: Long): Boolean {
        if (n < 2) return false
        for (p in longArrayOf(2, 3, 5, 7, 11, 13, 17, 19, 23, 29, 31, 37)) {
            if (n % p == 0L) return n == p
        }
        var d = n - 1; var r = 0
        while (d % 2 == 0L) { d /= 2; r++ }
        val bn = BigInteger.valueOf(n)
        outer@ for (a in longArrayOf(2, 3, 5, 7, 11, 13, 17, 19, 23, 29, 31, 37)) {
            var x = BigInteger.valueOf(a).modPow(BigInteger.valueOf(d), bn)
            if (x == BigInteger.ONE || x == bn - BigInteger.ONE) continue
            repeat(r - 1) {
                x = x.multiply(x).mod(bn)
                if (x == bn - BigInteger.ONE) continue@outer
            }
            return false
        }
        return true
    }

    /** Prime factorization as (prime, exponent) pairs, or null if it could not be completed. */
    fun factorize(n0: BigInteger): List<Pair<BigInteger, Int>>? {
        var n = n0.abs()
        if (n.signum() == 0) return null
        val out = sortedMapOf<BigInteger, Int>()
        var p = 2L
        while (p <= SMALL_LIMIT && BigInteger.valueOf(p * p) <= n) {
            val bp = BigInteger.valueOf(p)
            while (n.mod(bp).signum() == 0) { out[bp] = (out[bp] ?: 0) + 1; n = n.divide(bp) }
            p += if (p == 2L) 1 else 2
        }
        val stack = ArrayDeque<BigInteger>()
        if (n > BigInteger.ONE) stack.add(n)
        while (stack.isNotEmpty()) {
            val m = stack.removeLast()
            if (m == BigInteger.ONE) continue
            if (isPrime(m)) { out[m] = (out[m] ?: 0) + 1; continue }
            if (m.bitLength() > 200) return null
            val d = pollardBrent(m) ?: return null
            stack.add(d); stack.add(m.divide(d))
        }
        return out.map { it.key to it.value }
    }

    private fun pollardBrent(n: BigInteger): BigInteger? {
        if (!n.testBit(0)) return BigInteger.TWO
        val rnd = java.util.Random(12345)
        repeat(20) {
            var y = BigInteger(n.bitLength(), rnd).mod(n)
            val c = BigInteger(n.bitLength(), rnd).mod(n).max(BigInteger.ONE)
            val m = 128
            var g = BigInteger.ONE; var r = 1; var q = BigInteger.ONE
            var x = y; var ys = y
            var iterations = 0
            while (g == BigInteger.ONE) {
                x = y
                repeat(r) { y = y.multiply(y).add(c).mod(n) }
                var k = 0
                while (k < r && g == BigInteger.ONE) {
                    ys = y
                    for (i in 0 until minOf(m, r - k)) { y = y.multiply(y).add(c).mod(n); q = q.multiply(x.subtract(y).abs()).mod(n) }
                    g = q.gcd(n); k += m
                }
                r *= 2
                iterations += r
                if (iterations > 2_000_000) return@repeat
            }
            if (g == n) {
                do { ys = ys.multiply(ys).add(c).mod(n); g = x.subtract(ys).abs().gcd(n) } while (g == BigInteger.ONE)
            }
            if (g != n && g != BigInteger.ONE) return g
        }
        return null
    }

    fun gcd(a: BigInteger, b: BigInteger): BigInteger = a.gcd(b)
    fun lcm(a: BigInteger, b: BigInteger): BigInteger = if (a.signum() == 0 || b.signum() == 0) BigInteger.ZERO else a.multiply(b).abs().divide(a.gcd(b))

    fun nextPrime(n: BigInteger): BigInteger {
        var c = if (n < BigInteger.TWO) BigInteger.TWO else n.add(BigInteger.ONE)
        while (!isPrime(c)) c = c.add(BigInteger.ONE)
        return c
    }

    fun primesUpTo(limit: Int): IntArray {
        require(limit <= 10_000_000)
        if (limit < 2) return IntArray(0)
        val sieve = BooleanArray(limit + 1) { true }
        sieve[0] = false; sieve[1] = false
        var i = 2
        while (i.toLong() * i <= limit) { if (sieve[i]) { var j = i * i; while (j <= limit) { sieve[j] = false; j += i } }; i++ }
        return (2..limit).filter { sieve[it] }.toIntArray()
    }

    fun eulerPhi(n: BigInteger): BigInteger? {
        val f = factorize(n) ?: return null
        var r = n.abs()
        for ((p, _) in f) r = r.divide(p).multiply(p - BigInteger.ONE)
        return r
    }

    fun divisors(n: Long): List<Long> {
        require(n > 0 && n <= 1_000_000_000_000L)
        val small = ArrayList<Long>(); val large = ArrayList<Long>()
        var i = 1L
        while (i * i <= n) { if (n % i == 0L) { small.add(i); if (i != n / i) large.add(n / i) }; i++ }
        return small + large.reversed()
    }
}
