package com.example.ui.screens

import android.content.res.Configuration
import androidx.annotation.StringRes
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Assignment
import androidx.compose.material.icons.filled.Bookmarks
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Collections
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.PhotoSizeSelectLarge
import androidx.compose.material.icons.filled.Print
import androidx.compose.material.icons.filled.PrivacyTip
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.SearchOff
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.ui.components.ToolGridItem
import com.example.ui.theme.LocalSmartDocColors
import com.example.ui.theme.ToolConvertCoral
import com.example.ui.theme.ToolIdCardEmerald
import com.example.ui.theme.ToolLockTealDark
import com.example.ui.theme.ToolOcrAmber
import com.example.ui.theme.ToolSignOrange
import com.example.ui.theme.ToolSplitPurple
import com.example.ui.theme.ToolSummaryCyan
import java.util.Locale

private data class MoreToolItemSpec(
    @StringRes val labelRes: Int,
    val icon: ImageVector,
    val accent: Color,
    val testTag: String,
    val extraSearchTerms: String = "",
    val onClick: () -> Unit,
)

private data class MoreToolSectionSpec(
    @StringRes val titleRes: Int,
    val testTag: String,
    val items: List<MoreToolItemSpec>,
)

@Composable
fun MoreToolsScreen(
    onBack: () -> Unit,
    onOpenConvert: () -> Unit,
    onOpenSecureRedact: () -> Unit,
    onOpenFormFiller: () -> Unit,
    onOpenBookmarksToc: () -> Unit,
    onOpenMetadataEditor: () -> Unit,
    onOpenExtractImages: () -> Unit,
    onOpenLongImage: () -> Unit,
    onOpenPrintPdf: () -> Unit,
    onOpenBatchProcess: () -> Unit,
) {
    val extended = LocalSmartDocColors.current
    val context = LocalContext.current
    var searchQuery by rememberSaveable { mutableStateOf("") }

    // Preload both English and Hindi resources so search always matches both languages
    val bilingualResources = remember(context) {
        val enConfig = Configuration(context.resources.configuration).apply { setLocale(Locale("en")) }
        val hiConfig = Configuration(context.resources.configuration).apply { setLocale(Locale("hi")) }
        val enRes = runCatching { context.createConfigurationContext(enConfig).resources }.getOrDefault(context.resources)
        val hiRes = runCatching { context.createConfigurationContext(hiConfig).resources }.getOrDefault(context.resources)
        enRes to hiRes
    }

    val allSections = remember(
        onOpenConvert,
        onOpenSecureRedact,
        onOpenFormFiller,
        onOpenBookmarksToc,
        onOpenMetadataEditor,
        onOpenExtractImages,
        onOpenLongImage,
        onOpenPrintPdf,
        onOpenBatchProcess,
    ) {
        listOf(
            MoreToolSectionSpec(
                titleRes = R.string.more_tools_section_convert,
                testTag = "more_tools_section_convert",
                items = listOf(
                    MoreToolItemSpec(
                        labelRes = R.string.more_tools_tile_convert,
                        icon = Icons.Filled.SwapHoriz,
                        accent = ToolConvertCoral,
                        testTag = "more_tool_convert",
                        extraSearchTerms = "pdf jpg png txt word excel powerpoint ppt image text html web url इमेज टेक्स्ट वर्ड एक्सेल वेब कन्वर्ट",
                        onClick = onOpenConvert,
                    ),
                ),
            ),
            MoreToolSectionSpec(
                titleRes = R.string.more_tools_section_protect,
                testTag = "more_tools_section_protect",
                items = listOf(
                    MoreToolItemSpec(
                        labelRes = R.string.tool_secure_redact,
                        icon = Icons.Filled.PrivacyTip,
                        accent = Color(0xFFDC2626),
                        testTag = "more_tool_secure_redact",
                        extraSearchTerms = "redact hide sensitive privacy रिडैक्ट गोपनीय",
                        onClick = onOpenSecureRedact,
                    ),
                    MoreToolItemSpec(
                        labelRes = R.string.tool_form_filler,
                        icon = Icons.Filled.Assignment,
                        accent = ToolIdCardEmerald,
                        testTag = "more_tool_form_filler",
                        extraSearchTerms = "form fill acroform फ़ॉर्म भरें",
                        onClick = onOpenFormFiller,
                    ),
                    MoreToolItemSpec(
                        labelRes = R.string.tool_bookmarks_toc,
                        icon = Icons.Filled.Bookmarks,
                        accent = ToolSplitPurple,
                        testTag = "more_tool_bookmarks_toc",
                        extraSearchTerms = "bookmarks table of contents outline toc बुकमार्क विषय सूची",
                        onClick = onOpenBookmarksToc,
                    ),
                    MoreToolItemSpec(
                        labelRes = R.string.tool_metadata_editor,
                        icon = Icons.Filled.Info,
                        accent = ToolSummaryCyan,
                        testTag = "more_tool_metadata_editor",
                        extraSearchTerms = "metadata author title keywords properties मेटाडेटा लेखक",
                        onClick = onOpenMetadataEditor,
                    ),
                ),
            ),
            MoreToolSectionSpec(
                titleRes = R.string.more_tools_section_extra,
                testTag = "more_tools_section_extra",
                items = listOf(
                    MoreToolItemSpec(
                        labelRes = R.string.tool_extract_images,
                        icon = Icons.Filled.Collections,
                        accent = ToolOcrAmber,
                        testTag = "more_tool_extract_images",
                        extraSearchTerms = "extract images photos pictures इमेज निकालें फ़ोटो",
                        onClick = onOpenExtractImages,
                    ),
                    MoreToolItemSpec(
                        labelRes = R.string.tool_long_image,
                        icon = Icons.Filled.PhotoSizeSelectLarge,
                        accent = ToolConvertCoral,
                        testTag = "more_tool_long_image",
                        extraSearchTerms = "long image scroll stitch लंबी इमेज",
                        onClick = onOpenLongImage,
                    ),
                    MoreToolItemSpec(
                        labelRes = R.string.tool_print_pdf,
                        icon = Icons.Filled.Print,
                        accent = ToolLockTealDark,
                        testTag = "more_tool_print_pdf",
                        extraSearchTerms = "print printer प्रिंट",
                        onClick = onOpenPrintPdf,
                    ),
                    MoreToolItemSpec(
                        labelRes = R.string.tool_batch_process,
                        icon = Icons.Filled.Layers,
                        accent = ToolSignOrange,
                        testTag = "more_tool_batch_process",
                        extraSearchTerms = "batch bulk multiple compress watermark lock page numbers बैच प्रोसेस",
                        onClick = onOpenBatchProcess,
                    ),
                ),
            ),
        )
    }

    val filteredSections = remember(searchQuery, allSections, bilingualResources) {
        val q = searchQuery.trim().lowercase(Locale.ROOT)
        if (q.isEmpty()) {
            allSections
        } else {
            val (enRes, hiRes) = bilingualResources
            allSections.mapNotNull { section ->
                val sectionEn = runCatching { enRes.getString(section.titleRes) }.getOrDefault("").lowercase(Locale.ROOT)
                val sectionHi = runCatching { hiRes.getString(section.titleRes) }.getOrDefault("").lowercase(Locale.ROOT)
                val matchedItems = section.items.filter { item ->
                    val nameEn = runCatching { enRes.getString(item.labelRes) }.getOrDefault("").lowercase(Locale.ROOT)
                    val nameHi = runCatching { hiRes.getString(item.labelRes) }.getOrDefault("").lowercase(Locale.ROOT)
                    val extra = item.extraSearchTerms.lowercase(Locale.ROOT)
                    nameEn.contains(q) || nameHi.contains(q) || extra.contains(q) ||
                        sectionEn.contains(q) || sectionHi.contains(q)
                }
                if (matchedItems.isEmpty()) null else section.copy(items = matchedItems)
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .testTag("more_tools_screen"),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(210.dp)
                .background(extended.headerGradientBrush),
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding(),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            // Top App Bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 720.dp)
                    .padding(horizontal = 4.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier
                        .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                        .testTag("more_tools_back_button"),
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = stringResource(R.string.viewer_back_desc),
                        tint = MaterialTheme.colorScheme.onBackground,
                    )
                }
                Text(
                    text = stringResource(R.string.home_more_tools),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onBackground,
                    modifier = Modifier
                        .weight(1f)
                        .padding(start = 4.dp),
                )
            }

            // Bilingual Search Bar (English & Hindi)
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = {
                    Text(
                        text = stringResource(R.string.more_tools_search_hint),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                },
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Filled.Search,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                    )
                },
                trailingIcon = {
                    if (searchQuery.isNotEmpty()) {
                        IconButton(
                            onClick = { searchQuery = "" },
                            modifier = Modifier.testTag("more_tools_search_clear_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Clear,
                                contentDescription = stringResource(R.string.more_tools_search_clear),
                            )
                        }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                    unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                    focusedBorderColor = MaterialTheme.colorScheme.primary,
                    unfocusedBorderColor = extended.cardBorder,
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 720.dp)
                    .padding(horizontal = 16.dp, vertical = 6.dp)
                    .testTag("more_tools_search_input"),
            )

            if (filteredSections.isEmpty()) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(32.dp)
                        .testTag("more_tools_empty_search"),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Icon(
                        imageVector = Icons.Filled.SearchOff,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(56.dp),
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    Text(
                        text = stringResource(R.string.more_tools_no_results),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .widthIn(max = 720.dp)
                        .testTag("more_tools_sections_list"),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    filteredSections.forEach { section ->
                        item(key = section.testTag) {
                            Card(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag(section.testTag),
                                shape = RoundedCornerShape(18.dp),
                                colors = CardDefaults.cardColors(
                                    containerColor = MaterialTheme.colorScheme.surfaceContainer,
                                ),
                                elevation = CardDefaults.cardElevation(
                                    defaultElevation = if (extended.isDark) 0.dp else 1.5.dp,
                                ),
                                border = BorderStroke(1.dp, extended.cardBorder),
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp, vertical = 14.dp),
                                    verticalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    Text(
                                        text = stringResource(section.titleRes),
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.padding(horizontal = 4.dp),
                                    )
                                    section.items.chunked(4).forEach { rowItems ->
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                                        ) {
                                            rowItems.forEach { item ->
                                                ToolGridItem(
                                                    label = stringResource(item.labelRes),
                                                    icon = item.icon,
                                                    iconTint = Color.White,
                                                    iconContainerColor = item.accent,
                                                    onClick = item.onClick,
                                                    testTag = item.testTag,
                                                    modifier = Modifier.weight(1f),
                                                )
                                            }
                                            repeat((4 - rowItems.size).coerceAtLeast(0)) {
                                                Spacer(modifier = Modifier.weight(1f))
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                    item(key = "more_tools_bottom_spacer") {
                        Spacer(modifier = Modifier.height(12.dp))
                    }
                }
            }
        }
    }
}
