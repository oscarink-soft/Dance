package com.disisot.app.domain.practice

/**
 * Elige el rango de cuadros por segundo que se le pide a la cámara. En poca luz, la cámara
 * frontal baja los cuadros para exponer más tiempo (10–15 fps): una imagen algo más oscura pero
 * fluida es mejor para seguir el cuerpo que una clara y lenta.
 *
 * Prefiere rangos que lleguen a [target] y, entre ellos, el de mínimo más alto ([30, 30] antes que
 * [15, 30]). Si ninguno llega, el de máximo más alto.
 */
fun chooseFrameRateRange(supported: Collection<IntRange>, target: Int = 30): IntRange? {
    if (supported.isEmpty()) return null
    val reaching = supported.filter { it.last == target }
    if (reaching.isNotEmpty()) return reaching.maxBy { it.first }
    val below = supported.filter { it.last < target }
    if (below.isNotEmpty()) return below.maxWith(compareBy<IntRange> { it.last }.thenBy { it.first })
    // Solo hay rangos por encima (por ejemplo [30, 60]): el de máximo más bajo.
    return supported.minWith(compareBy<IntRange> { it.last }.thenByDescending { it.first })
}
