package io.github.kry4onok.mediahub.client.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicSecureTextField
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedSecureTextField
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.editableText
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.mohamedrejeb.calf.ui.ExperimentalCalfUiApi
import com.mohamedrejeb.calf.ui.button.AdaptiveButton
import com.mohamedrejeb.calf.ui.button.CupertinoButton
import com.mohamedrejeb.calf.ui.button.CupertinoButtonDefaults
import com.mohamedrejeb.calf.ui.dialog.AdaptiveAlertDialog
import com.mohamedrejeb.calf.ui.dialog.AdaptiveBasicAlertDialog
import com.mohamedrejeb.calf.ui.dialog.uikit.AlertDialogIosAction
import com.mohamedrejeb.calf.ui.dialog.uikit.AlertDialogIosActionStyle
import com.mohamedrejeb.calf.ui.dialog.uikit.rememberAlertDialogIosProperties
import com.mohamedrejeb.calf.ui.navigation.AdaptiveScaffold
import com.mohamedrejeb.calf.ui.navigation.AdaptiveTopBar
import com.mohamedrejeb.calf.ui.navigation.UIKitNavigationBarConfiguration
import com.mohamedrejeb.calf.ui.navigation.UIKitUIBarButtonItem
import com.mohamedrejeb.calf.ui.progress.AdaptiveCircularProgressIndicator
import io.github.kry4onok.mediahub.client.core.network.MediaDto
import io.github.kry4onok.mediahub.client.ui.isAppleUI

data class ScreenAction(
    val title: String,
    val enabled: Boolean = true,
    val onClick: () -> Unit,
)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalCalfUiApi::class)
@Composable
fun ScreenFrame(
    title: String,
    onBack: (() -> Unit)? = null,
    actions: @Composable RowScope.() -> Unit = {},
    toolbarActions: List<ScreenAction> = emptyList(),
    content: @Composable (Modifier) -> Unit,
) {
    if (isAppleUI) {
        AdaptiveScaffold(topBar = {
            AdaptiveTopBar(
                iosTitle = title,
                iosLeadingItems = if (onBack == null) emptyList() else listOf(UIKitUIBarButtonItem.back("Назад", onBack)),
                iosTrailingItems =
                    toolbarActions.map { action ->
                        UIKitUIBarButtonItem.title(action.title, enabled = action.enabled, onClick = action.onClick)
                    },
                iosConfiguration =
                    UIKitNavigationBarConfiguration(
                        prefersLargeTitles = false,
                        titleColor = MaterialTheme.colorScheme.onSurface,
                    ),
            )
        }) { padding -> content(Modifier.fillMaxSize().padding(padding)) }
        return
    }
    Scaffold(topBar = {
        TopAppBar(title = { Text(title, style = MaterialTheme.typography.titleLarge) }, navigationIcon = {
            if (onBack != null) ActionButton(onClick = onBack) { Text("Назад") }
        }, actions = actions)
    }) { padding -> content(Modifier.fillMaxSize().padding(padding)) }
}

@Composable
fun Page(
    title: String,
    onBack: (() -> Unit)? = null,
    actions: @Composable RowScope.() -> Unit = {},
    toolbarActions: List<ScreenAction> = emptyList(),
    content: @Composable ColumnScope.() -> Unit,
) {
    ScreenFrame(title, onBack, actions, toolbarActions) { modifier ->
        Column(
            modifier.imePadding().verticalScroll(rememberScrollState()).padding(if (isAppleUI) 20.dp else 24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
            content = content,
        )
    }
}

@Composable
fun Heading(
    title: String,
    subtitle: String,
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(title, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.SemiBold)
        Text(subtitle, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
fun FormField(
    value: String,
    change: (String) -> Unit,
    label: String,
    error: String? = null,
    help: String? = null,
    enabled: Boolean = true,
    keyboard: KeyboardType = KeyboardType.Text,
) {
    if (isAppleUI) {
        AppleFieldContainer(label, error, help) {
            BasicTextField(
                value = value,
                onValueChange = change,
                enabled = enabled,
                singleLine = true,
                textStyle = MaterialTheme.typography.bodyLarge.copy(color = MaterialTheme.colorScheme.onSurface),
                cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                keyboardOptions = KeyboardOptions(keyboardType = keyboard, capitalization = KeyboardCapitalization.None),
                modifier = Modifier.fillMaxWidth().semantics { contentDescription = label },
            )
        }
        return
    }
    OutlinedTextField(
        value = value,
        onValueChange = change,
        modifier = Modifier.fillMaxWidth(),
        label = { Text(label) },
        enabled = enabled,
        singleLine = true,
        isError = error != null,
        keyboardOptions = KeyboardOptions(keyboardType = keyboard),
        supportingText =
            if (error != null || help != null) {
                { Text(error ?: help.orEmpty()) }
            } else {
                null
            },
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SecurePasswordField(
    state: TextFieldState,
    label: String,
    error: String?,
    help: String?,
    enabled: Boolean,
) {
    if (isAppleUI) {
        AppleFieldContainer(label, error, help) {
            BasicSecureTextField(
                state = state,
                enabled = enabled,
                textStyle = MaterialTheme.typography.bodyLarge.copy(color = MaterialTheme.colorScheme.onSurface),
                cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                modifier =
                    Modifier.fillMaxWidth().semantics {
                        contentDescription = label
                        editableText = AnnotatedString("•".repeat(state.text.length))
                    },
            )
        }
        return
    }
    OutlinedSecureTextField(
        state = state,
        modifier =
            Modifier.fillMaxWidth().semantics {
                // Preserve the text input actions while keeping secure content out of the AX value.
                editableText = AnnotatedString("•".repeat(state.text.length))
            },
        label = { Text(label) },
        enabled = enabled,
        isError = error != null,
        supportingText =
            if (error != null || help != null) {
                { Text(error ?: help.orEmpty()) }
            } else {
                null
            },
    )
}

@Composable
private fun AppleFieldContainer(
    label: String,
    error: String?,
    help: String?,
    content: @Composable () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
        Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Surface(
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            shape = RoundedCornerShape(10.dp),
            border = BorderStroke(1.dp, if (error != null) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.outlineVariant),
        ) {
            Box(
                Modifier.fillMaxWidth().heightIn(min = 48.dp).padding(horizontal = 12.dp, vertical = 13.dp),
                contentAlignment = Alignment.CenterStart,
            ) {
                content()
            }
        }
        (error ?: help)?.let {
            Text(
                it,
                style = MaterialTheme.typography.bodySmall,
                color =
                    if (error !=
                        null
                    ) {
                        MaterialTheme.colorScheme.error
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
            )
        }
    }
}

@Composable
fun ProgressButton(
    label: String,
    pending: Boolean,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    AdaptiveButton(onClick = onClick, enabled = enabled && !pending, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            if (pending) AdaptiveCircularProgressIndicator(Modifier.size(20.dp))
            Text(if (pending) "Выполняем…" else label)
        }
    }
}

@Composable
fun ActionButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    destructive: Boolean = false,
    content: @Composable RowScope.() -> Unit,
) {
    val color = if (destructive) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
    if (isAppleUI) {
        CupertinoButton(
            onClick = onClick,
            enabled = enabled,
            modifier = modifier.heightIn(min = 44.dp),
            shape = RoundedCornerShape(10.dp),
            colors = CupertinoButtonDefaults.borderedButtonColors(contentColor = color, containerColor = color.copy(alpha = .10f)),
            content = content,
        )
        return
    }
    OutlinedButton(
        onClick = onClick,
        modifier = modifier.heightIn(min = 44.dp),
        enabled = enabled,
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, color.copy(alpha = if (enabled) .65f else .2f)),
        colors = ButtonDefaults.outlinedButtonColors(contentColor = color),
        content = content,
    )
}

@Composable
fun Notice(
    text: String,
    error: Boolean = false,
    action: String? = null,
    onAction: (() -> Unit)? = null,
) {
    Surface(
        color = if (error) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.primaryContainer,
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(text, style = MaterialTheme.typography.bodyMedium)
            if (action != null && onAction != null) ActionButton(onClick = onAction) { Text(action) }
        }
    }
}

@Composable
fun Loading(text: String = "Загружаем…") {
    Row(
        Modifier.fillMaxWidth().padding(vertical = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AdaptiveCircularProgressIndicator(Modifier.size(24.dp))
        Text(text, style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
fun Confirm(
    title: String,
    message: String,
    confirm: String,
    onConfirm: () -> Unit,
    onCancel: () -> Unit,
    destructive: Boolean = false,
) {
    if (isAppleUI) {
        AdaptiveAlertDialog(
            title = title,
            text = message,
            confirmText = confirm,
            dismissText = "Отмена",
            onConfirm = onConfirm,
            onDismiss = onCancel,
            iosConfirmButtonStyle = if (destructive) AlertDialogIosActionStyle.Destructive else AlertDialogIosActionStyle.Default,
            iosDismissButtonStyle = AlertDialogIosActionStyle.Cancel,
            iosConfirmButtonIsPreferred = !destructive,
        )
        return
    }
    AlertDialog(
        onDismissRequest = onCancel,
        title = { Text(title) },
        text = { Text(message) },
        confirmButton = { ActionButton(onClick = onConfirm, destructive = destructive) { Text(confirm) } },
        dismissButton = { ActionButton(onClick = onCancel) { Text("Отмена") } },
    )
}

@Composable
fun ChoiceChips(
    options: List<Pair<String?, String>>,
    selected: String?,
    select: (String?) -> Unit,
    enabled: Boolean = true,
) {
    if (isAppleUI) {
        val fixedSegments = options.size <= 4 && LocalDensity.current.fontScale <= 1.3f
        Row(
            Modifier
                .fillMaxWidth()
                .then(if (!fixedSegments) Modifier.horizontalScroll(rememberScrollState()) else Modifier)
                .clip(RoundedCornerShape(9.dp))
                .background(MaterialTheme.colorScheme.surfaceContainer)
                .padding(3.dp),
            horizontalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            options.forEach { (value, label) ->
                val active = value == selected
                Box(
                    Modifier
                        .then(if (fixedSegments) Modifier.weight(1f) else Modifier)
                        .clip(RoundedCornerShape(7.dp))
                        .background(if (active) MaterialTheme.colorScheme.surfaceContainerLow else Color.Transparent)
                        .selectable(active, enabled = enabled, role = Role.Tab, onClick = { select(value) })
                        .heightIn(min = 44.dp)
                        .padding(horizontal = if (fixedSegments) 6.dp else 14.dp, vertical = 10.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        label,
                        style = MaterialTheme.typography.bodySmall,
                        maxLines = 1,
                        softWrap = false,
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                        fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
                    )
                }
            }
        }
        return
    }
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        options.forEach { (value, label) ->
            FilterChip(
                selected = value == selected,
                onClick = { select(value) },
                label = { Text(label) },
                enabled = enabled,
                shape = RoundedCornerShape(24.dp),
                colors =
                    FilterChipDefaults.filterChipColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainer,
                        selectedContainerColor = MaterialTheme.colorScheme.primary,
                        selectedLabelColor = MaterialTheme.colorScheme.onPrimary,
                    ),
            )
        }
    }
}

@Composable
fun MediaCard(
    media: MediaDto,
    onClick: () -> Unit,
    enabled: Boolean = true,
    extra: @Composable ColumnScope.() -> Unit = {},
) {
    Card(
        onClick = onClick,
        enabled = enabled,
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
    ) {
        Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
                Surface(shape = RoundedCornerShape(14.dp), color = MaterialTheme.colorScheme.primaryContainer) {
                    Box(Modifier.size(56.dp), contentAlignment = Alignment.Center) { MediaSymbol("catalog") }
                }
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(media.title, style = MaterialTheme.typography.titleMedium, maxLines = 3, overflow = TextOverflow.Ellipsis)
                    Text(
                        "${mediaType(media.type)} · ${media.totalUnits} ${if (media.totalUnits == 1) "часть" else "частей"}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            Text("Сообщество: ${rating(media.communityRating)} · оценок: ${media.ratingsCount}", style = MaterialTheme.typography.bodySmall)
            Text("Внешняя оценка: ${rating(media.externalRating)}", style = MaterialTheme.typography.bodySmall)
            extra()
        }
    }
}

@Composable
fun MediaSymbol(kind: String) {
    val color = MaterialTheme.colorScheme.primary
    Canvas(Modifier.size(24.dp)) {
        val stroke = Stroke(width = 1.8.dp.toPx())
        when (kind) {
            "profile" -> {
                drawCircle(color, size.width * .18f, Offset(size.width / 2, size.height * .28f), style = stroke)
                drawArc(
                    color,
                    180f,
                    180f,
                    false,
                    Offset(
                        size.width * .12f,
                        size.height * .48f,
                    ),
                    Size(size.width * .76f, size.height * .66f),
                    style = stroke,
                )
            }
            "library" -> {
                for (i in 0..2) {
                    val x =
                        size.width * (.16f + .3f * i)
                    drawLine(color, Offset(x, size.height * .18f), Offset(x, size.height * .85f), 2.5.dp.toPx())
                }
            }
            else -> {
                drawRoundRect(
                    color,
                    Offset(size.width * .08f, size.height * .15f),
                    Size(size.width * .84f, size.height * .7f),
                    CornerRadius(3.dp.toPx()),
                    style = stroke,
                )
                drawLine(
                    color,
                    Offset(
                        size.width * .3f,
                        size.height * .15f,
                    ),
                    Offset(size.width * .3f, size.height * .85f),
                    1.8.dp.toPx(),
                )
                drawLine(
                    color,
                    Offset(
                        size.width * .7f,
                        size.height * .15f,
                    ),
                    Offset(size.width * .7f, size.height * .85f),
                    1.8.dp.toPx(),
                )
            }
        }
    }
}

fun mediaType(type: String): String =
    when (type) {
        "MOVIE" -> "Фильм"
        "SERIES" -> "Сериал"
        "ANIME" -> "Аниме"
        else -> type
    }

fun libraryStatus(status: String): String =
    when (status) {
        "PLANNED" -> "В планах"
        "IN_PROGRESS" -> "Смотрю"
        "ON_HOLD" -> "На паузе"
        "COMPLETED" -> "Завершено"
        "DROPPED" -> "Брошено"
        else -> status
    }

fun rating(value: Double?): String = value?.let { (kotlin.math.round(it * 10) / 10).toString().replace('.', ',') } ?: "пока нет"

@OptIn(ExperimentalCalfUiApi::class)
@Composable
fun UnsavedChangesDialog(
    message: String,
    primaryLabel: String,
    onPrimary: () -> Unit,
    onDiscard: () -> Unit,
    onCancel: () -> Unit,
) {
    if (isAppleUI) {
        AdaptiveBasicAlertDialog(
            onDismissRequest = onCancel,
            iosProperties =
                rememberAlertDialogIosProperties(
                    title = "Несохранённые изменения",
                    text = message,
                    actions =
                        listOf(
                            AlertDialogIosAction(primaryLabel, AlertDialogIosActionStyle.Default, onClick = onPrimary),
                            AlertDialogIosAction("Выйти без сохранения", AlertDialogIosActionStyle.Destructive, onClick = onDiscard),
                            AlertDialogIosAction("Отмена", AlertDialogIosActionStyle.Cancel, onClick = onCancel),
                        ),
                ),
            materialContent = {},
        )
    } else {
        AlertDialog(
            onDismissRequest = onCancel,
            title = { Text("Несохранённые изменения") },
            text = { Text(message) },
            confirmButton = { ActionButton(onClick = onPrimary) { Text(primaryLabel) } },
            dismissButton = {
                Column {
                    ActionButton(onClick = onDiscard, destructive = true) { Text("Выйти без сохранения") }
                    ActionButton(onClick = onCancel) { Text("Отмена") }
                }
            },
        )
    }
}
