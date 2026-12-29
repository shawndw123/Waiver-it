package com.example.ui.components

import androidx.annotation.StringRes
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoFixHigh
import androidx.compose.material.icons.outlined.BrokenImage
import androidx.compose.material.icons.outlined.BuildCircle
import androidx.compose.material.icons.outlined.CarRepair
import androidx.compose.material.icons.outlined.Chair
import androidx.compose.material.icons.outlined.Label
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DirectionsCar
import androidx.compose.material.icons.rounded.ReportProblem
import androidx.compose.material.icons.rounded.Verified
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.WaiverCategory
import com.example.ui.theme.PlateLargeTextStyle
import com.example.ui.theme.PlateTextStyle
import com.example.ui.theme.StatNumberTextStyle
import java.text.DateFormat
import java.util.Date
import java.util.Locale

@Composable
fun RegistrationPlateBadge(
    registrationNumber: String,
    modifier: Modifier = Modifier,
    large: Boolean = false
) {
    val shape = RoundedCornerShape(if (large) 10.dp else 8.dp)
    Surface(
        modifier = modifier,
        shape = shape,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(
            width = if (large) 1.5.dp else 1.2.dp,
            color = MaterialTheme.colorScheme.primary
        )
    ) {
        Row(
            modifier = Modifier.height(IntrinsicSize.Min),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .fillMaxHeight()
                    .background(MaterialTheme.colorScheme.primary)
                    .padding(horizontal = if (large) 8.dp else 6.dp, vertical = 4.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = stringResource(R.string.label_registration_short),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onPrimary
                )
            }
            Text(
                text = registrationNumber,
                style = if (large) PlateLargeTextStyle else PlateTextStyle,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(
                    horizontal = if (large) 14.dp else 10.dp,
                    vertical = if (large) 8.dp else 5.dp
                )
            )
        }
    }
}

@Composable
fun WaiverStatusBadge(
    activeCount: Int,
    modifier: Modifier = Modifier
) {
    val hasWaivers = activeCount > 0
    val containerColor = if (hasWaivers) {
        MaterialTheme.colorScheme.secondaryContainer
    } else {
        MaterialTheme.colorScheme.tertiaryContainer
    }
    val contentColor = if (hasWaivers) {
        MaterialTheme.colorScheme.onSecondaryContainer
    } else {
        MaterialTheme.colorScheme.onTertiaryContainer
    }
    val label = when (activeCount) {
        0 -> stringResource(R.string.badge_clear_status)
        1 -> stringResource(R.string.badge_waiver_count_one)
        else -> stringResource(R.string.badge_waiver_count_many, activeCount)
    }

    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(999.dp),
        color = containerColor
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Icon(
                imageVector = if (hasWaivers) Icons.Rounded.ReportProblem else Icons.Rounded.CheckCircle,
                contentDescription = null,
                tint = contentColor,
                modifier = Modifier.size(14.dp)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = contentColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
fun FleetTelemetryStrip(
    totalVehicles: Int,
    totalActiveWaivers: Int,
    clearUnits: Int,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        TelemetryStatTile(
            label = stringResource(R.string.stat_total_vehicles),
            value = totalVehicles.toString(),
            icon = Icons.Rounded.DirectionsCar,
            accentColor = MaterialTheme.colorScheme.primary,
            containerColor = MaterialTheme.colorScheme.surface,
            modifier = Modifier.weight(1f)
        )
        TelemetryStatTile(
            label = stringResource(R.string.stat_active_waivers),
            value = totalActiveWaivers.toString(),
            icon = Icons.Rounded.ReportProblem,
            accentColor = MaterialTheme.colorScheme.secondary,
            containerColor = MaterialTheme.colorScheme.surface,
            modifier = Modifier.weight(1f)
        )
        TelemetryStatTile(
            label = stringResource(R.string.stat_clear_units),
            value = clearUnits.toString(),
            icon = Icons.Rounded.Verified,
            accentColor = MaterialTheme.colorScheme.tertiary,
            containerColor = MaterialTheme.colorScheme.surface,
            modifier = Modifier.weight(1f)
        )
    }
}

@Composable
private fun TelemetryStatTile(
    label: String,
    value: String,
    icon: ImageVector,
    accentColor: Color,
    containerColor: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = MaterialTheme.shapes.medium,
        color = containerColor,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(22.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(accentColor.copy(alpha = 0.14f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = accentColor,
                        modifier = Modifier.size(14.dp)
                    )
                }
                Spacer(modifier = Modifier.width(2.dp))
                Text(
                    text = value,
                    style = StatNumberTextStyle,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@StringRes
fun WaiverCategory.labelRes(): Int = when (this) {
    WaiverCategory.MINOR_DENT -> R.string.cat_minor_dent
    WaiverCategory.PAINT_SCUFF -> R.string.cat_paint_scuff
    WaiverCategory.INTERIOR_WEAR -> R.string.cat_interior_wear
    WaiverCategory.GLASS_CHIP -> R.string.cat_glass_chip
    WaiverCategory.TRIM_DECAL -> R.string.cat_trim_decal
    WaiverCategory.OTHER -> R.string.cat_other
}

fun WaiverCategory.icon(): ImageVector = when (this) {
    WaiverCategory.MINOR_DENT -> Icons.Outlined.CarRepair
    WaiverCategory.PAINT_SCUFF -> Icons.Outlined.AutoFixHigh
    WaiverCategory.INTERIOR_WEAR -> Icons.Outlined.Chair
    WaiverCategory.GLASS_CHIP -> Icons.Outlined.BrokenImage
    WaiverCategory.TRIM_DECAL -> Icons.Outlined.Label
    WaiverCategory.OTHER -> Icons.Outlined.BuildCircle
}

fun formatTrackerDate(timestamp: Long): String {
    val formatter = DateFormat.getDateInstance(DateFormat.MEDIUM, Locale.getDefault())
    return formatter.format(Date(timestamp))
}
