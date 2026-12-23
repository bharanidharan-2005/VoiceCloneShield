package com.voxaegis.app.presentation.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import com.voxaegis.app.domain.model.AnalysisRecord
import com.voxaegis.app.domain.model.SegmentSpoofPrediction
import com.voxaegis.app.presentation.theme.ElectricBlue
import com.voxaegis.app.presentation.theme.SecurityAmber
import com.voxaegis.app.presentation.theme.SecurityGreen
import com.voxaegis.app.presentation.theme.SecurityRed
import com.voxaegis.app.presentation.theme.SubtleBorder
import com.voxaegis.app.presentation.theme.TextMuted
import com.voxaegis.app.presentation.theme.TextPrimary
import com.voxaegis.app.presentation.theme.TextSecondary
import com.voxaegis.app.presentation.theme.VoxAegisSpacing
import java.text.DateFormat
import java.util.Date

@Composable
fun StructuredAnalysisReportView(
    record: AnalysisRecord,
    modifier: Modifier = Modifier
) {
    val parsedSegments = remember(record.segmentSummaryJson) {
        parseSegments(record.segmentSummaryJson)
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(VoxAegisSpacing.md)
    ) {
        // Section 1: Voice Authenticity
        SecurityCard(highlighted = true) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(Icons.Rounded.Security, contentDescription = null, tint = ElectricBlue)
                    Text(
                        text = "Voice Authenticity",
                        style = MaterialTheme.typography.titleMedium,
                        color = TextPrimary
                    )
                }
                StatusIndicatorChip(
                    label = record.riskLevel.displayName,
                    tone = record.riskLevel.toStatusTone()
                )
            }
            Spacer(modifier = Modifier.height(10.dp))
            Text(
                text = record.summary,
                style = MaterialTheme.typography.bodyMedium,
                color = TextPrimary
            )
            Spacer(modifier = Modifier.height(10.dp))
            HorizontalDivider(color = SubtleBorder)
            Spacer(modifier = Modifier.height(8.dp))
            record.aggregateLogitMargin?.let { margin ->
                ReportKeyValueRow("Logit Margin (bonafide - spoof)", "${"%.3f".format(margin)}")
            }
            record.minSegmentLogitMargin?.let { minMargin ->
                ReportKeyValueRow("Worst Window Margin", "${"%.3f".format(minMargin)}")
            }
            if (record.bonafideLogit != null && record.spoofLogit != null) {
                ReportKeyValueRow(
                    "Raw Model Logits",
                    "BF ${"%.2f".format(record.bonafideLogit)} / SP ${"%.2f".format(record.spoofLogit)}"
                )
            }
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = "Scores reflect uncalibrated AASIST neural logits, not probability of fraud or proof of caller identity.",
                style = MaterialTheme.typography.labelSmall,
                color = SecurityAmber
            )
        }

        // Section 2: Audio Information
        SecurityCard {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(Icons.Rounded.GraphicEq, contentDescription = null, tint = ElectricBlue)
                Text("Audio Information", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
            }
            Spacer(modifier = Modifier.height(8.dp))
            ReportKeyValueRow("Filename", record.fileName)
            ReportKeyValueRow("Format / Codec", "${record.audioFormat} • ${record.codecName}")
            ReportKeyValueRow(
                "Duration",
                record.durationSeconds?.let { "${"%.2f".format(it)} s" } ?: "Unknown"
            )
            ReportKeyValueRow(
                "Sample Rate",
                record.sampleRateHz?.let { "$it Hz" } ?: "Unknown"
            )
            ReportKeyValueRow(
                "Channels / Bit Depth",
                "${record.channels ?: "?"} ch • ${record.bitDepth?.let { "$it-bit" } ?: "Auto"}"
            )
        }

        // Section 3: Audio Reliability
        SecurityCard {
            val qualityTone = when (record.audioQualityLabel) {
                "Reliable" -> StatusTone.SUCCESS
                "Degraded" -> StatusTone.WARNING
                "Near-Silent" -> StatusTone.DANGER
                else -> StatusTone.NEUTRAL
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(Icons.Rounded.VerifiedUser, contentDescription = null, tint = ElectricBlue)
                    Text("Audio Reliability", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                }
                StatusIndicatorChip(label = record.audioQualityLabel, tone = qualityTone)
            }
            Spacer(modifier = Modifier.height(8.dp))
            record.estimatedSnrDb?.let { snr ->
                ReportKeyValueRow("Estimated SNR", "${"%.1f".format(snr)} dB")
            }
            record.clippingRatio?.let { clip ->
                ReportKeyValueRow("Clipping Ratio", "${"%.2f".format(clip * 100f)}%")
            }
            record.silenceRatio?.let { sil ->
                ReportKeyValueRow("Silence Ratio", "${"%.1f".format(sil * 100f)}%")
            }
            ReportKeyValueRow("Processing Reliability", record.statusNote)
        }

        // Segment Timeline (when windows were scored locally)
        if (parsedSegments.isNotEmpty()) {
            SecurityCard {
                Text(
                    text = "Evaluated Audio Windows (${parsedSegments.size})",
                    style = MaterialTheme.typography.titleMedium,
                    color = TextPrimary
                )
                Spacer(modifier = Modifier.height(8.dp))
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    parsedSegments.take(12).forEach { seg ->
                        val color = when (seg.verdict) {
                            "bona_fide" -> SecurityGreen
                            "spoof_suspicious" -> SecurityRed
                            else -> SecurityAmber
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 2.dp),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "#${seg.segmentIndex + 1} (${"%.1f".format(seg.startSec)}s–${"%.1f".format(seg.endSec)}s)${if (seg.isPadded) " [pad]" else ""}",
                                style = MaterialTheme.typography.labelSmall,
                                color = TextSecondary
                            )
                            Text(
                                text = "${seg.verdict} (${"%.2f".format(seg.logitMargin)})",
                                style = MaterialTheme.typography.labelSmall,
                                color = color
                            )
                        }
                    }
                    if (parsedSegments.size > 12) {
                        Text(
                            text = "+${parsedSegments.size - 12} more windows persisted.",
                            style = MaterialTheme.typography.labelSmall,
                            color = TextMuted
                        )
                    }
                }
            }
        }

        // Section 4: Analysis Details & Limitations
        SecurityCard {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(Icons.Rounded.Info, contentDescription = null, tint = ElectricBlue)
                Text("Analysis Details", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
            }
            Spacer(modifier = Modifier.height(8.dp))
            ReportKeyValueRow("Model Used", "${record.modelId} (${record.modelVersion})")
            ReportKeyValueRow("Processing Method", record.processingMethod)
            ReportKeyValueRow(
                "Analysis Time",
                DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT)
                    .format(Date(record.analyzedAtEpochMs))
            )
            record.inferenceLatencyMs?.let { ms ->
                ReportKeyValueRow("Execution Latency", "$ms ms")
            }
            if (record.scamIntentVerdict.isNotBlank()) {
                Spacer(modifier = Modifier.height(6.dp))
                ReportKeyValueRow("Language Detected", record.detectedLanguage.ifBlank { "Auto" })
                ReportKeyValueRow("Scam-Context Result", record.scamIntentVerdict)
                if (record.scamExplanation.isNotBlank()) {
                    Text(
                        text = record.scamExplanation,
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextSecondary
                    )
                }
            }
            if (record.explanation.isNotBlank()) {
                Spacer(modifier = Modifier.height(8.dp))
                HorizontalDivider(color = SubtleBorder)
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = record.explanation,
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextSecondary
                )
            }
            record.errorDetails?.takeIf { it.isNotBlank() }?.let { err ->
                Spacer(modifier = Modifier.height(6.dp))
                Text(text = "Error: $err", style = MaterialTheme.typography.labelSmall, color = SecurityRed)
            }
        }
    }
}

@Composable
private fun ReportKeyValueRow(label: String, value: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 3.dp),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = TextSecondary,
            modifier = Modifier.weight(1f)
        )
        Text(
            text = value,
            style = MaterialTheme.typography.labelLarge,
            color = TextPrimary
        )
    }
}

private fun parseSegments(json: String): List<SegmentSpoofPrediction> {
    if (json.isBlank() || json == "[]") return emptyList()
    return runCatching {
        val type = object : TypeToken<List<SegmentSpoofPrediction>>() {}.type
        Gson().fromJson<List<SegmentSpoofPrediction>>(json, type).orEmpty()
    }.getOrDefault(emptyList())
}
