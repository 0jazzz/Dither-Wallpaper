package com.dither.wallpaper

import kotlin.math.hypot

data class TrailPoint(
    var x: Float = 0f,
    var y: Float = 0f,
    var vx: Float = 0f,
    var vy: Float = 0f
)

data class RipplePoint(
    var x: Float = 0f,
    var y: Float = 0f,
    var age: Float = 0f,
    var active: Boolean = false
)

class TouchPhysicsEngine {

    companion object {
        const val MAX_TRAIL = 32
        const val MAX_RIPPLES = 8
    }

    val trail = Array(MAX_TRAIL) { TrailPoint() }
    private var trailHead = 0
    var trailCount = 0
        private set

    val ripples = Array(MAX_RIPPLES) { RipplePoint() }
    private var rippleIdx = 0

    private var currentX = 0f
    private var currentY = 0f
    private var lastX = 0f
    private var lastY = 0f
    private var targetX = 0f
    private var targetY = 0f
    private var smoothedVx = 0f
    private var smoothedVy = 0f

    // Reusable pre-allocated arrays to eliminate Garbage Collection allocations
    private val cachedTrailData = FloatArray(MAX_TRAIL * 4)
    private val cachedRippleData = FloatArray(MAX_RIPPLES * 4)

    fun addTouch(x: Float, y: Float) {
        targetX = x
        targetY = y
    }

    fun addRipple(x: Float, y: Float) {
        ripples[rippleIdx].apply {
            this.x = x
            this.y = y
            this.age = 0f
            this.active = true
        }
        rippleIdx = (rippleIdx + 1) % MAX_RIPPLES
    }

    fun update(dt: Float) {
        // Age active ripples
        for (r in ripples) {
            if (r.active) {
                r.age += dt
                if (r.age > 2.0f) {
                    r.active = false
                }
            }
        }

        val lerp = (dt * 24.0f).coerceAtMost(1.0f)
        currentX += (targetX - currentX) * lerp
        currentY += (targetY - currentY) * lerp

        val vx = if (dt > 0.0001f) (currentX - lastX) / dt else 0f
        val vy = if (dt > 0.0001f) (currentY - lastY) / dt else 0f

        val vLerp = (dt * 16.0f).coerceAtMost(1.0f)
        smoothedVx += (vx - smoothedVx) * vLerp
        smoothedVy += (vy - smoothedVy) * vLerp

        val spd = hypot(smoothedVx, smoothedVy)

        if (spd > 1.0f) {
            val sc = if (spd > 8000.0f) 8000.0f / spd else 1.0f
            pushTrail(currentX, currentY, smoothedVx * sc, smoothedVy * sc)
        } else if (trailCount > 0) {
            // Decay trail when stationary
            trailCount--
        }

        lastX = currentX
        lastY = currentY
    }

    private fun pushTrail(x: Float, y: Float, vx: Float, vy: Float) {
        trailHead = (trailHead - 1 + MAX_TRAIL) % MAX_TRAIL
        trail[trailHead].apply {
            this.x = x
            this.y = y
            this.vx = vx
            this.vy = vy
        }
        if (trailCount < MAX_TRAIL) trailCount++
    }

    fun getOrderedTrail(): FloatArray {
        val count = trailCount.coerceAtMost(MAX_TRAIL)
        for (i in 0 until count) {
            val idx = (trailHead + i) % MAX_TRAIL
            val pt = trail[idx]
            cachedTrailData[i * 4] = pt.x
            cachedTrailData[i * 4 + 1] = pt.y
            cachedTrailData[i * 4 + 2] = pt.vx
            cachedTrailData[i * 4 + 3] = pt.vy
        }
        // Zero out unused entries
        for (i in count until MAX_TRAIL) {
            cachedTrailData[i * 4] = 0f
            cachedTrailData[i * 4 + 1] = 0f
            cachedTrailData[i * 4 + 2] = 0f
            cachedTrailData[i * 4 + 3] = 0f
        }
        return cachedTrailData
    }

    fun getRipplesData(): FloatArray {
        for (i in 0 until MAX_RIPPLES) {
            val r = ripples[i]
            cachedRippleData[i * 4] = if (r.active) r.x else 0f
            cachedRippleData[i * 4 + 1] = if (r.active) r.y else 0f
            cachedRippleData[i * 4 + 2] = r.age
            cachedRippleData[i * 4 + 3] = if (r.active) 1f else 0f
        }
        return cachedRippleData
    }
}
