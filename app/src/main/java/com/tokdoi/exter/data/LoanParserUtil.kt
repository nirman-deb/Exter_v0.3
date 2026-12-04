package com.tokdoi.exter.data

import android.content.Context
import android.net.Uri
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import java.util.Calendar
import java.util.UUID
import kotlin.math.max
import kotlin.math.min

object LoanParserUtil {

    private val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
    private val numberRegex = Regex("""[0-9]+(?:\.[0-9]{1,2})?""")

    fun parseScheduleImage(
        context: Context,
        imageUri: Uri,
        loanId: String,
        emiDayOfMonth: Int,
        startMonth: Int, // 0 = Jan, 11 = Dec
        startYear: Int,
        onSuccess: (List<LoanSchedule>) -> Unit,
        onError: (String) -> Unit
    ) {
        try {
            val image = InputImage.fromFilePath(context, imageUri)
            recognizer.process(image)
                .addOnSuccessListener { visionText ->
                    val rawLines = visionText.textBlocks.flatMap { it.lines }
                    if (rawLines.isEmpty()) {
                        onError("No readable text found in image.")
                        return@addOnSuccessListener
                    }

                    val sortedByY = rawLines.sortedBy { it.boundingBox?.top ?: 0 }
                    val clusteredRows = mutableListOf<MutableList<com.google.mlkit.vision.text.Text.Line>>()

                    for (line in sortedByY) {
                        val box = line.boundingBox ?: continue
                        val matchedRow = clusteredRows.find { row ->
                            val rowBox = row.first().boundingBox ?: return@find false
                            val overlapTop = max(box.top, rowBox.top)
                            val overlapBottom = min(box.bottom, rowBox.bottom)
                            val overlapHeight = max(0, overlapBottom - overlapTop)
                            val minHeight = min(box.height(), rowBox.height())
                            overlapHeight >= (minHeight * 0.4)
                        }

                        if (matchedRow != null) {
                            matchedRow.add(line)
                        } else {
                            clusteredRows.add(mutableListOf(line))
                        }
                    }

                    val parsedDraft = mutableListOf<Pair<Int, Double>>()

                    for (row in clusteredRows) {
                        val sortedRowElements = row.flatMap { it.elements }.sortedBy { it.boundingBox?.left ?: 0 }
                        val rowTokens = sortedRowElements.mapNotNull { elem ->
                            val clean = elem.text
                                .replace("₹", "")
                                .replace("Rs", "")
                                .replace("INR", "")
                                .replace(",", "")
                                .trim()

                            val match = numberRegex.find(clean)?.value
                            match?.toDoubleOrNull()
                        }

                        if (rowTokens.size >= 3) {
                            val periodCandidate = rowTokens.first().toInt()
                            val emiCandidate = rowTokens.last()

                            if (periodCandidate in 1..120 && emiCandidate > 100.0) {
                                parsedDraft.add(Pair(periodCandidate, emiCandidate))
                            }
                        }
                    }

                    if (parsedDraft.isEmpty()) {
                        onError("Could not detect tabular schedule. Try entering manually.")
                        return@addOnSuccessListener
                    }

                    val sortedEmiValues = parsedDraft.map { it.second }.sorted()
                    val medianEmi = sortedEmiValues[sortedEmiValues.size / 2]

                    // Anchor starting date from user selection
                    val calendar = Calendar.getInstance()
                    val safeDay = if (emiDayOfMonth in 1..28) emiDayOfMonth else 5
                    calendar.set(Calendar.YEAR, startYear)
                    calendar.set(Calendar.MONTH, startMonth)
                    calendar.set(Calendar.DAY_OF_MONTH, safeDay)

                    val finalSchedules = parsedDraft.map { (period, rawEmi) ->
                        var cleanEmi = rawEmi

                        if (cleanEmi > medianEmi * 3) {
                            val emiStr = rawEmi.toLong().toString()
                            if (emiStr.startsWith("7")) {
                                val corrected = emiStr.substring(1).toDoubleOrNull()
                                if (corrected != null && corrected > 0) {
                                    cleanEmi = corrected
                                }
                            }
                        }

                        val dueCal = calendar.clone() as Calendar
                        dueCal.add(Calendar.MONTH, period - 1)

                        LoanSchedule(
                            id = UUID.randomUUID().toString(),
                            loanId = loanId,
                            installmentNumber = period,
                            dueDate = dueCal.timeInMillis,
                            emiAmount = cleanEmi,
                            isPaid = false
                        )
                    }.sortedBy { it.installmentNumber }

                    onSuccess(finalSchedules)
                }
                .addOnFailureListener { e ->
                    onError(e.message ?: "Failed to process document.")
                }
        } catch (e: Exception) {
            onError("Error loading image: ${e.message}")
        }
    }
}