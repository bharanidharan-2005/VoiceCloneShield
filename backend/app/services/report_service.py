"""
PDF Report Generator for VoiceClone Shield (Module 8).

Generates structured forensic summary PDFs via ReportLab including:
- Analysis metadata, timestamps, model version, and assessment
- Signal-by-signal breakdown (AASIST logits, ASR transcript, scam intent, quality, context)
- Tamper-evident SHA-256 report integrity hash (explicitly noted as integrity check only)
- Explicit AI detection limitations & legal non-proof disclaimer
"""

from __future__ import annotations

import io
from xml.sax.saxutils import escape

from reportlab.lib import colors
from reportlab.lib.pagesizes import A4
from reportlab.lib.styles import ParagraphStyle, getSampleStyleSheet
from reportlab.lib.units import mm
from reportlab.platypus import Paragraph, SimpleDocTemplate, Spacer, Table, TableStyle

from app.schemas.analysis import AnalysisResponse


def generate_pdf_report(analysis: AnalysisResponse) -> bytes:
    """Render an `AnalysisResponse` into a clean downloadable PDF byte stream."""
    buf = io.BytesIO()
    doc = SimpleDocTemplate(
        buf,
        pagesize=A4,
        leftMargin=16 * mm,
        rightMargin=16 * mm,
        topMargin=16 * mm,
        bottomMargin=16 * mm,
        title=f"VoiceClone Shield Report - {analysis.analysis_id}",
    )

    styles = getSampleStyleSheet()
    title_style = ParagraphStyle(
        "VCS_Title",
        parent=styles["Heading1"],
        fontSize=16,
        textColor=colors.HexColor("#0F172A"),
        spaceAfter=4,
    )
    subtitle_style = ParagraphStyle(
        "VCS_Sub",
        parent=styles["Normal"],
        fontSize=9,
        textColor=colors.HexColor("#475569"),
        spaceAfter=10,
    )
    h2_style = ParagraphStyle(
        "VCS_H2",
        parent=styles["Heading2"],
        fontSize=11,
        textColor=colors.HexColor("#0F172A"),
        spaceBefore=10,
        spaceAfter=4,
    )
    body_style = ParagraphStyle(
        "VCS_Body",
        parent=styles["Normal"],
        fontSize=9.2,
        leading=13,
        textColor=colors.HexColor("#1E293B"),
    )
    mono_style = ParagraphStyle(
        "VCS_Mono",
        parent=styles["Code"],
        fontSize=7.8,
        leading=10,
        textColor=colors.HexColor("#334155"),
    )

    story = []
    story.append(Paragraph("VoiceClone Shield — Voice Authenticity & Scam Context Report", title_style))
    story.append(
        Paragraph(
            f"Analysis ID: {escape(analysis.analysis_id)} | Generated: {escape(analysis.created_at.isoformat())} | "
            f"Model: {escape(analysis.deepfake_assessment.model_version)}",
            subtitle_style,
        )
    )

    # Summary Table
    verdict_label = analysis.risk_assessment.overall_assessment.replace("_", " ").upper()
    summary_rows = [
        ["Overall Assessment", verdict_label, "Reliability Status", analysis.risk_assessment.reliability_status.upper()],
        ["File Name", analysis.filename, "Format / Duration", f"{analysis.detected_format.upper()} / {analysis.audio_quality.duration_sec:.2f}s"],
        ["AASIST Verdict", analysis.deepfake_assessment.verdict, "Logit Margin (mean / min)", f"{analysis.deepfake_assessment.aggregate_logit_margin:.3f} / {analysis.deepfake_assessment.min_segment_logit_margin:.3f}"],
        ["Scam Intent Verdict", analysis.scam_intent.verdict, "ASR Language / Status", f"{analysis.speech_transcription.language_code or 'n/a'} ({analysis.speech_transcription.status})"],
        ["Audio Retained", "Yes (Consented)" if analysis.audio_retained else "No (Deleted after analysis)", "Processing Latency", f"{analysis.processing_latency_ms:.1f} ms"],
    ]
    summary_table = Table(summary_rows, colWidths=[35 * mm, 55 * mm, 38 * mm, 50 * mm])
    summary_table.setStyle(
        TableStyle(
            [
                ("BACKGROUND", (0, 0), (0, -1), colors.HexColor("#F1F5F9")),
                ("BACKGROUND", (2, 0), (2, -1), colors.HexColor("#F1F5F9")),
                ("TEXTCOLOR", (0, 0), (-1, -1), colors.HexColor("#0F172A")),
                ("FONTNAME", (0, 0), (0, -1), "Helvetica-Bold"),
                ("FONTNAME", (2, 0), (2, -1), "Helvetica-Bold"),
                ("FONTSIZE", (0, 0), (-1, -1), 8.2),
                ("GRID", (0, 0), (-1, -1), 0.4, colors.HexColor("#CBD5E1")),
                ("VALIGN", (0, 0), (-1, -1), "MIDDLE"),
                ("PADDING", (0, 0), (-1, -1), 5),
            ]
        )
    )
    story.append(summary_table)
    story.append(Spacer(1, 6))

    story.append(Paragraph("Explainable Risk Summary", h2_style))
    story.append(Paragraph(escape(analysis.risk_assessment.explainable_summary), body_style))

    story.append(Paragraph("Independent Signal Contributions", h2_style))
    sig_rows = [["Signal", "Status", "Direction", "Summary"]]
    for sig in analysis.risk_assessment.signal_contributions:
        sig_rows.append(
            [
                Paragraph(escape(sig.label), body_style),
                Paragraph(escape(sig.status), body_style),
                Paragraph(escape(sig.direction), body_style),
                Paragraph(escape(sig.summary), body_style),
            ]
        )
    sig_table = Table(sig_rows, colWidths=[38 * mm, 30 * mm, 26 * mm, 84 * mm])
    sig_table.setStyle(
        TableStyle(
            [
                ("BACKGROUND", (0, 0), (-1, 0), colors.HexColor("#0F172A")),
                ("TEXTCOLOR", (0, 0), (-1, 0), colors.white),
                ("FONTNAME", (0, 0), (-1, 0), "Helvetica-Bold"),
                ("FONTSIZE", (0, 0), (-1, 0), 8.2),
                ("GRID", (0, 0), (-1, -1), 0.4, colors.HexColor("#CBD5E1")),
                ("VALIGN", (0, 0), (-1, -1), "TOP"),
                ("PADDING", (0, 0), (-1, -1), 4),
            ]
        )
    )
    story.append(sig_table)

    story.append(Paragraph("Speech Transcript & Flagged Scam Context", h2_style))
    transcript_text = analysis.speech_transcription.transcript or "(No transcript produced)"
    story.append(Paragraph(escape(transcript_text), body_style))
    if analysis.scam_intent.flagged_phrases:
        story.append(Spacer(1, 4))
        for fp in analysis.scam_intent.flagged_phrases:
            ts = f" [{fp.start_sec:.2f}s–{fp.end_sec:.2f}s]" if fp.start_sec is not None and fp.end_sec is not None else ""
            story.append(
                Paragraph(
                    f"• <b>{escape(fp.category_label)}</b>{escape(ts)}: \"{escape(fp.matched_text)}\"",
                    body_style,
                )
            )

    story.append(Paragraph("Safety Recommendations", h2_style))
    for rec in analysis.risk_assessment.safety_recommendations:
        story.append(Paragraph(f"• {escape(rec)}", body_style))

    story.append(Paragraph("AI Detection Limitations & Legal Notice", h2_style))
    story.append(Paragraph(escape(analysis.risk_assessment.limitations_notice), body_style))
    story.append(
        Paragraph(
            "Report Integrity Hash (SHA-256 — detects post-generation tampering only; NOT cryptographic proof of audio authenticity):",
            body_style,
        )
    )
    story.append(Paragraph(escape(analysis.report_hash), mono_style))

    doc.build(story)
    return buf.getvalue()

