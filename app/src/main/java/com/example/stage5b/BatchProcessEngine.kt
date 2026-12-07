package com.example.stage5b

import android.content.Context
import com.example.convert.CompressOutcome
import com.example.convert.ConvertFailureReason
import com.example.convert.PdfConvertEngine
import com.example.core.SafeFileShareHelper
import com.example.manage.ManageFailureReason
import com.example.manage.ManageOperationResult
import com.example.manage.PageTransformSpec
import com.example.manage.PdfManageEngine
import com.example.tools.PageNumberConfig
import com.example.tools.PdfStampEngine
import com.example.tools.PdfStampOutcome
import com.example.tools.Stage3cFailureReason
import com.example.tools.WatermarkConfig
import com.example.tools.WatermarkType
import kotlin.coroutines.coroutineContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

/**
 * Local-first multi-file Batch Processing engine for Stage 5b.
 * Applies ONE chosen action (Compress, Rotate, Add Watermark, Add Page Numbers, or Lock)
 * across all selected PDFs in the background.
 *
 * Guarantees:
 * - Never overwrites original files (every result is created as a unique new file in My Documents).
 * - Per-file error isolation so one corrupted/locked file does not abort remaining files.
 * - Reports overall progress and detailed done/failed summary.
 */
class BatchProcessEngine(
    private val appContext: Context,
) {
    private val manageEngine = PdfManageEngine(appContext)
    private val convertEngine = PdfConvertEngine(appContext)
    private val stampEngine = PdfStampEngine(appContext)

    suspend fun runBatch(
        inputs: List<BatchInputItem>,
        config: BatchActionConfig,
        pageWord: String,
        ofWord: String,
        onProgress: (completedIndex: Int, totalCount: Int, currentFileName: String) -> Unit,
    ): BatchRunSummary = withContext(Dispatchers.IO) {
        val results = mutableListOf<BatchItemResult>()
        val total = inputs.size

        inputs.forEachIndexed { index, item ->
            coroutineContext.ensureActive()
            val src = item.source
            onProgress(index + 1, total, src.displayName)
            val baseName = manageEngine.sanitizeBaseName(src.displayName)

            val itemResult = try {
                when (config.action) {
                    BatchActionType.COMPRESS -> {
                        when (
                            val outcome = convertEngine.compressPdf(
                                sourceFile = src.file,
                                level = config.compressionLevel,
                                outputBaseName = "${baseName}_compressed",
                                onProgress = { _, _ -> },
                            )
                        ) {
                            is CompressOutcome.Reduced -> successItem(src.displayName, outcome.savedFile)
                            is CompressOutcome.NotReducible -> {
                                val outFile = convertEngine.createUniqueOutputFile(
                                    requestedBaseName = "${baseName}_compressed",
                                    extension = "pdf",
                                )
                                src.file.copyTo(outFile, overwrite = true)
                                successItem(src.displayName, outFile)
                            }
                            is CompressOutcome.Failure -> failItem(src.displayName, mapConvertFailure(outcome.reason))
                        }
                    }

                    BatchActionType.ROTATE -> {
                        val ops = (0 until src.pageCount).map { pageIdx ->
                            PageTransformSpec(
                                originalPageIndex = pageIdx,
                                addedRotationDegrees = config.rotateAngle.degrees,
                            )
                        }
                        when (
                            val outcome = manageEngine.transformPdfPages(
                                sourceFile = src.file,
                                pageOps = ops,
                                outputBaseName = "${baseName}_rotated",
                                onProgress = { _, _ -> },
                            )
                        ) {
                            is ManageOperationResult.Success -> successItem(src.displayName, outcome.savedFile)
                            is ManageOperationResult.Failure -> failItem(src.displayName, mapManageFailure(outcome.reason))
                        }
                    }

                    BatchActionType.WATERMARK -> {
                        val wmConfig = WatermarkConfig(
                            type = WatermarkType.TEXT,
                            text = config.watermarkText.trim(),
                            colorPreset = config.watermarkColor,
                            opacity = config.watermarkOpacity,
                            position = config.watermarkPosition,
                            applyToAllPages = true,
                        )
                        when (
                            val outcome = stampEngine.applyWatermark(
                                sourceFile = src.file,
                                config = wmConfig,
                                outputBaseName = "${baseName}_watermarked",
                                onProgress = { _, _ -> },
                            )
                        ) {
                            is PdfStampOutcome.Success -> successItem(src.displayName, outcome.savedFile)
                            is PdfStampOutcome.Failure -> failItem(src.displayName, mapStage3cFailure(outcome.reason))
                        }
                    }

                    BatchActionType.PAGE_NUMBERS -> {
                        val pnConfig = PageNumberConfig(
                            position = config.pageNumberPosition,
                            startNumber = 1,
                            format = config.pageNumberFormat,
                        )
                        when (
                            val outcome = stampEngine.applyPageNumbers(
                                sourceFile = src.file,
                                config = pnConfig,
                                pageWord = pageWord,
                                ofWord = ofWord,
                                outputBaseName = "${baseName}_numbered",
                                onProgress = { _, _ -> },
                            )
                        ) {
                            is PdfStampOutcome.Success -> successItem(src.displayName, outcome.savedFile)
                            is PdfStampOutcome.Failure -> failItem(src.displayName, mapStage3cFailure(outcome.reason))
                        }
                    }

                    BatchActionType.LOCK -> {
                        when (
                            val outcome = manageEngine.lockPdf(
                                sourceFile = src.file,
                                password = config.lockPassword,
                                outputBaseName = "${baseName}_locked",
                            )
                        ) {
                            is ManageOperationResult.Success -> successItem(src.displayName, outcome.savedFile)
                            is ManageOperationResult.Failure -> failItem(src.displayName, mapManageFailure(outcome.reason))
                        }
                    }
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (_: OutOfMemoryError) {
                failItem(src.displayName, Stage5bFailureReason.OUT_OF_MEMORY)
            } catch (_: Exception) {
                failItem(src.displayName, Stage5bFailureReason.CORRUPTED_FILE)
            }

            results.add(itemResult)
        }

        BatchRunSummary(
            action = config.action,
            items = results,
        )
    }

    private fun successItem(sourceName: String, savedFile: java.io.File): BatchItemResult {
        val uri = SafeFileShareHelper.getContentUri(appContext, savedFile)
        return BatchItemResult(
            sourceName = sourceName,
            success = true,
            outputFile = savedFile,
            outputUri = uri,
            outputSizeBytes = savedFile.length(),
        )
    }

    private fun failItem(sourceName: String, reason: Stage5bFailureReason): BatchItemResult {
        return BatchItemResult(
            sourceName = sourceName,
            success = false,
            failureReason = reason,
        )
    }

    private fun mapManageFailure(reason: ManageFailureReason): Stage5bFailureReason = when (reason) {
        ManageFailureReason.CORRUPTED_FILE -> Stage5bFailureReason.CORRUPTED_FILE
        ManageFailureReason.PASSWORD_PROTECTED,
        ManageFailureReason.ALREADY_PASSWORD_PROTECTED,
        -> Stage5bFailureReason.PASSWORD_PROTECTED
        ManageFailureReason.LOW_STORAGE -> Stage5bFailureReason.LOW_STORAGE
        ManageFailureReason.SAVE_FAILED -> Stage5bFailureReason.SAVE_FAILED
        ManageFailureReason.READ_FAILED -> Stage5bFailureReason.READ_FAILED
        else -> Stage5bFailureReason.CORRUPTED_FILE
    }

    private fun mapConvertFailure(reason: ConvertFailureReason): Stage5bFailureReason = when (reason) {
        ConvertFailureReason.CORRUPTED_FILE -> Stage5bFailureReason.CORRUPTED_FILE
        ConvertFailureReason.PASSWORD_PROTECTED -> Stage5bFailureReason.PASSWORD_PROTECTED
        ConvertFailureReason.LOW_STORAGE -> Stage5bFailureReason.LOW_STORAGE
        ConvertFailureReason.OUT_OF_MEMORY -> Stage5bFailureReason.OUT_OF_MEMORY
        ConvertFailureReason.EMPTY_INPUT -> Stage5bFailureReason.EMPTY_INPUT
        ConvertFailureReason.SAVE_FAILED -> Stage5bFailureReason.SAVE_FAILED
        ConvertFailureReason.READ_FAILED -> Stage5bFailureReason.READ_FAILED
    }

    private fun mapStage3cFailure(reason: Stage3cFailureReason): Stage5bFailureReason = when (reason) {
        Stage3cFailureReason.CORRUPTED_FILE -> Stage5bFailureReason.CORRUPTED_FILE
        Stage3cFailureReason.PASSWORD_PROTECTED -> Stage5bFailureReason.PASSWORD_PROTECTED
        Stage3cFailureReason.LOW_STORAGE -> Stage5bFailureReason.LOW_STORAGE
        Stage3cFailureReason.OUT_OF_MEMORY -> Stage5bFailureReason.OUT_OF_MEMORY
        Stage3cFailureReason.EMPTY_INPUT -> Stage5bFailureReason.EMPTY_INPUT
        Stage3cFailureReason.SAVE_FAILED -> Stage5bFailureReason.SAVE_FAILED
        Stage3cFailureReason.READ_FAILED -> Stage5bFailureReason.READ_FAILED
        else -> Stage5bFailureReason.SAVE_FAILED
    }
}
