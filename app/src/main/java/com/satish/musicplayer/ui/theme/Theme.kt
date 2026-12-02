package com.satish.musicplayer.ui.theme

import android.app.Activity
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Build
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import java.time.LocalTime

private val EspressoDarkColorScheme = darkColorScheme(
    primary = WarmCremaGold,
    onPrimary = DarkRoastInk,
    primaryContainer = CaramelContainer,
    onPrimaryContainer = CaramelOnContainer,
    secondary = SoftCaramel,
    onSecondary = DarkRoastInk,
    secondaryContainer = WarmMochaElevated,
    onSecondaryContainer = CleanWarmCream,
    tertiary = CopperMocha,
    onTertiary = DarkRoastInk,
    background = EspressoBackground,
    onBackground = CleanWarmCream,
    surface = EspressoSurface,
    onSurface = CleanWarmCream,
    surfaceVariant = WarmMochaCard,
    onSurfaceVariant = MutedLatte,
    surfaceContainer = WarmMochaCard,
    surfaceContainerLow = EspressoSurface,
    surfaceContainerHigh = WarmMochaElevated,
    surfaceContainerHighest = WarmMochaElevated,
    outline = EspressoOutline,
)

private val CappuccinoLightColorScheme = lightColorScheme(
    primary = RichRoastedCoffee,
    onPrimary = PureCream,
    primaryContainer = LattePrimaryContainer,
    onPrimaryContainer = LatteOnPrimaryContainer,
    secondary = CinnamonRoast,
    onSecondary = PureCream,
    secondaryContainer = CreamyLatte,
    onSecondaryContainer = DarkEspressoInk,
    tertiary = WarmAmber,
    onTertiary = PureCream,
    background = WarmOatMilk,
    onBackground = DarkEspressoInk,
    surface = WarmOatMilk,
    onSurface = DarkEspressoInk,
    surfaceVariant = CreamyLatte,
    onSurfaceVariant = MochaBrown,
    surfaceContainer = CreamyLatte,
    surfaceContainerLow = WarmOatMilk,
    surfaceContainerHigh = CreamyLatteHigh,
    surfaceContainerHighest = CreamyLatteHigh,
    outline = LatteOutline,
)

/**
 * Automatic 6:00 PM / 6:00 AM rule:
 * - Light Theme (Cappuccino Latte): 06:00 (6:00 AM) through 17:59 (5:59 PM)
 * - Dark Theme (Night Coffee): 18:00 (6:00 PM) through 05:59 (5:59 AM)
 */
fun isDarkThemeForTime(time: LocalTime = LocalTime.now()): Boolean {
    return time.hour < 6 || time.hour >= 18
}

@Composable
fun rememberTimeBasedDarkTheme(): Boolean {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var isDark by remember { mutableStateOf(isDarkThemeForTime()) }

    DisposableEffect(context, lifecycleOwner) {
        val updateThemeFromClock = {
            isDark = isDarkThemeForTime()
        }

        val timeReceiver = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context?, intent: Intent?) {
                updateThemeFromClock()
            }
        }

        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_TIME_TICK)
            addAction(Intent.ACTION_TIME_CHANGED)
            addAction(Intent.ACTION_TIMEZONE_CHANGED)
        }

        ContextCompat.registerReceiver(
            context,
            timeReceiver,
            filter,
            ContextCompat.RECEIVER_NOT_EXPORTED,
        )

        val lifecycleObserver = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                updateThemeFromClock()
            }
        }
        lifecycleOwner.lifecycle.addObserver(lifecycleObserver)

        onDispose {
            lifecycleOwner.lifecycle.removeObserver(lifecycleObserver)
            try {
                context.unregisterReceiver(timeReceiver)
            } catch (_: IllegalArgumentException) {
                // Already unregistered
            }
        }
    }

    return isDark
}

@Composable
fun RagaTheme(
    darkTheme: Boolean = rememberTimeBasedDarkTheme(),
    dynamicColor: Boolean = false,
    content: @Composable () -> Unit,
) {
    val colorScheme = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            val context = LocalContext.current
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }
        darkTheme -> EspressoDarkColorScheme
        else -> CappuccinoLightColorScheme
    }

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window ?: return@SideEffect
            val insetsController = WindowCompat.getInsetsController(window, view)
            insetsController.isAppearanceLightStatusBars = !darkTheme
            insetsController.isAppearanceLightNavigationBars = !darkTheme
        }
    }

    MaterialTheme(
        colorScheme = colorScheme,
        content = content,
    )
}
