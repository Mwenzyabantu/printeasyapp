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
 * Supports session-scoped overrides AND persistent daily defaults (mode, permissions,
 * safety caps, pricing rates, and user-chosen printers).
 */
class CopilotSessionManager(
    @Volatile var defaultBwRateZmw: Double = 1.5,
    @Volatile var defaultColorRateZmw: Double = 5.0,
    @Volatile var defaultBwPrinterName: String? = null,
    @Volatile var defaultColorPrinterName: String? = null,
    @Volatile var defaultMode: AutonomyMode = AutonomyMode.INTERACTIVE,
    @Volatile var defaultSafetyCaps: SafetyCaps = SafetyCaps(),
    @Volatile var defaultCustomPermissions: Set<CopilotPermission>? = null,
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

    fun updateDailyDefaults(
        bwRateZmw: Double = defaultBwRateZmw,
        colorRateZmw: Double = defaultColorRateZmw,
        bwPrinterName: String? = defaultBwPrinterName,
        colorPrinterName: String? = defaultColorPrinterName,
        mode: AutonomyMode = defaultMode,
        safetyCaps: SafetyCaps = defaultSafetyCaps,
        customPermissions: Set<CopilotPermission>? = defaultCustomPermissions,
    ) {
        defaultBwRateZmw = bwRateZmw
        defaultColorRateZmw = colorRateZmw
        defaultBwPrinterName = bwPrinterName?.takeIf { it.isNotBlank() }
        defaultColorPrinterName = colorPrinterName?.takeIf { it.isNotBlank() }
        defaultMode = mode
        defaultSafetyCaps = safetyCaps
        defaultCustomPermissions = customPermissions
    }

    fun createSession(
        role: DesktopRole,
        title: String = "Chat ${_sessions.value.size + 1}",
        mode: AutonomyMode = defaultMode,
        attachedFilePath: String? = null,
    ): CopilotSessionState {
        val roleMax = CopilotPermission.roleMaximum(role)
        val initialPerms = defaultCustomPermissions
            ?.intersect(roleMax)
            ?: CopilotPermission.roleDefaults(role)
        val created = CopilotSessionState(
            title = title,
            role = role,
            mode = mode,
            allowedPermissions = initialPerms,
            safetyCaps = defaultSafetyCaps,
            attachedFilePath = attachedFilePath,
            messages = listOf(
                CopilotChatMessage(
                    isUser = false,
                    text = when (role) {
                        DesktopRole.FOUNDER ->
                            "Ready to help with platform overview and broadcasts."
                        DesktopRole.CUSTOMER ->
                            "Attach a file and ask for a page count, quote, or B&W vs Color breakdown."
                        else ->
                            "Attach a document and tell me what to scan, quote, or print."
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

    fun updateSafetyCaps(sessionId: String, safetyCaps: SafetyCaps) {
        _sessions.update { list ->
            list.map { if (it.id == sessionId) it.copy(safetyCaps = safetyCaps) else it }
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

    fun submitPrompt(sessionId: String, userText: String) {
        val current = _sessions.value.firstOrNull { it.id == sessionId } ?: return
        appendMessage(sessionId, CopilotChatMessage(isUser = true, text = userText))

        rootScope.launch {
            updateStatus(sessionId, CopilotTaskStatus.WORKING, "Thinking…")

            val filePath = current.attachedFilePath
            if (current.role == DesktopRole.FOUNDER) {
                delay(300)
                replyAndNotify(
                    sessionId = sessionId,
                    text = "Noted: \"$userText\". Founder tools stay isolated from shop files and revenue.",
                    status = CopilotTaskStatus.DONE,
                )
                return@launch
            }

            if (filePath.isNullOrBlank()) {
                replyAndNotify(
                    sessionId = sessionId,
                    text = "Click + below to attach a PDF so I can count pages, detect color, or prepare a print plan.",
                    status = CopilotTaskStatus.DONE,
                )
                return@launch
            }

            val file = File(filePath)
            if (!file.exists()) {
                replyAndNotify(
                    sessionId = sessionId,
                    text = "Could not find ${file.name}. Attach it again.",
                    status = CopilotTaskStatus.ERROR,
                )
                return@launch
            }

            runCatching {
                updateStatus(sessionId, CopilotTaskStatus.WORKING, "Scanning ${file.name}…")
                val scan = DocumentIntelligenceEngine.scanPdf(file) { cur, total ->
                    updateStatus(sessionId, CopilotTaskStatus.WORKING, "Page $cur/$total…")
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

                val bwRate = defaultBwRateZmw
                val colorRate = defaultColorRateZmw
                val totalZmw = round2(((bwPages.size * bwRate) + (colorPages.size * colorRate)) * copies)
                val allColorZmw = round2((targetPages.size * colorRate) * copies)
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
                    bwPrinterName = defaultBwPrinterName,
                    colorPrinterName = defaultColorPrinterName,
                    estimatedTotalZmw = totalZmw,
                    savingsVsAllColorZmw = savings,
                    summary = buildString {
                        if (topic != null && matches.isNotEmpty()) {
                            append("Matched ${targetPages.size} page(s) for \"$topic\": ${DocumentIntelligenceEngine.formatCompactRanges(targetPages)}.\n")
                        } else if (topic != null) {
                            append("No hits for \"$topic\" — full ${scan.totalPages}-page summary:\n")
                        } else {
                            append("${scan.totalPages} page(s) scanned.\n")
                        }
                        append("B&W: ${bwPages.size}p · Color: ${colorPages.size}p · Copies: $copies · ${if (duplex) "2-sided" else "1-sided"}\n")
                        append("Total: K%.2f".format(totalZmw))
                        if (savings > 0.0) append(" (saves K%.2f)".format(savings))
                    },
                )

                logAudit(sessionId, current.role, "build_print_plan", plan.summary.replace('\n', ' '), "READ_ONLY")

                val wantsPrint = userText.contains("print", true) && current.role != DesktopRole.CUSTOMER
                val updatedSession = _sessions.value.firstOrNull { it.id == sessionId } ?: current
                val decision = if (wantsPrint) {
                    PermissionGate.evaluate(updatedSession, CopilotPermission.TRIGGER_PRINT_JOB, plan)
                } else {
                    PermissionDecision.Deny("Plan only.")
                }

                when {
                    wantsPrint && decision is PermissionDecision.AllowAuto -> {
                        val wait = updatedSession.safetyCaps.preSpoolCancelSeconds
                        if (wait > 0) {
                            updateStatus(sessionId, CopilotTaskStatus.WORKING, "Printing in ${wait}s…")
                            delay(wait * 1000L)
                        }
                        executePrintPlan(sessionId, plan, "AUTO_RUN")
                    }
                    wantsPrint && decision is PermissionDecision.RequireApproval -> {
                        val req = CopilotActionRequest(
                            permission = CopilotPermission.TRIGGER_PRINT_JOB,
                            title = "Approve print · ${file.name}",
                            detail = plan.summary,
                            reasonRequiredApproval = decision.reason,
                            printPlan = plan,
                        )
                        setPendingApproval(sessionId, req)
                        replyAndNotify(
                            sessionId = sessionId,
                            text = "${plan.summary}\n\n${decision.reason}",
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
                    text = "Could not analyze ${file.name}: ${err.message}",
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
        appendMessage(sessionId, CopilotChatMessage(isUser = false, text = "Cancelled — nothing was printed."))
        updateStatus(sessionId, CopilotTaskStatus.IDLE, "Cancelled")
    }

    private suspend fun executePrintPlan(sessionId: String, plan: PrintPlan, decisionTag: String) {
        val session = _sessions.value.firstOrNull { it.id == sessionId } ?: return
        updateStatus(sessionId, CopilotTaskStatus.WORKING, "Printing…")
        val result = WindowsPrintService.printSmartSplit(
            pdfFile = File(plan.documentPath),
            bwPages = plan.bwPages,
            colorPages = plan.colorPages,
            copies = plan.copies,
            duplex = if (plan.duplex) DuplexOption.LONG_EDGE else DuplexOption.ONE_SIDED,
            bwPrinterName = plan.bwPrinterName ?: defaultBwPrinterName,
            colorPrinterName = plan.colorPrinterName ?: defaultColorPrinterName,
        )
        result.onSuccess { msgs ->
            logAudit(sessionId, session.role, "trigger_print_job", msgs.joinToString(" | "), decisionTag)
            replyAndNotify(
                sessionId = sessionId,
                text = "Sent to printer:\n• ${msgs.joinToString("\n• ")}",
                status = CopilotTaskStatus.DONE,
                printPlan = plan,
            )
        }.onFailure { err ->
            logAudit(sessionId, session.role, "trigger_print_job", "Failed: ${err.message}", decisionTag)
            replyAndNotify(
                sessionId = sessionId,
                text = "Print failed: ${err.message}",
                status = CopilotTaskStatus.ERROR,
                printPlan = plan,
            )
        }
    }

    private fun extractTopicQuery(prompt: String): String? {
        val regex = Regex(
            "(?:about|on|covering|mentioning|containing|having information on|with info on)\\s+([a-zA-Z0-9\\s]{3,40}?)(?:[,.;]|\\band\\b|\\bin color\\b|\\bin b&w\\b|\\bdouble|\\bquote|$)",
            RegexOption.IGNORE_CASE,
        )
        return regex.find(prompt)?.groupValues?.getOrNull(1)?.trim()?.takeIf { it.isNotBlank() }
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
            if (isApproval) "Needs approval" else if (status == CopilotTaskStatus.DONE) "Ready" else "Error",
        )
        _notifications.emit(
            CopilotNotificationEvent(
                sessionId = sessionId,
                title = if (isApproval) "Approve print · ${session.title}" else session.title,
                message = text.lineSequence().firstOrNull().orEmpty().take(120),
                isApprovalNeeded = isApproval,
            ),
        )
    }

    private fun round2(v: Double): Double = (v * 100.0).roundToLong() / 100.0
}
