package com.alladmin.hub.ui.editor

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AddPhotoAlternate
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Title
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.alladmin.hub.data.local.SiteEntity
import com.alladmin.hub.domain.UrlNormalizer
import java.io.File

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SiteEditorSheet(
    editingSite: SiteEntity?,
    defaultEntryType: String = SiteEntity.TYPE_ADMIN,
    onDismiss: () -> Unit,
    onSave: (
        id: Long?,
        rawUrl: String,
        customName: String,
        category: String,
        autoAppendAdmin: Boolean,
        openExternally: Boolean?,
        savedUsername: String,
        savedPassword: String,
        customIconUri: Uri?,
        removeCustomIcon: Boolean,
        entryType: String
    ) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    var entryType by remember(editingSite, defaultEntryType) {
        mutableStateOf(editingSite?.entryType ?: defaultEntryType)
    }
    var urlInput by remember(editingSite) { mutableStateOf(editingSite?.url.orEmpty()) }
    var nameInput by remember(editingSite) {
        mutableStateOf(if (editingSite?.isCustomName == true) editingSite.name else "")
    }
    var categoryInput by remember(editingSite) { mutableStateOf(editingSite?.category.orEmpty()) }
    var autoAdmin by remember(editingSite, defaultEntryType) {
        mutableStateOf(
            editingSite?.autoAppendAdmin ?: (defaultEntryType == SiteEntity.TYPE_ADMIN)
        )
    }
    var openExternally by remember(editingSite) { mutableStateOf(editingSite?.openExternally == true) }
    var usernameInput by remember(editingSite) { mutableStateOf(editingSite?.savedUsername.orEmpty()) }
    var passwordInput by remember(editingSite) { mutableStateOf(editingSite?.savedPassword.orEmpty()) }
    var showPassword by remember { mutableStateOf(false) }
    var pickedIconUri by remember(editingSite) { mutableStateOf<Uri?>(null) }
    var removeCustomIcon by remember(editingSite) { mutableStateOf(false) }
    var urlError by remember { mutableStateOf<String?>(null) }

    val iconPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri ->
        if (uri != null) {
            pickedIconUri = uri
            removeCustomIcon = false
        }
    }

    val previewUrl = remember(urlInput, autoAdmin, entryType) {
        val effectiveAuto = if (entryType == SiteEntity.TYPE_ADMIN) autoAdmin else false
        if (urlInput.isBlank()) "" else UrlNormalizer.normalize(urlInput, effectiveAuto)
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
        dragHandle = null
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 22.dp, vertical = 22.dp)
        ) {
            Text(
                text = when {
                    editingSite != null -> "تعديل البيانات"
                    entryType == SiteEntity.TYPE_ADMIN -> "إضافة صفحة أدمن جديدة"
                    else -> "إضافة موقع جديد"
                },
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = if (entryType == SiteEntity.TYPE_ADMIN) {
                    "أضف رابط الموقع وسيتكفل التطبيق بإضافة /admin وسحب الأيقونة والاسم تلقائياً"
                } else {
                    "أضف رابط الموقع للدخول إليه مباشرة مع سحب الأيقونة والاسم تلقائياً"
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Spacer(modifier = Modifier.height(14.dp))

            // Entry Type Switcher (Admin Page vs Regular Website)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant)
                    .padding(4.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                val isAdminSelected = entryType == SiteEntity.TYPE_ADMIN
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(10.dp))
                        .background(
                            if (isAdminSelected) MaterialTheme.colorScheme.primaryContainer
                            else androidx.compose.ui.graphics.Color.Transparent
                        )
                        .border(
                            if (isAdminSelected) 1.dp else 0.dp,
                            if (isAdminSelected) MaterialTheme.colorScheme.primary.copy(alpha = 0.55f)
                            else androidx.compose.ui.graphics.Color.Transparent,
                            RoundedCornerShape(10.dp)
                        )
                        .clickable {
                            entryType = SiteEntity.TYPE_ADMIN
                            autoAdmin = true
                        }
                        .padding(vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Shield,
                        contentDescription = null,
                        tint = if (isAdminSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "صفحة أدمن",
                        style = MaterialTheme.typography.titleSmall,
                        color = if (isAdminSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(10.dp))
                        .background(
                            if (!isAdminSelected) MaterialTheme.colorScheme.primaryContainer
                            else androidx.compose.ui.graphics.Color.Transparent
                        )
                        .border(
                            if (!isAdminSelected) 1.dp else 0.dp,
                            if (!isAdminSelected) MaterialTheme.colorScheme.primary.copy(alpha = 0.55f)
                            else androidx.compose.ui.graphics.Color.Transparent,
                            RoundedCornerShape(10.dp)
                        )
                        .clickable {
                            entryType = SiteEntity.TYPE_SITE
                            autoAdmin = false
                        }
                        .padding(vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Language,
                        contentDescription = null,
                        tint = if (!isAdminSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "موقع",
                        style = MaterialTheme.typography.titleSmall,
                        color = if (!isAdminSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            // Optional Custom Icon Picker from Device
            val existingIconFile = remember(editingSite, removeCustomIcon) {
                if (removeCustomIcon) null
                else editingSite?.faviconPath?.let { File(it) }?.takeIf { it.exists() && it.length() > 0 }
            }
            val hasCustomSelection = pickedIconUri != null ||
                (editingSite?.isCustomIcon == true && !removeCustomIcon)

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant)
                    .border(
                        1.dp,
                        MaterialTheme.colorScheme.outline.copy(alpha = 0.6f),
                        RoundedCornerShape(16.dp)
                    )
                    .clickable { iconPickerLauncher.launch("image/*") }
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(MaterialTheme.colorScheme.surface),
                    contentAlignment = Alignment.Center
                ) {
                    when {
                        pickedIconUri != null -> {
                            AsyncImage(
                                model = pickedIconUri,
                                contentDescription = "الأيقونة المختارة",
                                contentScale = ContentScale.Fit,
                                modifier = Modifier.size(48.dp)
                            )
                        }
                        existingIconFile != null -> {
                            AsyncImage(
                                model = existingIconFile,
                                contentDescription = "الأيقونة الحالية",
                                contentScale = ContentScale.Fit,
                                modifier = Modifier.size(48.dp)
                            )
                        }
                        else -> {
                            Icon(
                                imageVector = Icons.Rounded.AddPhotoAlternate,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "أيقونة مخصصة من الجهاز (اختياري)",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = if (hasCustomSelection) {
                            "اضغط لتغيير الصورة"
                        } else {
                            "اتركها فارغة لجلب أيقونة الموقع تلقائياً"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (hasCustomSelection) {
                    TextButton(
                        onClick = {
                            pickedIconUri = null
                            removeCustomIcon = true
                        }
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "إزالة",
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(2.dp))
                        Text("تلقائي")
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            OutlinedTextField(
                value = urlInput,
                onValueChange = {
                    urlInput = it
                    urlError = null
                },
                label = { Text("رابط الموقع") },
                placeholder = { Text("example.com") },
                leadingIcon = { Icon(Icons.Rounded.Link, contentDescription = null) },
                singleLine = true,
                isError = urlError != null,
                supportingText = urlError?.let { { Text(it) } },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth()
            )

            if (previewUrl.isNotBlank()) {
                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f))
                        .border(
                            1.dp,
                            MaterialTheme.colorScheme.primary.copy(alpha = 0.35f),
                            RoundedCornerShape(12.dp)
                        )
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Rounded.AutoAwesome,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "الرابط النهائي",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = previewUrl,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            OutlinedTextField(
                value = nameInput,
                onValueChange = { nameInput = it },
                label = { Text("اسم الموقع (اختياري)") },
                placeholder = { Text("اتركه فارغاً للجلب التلقائي") },
                leadingIcon = { Icon(Icons.Rounded.Title, contentDescription = null) },
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth()
            )

            Spacer(modifier = Modifier.height(14.dp))

            OutlinedTextField(
                value = categoryInput,
                onValueChange = { categoryInput = it },
                label = { Text("التصنيف (اختياري)") },
                placeholder = { Text("مثال: متاجر، عملاء، مشاريع") },
                leadingIcon = { Icon(Icons.Rounded.Folder, contentDescription = null) },
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth()
            )

            Spacer(modifier = Modifier.height(16.dp))

            Text(
                text = "بيانات تسجيل الدخول (تُحفظ محلياً وتُملأ تلقائياً)",
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.primary
            )
            Spacer(modifier = Modifier.height(8.dp))

            OutlinedTextField(
                value = usernameInput,
                onValueChange = { usernameInput = it },
                label = { Text("اسم المستخدم / الإيميل (اختياري)") },
                leadingIcon = { Icon(Icons.Rounded.Person, contentDescription = null) },
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth()
            )

            Spacer(modifier = Modifier.height(10.dp))

            OutlinedTextField(
                value = passwordInput,
                onValueChange = { passwordInput = it },
                label = { Text("كلمة المرور (اختياري)") },
                leadingIcon = { Icon(Icons.Rounded.Key, contentDescription = null) },
                trailingIcon = {
                    IconButton(onClick = { showPassword = !showPassword }) {
                        Icon(
                            imageVector = if (showPassword) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                            contentDescription = if (showPassword) "إخفاء" else "إظهار"
                        )
                    }
                },
                visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth()
            )

            Spacer(modifier = Modifier.height(16.dp))

            if (entryType == SiteEntity.TYPE_ADMIN) {
                SettingToggleRow(
                    title = "إضافة /admin تلقائياً",
                    subtitle = "أطفئها فقط إذا كان المسار مختلفاً مثل /wp-admin",
                    checked = autoAdmin,
                    onCheckedChange = { autoAdmin = it }
                )

                Spacer(modifier = Modifier.height(10.dp))
            }

            SettingToggleRow(
                title = "فتح في المتصفح الخارجي",
                subtitle = "بدلاً من المتصفح المدمج داخل التطبيق",
                checked = openExternally,
                onCheckedChange = { openExternally = it }
            )

            Spacer(modifier = Modifier.height(24.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                OutlinedButton(
                    onClick = onDismiss,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(50.dp)
                ) {
                    Text("إلغاء")
                }

                Button(
                    onClick = {
                        if (urlInput.trim().isEmpty()) {
                            urlError = "من فضلك أدخل رابط الموقع"
                            return@Button
                        }
                        onSave(
                            editingSite?.id,
                            urlInput,
                            nameInput,
                            categoryInput,
                            autoAdmin,
                            if (openExternally) true else null,
                            usernameInput,
                            passwordInput,
                            pickedIconUri,
                            removeCustomIcon,
                            entryType
                        )
                    },
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary
                    ),
                    modifier = Modifier
                        .weight(1.4f)
                        .height(50.dp)
                ) {
                    Icon(Icons.Rounded.Language, contentDescription = null)
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = if (editingSite == null) "إضافة الموقع" else "حفظ التعديلات",
                        fontWeight = FontWeight.Bold
                    )
                }
            }
            Spacer(modifier = Modifier.height(12.dp))
        }
    }
}

@Composable
private fun SettingToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Spacer(modifier = Modifier.width(12.dp))
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = MaterialTheme.colorScheme.onPrimary,
                checkedTrackColor = MaterialTheme.colorScheme.primary
            )
        )
    }
}
