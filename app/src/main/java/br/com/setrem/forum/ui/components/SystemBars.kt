package br.com.setrem.forum.ui.components

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat

private fun Context.findActivity(): Activity? {
    var ctx: Context? = this
    while (ctx is ContextWrapper) {
        if (ctx is Activity) return ctx
        ctx = ctx.baseContext
    }
    return null
}

/** Contador de telas que pedem ícones claros (sobrevive à sobreposição durante transições). */
private object LightIconsRequests {
    var count = 0
}

/**
 * Enquanto esta composição estiver ativa, os ícones da barra de status ficam claros
 * (para faixas coloridas escuras que passam por trás dela, como a capa do perfil).
 */
@Composable
fun LightStatusBarIcons(enabled: Boolean = true) {
    if (!enabled) return
    val view = LocalView.current
    val defaultLightIcons = !isSystemInDarkTheme()
    if (view.isInEditMode) return
    DisposableEffect(view, defaultLightIcons) {
        val window = view.context.findActivity()?.window
        val controller = window?.let { WindowCompat.getInsetsController(it, view) }
        LightIconsRequests.count++
        controller?.isAppearanceLightStatusBars = false
        onDispose {
            LightIconsRequests.count--
            if (LightIconsRequests.count <= 0) {
                LightIconsRequests.count = 0
                controller?.isAppearanceLightStatusBars = defaultLightIcons
            }
        }
    }
}
