package com.hibiki.app.physics

import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Immutable 2D vector in Hibiki's logical coordinate space (`1000f x 1500f`).
 */
data class Vec2(val x: Float, val y: Float) {

    operator fun plus(other: Vec2): Vec2 = Vec2(x + other.x, y + other.y)

    operator fun minus(other: Vec2): Vec2 = Vec2(x - other.x, y - other.y)

    operator fun times(scalar: Float): Vec2 = Vec2(x * scalar, y * scalar)

    operator fun div(scalar: Float): Vec2 = Vec2(x / scalar, y / scalar)

    operator fun unaryMinus(): Vec2 = Vec2(-x, -y)

    fun dot(other: Vec2): Float = x * other.x + y * other.y

    fun cross(other: Vec2): Float = x * other.y - y * other.x

    fun lengthSquared(): Float = x * x + y * y

    fun length(): Float = sqrt(lengthSquared())

    /**
     * Returns a unit vector in the same direction, or [ZERO] when magnitude is negligible.
     */
    fun normalized(): Vec2 {
        val lenSq = lengthSquared()
        if (lenSq <= 1e-12f) return ZERO
        val inv = 1f / sqrt(lenSq)
        return Vec2(x * inv, y * inv)
    }

    /**
     * Reflects this vector across a surface with outward [normal].
     */
    fun reflect(normal: Vec2): Vec2 {
        val lenSq = normal.lengthSquared()
        if (lenSq <= 1e-12f) return this
        val n = if (kotlin.math.abs(lenSq - 1f) < 1e-6f) normal else normal * (1f / sqrt(lenSq))
        return this - n * (2f * this.dot(n))
    }

    fun distanceTo(other: Vec2): Float = (this - other).length()

    fun distanceSquaredTo(other: Vec2): Float = (this - other).lengthSquared()

    companion object {
        val ZERO = Vec2(0f, 0f)

        fun fromAngle(rad: Float): Vec2 = Vec2(cos(rad), sin(rad))
    }
}
