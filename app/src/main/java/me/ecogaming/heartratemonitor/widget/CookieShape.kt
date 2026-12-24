package me.ecogaming.heartratemonitor.widget

import androidx.graphics.shapes.CornerRounding
import androidx.graphics.shapes.RoundedPolygon
import androidx.graphics.shapes.star

/** Soft shapes in the style of Material 3 Expressive, with a radius of 1 around the origin. */
object CookieShape {

    private const val BUMPS = 9

    val COOKIE = create(innerRadius = 0.8f, rounding = 0.5f)
    val BURST = create(innerRadius = 0.68f, rounding = 0.22f)

    private fun create(innerRadius: Float, rounding: Float) = RoundedPolygon.star(
        numVerticesPerRadius = BUMPS, innerRadius = innerRadius, rounding = CornerRounding(rounding)
    )
}
