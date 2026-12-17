package com.podbattery.popup

import com.podbattery.ui.i18n.LocalStrings
import com.podbattery.ui.i18n.Strings
import android.content.Context
import android.content.Intent
import android.graphics.PixelFormat
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.Gravity
import android.view.WindowManager
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.savedstate.SavedStateRegistry
import androidx.savedstate.SavedStateRegistryController
import androidx.savedstate.SavedStateRegistryOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import com.podbattery.MainActivity
import com.podbattery.model.AirPodsStatus
import com.podbattery.ui.BudRing
import com.podbattery.ui.theme.AppTheme
import com.podbattery.ui.theme.LocalSkin
import com.podbattery.ui.theme.StylePrefs
import kotlinx.coroutines.flow.MutableStateFlow

/**
 * iPhone-style card that slides up from the bottom over any app when the case opens.
 * Needs "Display over other apps" (Settings.canDrawOverlays); otherwise the app falls back to a
 * heads-up notification. Call from the main thread.
 *
 * A visible overlay keeps the app's process alive while it shows, so no service is needed.
 */
object PopupOverlay {
    private const val SHOW_MS = 8_000L
    private const val EXIT_ANIMATION_MS = 350L

    private val status = MutableStateFlow<AirPodsStatus?>(null)
    private val visible = MutableStateFlow(false)
    private val handler = Handler(Looper.getMainLooper())
    private val autoHide = Runnable { dismiss() }

    private var view: ComposeView? = null
    private var owner: OverlayOwner? = null

    fun canShow(context: Context): Boolean = Settings.canDrawOverlays(context)

    val isShowing: Boolean get() = view != null

    /** Show (or re-show) the card with [newStatus]. */
    fun show(context: Context, newStatus: AirPodsStatus) {
        if (!canShow(context)) return
        status.value = newStatus
        if (view == null) attach(context.applicationContext)
        visible.value = true
        handler.removeCallbacks(autoHide)
        handler.postDelayed(autoHide, SHOW_MS)
    }

    /** Refresh the numbers if the card is already up; does not keep it open longer. */
    fun update(newStatus: AirPodsStatus) {
        if (view != null) status.value = newStatus
    }

    fun dismiss() {
        handler.removeCallbacks(autoHide)
        if (view == null) return
        visible.value = false
        handler.postDelayed({ detach() }, EXIT_ANIMATION_MS)
    }

    private fun attach(context: Context) {
        val wm = context.getSystemService(WindowManager::class.java)
        val newOwner = OverlayOwner().also { it.start() }
        val composeView = ComposeView(context).apply {
            setViewTreeLifecycleOwner(newOwner)
            setViewTreeSavedStateRegistryOwner(newOwner)
            setContent {
                // Phone is RTL (Hebrew): force LTR so Left stays on the left, like MainActivity.
                AppTheme(StylePrefs.get(context)) {
                  CompositionLocalProvider(
                    LocalLayoutDirection provides LayoutDirection.Ltr,
                    LocalStrings provides Strings.of(context),
                  ) {
                    val current by status.collectAsState()
                    val shown by visible.collectAsState()
                    current?.let { s ->
                        PopupCard(
                            status = s,
                            visible = shown,
                            onClose = ::dismiss,
                            onOpen = {
                                dismiss()
                                context.startActivity(
                                    Intent(context, MainActivity::class.java)
                                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                )
                            },
                        )
                    }
                  }
                }
            }
        }
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            // Don't take keyboard focus; touches outside the card go to the app below.
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT,
        ).apply { gravity = Gravity.BOTTOM }
        try {
            wm.addView(composeView, params)
            view = composeView
            owner = newOwner
        } catch (e: Exception) {
            newOwner.destroy()
        }
    }

    private fun detach() {
        if (visible.value) return // shown again during the exit animation
        val v = view ?: return
        runCatching { v.context.getSystemService(WindowManager::class.java).removeView(v) }
        owner?.destroy()
        view = null
        owner = null
    }
}

@Composable
private fun PopupCard(
    status: AirPodsStatus,
    visible: Boolean,
    onClose: () -> Unit,
    onOpen: () -> Unit,
) {
    val transition = remember { MutableTransitionState(false) }
    transition.targetState = visible
    val skin = LocalSkin.current
    val shape = RoundedCornerShape(if (skin.isCyber) 32.dp else 38.dp)

    AnimatedVisibility(
        visibleState = transition,
        enter = slideInVertically { it } + fadeIn(),
        exit = slideOutVertically { it } + fadeOut(),
    ) {
        Box(
            Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(12.dp)
        ) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .clip(shape)
                    .background(skin.panel)
                    .then(if (skin.isCyber) Modifier.border(1.dp, skin.accent.copy(alpha = 0.5f), shape) else Modifier)
                    .clickable(onClick = onOpen)
                    .padding(horizontal = 16.dp, vertical = 18.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Spacer(Modifier.width(32.dp))
                    Text(
                        status.modelName,
                        color = skin.text,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 18.sp,
                        modifier = Modifier.weight(1f),
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                    )
                    Box(
                        Modifier
                            .size(32.dp)
                            .clip(CircleShape)
                            .background(skin.dim.copy(alpha = 0.3f))
                            .clickable(onClick = onClose),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text("✕", color = skin.text, fontSize = 14.sp)
                    }
                }
                Spacer(Modifier.height(14.dp))
                val t = LocalStrings.current
                Row(Modifier.fillMaxWidth()) {
                    BudRing(t.left, status.left, status.leftCharging, status.leftInEar, Modifier.weight(1f), ringSize = 96.dp)
                    BudRing(t.case, status.case, status.caseCharging, inEar = false, Modifier.weight(1f), ringSize = 96.dp)
                    BudRing(t.right, status.right, status.rightCharging, status.rightInEar, Modifier.weight(1f), ringSize = 96.dp)
                }
            }
        }
    }
}

/** Minimal lifecycle so Compose can run in a window that has no Activity. */
private class OverlayOwner : LifecycleOwner, SavedStateRegistryOwner {
    private val registry = LifecycleRegistry(this)
    private val savedState = SavedStateRegistryController.create(this)

    override val lifecycle: Lifecycle get() = registry
    override val savedStateRegistry: SavedStateRegistry get() = savedState.savedStateRegistry

    fun start() {
        savedState.performRestore(null)
        registry.currentState = Lifecycle.State.RESUMED
    }

    fun destroy() {
        registry.currentState = Lifecycle.State.DESTROYED
    }
}
