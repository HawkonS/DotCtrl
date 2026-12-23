package tech.hawkon.dotctrl.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Email
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import tech.hawkon.dotctrl.BuildConfig
import tech.hawkon.dotctrl.R

private const val DOTCTRL_REPOSITORY_URL = "https://github.com/HawkonS/DotCtrl"

@Composable
internal fun AboutPage(
    onOpenLink: (String) -> Unit,
    onEmailContact: () -> Unit,
    onOpenAgreement: () -> Unit,
    onOpenUsageGuide: () -> Unit,
) {
    val context = LocalContext.current
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val minimumHeight = maxHeight
        Column(
            Modifier.fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .heightIn(min = minimumHeight)
                .padding(horizontal = 20.dp, vertical = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Image(
                painter = painterResource(R.drawable.ic_dotctrl_logo),
                contentDescription = null,
                modifier = Modifier.size(84.dp),
            )
            Spacer(Modifier.height(12.dp))
            Text(
                context.getString(R.string.ui_about_app_name),
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(8.dp))
            Text(
                context.getString(R.string.ui_about_tagline),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.secondary,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(28.dp))
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                AboutActionButton(
                    label = context.getString(R.string.ui_about_repository),
                    onClick = { onOpenLink(DOTCTRL_REPOSITORY_URL) },
                )
                AboutActionButton(
                    label = context.getString(R.string.ui_about_user_agreement),
                    onClick = onOpenAgreement,
                )
                AboutActionButton(
                    label = context.getString(R.string.ui_about_usage_guide),
                    onClick = onOpenUsageGuide,
                )
            }
            Spacer(Modifier.height(20.dp))
            Button(
                onClick = onEmailContact,
                modifier = Modifier.fillMaxWidth().heightIn(min = 50.dp),
                shape = RoundedCornerShape(16.dp),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                ),
            ) {
                Icon(Icons.Outlined.Email, null, Modifier.size(18.dp))
                Spacer(Modifier.width(9.dp))
                Text(
                    context.getString(R.string.ui_about_email_contact),
                    style = MaterialTheme.typography.labelLarge.copy(fontSize = 15.sp),
                    fontWeight = FontWeight.SemiBold,
                )
            }
            Spacer(Modifier.height(17.dp))
            Text(
                context.getString(R.string.ui_about_email_hint),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(2.dp))
            Text(
                context.getString(R.string.ui_about_email_address),
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .clickable(role = Role.Button, onClick = onEmailContact)
                    .padding(horizontal = 8.dp, vertical = 2.dp),
                style = MaterialTheme.typography.bodySmall,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.primary,
                textAlign = TextAlign.Center,
            )
        }
    }
}

@Composable
private fun RowScope.AboutActionButton(label: String, onClick: () -> Unit) {
    Box(
        Modifier.weight(1f)
            .heightIn(min = 38.dp)
            .clip(RoundedCornerShape(50))
            .background(MaterialTheme.colorScheme.secondaryContainer.copy(alpha = .62f))
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 6.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            label,
            style = MaterialTheme.typography.labelLarge.copy(fontSize = 13.sp, lineHeight = 17.sp),
            fontWeight = FontWeight.Medium,
            color = MaterialTheme.colorScheme.primary,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
internal fun AboutFooter() {
    val context = LocalContext.current
    val style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp, lineHeight = 18.sp)
    Column(
        Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(top = 10.dp, bottom = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            context.getString(R.string.ui_about_copyright),
            style = style,
            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = .78f),
            textAlign = TextAlign.Center,
        )
    }
}

private data class DocumentSection(val title: Int, val paragraphs: List<Int>)

private val agreementSections = listOf(
    DocumentSection(R.string.ui_agreement_section_scope, listOf(R.string.ui_agreement_scope_body)),
    DocumentSection(R.string.ui_agreement_section_usage, listOf(R.string.ui_agreement_usage_body)),
    DocumentSection(R.string.ui_agreement_section_license, listOf(R.string.ui_agreement_license_body)),
    DocumentSection(
        R.string.ui_agreement_section_liability,
        listOf(R.string.ui_agreement_liability_body, R.string.ui_agreement_liability_system_body),
    ),
    DocumentSection(R.string.ui_agreement_section_acceptance, listOf(R.string.ui_agreement_acceptance_body)),
)

private val usageGuideSections = listOf(
    DocumentSection(
        R.string.ui_usage_section_access,
        listOf(R.string.ui_usage_access_body, R.string.ui_usage_access_service_body),
    ),
    DocumentSection(
        R.string.ui_usage_section_single,
        listOf(R.string.ui_usage_single_body, R.string.ui_usage_single_picker_body),
    ),
    DocumentSection(
        R.string.ui_usage_section_scripts,
        listOf(R.string.ui_usage_scripts_body, R.string.ui_usage_scripts_actions_body),
    ),
    DocumentSection(
        R.string.ui_usage_section_overlay,
        listOf(R.string.ui_usage_overlay_body, R.string.ui_usage_overlay_running_body),
    ),
    DocumentSection(R.string.ui_usage_section_safety, listOf(R.string.ui_usage_safety_body)),
    DocumentSection(R.string.ui_usage_section_privacy, listOf(R.string.ui_usage_privacy_body)),
)

@Composable
internal fun AgreementPage() {
    AboutDocumentPage(
        sections = agreementSections,
        footerRes = R.string.ui_agreement_updated,
    )
}

@Composable
internal fun UsageGuidePage() {
    AboutDocumentPage(
        sections = usageGuideSections,
        footerRes = R.string.ui_usage_version,
        footerArgs = arrayOf(BuildConfig.VERSION_NAME),
    )
}

@Composable
private fun AboutDocumentPage(
    sections: List<DocumentSection>,
    footerRes: Int,
    footerArgs: Array<Any> = emptyArray(),
) {
    val context = LocalContext.current
    val bodyStyle = MaterialTheme.typography.bodyMedium.copy(lineHeight = 24.sp)
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(24.dp)) {
        sections.forEachIndexed { index, section ->
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    context.getString(section.title),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.secondary,
                )
                section.paragraphs.forEach { paragraph ->
                    Text(
                        context.getString(paragraph),
                        style = bodyStyle,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (index == sections.lastIndex) {
                    Text(
                        context.getString(footerRes, *footerArgs),
                        style = bodyStyle,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}
