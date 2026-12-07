package com.example.ui.navigation

import androidx.annotation.StringRes
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Badge
import androidx.compose.material.icons.filled.Compress
import androidx.compose.material.icons.filled.Draw
import androidx.compose.material.icons.filled.EditNote
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import com.example.R
import com.example.manage.PdfPageToolMode
import com.example.tools.OfficeConversionTarget
import com.example.ui.theme.ToolChatIndigo
import com.example.ui.theme.ToolCompressLime
import com.example.ui.theme.ToolConvertCoral
import com.example.ui.theme.ToolEditBlue
import com.example.ui.theme.ToolIdCardEmerald
import com.example.ui.theme.ToolSignOrange
import com.example.ui.theme.ToolSummaryCyan

const val ROUTE_HOME = "home"
const val ROUTE_AI = "ai"
const val ROUTE_DOCUMENTS = "documents"
const val ROUTE_SETTINGS = "settings"
const val ROUTE_FAVOURITES = "favourites"
const val ROUTE_LOCKED_PDF = "locked_pdf"
const val ROUTE_PDF_VIEWER = "pdf_viewer"
const val ROUTE_GALLERY_TO_PDF = "gallery_to_pdf"
const val ROUTE_SCAN_TO_PDF = "scan_to_pdf"
const val ROUTE_OCR = "ocr"

// Stage 3a: Manage PDF routes
const val ROUTE_MERGE_PDF = "merge_pdf"
const val ROUTE_SPLIT_PDF = "split_pdf"
const val ARG_PAGE_TOOL_MODE = "mode"
const val ROUTE_MANAGE_PAGES = "manage_pages/{$ARG_PAGE_TOOL_MODE}"

fun managePagesRoute(mode: PdfPageToolMode): String = "manage_pages/${mode.name}"

// Stage 3b: Compress & Convert routes
const val ROUTE_COMPRESS_PDF = "compress_pdf"
const val ROUTE_PDF_TO_IMAGE = "pdf_to_image"
const val ROUTE_PDF_TO_TXT = "pdf_to_txt"
const val ROUTE_TEXT_TO_PDF = "text_to_pdf"
const val ROUTE_IMAGE_VIEWER = "image_viewer"

// Stage 3c: Additional Tools & Basic Office Conversion routes
const val ROUTE_WATERMARK_PDF = "watermark_pdf"
const val ROUTE_PAGE_NUMBERS = "page_numbers"
const val ROUTE_HEADER_FOOTER = "header_footer"
const val ROUTE_EXTRACT_IMAGES = "extract_images"
const val ROUTE_LONG_IMAGE = "long_image"
const val ROUTE_PRINT_PDF = "print_pdf"
const val ARG_OFFICE_TARGET = "target"
const val ROUTE_PDF_TO_OFFICE = "pdf_to_office/{$ARG_OFFICE_TARGET}"

fun pdfToOfficeRoute(target: OfficeConversionTarget): String = "pdf_to_office/${target.name}"

// Stage 4a: PDF Editor base route
const val ROUTE_EDIT_PDF = "edit_pdf"

// Stage 4b: Create Sign & ID Card Home tool routes
const val ROUTE_CREATE_SIGN = "create_sign"
const val ROUTE_ID_CARD = "id_card"

// Stage 5a: Form Filler, Secure Redaction, Bookmarks/TOC, Metadata Editor, Compare PDF
const val ROUTE_FORM_FILLER = "form_filler"
const val ROUTE_SECURE_REDACT = "secure_redact"
const val ROUTE_BOOKMARKS_TOC = "bookmarks_toc"
const val ROUTE_METADATA_EDITOR = "metadata_editor"
const val ROUTE_COMPARE_PDF = "compare_pdf"

// Stage 5b: Read Aloud, Smart Search, Batch Processing, Web to PDF, HTML to PDF
const val ROUTE_READ_ALOUD = "read_aloud"
const val ROUTE_SMART_SEARCH = "smart_search"
const val ROUTE_BATCH_PROCESS = "batch_process"
const val ROUTE_WEB_TO_PDF = "web_to_pdf"
const val ROUTE_HTML_TO_PDF = "html_to_pdf"

// Stage 6: AI Features (Chat with PDF & AI Summary via Firebase AI Logic)
const val ROUTE_AI_CHAT = "ai_chat"
const val ROUTE_AI_SUMMARY = "ai_summary"

// Reorganized dedicated More Tools & Unified Convert screens
const val ROUTE_MORE_TOOLS = "more_tools"
const val ROUTE_CONVERT = "convert"

enum class SmartDocTab(
    val route: String,
    @StringRes val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String,
) {
    HOME(
        route = ROUTE_HOME,
        labelRes = R.string.nav_home,
        selectedIcon = Icons.Filled.Home,
        unselectedIcon = Icons.Outlined.Home,
        testTag = "nav_tab_home",
    ),
    AI(
        route = ROUTE_AI,
        labelRes = R.string.nav_ai,
        selectedIcon = Icons.Filled.AutoAwesome,
        unselectedIcon = Icons.Outlined.AutoAwesome,
        testTag = "nav_tab_ai",
    ),
    DOCUMENTS(
        route = ROUTE_DOCUMENTS,
        labelRes = R.string.nav_documents,
        selectedIcon = Icons.Filled.Folder,
        unselectedIcon = Icons.Outlined.Folder,
        testTag = "nav_tab_documents",
    ),
    SETTINGS(
        route = ROUTE_SETTINGS,
        labelRes = R.string.nav_settings,
        selectedIcon = Icons.Filled.Settings,
        unselectedIcon = Icons.Outlined.Settings,
        testTag = "nav_tab_settings",
    ),
}
