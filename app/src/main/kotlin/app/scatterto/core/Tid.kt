package app.scatterto.core

import kotlin.random.Random

/**
 * Record-Schlüssel des AT-Protokolls (TID): Zeitstempel in Mikrosekunden plus 10 Bit Zufall, als
 * 13 Zeichen in sortierbarem Base32. Vergibt die App ihn selbst, kann derselbe Post im Konto nur
 * einmal existieren, egal wie oft er ankommt (§12.1 Nr. 5).
 */
object Tid {
    private const val ALPHABET = "234567abcdefghijklmnopqrstuvwxyz"
    private const val LENGTH = 13

    fun next(nowMillis: Long = System.currentTimeMillis()): String =
        encode(micros = nowMillis * 1000 + Random.nextInt(1000), clockId = Random.nextInt(1024))

    internal fun encode(micros: Long, clockId: Int): String {
        var value = (micros shl 10) or (clockId and 0x3FF).toLong()
        val out = CharArray(LENGTH)
        for (i in LENGTH - 1 downTo 0) {
            out[i] = ALPHABET[(value and 31).toInt()]
            value = value ushr 5
        }
        return String(out)
    }
}
