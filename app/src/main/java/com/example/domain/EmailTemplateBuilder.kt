package com.example.domain

import android.content.Context
import android.content.Intent
import android.net.Uri
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class FormattedBusinessEmail(
    val to: String,
    val subject: String,
    val plainTextBody: String,
    val htmlBody: String,
)

/**
 * Produces polished, standard business emails for team approvals, rejections,
 * subscription reminders, and founder feedback alerts.
 */
object EmailTemplateBuilder {

    private fun todayFormatted(): String =
        SimpleDateFormat("dd MMMM yyyy, HH:mm", Locale.US).format(Date())

    private fun wrapHtml(title: String, bodyParagraphs: List<String>, highlightBox: Pair<String, String>? = null): String {
        val paras = bodyParagraphs.joinToString("\n") {
            "<p style=\"margin:0 0 12px 0;line-height:1.6;color:#1e293b;\">$it</p>"
        }
        val box = highlightBox?.let { (label, detail) ->
            """
            <div style="margin:16px 0;padding:14px 16px;background:#f1f5f9;border-left:4px solid #0f52ba;border-radius:6px;">
              <div style="font-size:12px;font-weight:700;text-transform:uppercase;color:#0f52ba;margin-bottom:4px;">$label</div>
              <div style="font-size:14px;color:#0f172a;line-height:1.5;">$detail</div>
            </div>
            """.trimIndent()
        }.orEmpty()
        return """
            <!DOCTYPE html>
            <html>
            <body style="font-family:Arial,Helvetica,sans-serif;background:#f8fafc;padding:24px;color:#0f172a;">
              <div style="max-width:600px;margin:0 auto;background:#ffffff;border:1px solid #e2e8f0;border-radius:12px;overflow:hidden;">
                <div style="background:#0f172a;color:#ffffff;padding:20px 24px;">
                  <div style="font-size:12px;letter-spacing:1.2px;text-transform:uppercase;color:#f59e0b;font-weight:700;">PrintEasy Platform</div>
                  <div style="font-size:20px;font-weight:700;margin-top:4px;">$title</div>
                </div>
                <div style="padding:24px;">
                  $paras
                  $box
                  <p style="margin:20px 0 0 0;color:#475569;font-size:13px;line-height:1.5;">
                    Best regards,<br/>
                    <strong>PrintEasy Administration</strong><br/>
                    Zambia Print Network &amp; Shop Wi-Fi Platform
                  </p>
                </div>
                <div style="background:#f8fafc;border-top:1px solid #e2e8f0;padding:12px 24px;font-size:11px;color:#64748b;">
                  Sent on ${todayFormatted()} · This is an official PrintEasy platform communication.
                </div>
              </div>
            </body>
            </html>
        """.trimIndent()
    }

    fun founderJoinRequestAlert(
        primaryFounderEmail: String,
        applicantName: String,
        applicantEmail: String,
        applicantUid: String,
        reason: String,
    ): FormattedBusinessEmail {
        val safeName = applicantName.ifBlank { "Unknown Applicant" }
        val safeReason = reason.ifBlank { "No additional message provided." }
        val subject = "Action Required: New Founder Access Request from $safeName"
        val plain = """
            Dear Founder,

            A new account has requested access to join the PrintEasy Founder Console. Please review the applicant details below before approving or rejecting this request inside the app.

            Applicant Details
            ----------------------------------------
            Full Name:   $safeName
            Email:       $applicantEmail
            Account ID:  $applicantUid
            Requested:   ${todayFormatted()}
            Reason/Note: $safeReason
            ----------------------------------------

            Next Steps:
            • If you authorized $safeName to join the Founder team, open PrintEasy → Founder Command → Team Requests and tap Approve.
            • If you do not recognize or did not authorize this request, tap Reject immediately to block access.

            For security, no administrative permissions are granted until you explicitly approve the request.

            Best regards,
            PrintEasy Security & Administration
            Zambia Print Network & Shop Wi-Fi Platform
        """.trimIndent()
        val html = wrapHtml(
            title = "New Founder Access Request",
            bodyParagraphs = listOf(
                "Dear Founder,",
                "A new account has requested access to join the <strong>PrintEasy Founder Console</strong>. No permissions have been granted yet.",
                "Please verify the applicant's identity below, then open <strong>Founder Command → Team Requests</strong> to approve or reject.",
            ),
            highlightBox = "Applicant Details" to
                "<strong>Name:</strong> $safeName<br/><strong>Email:</strong> $applicantEmail<br/><strong>Account ID:</strong> $applicantUid<br/><strong>Note:</strong> $safeReason",
        )
        return FormattedBusinessEmail(primaryFounderEmail, subject, plain, html)
    }

    fun founderJoinDecision(
        applicantEmail: String,
        applicantName: String,
        approved: Boolean,
        note: String = "",
    ): FormattedBusinessEmail {
        val safeName = applicantName.ifBlank { "Applicant" }
        val subject = if (approved) {
            "Welcome to PrintEasy: Founder Team Access Approved"
        } else {
            "Update on Your PrintEasy Founder Access Request"
        }
        val plain = if (approved) {
            """
            Dear $safeName,

            We are pleased to inform you that your request to join the PrintEasy Founder team has been approved.

            You may now sign in to the PrintEasy app using $applicantEmail and access the Founder Console to help manage platform operations, shop verification, subscriptions, and customer support.
            ${if (note.isNotBlank()) "\nNote from the Founder:\n$note\n" else ""}
            Please ensure you uphold PrintEasy privacy standards and keep all platform credentials strictly confidential.

            Best regards,
            PrintEasy Administration
            Zambia Print Network & Shop Wi-Fi Platform
            """.trimIndent()
        } else {
            """
            Dear $safeName,

            Thank you for your interest in PrintEasy. After reviewing your request, the founder has rejected your request to join the founder's team.
            ${if (note.isNotBlank()) "\nReason / Note:\n$note\n" else ""}
            Your account does not have administrative access to the Founder Console. You are still welcome to use PrintEasy as a Customer or register a print shop.

            If you believe this decision was made in error, please contact the primary founder directly to verify your authorization.

            Best regards,
            PrintEasy Administration
            Zambia Print Network & Shop Wi-Fi Platform
            """.trimIndent()
        }
        val html = wrapHtml(
            title = if (approved) "Founder Team Access Approved" else "Founder Access Request Declined",
            bodyParagraphs = if (approved) {
                listOf(
                    "Dear $safeName,",
                    "Your request to join the PrintEasy Founder team has been <strong>approved</strong>. You may now sign in using <strong>$applicantEmail</strong>.",
                    "Please handle all platform records with strict confidentiality.",
                )
            } else {
                listOf(
                    "Dear $safeName,",
                    "After reviewing your submission, <strong>the founder has rejected your request to join the founder's team</strong>.",
                    "You may continue using PrintEasy as a Customer or register your own print shop.",
                )
            },
            highlightBox = if (note.isNotBlank()) "Note from the Founder" to note else null,
        )
        return FormattedBusinessEmail(applicantEmail, subject, plain, html)
    }

    fun staffApprovalNotice(
        staffEmail: String,
        staffName: String,
        shopName: String,
        shopCode: String,
        approved: Boolean,
    ): FormattedBusinessEmail {
        val safeName = staffName.ifBlank { "Team Member" }
        val subject = if (approved) {
            "Approved: Staff Access for $shopName on PrintEasy"
        } else {
            "Update: Staff Request for $shopName on PrintEasy"
        }
        val plain = if (approved) {
            """
            Dear $safeName,

            Great news — the owner of $shopName (Code: $shopCode) has approved your request to join as a staff member on PrintEasy.

            To get started:
            1. Open the PrintEasy app and choose "Log in as Shop".
            2. Sign in with $staffEmail.
            3. You will be taken straight to the $shopName counter queue, QR sharing, supplies, and PrintEasy Copilot.

            Best regards,
            $shopName Management via PrintEasy
            """.trimIndent()
        } else {
            """
            Dear $safeName,

            Your request to join $shopName (Code: $shopCode) as a staff member was not approved at this time. Please reach out to the shop owner directly if you believe this is a mistake.

            Best regards,
            $shopName Management via PrintEasy
            """.trimIndent()
        }
        val html = wrapHtml(
            title = if (approved) "Staff Access Approved" else "Staff Request Update",
            bodyParagraphs = listOf("Dear $safeName,", plain.lines().drop(2).joinToString("<br/>")),
        )
        return FormattedBusinessEmail(staffEmail, subject, plain, html)
    }

    fun feedbackAlertToFounder(
        founderEmail: String,
        senderName: String,
        senderRole: String,
        senderEmail: String,
        previewMessage: String,
        hasAudio: Boolean,
        hasPhoto: Boolean,
    ): FormattedBusinessEmail {
        val extras = buildList {
            if (hasAudio) add("Voice note attached")
            if (hasPhoto) add("Photo attached")
        }.joinToString(" · ").ifBlank { "Text message" }
        val subject = "New PrintEasy Feedback from $senderName (${senderRole.uppercase()})"
        val plain = """
            Dear Founder,

            You have received a new direct feedback message that requires your attention inside PrintEasy.

            Sender:      $senderName ($senderRole)
            Email:       ${senderEmail.ifBlank { "Not provided" }}
            Attachments: $extras
            Received:    ${todayFormatted()}

            Message Preview:
            "$previewMessage"

            Open PrintEasy → Founder Command → Feedback to listen to any voice note, inspect attached photos, and reply directly.

            Best regards,
            PrintEasy Support Desk
        """.trimIndent()
        val html = wrapHtml(
            title = "New Direct Feedback Message",
            bodyParagraphs = listOf(
                "Dear Founder,",
                "A ${senderRole.lowercase()} has sent a new feedback message in PrintEasy.",
                "Open <strong>Founder Command → Feedback</strong> to view attachments and reply directly.",
            ),
            highlightBox = "$senderName ($extras)" to previewMessage,
        )
        return FormattedBusinessEmail(founderEmail, subject, plain, html)
    }

    fun subscriptionReminder(
        shopEmail: String,
        shopName: String,
        planLabel: String,
        daysLeft: Int,
        draftedMessage: String,
    ): FormattedBusinessEmail {
        val subject = when {
            daysLeft < 0 -> "Action Required: $shopName PrintEasy Listing Paused (Subscription Expired)"
            daysLeft == 0 -> "Final Reminder: $shopName PrintEasy Subscription Ends Today"
            else -> "Reminder: $shopName PrintEasy Subscription Renews in $daysLeft Day${if (daysLeft == 1) "" else "s"}"
        }
        val plain = """
            Dear $shopName Team,

            $draftedMessage

            Plan: ${planLabel.uppercase()}
            Status: ${if (daysLeft < 0) "Expired (${-daysLeft} day(s) overdue)" else if (daysLeft == 0) "Ends today" else "$daysLeft day(s) remaining"}

            Renew inside PrintEasy → Operations Hub → Subscriptions to keep your shop verified and visible to customers.

            Best regards,
            PrintEasy Billing & Partner Success
        """.trimIndent()
        val html = wrapHtml(
            title = "Subscription Renewal Notice",
            bodyParagraphs = listOf("Dear $shopName Team,", draftedMessage),
            highlightBox = "Subscription Status" to "Plan: $planLabel<br/>${if (daysLeft < 0) "Expired" else "$daysLeft day(s) remaining"}",
        )
        return FormattedBusinessEmail(shopEmail, subject, plain, html)
    }

    fun openEmailDraft(context: Context, email: FormattedBusinessEmail): Boolean = runCatching {
        val intent = Intent(Intent.ACTION_SENDTO).apply {
            data = Uri.parse("mailto:${Uri.encode(email.to)}")
            putExtra(Intent.EXTRA_SUBJECT, email.subject)
            putExtra(Intent.EXTRA_TEXT, email.plainTextBody)
        }
        context.startActivity(Intent.createChooser(intent, "Send business email"))
        true
    }.getOrDefault(false)
}
