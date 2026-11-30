package ye.alkamel.cardsender.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import ye.alkamel.cardsender.BuildConfig
import ye.alkamel.cardsender.LicenseManager
import ye.alkamel.cardsender.R
import ye.alkamel.cardsender.ui.components.AlKamelBadge
import ye.alkamel.cardsender.ui.components.AlKamelCard
import ye.alkamel.cardsender.ui.components.AlKamelHeroCard
import ye.alkamel.cardsender.ui.components.AlKamelPrimaryButton
import ye.alkamel.cardsender.ui.components.AlKamelTextField
import ye.alkamel.cardsender.ui.components.BadgeTone
import ye.alkamel.cardsender.ui.components.PremiumScreenBackground
import ye.alkamel.cardsender.ui.theme.AlKamelIcons
import ye.alkamel.cardsender.ui.theme.AlKamelSpacing
import ye.alkamel.cardsender.ui.theme.ArabicTextFormat

@Composable
fun ActivationScreen(
    onActivated: (licenseType: String) -> Unit
) {
    val context = LocalContext.current
    var code by rememberSaveable { mutableStateOf("") }
    var isVerifying by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    fun submitCode() {
        val trimmed = code.trim()
        if (trimmed.isBlank()) {
            errorMessage = "أدخل كود التفعيل أولاً"
            return
        }
        errorMessage = null
        isVerifying = true
        LicenseManager.activate(context, trimmed) { result ->
            isVerifying = false
            when (result) {
                is LicenseManager.Result.Success -> onActivated(result.type)
                is LicenseManager.Result.Error -> errorMessage = result.message
            }
        }
    }

    PremiumScreenBackground {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .safeDrawingPadding()
                .imePadding()
                .padding(horizontal = AlKamelSpacing.lg),
            contentAlignment = Alignment.Center
        ) {
        Column(
            modifier = Modifier
                .widthIn(max = 480.dp)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(vertical = AlKamelSpacing.xl),
            verticalArrangement = Arrangement.spacedBy(AlKamelSpacing.md)
        ) {
            AlKamelHeroCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = AlKamelIcons.License,
                        contentDescription = stringResource(R.string.activation_title),
                        tint = Color.White,
                        modifier = Modifier.size(40.dp)
                    )
                    AlKamelBadge(
                        label = "v${ArabicTextFormat.ltr(BuildConfig.VERSION_NAME)}",
                        tone = BadgeTone.GOLD,
                        showDot = false
                    )
                }
                Spacer(modifier = Modifier.height(AlKamelSpacing.sm))
                Text(
                    text = stringResource(R.string.app_name),
                    style = MaterialTheme.typography.headlineMedium,
                    color = Color.White
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = stringResource(R.string.activation_subtitle),
                    style = MaterialTheme.typography.bodySmall,
                    color = Color.White.copy(alpha = 0.86f)
                )
            }

            AlKamelCard {
                Text(
                    text = stringResource(R.string.activation_title),
                    style = MaterialTheme.typography.titleMedium
                )
                Spacer(modifier = Modifier.height(AlKamelSpacing.sm))
                AlKamelTextField(
                    value = code,
                    onValueChange = {
                        code = it
                        errorMessage = null
                    },
                    label = "كود التفعيل",
                    placeholder = stringResource(R.string.activation_hint),
                    leadingIcon = AlKamelIcons.Key,
                    errorText = errorMessage,
                    forceLtrContent = true,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { submitCode() }),
                    tag = "activation_code_input"
                )
                Spacer(modifier = Modifier.height(AlKamelSpacing.md))
                AlKamelPrimaryButton(
                    text = if (isVerifying) stringResource(R.string.activation_verifying) else stringResource(R.string.activation_action),
                    icon = AlKamelIcons.License,
                    loading = isVerifying,
                    modifier = Modifier.fillMaxWidth(),
                    tag = "activate_app_button",
                    onClick = ::submitCode
                )
            }

            AlKamelCard {
                Text(
                    text = "أنواع أكواد التفعيل",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.primary
                )
                Spacer(modifier = Modifier.height(AlKamelSpacing.xxs))
                Text(
                    text = stringResource(R.string.activation_types_note),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
    }
}
