package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeOut
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.BuildConfig
import com.example.R
import com.example.ui.theme.LocalAppTheme
import kotlinx.coroutines.delay

private const val SPLASH_DURATION_MS = 1000L

@Composable
fun BrowsonSplashScreen(
    visible: Boolean,
    onFinished: () -> Unit,
    modifier: Modifier = Modifier
) {
    val appTheme = LocalAppTheme.current

    LaunchedEffect(visible) {
        if (visible) {
            delay(SPLASH_DURATION_MS)
            onFinished()
        }
    }

    AnimatedVisibility(
        visible = visible,
        exit = fadeOut(animationSpec = tween(durationMillis = 180)),
        modifier = modifier
    ) {
        val infiniteTransition = rememberInfiniteTransition(label = "splash_logo_bounce")
        val bounceOffsetY by infiniteTransition.animateFloat(
            initialValue = 0f,
            targetValue = -18f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 250, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "bounce_offset_y"
        )
        val bounceScale by infiniteTransition.animateFloat(
            initialValue = 0.96f,
            targetValue = 1.06f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 250, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "bounce_scale"
        )

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(appTheme.background)
                .testTag("browson_splash_screen")
        ) {
            Column(
                modifier = Modifier.align(Alignment.Center),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Image(
                    painter = painterResource(id = R.drawable.browson_small_chakra_1797098971281),
                    contentDescription = "Browson Logo",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(96.dp)
                        .graphicsLayer {
                            translationY = bounceOffsetY
                            scaleX = bounceScale
                            scaleY = bounceScale
                        }
                        .clip(CircleShape)
                        .testTag("splash_logo")
                )

                Spacer(modifier = Modifier.height(20.dp))

                Text(
                    text = "Browson",
                    fontSize = 32.sp,
                    fontWeight = FontWeight.Bold,
                    color = appTheme.onSurface,
                    letterSpacing = 0.5.sp,
                    modifier = Modifier.testTag("splash_title")
                )

                Spacer(modifier = Modifier.height(4.dp))

                Text(
                    text = "Vilson Sonkar",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                    color = appTheme.onSurfaceVariant,
                    letterSpacing = 0.3.sp,
                    modifier = Modifier.testTag("splash_author")
                )
            }

            Text(
                text = "v${BuildConfig.VERSION_NAME}",
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
                color = appTheme.onSurfaceVariant.copy(alpha = 0.72f),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(bottom = 24.dp)
                    .testTag("splash_version")
            )
        }
    }
}
