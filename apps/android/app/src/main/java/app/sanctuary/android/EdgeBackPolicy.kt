package app.sanctuary.android

internal fun completesLeftEdgeBack(startX: Float, horizontal: Float, vertical: Float): Boolean =
    startX in 0f..24f && horizontal >= 48f && kotlin.math.abs(vertical) <= horizontal * 0.5f
