package com.example.ui.components

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import androidx.annotation.DrawableRes
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.ui.theme.PixelCardBlack
import com.example.ui.theme.PixelCardElevated
import com.example.ui.theme.PixelWarmPeach

enum class AppIconVariant(
    val aliasClassName: String,
    val label: String,
    val subtitle: String,
    @DrawableRes val previewDrawableRes: Int
) {
    DARK(
        aliasClassName = "com.example.MainActivityDark",
        label = "Dark",
        subtitle = "True-black backdrop",
        previewDrawableRes = R.drawable.ic_app_icon_preview_dark
    ),
    LIGHT(
        aliasClassName = "com.example.MainActivityLight",
        label = "Light",
        subtitle = "Bright white backdrop",
        previewDrawableRes = R.drawable.ic_app_icon_preview_light
    )
}

/**
 * Switches between the Dark and Light launcher <activity-alias> entries safely.
 * Always enables the target alias BEFORE disabling the previous alias so the app
 * never loses its launcher entry and MainActivity remains directly launchable.
 */
object AppIconManager {

    fun currentIcon(context: Context): AppIconVariant {
        val appContext = context.applicationContext
        val pm = appContext.packageManager
        val lightComponent = ComponentName(appContext.packageName, AppIconVariant.LIGHT.aliasClassName)
        val lightState = pm.getComponentEnabledSetting(lightComponent)
        return if (lightState == PackageManager.COMPONENT_ENABLED_STATE_ENABLED) {
            AppIconVariant.LIGHT
        } else {
            AppIconVariant.DARK
        }
    }

    fun switchIcon(context: Context, target: AppIconVariant): Boolean {
        return try {
            val appContext = context.applicationContext
            val pm = appContext.packageManager
            val enableComponent = ComponentName(appContext.packageName, target.aliasClassName)
            val other = if (target == AppIconVariant.DARK) AppIconVariant.LIGHT else AppIconVariant.DARK
            val disableComponent = ComponentName(appContext.packageName, other.aliasClassName)

            pm.setComponentEnabledSetting(
                enableComponent,
                PackageManager.COMPONENT_ENABLED_STATE_ENABLED,
                PackageManager.DONT_KILL_APP
            )
            pm.setComponentEnabledSetting(
                disableComponent,
                PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
                PackageManager.DONT_KILL_APP
            )
            true
        } catch (_: Exception) {
            false
        }
    }
}

@Composable
fun AppIconPickerCard(
    selectedIcon: AppIconVariant,
    onSelectIcon: (AppIconVariant) -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(22.dp),
        color = PixelCardBlack,
        border = BorderStroke(1.dp, PixelWarmPeach.copy(alpha = 0.24f)),
        modifier = modifier
            .fillMaxWidth()
            .testTag("app_icon_picker_card")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = "App Icon",
                    style = MaterialTheme.typography.titleSmall,
                    color = Color.White,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = "Choose which SkyPulse icon appears on your home screen",
                    style = MaterialTheme.typography.bodySmall,
                    color = Color.White.copy(alpha = 0.68f)
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                AppIconVariant.entries.forEach { variant ->
                    val isSelected = variant == selectedIcon
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = if (isSelected) PixelWarmPeach.copy(alpha = 0.14f) else PixelCardElevated,
                        border = BorderStroke(
                            width = if (isSelected) 1.5.dp else 1.dp,
                            color = if (isSelected) PixelWarmPeach else Color.White.copy(alpha = 0.12f)
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 112.dp)
                            .clip(RoundedCornerShape(18.dp))
                            .clickable { onSelectIcon(variant) }
                            .testTag("app_icon_option_${variant.name}")
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 14.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Image(
                                painter = painterResource(id = variant.previewDrawableRes),
                                contentDescription = "${variant.label} SkyPulse app icon preview",
                                modifier = Modifier
                                    .size(56.dp)
                                    .clip(RoundedCornerShape(14.dp))
                            )
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(
                                    text = variant.label,
                                    style = MaterialTheme.typography.labelLarge,
                                    color = if (isSelected) PixelWarmPeach else Color.White,
                                    fontWeight = FontWeight.SemiBold
                                )
                                if (isSelected) {
                                    Icon(
                                        imageVector = Icons.Filled.CheckCircle,
                                        contentDescription = "Selected icon",
                                        tint = PixelWarmPeach,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                            Text(
                                text = variant.subtitle,
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White.copy(alpha = 0.62f)
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(0.dp))
        }
    }
}
