package com.printeasy.desktop.copilot

import com.printeasy.desktop.print.DuplexOption
import com.printeasy.desktop.print.WindowsPrintService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.File
import kotlin.math.roundToLong

/**
 * Manages multiple parallel PrintEasy Copilot instances running simultaneously.
 * Operators can minimize any session while it scans/prepares/prints in the background,
 * and click incoming notifications to jump straight back to that exact session.
 */
class CopilotSessionManager(
    private val defaultBwRateZmw: Double = 1.5,
    private val defaultColorRateZmw: Double = 5.0,
) {
    private val rootScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    private val _sessions = MutableStateFlow<List<CopilotSessionState>>(emptyList())
    val sessions: StateFlow<List<CopilotSessionState>> = _sessions.asStateFlow()

    private val _activeSessionId = MutableStateFlow<String?>(null)
    val activeSessionId: StateFlow<String?> = _activeSessionId.asStateFlow()

    private val _auditLog = MutableStateFlow<List<CopilotAuditEntry>>(emptyList())
    val auditLog: StateFlow<List<CopilotAuditEntry>> = _auditLog.asStateFlow()

    private val _notifications = MutableSharedFlow<CopilotNotificationEvent>(extraBufferCapacity = 32)
    val notifications: SharedFlow<CopilotNotificationEvent> = _notifications.asSharedFlow()

    fun createSession(
        role: DesktopRole,
        title: String = "Copilot #${_sessions.value.size + 1}",
        mode: AutonomyMode = AutonomyMode.INTERACTIVE,
        attachedFilePath: String? = null,
    ): CopilotSessionState {
        val created = CopilotSessionState(
            title = title,
            role = role,
            mode = mode,
            allowedPermissions = CopilotPermission.roleDefaults(role),
            attachedFilePath = attachedFilePath,
            messages = listOf(
                CopilotChatMessage(
                    isUser = false,
                    text = when (role) {
                        DesktopRole.FOUNDER ->
                            "Founder PrintEasy Copilot ready. I only access platform health, subscriptions, disputes, and feedback — never private shop revenues or customer files."
                        else ->
                            "PrintEasy Copilot ready (${mode.label} mode). Attach a PDF/Office file and tell me what pages or color settings to use, e.g. \"Print only pages covering cell biology, diagrams in color, double-sided.\""
                    },
                ),
            ),
        )
        _sessions.update { it + created }
        _activeSessionId.value = created.id
        return created
    }

    fun openSessionFromNotification(sessionId: String) {
        _activeSessionId.value = sessionId
        _sessions.update { list ->
            list.map { if (it.id == sessionId) it.copy(minimized = false, unreadCount = 0) else it }
        }
    }

    fun minimizeSession(sessionId: String) {
        _sessions.update { list ->
            list.map { if (it.id == sessionId) it.copy(minimized = true) else it }
        }
        if (_activeSessionId.value == sessionId) {
            _activeSessionId.value = _sessions.value.firstOrNull { !it.minimized }?.id
        }
    }

    fun updateMode(sessionId: String, mode: AutonomyMode) {
        _sessions.update { list ->
            list.map { if (it.id == sessionId) it.copy(mode = mode) else it }
        }
    }

    fun togglePermission(sessionId: String, permission: CopilotPermission, enabled: Boolean) {
        _sessions.update { list ->
            list.map { session ->
                if (session.id != sessionId) return@map session
                val allowed = CopilotPermission.roleMaximum(session.role)
                if (permission !in allowed) return@map session
                val next = if (enabled) session.allowedPermissions + permission else session.allowedPermissions - permission
                session.copy(allowedPermissions = next)
            }
        }
    }

    fun attachFile(sessionId: String, filePath: String) {
        _sessions.update { list ->
            list.map { if (it.id == sessionId) it.copy(attachedFilePath = filePath) else it }
        }
    }

    /**
     * Submits a natural-language operator prompt to a single session.
     * Runs asynchronously so multiple Copilot sessions execute in parallel.
     */
    fun submitPrompt(sessionId: String, userText: String) {
        val current = _sessions.value.firstOrNull { it.id == sessionId } ?: return
        appendMessage(sessionId, CopilotChatMessage(isUser = true, text = userText))

        rootScope.launch {
            updateStatus(sessionId, CopilotTaskStatus.WORKING, "Understanding request…")

            val filePath = current.attachedFilePath
            if (current.role == DesktopRole.FOUNDER) {
                delay(400)
                replyAndNotify(
                    sessionId = sessionId,
                    text = "Founder Analytics agent noted: \"$userText\". Connect Firestore/Gemini credentials in desktop settings to execute live platform queries.",
                    status = CopilotTaskStatus.DONE,
                )
                return@launch
            }

            if (filePath.isNullOrBlank()) {
                replyAndNotify(
                    sessionId = sessionId,
                    text = "Attach a PDF first (drag & drop onto Document Studio or this chat) so I can inspect its pages, detect color vs B&W, and find specific topics.",
                    status = CopilotTaskStatus.DONE,
                )
                return@launch
            }

            val file = File(filePath)
            if (!file.exists()) {
                replyAndNotify(
                    sessionId = sessionId,
                    text = "Could not find file: ${file.name}. Re-attach it and try again.",
                    status = CopilotTaskStatus.ERROR,
                )
                return@launch
            }

            runCatching {
                updateStatus(sessionId, CopilotTaskStatus.WORKING, "Scanning ${file.name}…")
                val scan = DocumentIntelligenceEngine.scanPdf(file) { cur, total ->
                    updateStatus(sessionId, CopilotTaskStatus.WORKING, "Scanning page $cur/$total…")
                }

                val topic = extractTopicQuery(userText)
                val matches = if (topic != null) DocumentIntelligenceEngine.findPagesByTopic(scan, topic) else emptyList()
                val targetPages = if (matches.isNotEmpty()) matches.map { it.pageNumber } else scan.pages.map { it.pageNumber }

                val forceBw = userText.contains("b&w", true) || userText.contains("black and white", true) || userText.contains("grayscale", true)
                val forceColor = userText.contains("all color", true) || userText.contains("full color", true)
                val duplex = userText.contains("double", true) || userText.contains("duplex", true) || userText.contains("both sides", true)
                val copies = extractCopies(userText)

                val colorPages = when {
                    forceBw -> emptyList()
                    forceColor -> targetPages
                    else -> targetPages.filter { p -> scan.pages[p - 1].isColor }
                }
                val bwPages = targetPages - colorPages.toSet()

                val totalZmw = round2(((bwPages.size * defaultBwRateZmw) + (colorPages.size * defaultColorRateZmw)) * copies)
                val allColorZmw = round2((targetPages.size * defaultColorRateZmw) * copies)
                val savings = round2((allColorZmw - totalZmw).coerceAtLeast(0.0))

                val plan = PrintPlan(
                    documentPath = file.absolutePath,
                    documentName = file.name,
                    matchedTopic = topic,
                    selectedPages = targetPages,
                    bwPages = bwPages,
                    colorPages = colorPages,
                    copies = copies,
                    duplex = duplex,
                    estimatedTotalZmw = totalZmw,
                    savingsVsAllColorZmw = savings,
                    summary = buildString {
                        if (topic != null && matches.isNotEmpty()) {
                            append("Matched ${targetPages.size} page(s) for \"$topic\": ${DocumentIntelligenceEngine.formatCompactRanges(targetPages)}.\n")
                        } else if (topic != null) {
                            append("No exact hits for \"$topic\" — showing full ${scan.totalPages}-page scan instead.\n")
                        } else {
                            append("Scanned all ${scan.totalPages} page(s).\n")
                        }
                        append("B&W: ${DocumentIntelligenceEngine.formatCompactRanges(bwPages)} (${bwPages.size}p) · ")
                        append("Color: ${DocumentIntelligenceEngine.formatCompactRanges(colorPages)} (${colorPages.size}p) · ")
                        append("Copies: $copies · ${if (duplex) "Double-sided" else "One-sided"}\n")
                        append("Estimated Total: K%.2f".format(totalZmw))
                        if (savings > 0.0) append(" (saves K%.2f vs all-color)".format(savings))
                    },
                )

                logAudit(sessionId, current.role, "build_print_plan", plan.summary.replace('\n', ' '), "READ_ONLY")

                val wantsPrint = userText.contains("print", true)
                val updatedSession = _sessions.value.firstOrNull { it.id == sessionId } ?: current
                val decision = if (wantsPrint) {
                    PermissionGate.evaluate(updatedSession, CopilotPermission.TRIGGER_PRINT_JOB, plan)
                } else {
                    PermissionDecision.Deny("Plan only — user did not ask to print yet.")
                }

                when {
                    wantsPrint && decision is PermissionDecision.AllowAuto -> {
                        updateStatus(
                            sessionId,
                            CopilotTaskStatus.WORKING,
                            "Autopilot printing in ${updatedSession.safetyCaps.preSpoolCancelSeconds}s…",
                        )
                        delay(updatedSession.safetyCaps.preSpoolCancelSeconds * 1000L)
                        executePrintPlan(sessionId, plan, "AUTO_RUN")
                    }
                    wantsPrint && decision is PermissionDecision.RequireApproval -> {
                        val req = CopilotActionRequest(
                            permission = CopilotPermission.TRIGGER_PRINT_JOB,
                            title = "Approve Print Job · ${file.name}",
                            detail = plan.summary,
                            reasonRequiredApproval = decision.reason,
                            printPlan = plan,
                        )
                        setPendingApproval(sessionId, req)
                        replyAndNotify(
                            sessionId = sessionId,
                            text = "${plan.summary}\n\nWaiting for approval: ${decision.reason}",
                            status = CopilotTaskStatus.WAITING_APPROVAL,
                            printPlan = plan,
                            pendingAction = req,
                            isApproval = true,
                        )
                    }
                    else -> {
                        replyAndNotify(
                            sessionId = sessionId,
                            text = plan.summary,
                            status = CopilotTaskStatus.DONE,
                            printPlan = plan,
                        )
                    }
                }
            }.onFailure { err ->
                replyAndNotify(
                    sessionId = sessionId,
                    text = "Failed to analyze ${file.name}: ${err.message}",
                    status = CopilotTaskStatus.ERROR,
                )
            }
        }
    }

    fun approvePendingAction(sessionId: String) {
        val session = _sessions.value.firstOrNull { it.id == sessionId } ?: return
        val req = session.pendingApproval ?: return
        val plan = req.printPlan ?: return
        setPendingApproval(sessionId, null)
        rootScope.launch {
            executePrintPlan(sessionId, plan, "APPROVED")
        }
    }

    fun rejectPendingAction(sessionId: String) {
        val session = _sessions.value.firstOrNull { it.id == sessionId } ?: return
        val req = session.pendingApproval ?: return
        setPendingApproval(sessionId, null)
        logAudit(sessionId, session.role, "trigger_print_job", req.title, "DENIED")
        appendMessage(sessionId, CopilotChatMessage(isUser = false, text = "Cancelled print job — nothing was sent to the printer."))
        updateStatus(sessionId, CopilotTaskStatus.IDLE, "Cancelled")
    }

    private suspend fun executePrintPlan(sessionId: String, plan: PrintPlan, decisionTag: String) {
        val session = _sessions.value.firstOrNull { it.id == sessionId } ?: return
        updateStatus(sessionId, CopilotTaskStatus.WORKING, "Sending to Windows Print Spooler…")
        val result = WindowsPrintService.printSmartSplit(
            pdfFile = File(plan.documentPath),
            bwPages = plan.bwPages,
            colorPages = plan.colorPages,
            copies = plan.copies,
            duplex = if (plan.duplex) DuplexOption.LONG_EDGE else DuplexOption.ONE_SIDED,
            bwPrinterName = plan.bwPrinterName,
            colorPrinterName = plan.colorPrinterName,
        )
        result.onSuccess { msgs ->
            logAudit(sessionId, session.role, "trigger_print_job", msgs.joinToString(" | "), decisionTag)
            replyAndNotify(
                sessionId = sessionId,
                text = "Print job spooled:\n• ${msgs.joinToString("\n• ")}",
                status = CopilotTaskStatus.DONE,
                printPlan = plan,
            )
        }.onFailure { err ->
            logAudit(sessionId, session.role, "trigger_print_job", "Failed: ${err.message}", decisionTag)
            replyAndNotify(
                sessionId = sessionId,
                text = "Could not spool print job: ${err.message}",
                status = CopilotTaskStatus.ERROR,
                printPlan = plan,
            )
        }
    }

    private fun extractTopicQuery(prompt: String): String? {
        val patterns = listOf(
            Regex("(?:about|on|covering|mentioning|containing|having information on|with info on)\\s+([a-zA-Z0-9\\s]{3,40}?)(?:[,.;]|\\band\\b|\\bin color\\b|\\bin b&w\\b|\\bdouble|\\bquote|$)", RegexOption.IGNORE_CASE),
        )
        for (regex in patterns) {
            val match = regex.find(prompt)?.groupValues?.getOrNull(1)?.trim()
            if (!match.isNullOrBlank()) return match
        }
        return null
    }

    private fun extractCopies(prompt: String): Int {
        val match = Regex("(\\d{1,3})\\s+copies", RegexOption.IGNORE_CASE).find(prompt)
        return match?.groupValues?.getOrNull(1)?.toIntOrNull()?.coerceIn(1, 200) ?: 1
    }

    private fun appendMessage(sessionId: String, msg: CopilotChatMessage) {
        _sessions.update { list ->
            list.map { s ->
                if (s.id != sessionId) s else {
                    val bumpUnread = !msg.isUser && (s.minimized || _activeSessionId.value != sessionId)
                    s.copy(
                        messages = s.messages + msg,
                        unreadCount = if (bumpUnread) s.unreadCount + 1 else s.unreadCount,
                    )
                }
            }
        }
    }

    private fun updateStatus(sessionId: String, status: CopilotTaskStatus, detail: String) {
        _sessions.update { list ->
            list.map { if (it.id == sessionId) it.copy(status = status, statusDetail = detail) else it }
        }
    }

    private fun setPendingApproval(sessionId: String, req: CopilotActionRequest?) {
        _sessions.update { list ->
            list.map { if (it.id == sessionId) it.copy(pendingApproval = req) else it }
        }
    }

    private fun logAudit(sessionId: String, role: DesktopRole, tool: String, summary: String, decision: String) {
        _auditLog.update { list ->
            (listOf(CopilotAuditEntry(sessionId = sessionId, operatorRole = role, toolName = tool, summary = summary, decision = decision)) + list).take(200)
        }
    }

    private suspend fun replyAndNotify(
        sessionId: String,
        text: String,
        status: CopilotTaskStatus,
        printPlan: PrintPlan? = null,
        pendingAction: CopilotActionRequest? = null,
        isApproval: Boolean = false,
    ) {
        val session = _sessions.value.firstOrNull { it.id == sessionId } ?: return
        appendMessage(
            sessionId,
            CopilotChatMessage(
                isUser = false,
                text = text,
                printPlan = printPlan,
                pendingAction = pendingAction,
            ),
        )
        updateStatus(
            sessionId,
            status,
            if (isApproval) "Needs approval" else if (status == CopilotTaskStatus.DONE) "Completed" else "Error",
        )
        _notifications.emit(
            CopilotNotificationEvent(
                sessionId = sessionId,
                title = if (isApproval) "Approval Needed · ${session.title}" else "PrintEasy Copilot · ${session.title}",
                message = text.lineSequence().firstOrNull().orEmpty().take(120),
                isApprovalNeeded = isApproval,
            ),
        )
    }

    private fun round2(v: Double): Double = (v * 100.0).roundToLong() / 100.0
}
