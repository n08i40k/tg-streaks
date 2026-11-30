package ru.n08i40k.streaks.ui

import android.annotation.SuppressLint
import android.content.Context
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.ViewGroup
import android.widget.FrameLayout
import org.telegram.messenger.AndroidUtilities
import org.telegram.ui.ActionBar.ActionBar
import ru.n08i40k.streaks.controller.StreakPetsController
import ru.n08i40k.streaks.resource.ResourcesProvider
import ru.n08i40k.streaks.util.dp
import kotlin.math.abs

@SuppressLint("ViewConstructor", "ClickableViewAccessibility")
class StreakPetFabView(
    context: Context,
    val accountId: Int,
    val peerUserId: Long,
    initialState: StreakPetsController.ViewStateSnapshot,
    resourcesProvider: ResourcesProvider,
    sizeDp: Int,
    private val position: Position,
    private val onOpenRequested: () -> Unit,
) : FrameLayout(context) {
    class Position {
        var offsetX: Int? = null
        var offsetY: Int? = null
    }

    private val petView = StreakPetAnimationView(context, resourcesProvider, accountId)

    private val touchSlop = ViewConfiguration.get(context)
        .scaledTouchSlop

    private var sizePx = dp(sizeDp.coerceIn(MIN_SIZE_DP, MAX_SIZE_DP))
    private var released = false

    private var startRawX = 0f
    private var startRawY = 0f
    private var startOffsetX = 0
    private var startOffsetY = 0
    private var dragging = false

    private val containerLayoutListener =
        OnLayoutChangeListener { _, _, _, _, _, _, _, _, _ -> applyPosition() }

    init {
        addView(petView, LayoutParams(-1, -1, Gravity.CENTER))
        isClickable = true
        bindState(initialState)
    }

    fun matches(accountId: Int, peerUserId: Long): Boolean =
        this.accountId == accountId && this.peerUserId == peerUserId

    fun attachTo(container: ViewGroup) {
        container.addView(this, LayoutParams(sizePx, sizePx, Gravity.TOP or Gravity.LEFT))
    }

    fun detach() {
        (parent as? ViewGroup)
            ?.removeView(this)

        release()
    }

    fun updateState(newState: StreakPetsController.ViewStateSnapshot) =
        bindState(newState)

    fun updateSizeDp(newSizeDp: Int) {
        sizePx = dp(newSizeDp.coerceIn(MIN_SIZE_DP, MAX_SIZE_DP))

        layoutParams?.let {
            it.width = sizePx
            it.height = sizePx
            layoutParams = it
        }
    }

    private fun bindState(state: StreakPetsController.ViewStateSnapshot) {
        if (released)
            return

        contentDescription = state.pet.name
        petView.bind(state.pet.level)
    }

    private fun release() {
        if (released)
            return

        released = true
        petView.release()
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        setMeasuredDimension(sizePx, sizePx)

        val side = (sizePx * .60526f)
            .toInt()
            .coerceAtLeast(1)

        val petSpec = MeasureSpec.makeMeasureSpec(side, MeasureSpec.EXACTLY)
        petView.measure(petSpec, petSpec)
    }

    override fun onLayout(changed: Boolean, left: Int, top: Int, right: Int, bottom: Int) {
        val x = (width - petView.measuredWidth) / 2
        val y = ((height - petView.measuredHeight) / 2f - height * .0363f).toInt()

        petView.layout(x, y, x + petView.measuredWidth, y + petView.measuredHeight)
        applyPosition()
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()

        (parent as? View)
            ?.addOnLayoutChangeListener(containerLayoutListener)
    }

    override fun onDetachedFromWindow() {
        (parent as? View)
            ?.removeOnLayoutChangeListener(containerLayoutListener)

        super.onDetachedFromWindow()
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                startRawX = event.rawX
                startRawY = event.rawY
                startOffsetX = currentOffsetX()
                startOffsetY = currentOffsetY()
                dragging = false
                parent?.requestDisallowInterceptTouchEvent(true)
                return true
            }

            MotionEvent.ACTION_MOVE -> {
                val dx = (event.rawX - startRawX).toInt()
                val dy = (event.rawY - startRawY).toInt()

                if (!dragging && (abs(dx) > touchSlop || abs(dy) > touchSlop))
                    dragging = true

                if (dragging) {
                    val bounds = resolveBounds()
                        ?: return true

                    position.offsetX = (startOffsetX - dx)
                        .coerceIn(0, bounds.maxOffsetX)

                    position.offsetY = (startOffsetY + dy)
                        .coerceIn(bounds.minOffsetY, bounds.maxOffsetY)

                    applyPosition()
                }

                return true
            }

            MotionEvent.ACTION_UP -> {
                if (!dragging)
                    performClick()

                dragging = false
                return true
            }

            MotionEvent.ACTION_CANCEL -> {
                dragging = false
                return true
            }
        }

        return super.onTouchEvent(event)
    }

    override fun performClick(): Boolean {
        super.performClick()
        onOpenRequested()
        return true
    }

    private fun currentOffsetX(): Int =
        position.offsetX
            ?: dp(DEFAULT_OFFSET_X_DP)

    private fun currentOffsetY(): Int =
        position.offsetY
            ?: (AndroidUtilities.statusBarHeight +
                    ActionBar.getCurrentActionBarHeight() +
                    dp(DEFAULT_OFFSET_Y_DP))

    private fun applyPosition() {
        val container = parent as? View
            ?: return

        val bounds = resolveBounds()
            ?: return

        val offsetX = currentOffsetX().coerceIn(0, bounds.maxOffsetX)
        val offsetY = currentOffsetY().coerceIn(bounds.minOffsetY, bounds.maxOffsetY)

        translationX = (container.width - sizePx - offsetX).toFloat()
        translationY = offsetY.toFloat()
    }

    private fun resolveBounds(): Bounds? {
        val container = parent as? View
            ?: return null

        if (container.width == 0 || container.height == 0)
            return null

        val minOffsetY = AndroidUtilities.statusBarHeight

        return Bounds(
            maxOffsetX = (container.width - sizePx)
                .coerceAtLeast(0),

            minOffsetY = minOffsetY,
            maxOffsetY = (container.height - AndroidUtilities.navigationBarHeight - sizePx)
                .coerceAtLeast(minOffsetY),
        )
    }

    private data class Bounds(
        val maxOffsetX: Int,
        val minOffsetY: Int,
        val maxOffsetY: Int,
    )

    companion object {
        private const val MIN_SIZE_DP = 48
        private const val MAX_SIZE_DP = 128

        private const val DEFAULT_OFFSET_X_DP = 8
        private const val DEFAULT_OFFSET_Y_DP = 8
    }
}
