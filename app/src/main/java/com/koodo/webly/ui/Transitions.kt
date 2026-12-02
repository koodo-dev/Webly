package com.koodo.webly.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import com.koodo.webly.R
import kotlinx.coroutines.delay

@Composable
fun SplashScreen(onFinished: () -> Unit) {
    val reveal = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        reveal.animateTo(1f, tween(1100, easing = FastOutSlowInEasing))
        delay(400)
        onFinished()
    }
    Box(Modifier.fillMaxSize().background(WeblyDesign.paper)) {
        Image(
            painter = painterResource(R.drawable.webly_wordmark),
            contentDescription = stringResource(R.string.app_name),
            modifier = Modifier.align(Alignment.Center).widthIn(max = WeblyDesign.splashMaxWidth).fillMaxWidth(0.7f)
                .graphicsLayer {
                    alpha = reveal.value
                    scaleX = 0.93f + reveal.value * 0.07f
                    scaleY = scaleX
                },
        )
        Text(
            stringResource(R.string.brand_credit),
            color = WeblyDesign.splashCaption,
            style = MaterialTheme.typography.labelMedium,
            modifier = Modifier.align(Alignment.BottomCenter)
                .navigationBarsPadding().padding(bottom = WeblyDesign.section),
        )
    }
}

@Composable
fun listAppearance(position: Int): Float {
    val alpha = remember { Animatable(0.6f) }
    LaunchedEffect(Unit) {
        alpha.animateTo(1f, tween(durationMillis = 230, delayMillis = (position % 6) * 40))
    }
    return alpha.value
}
