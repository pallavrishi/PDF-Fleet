package com.example

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToKey
import androidx.compose.ui.test.performTextInput
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w320dp-h800dp")
class SmartDocAppRobolectricTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<MainActivity>()

    @Test
    fun mainActivity_launchesReferenceUi_andNavigatesAllCoreAndComingSoonFlows() {
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("home_screen").assertIsDisplayed()
        composeRule.onNodeWithTag("home_app_title").assertIsDisplayed()

        // Open Settings via top-right gear icon -> test Language, Theme, Favourites, Lock PDF
        composeRule.onNodeWithTag("home_settings_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("settings_screen").assertIsDisplayed()
        composeRule.onNodeWithTag("settings_language_row").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("settings_language_hindi").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("settings_language_row").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("settings_language_english").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("settings_theme_switch").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("settings_theme_switch").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("settings_theme_row").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("settings_theme_system").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("settings_privacy_note_card").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("settings_storage_summary_card").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("settings_clear_trash_button").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("settings_favourites_row").performScrollTo()
        composeRule.waitForIdle()

        // Navigate to Favourites from Settings
        composeRule.onNodeWithTag("settings_favourites_row").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("favourites_screen").assertIsDisplayed()
        composeRule.onNodeWithTag("favourites_back_button").performClick()
        composeRule.waitForIdle()

        // Navigate to Locked PDF from Settings and verify real Lock / Unlock controls
        composeRule.onNodeWithTag("settings_lock_pdf_row").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("locked_pdf_screen").assertIsDisplayed()
        composeRule.onNodeWithTag("locked_pdf_lock_button").assertIsDisplayed()
        composeRule.onNodeWithTag("locked_pdf_unlock_device_button").assertIsDisplayed()
        composeRule.onNodeWithTag("locked_pdf_lock_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("locked_pick_source_sheet").assertIsDisplayed()
        composeRule.onNodeWithTag("locked_pick_lock_files_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("pick_my_docs_sheet").assertIsDisplayed()
        composeRule.onNodeWithTag("locked_pdf_back_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("settings_back_button").performClick()
        composeRule.waitForIdle()

        // Open All Files from Recent section -> test PDF/JPEG tabs, Filter & Sort sheets
        composeRule.onNodeWithTag("home_all_files_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("files_screen").assertIsDisplayed()
        composeRule.onNodeWithTag("files_storage_summary_bar").assertIsDisplayed()
        composeRule.onNodeWithTag("files_section_folders").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("files_folders_section").assertIsDisplayed()
        composeRule.onNodeWithTag("files_section_trash").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("files_trash_section").assertIsDisplayed()
        composeRule.onNodeWithTag("files_section_all").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("files_tab_jpeg").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("files_tab_txt").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("files_tab_pdf").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("files_menu_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("files_menu_filter_item").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("files_filter_sheet").assertIsDisplayed()
        composeRule.onNodeWithTag("filter_option_scanned_documents").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("files_active_filter_clear").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("files_back_button").performClick()
        composeRule.waitForIdle()

        // Test Green + FAB popup (Gallery / Camera) -> Gallery to PDF
        composeRule.onNodeWithTag("home_fab_add").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("home_add_popup_dialog").assertIsDisplayed()
        composeRule.onNodeWithTag("home_popup_gallery_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("gallery_empty_pick_button").assertIsDisplayed()
        composeRule.onNodeWithTag("gallery_back_button").performClick()
        composeRule.waitForIdle()

        // Test Scan Doc from 4x2 tool grid
        composeRule.onNodeWithTag("home_tool_scan_doc").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("scan_grant_camera_button").assertIsDisplayed()
        composeRule.onNodeWithTag("scan_mode_manual_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("scan_mode_auto_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("scan_camera_back_button").performClick()
        composeRule.waitForIdle()

        // Test Extract Text (OCR) from 4x2 tool grid
        composeRule.onNodeWithTag("home_tool_extract_text").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("ocr_separate_storage_notice").assertIsDisplayed()
        composeRule.onNodeWithTag("ocr_screen_list")
            .performScrollToKey("ocr_empty_state")
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("ocr_empty_pick_images_button").assertIsDisplayed()
        composeRule.onNodeWithTag("ocr_screen_list")
            .performScrollToKey("ocr_language_selector")
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("ocr_lang_hindi").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("ocr_lang_auto_both").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("ocr_back_button").performClick()
        composeRule.waitForIdle()

        // Test real Stage 3a Merge PDF & Split PDF from 4x2 tool grid
        composeRule.onNodeWithTag("home_tool_merge_pdf").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("merge_pdf_screen").assertIsDisplayed()
        composeRule.onNodeWithTag("merge_pick_device_button").assertIsDisplayed()
        composeRule.onNodeWithTag("merge_back_button").performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("home_tool_split_pdf").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("split_pdf_screen").assertIsDisplayed()
        composeRule.onNodeWithTag("split_pick_device_button").assertIsDisplayed()
        composeRule.onNodeWithTag("split_back_button").performClick()
        composeRule.waitForIdle()

        // Test real ID Card tool screen
        composeRule.onNodeWithTag("home_tool_id_card").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("id_card_screen").assertIsDisplayed()
        composeRule.onNodeWithTag("id_card_back_button").performClick()
        composeRule.waitForIdle()

        // Test More Tools sheet -> Rotate Pages (Stage 3a) and PDF Viewer
        composeRule.onNodeWithTag("home_more_tools_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("more_tools_sheet").assertIsDisplayed()
        composeRule.onNodeWithTag("more_tool_rotate_pages").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("manage_pages_screen_rotate").assertIsDisplayed()
        composeRule.onNodeWithTag("pages_back_button").performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("home_more_tools_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("more_tool_pdf_viewer").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("viewer_empty_open_pdf_button").assertIsDisplayed()
        composeRule.onNodeWithTag("viewer_back_button").performClick()
        composeRule.waitForIdle()

        // Test Stage 3b tools from More Tools: Compress PDF, PDF to Image, PDF to TXT, Text to PDF
        composeRule.onNodeWithTag("home_more_tools_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("more_tool_compress_pdf").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("compress_pdf_screen").assertIsDisplayed()
        composeRule.onNodeWithTag("compress_back_button").performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("home_more_tools_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("more_tool_pdf_to_image").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("pdf_to_image_screen").assertIsDisplayed()
        composeRule.onNodeWithTag("pdf_to_img_back_button").performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("home_more_tools_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("more_tool_pdf_to_txt").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("pdf_to_txt_screen").assertIsDisplayed()
        composeRule.onNodeWithTag("pdf_to_txt_back_button").performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("home_more_tools_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("more_tool_text_to_pdf").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("text_to_pdf_screen").assertIsDisplayed()
        composeRule.onNodeWithTag("text_to_pdf_text_input").performTextInput("Hello Smart Doc — नमस्ते")
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("text_to_pdf_page_letter").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("text_to_pdf_page_a4").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("text_to_pdf_back_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("home_screen").assertIsDisplayed()
    }
}
