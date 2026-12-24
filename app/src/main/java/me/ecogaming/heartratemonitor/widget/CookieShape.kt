package me.ecogaming.heartratemonitor.widget

import android.graphics.Matrix
import android.graphics.Path
import android.graphics.drawable.ShapeDrawable
import android.graphics.drawable.shapes.PathShape
import androidx.graphics.shapes.CornerRounding
import androidx.graphics.shapes.RoundedPolygon
import androidx.graphics.shapes.star
import androidx.graphics.shapes.toPath

/** Soft shapes in the style of Material 3 Expressive, with a radius of 1 around the origin. */
object CookieShape {

    private const val BUMPS = 9

    val COOKIE = create(innerRadius = 0.8f, rounding = 0.5f)
    val BURST = create(innerRadius = 0.68f, rounding = 0.22f)

    fun createDrawable(): ShapeDrawable {
        val path = COOKIE.toPath(Path())
        path.transform(Matrix().apply { setTranslate(1f, 1f) })
        return ShapeDrawable(PathShape(path, 2f, 2f))
    }

    private fun create(innerRadius: Float, rounding: Float) = RoundedPolygon.star(
        numVerticesPerRadius = BUMPS, innerRadius = innerRadius, rounding = CornerRounding(rounding)
    )
}
