package com.example.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.ui.theme.ZiiPurple
import kotlinx.coroutines.delay

/**
 * Displays the user's official ZiiYou! transparent logo (or compact geometric mark + wordmark).
 */
@Composable
fun ZiiYouLogoFull(
    modifier: Modifier = Modifier,
    height: Dp = 28.dp,
) {
    Image(
        painter = painterResource(R.drawable.ziiyou_logo_full),
        contentDescription = stringResource(R.string.cd_ziiyou_logo),
        contentScale = ContentScale.Fit,
        modifier = modifier
            .height(height)
            .widthIn(max = 160.dp),
    )
}

@Composable
fun ZiiYouMarkTile(
    size: Dp = 30.dp,
    modifier: Modifier = Modifier,
) {
    val innerPad = (size * 0.14f).coerceAtLeast(2.dp)
    Box(
        modifier = modifier
            .size(size)
            .clip(RoundedCornerShape((size * 0.28f).coerceAtLeast(5.dp)))
            .background(Color.White)
            .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape((size * 0.28f).coerceAtLeast(5.dp)))
            .padding(innerPad),
        contentAlignment = Alignment.Center,
    ) {
        Image(
            painter = painterResource(R.drawable.ziiyou_mark),
            contentDescription = stringResource(R.string.cd_ziiyou_logo),
            contentScale = ContentScale.Fit,
            modifier = Modifier.fillMaxSize(),
        )
    }
}

@Composable
fun ZiiYouWordmark(
    fontSizeSp: Float = 15f,
    modifier: Modifier = Modifier,
) {
    Row(modifier = modifier, verticalAlignment = Alignment.CenterVertically) {
        Text(
            text = "Zii ",
            fontSize = fontSizeSp.sp,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface,
        )
        Text(
            text = "You!",
            fontSize = fontSizeSp.sp,
            fontWeight = FontWeight.Bold,
            color = ZiiPurple,
        )
    }
}

/**
 * Vertical sliding "Powered by" ticker mirroring web PoweredByBadge.tsx.
 */
@Composable
fun PoweredByBadge(modifier: Modifier = Modifier) {
    var slideIdx by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(3800L)
            slideIdx = (slideIdx + 1) % 2
        }
    }

    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text(
            text = "Powered by",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.72f),
        )
        AnimatedContent(
            targetState = slideIdx,
            transitionSpec = {
                (slideInVertically { it } + fadeIn()) togetherWith
                    (slideOutVertically { -it } + fadeOut())
            },
            label = "powered_by_ticker",
        ) { idx ->
            if (idx == 0) {
                Image(
                    painter = painterResource(R.drawable.padatilmu_logo),
                    contentDescription = stringResource(R.string.cd_powered_by_padat),
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .height(16.dp)
                        .widthIn(max = 110.dp),
                )
            } else {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Image(
                        painter = painterResource(R.drawable.google_studio_logo),
                        contentDescription = stringResource(R.string.cd_powered_by_studio),
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(Modifier.width(5.dp))
                    Text(
                        text = "google studio",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}
