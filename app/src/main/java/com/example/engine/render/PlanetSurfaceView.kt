package com.example.engine.render

import android.annotation.SuppressLint
import android.opengl.GLSurfaceView
import android.view.MotionEvent
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView
import kotlin.math.hypot

/**
 * Interactive OpenGL ES 3.0 Surface composable supporting:
 * - 1-finger drag: Orbit camera (in Camera/Weather/Light/Water modes) OR Terrain Sculpt / Vegetation Paint (in Terrain/Paint modes)
 * - 1-finger tap: Place or select object on curved planet surface
 * - 2-finger pinch + pan: Zoom in/out & pan camera seamlessly in any mode
 */
@SuppressLint("ClickableViewAccessibility")
@Composable
fun PlanetGlViewport(
    renderer: PlanetGlRenderer,
    isInteractiveBrushMode: Boolean,
    modifier: Modifier = Modifier,
    onTouchDownSurface: (Float, Float) -> Unit = { _, _ -> },
    onTouchMoveSurface: (Float, Float) -> Unit = { _, _ -> },
    onTouchUpSurface: () -> Unit = {},
    onTapSurface: (Float, Float) -> Unit = { _, _ -> }
) {
    val currentBrushMode by rememberUpdatedState(isInteractiveBrushMode)
    val currentOnDown by rememberUpdatedState(onTouchDownSurface)
    val currentOnMove by rememberUpdatedState(onTouchMoveSurface)
    val currentOnUp by rememberUpdatedState(onTouchUpSurface)
    val currentOnTap by rememberUpdatedState(onTapSurface)

    var glSurfaceRef: GLSurfaceView? = null

    DisposableEffect(Unit) {
        onDispose {
            glSurfaceRef?.onPause()
        }
    }

    AndroidView(
        modifier = modifier,
        factory = { context ->
            GLSurfaceView(context).apply {
                setEGLContextClientVersion(3)
                preserveEGLContextOnPause = true
                setRenderer(renderer)
                renderMode = GLSurfaceView.RENDERMODE_CONTINUOUSLY
                glSurfaceRef = this

                var prevX = 0f
                var prevY = 0f
                var downX = 0f
                var downY = 0f
                var prevPinchDist = 0f
                var prevMidX = 0f
                var prevMidY = 0f
                var movedDistance = 0f
                var multiTouchActive = false

                setOnTouchListener { _, event ->
                    when (event.actionMasked) {
                        MotionEvent.ACTION_DOWN -> {
                            prevX = event.x
                            prevY = event.y
                            downX = event.x
                            downY = event.y
                            movedDistance = 0f
                            multiTouchActive = false
                            if (currentBrushMode) {
                                currentOnDown(event.x, event.y)
                            }
                            true
                        }
                        MotionEvent.ACTION_POINTER_DOWN -> {
                            multiTouchActive = true
                            if (currentBrushMode) {
                                currentOnUp()
                            }
                            if (event.pointerCount >= 2) {
                                prevPinchDist = hypot(
                                    event.getX(0) - event.getX(1),
                                    event.getY(0) - event.getY(1)
                                )
                                prevMidX = (event.getX(0) + event.getX(1)) * 0.5f
                                prevMidY = (event.getY(0) + event.getY(1)) * 0.5f
                            }
                            true
                        }
                        MotionEvent.ACTION_MOVE -> {
                            if (event.pointerCount >= 2) {
                                multiTouchActive = true
                                val dist = hypot(
                                    event.getX(0) - event.getX(1),
                                    event.getY(0) - event.getY(1)
                                )
                                val midX = (event.getX(0) + event.getX(1)) * 0.5f
                                val midY = (event.getY(0) + event.getY(1)) * 0.5f
                                if (prevPinchDist > 10f && dist > 10f) {
                                    val zoomDelta = (prevPinchDist - dist) * 0.008f
                                    renderer.cameraDistance = (renderer.cameraDistance + zoomDelta).coerceIn(1.55f, 7.2f)
                                }
                                renderer.panX = (renderer.panX - (midX - prevMidX) * 0.0022f).coerceIn(-1.4f, 1.4f)
                                renderer.panY = (renderer.panY + (midY - prevMidY) * 0.0022f).coerceIn(-1.4f, 1.4f)
                                prevPinchDist = dist
                                prevMidX = midX
                                prevMidY = midY
                            } else if (!multiTouchActive) {
                                val dx = event.x - prevX
                                val dy = event.y - prevY
                                movedDistance += hypot(dx, dy)
                                if (currentBrushMode) {
                                    currentOnMove(event.x, event.y)
                                } else {
                                    renderer.cameraYawDeg = (renderer.cameraYawDeg - dx * 0.34f) % 360f
                                    renderer.cameraPitchDeg = (renderer.cameraPitchDeg + dy * 0.30f).coerceIn(-84f, 84f)
                                }
                                prevX = event.x
                                prevY = event.y
                            }
                            true
                        }
                        MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                            if (currentBrushMode) {
                                currentOnUp()
                            }
                            if (!multiTouchActive && movedDistance < 18f) {
                                currentOnTap(downX, downY)
                            }
                            multiTouchActive = false
                            true
                        }
                        else -> true
                    }
                }
            }
        }
    )
}
