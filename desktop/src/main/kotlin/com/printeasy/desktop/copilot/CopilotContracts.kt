package com.printeasy.desktop.copilot

import java.util.UUID

/**
 * Operator roles supported by Print Easy Desktop.
 * CUSTOMER is reserved so a future desktop customer module drops straight in.
 */
enum class DesktopRole(val label: String) {
    SHOP_OWNER("Shop Owner"),
    STAFF("Staff"),
    FOUNDER("Founder"),
    CUSTOMER("Customer (Future)"),
}

/**
 * Autonomy modes matching VS Code Copilot / AI Studio Agent Mode.
 */
enum class AutonomyMode(val label: String, val description: String) {
    ASK(
        label = "Ask",
        description = "Read-only answers, topic scans, and price estimates. Never prints or edits orders.",
    ),
    INTERACTIVE(
        label = "Interactive",
        description = "Scans files and prepares a full Print Plan, then waits for your Approve click.",
    ),
    AUTOPILOT(
        label = "Autopilot",
        description = "Runs permitted actions automatically within your safety caps.",
    ),
}

/**
 * Granular permissions toggled per role and per Copilot session.
 */
enum class CopilotPermission(val label: String, val highImpact: Boolean = false) {
    READ_DOCUMENTS("Read & scan documents"),
    SEARCH_CONTENT("Search pages by topic"),
    AUTO_SELECT_PAGES("Auto-select page ranges"),
    COMPUTE_QUOTES("Calculate print quotes"),
    SEND_QUOTES("Send quotes to customers", highImpact = true),
    UPDATE_ORDER_STATUS("Update order status", highImpact = true),
    REPLY_CUSTOMER_CHAT("Reply in customer chat", highImpact = true),
    LOG_FINANCE_STOCK("Log expenses & supplies", highImpact = true),
    TRIGGER_PRINT_JOB("Send directly to printer", highImpact = true),
    PLATFORM_ANALYTICS("View platform analytics (Founder)"),
    SEND_BROADCASTS("Send shop broadcasts (Founder)", highImpact = true);

    companion object {
        fun roleMaximum(role: DesktopRole): Set<CopilotPermission> = when (role) {
            DesktopRole.SHOP_OWNER -> setOf(
                READ_DOCUMENTS,
                SEARCH_CONTENT,
                AUTO_SELECT_PAGES,
                COMPUTE_QUOTES,
                SEND_QUOTES,
                UPDATE_ORDER_STATUS,
                REPLY_CUSTOMER_CHAT,
                LOG_FINANCE_STOCK,
                TRIGGER_PRINT_JOB,
            )
            DesktopRole.STAFF -> setOf(
                READ_DOCUMENTS,
                SEARCH_CONTENT,
                AUTO_SELECT_PAGES,
                COMPUTE_QUOTES,
                SEND_QUOTES,
                UPDATE_ORDER_STATUS,
                REPLY_CUSTOMER_CHAT,
                TRIGGER_PRINT_JOB,
            )
            // Founder stays strictly isolated from private shop documents, finances, and orders.
            DesktopRole.FOUNDER -> setOf(PLATFORM_ANALYTICS, SEND_BROADCASTS)
            DesktopRole.CUSTOMER -> setOf(READ_DOCUMENTS, SEARCH_CONTENT, COMPUTE_QUOTES)
        }

        fun roleDefaults(role: DesktopRole): Set<CopilotPermission> = when (role) {
            DesktopRole.SHOP_OWNER -> setOf(
                READ_DOCUMENTS,
                SEARCH_CONTENT,
                AUTO_SELECT_PAGES,
                COMPUTE_QUOTES,
                SEND_QUOTES,
                UPDATE_ORDER_STATUS,
            )
            DesktopRole.STAFF -> setOf(
                READ_DOCUMENTS,
                SEARCH_CONTENT,
                AUTO_SELECT_PAGES,
                COMPUTE_QUOTES,
            )
            DesktopRole.FOUNDER -> setOf(PLATFORM_ANALYTICS)
            DesktopRole.CUSTOMER -> setOf(READ_DOCUMENTS, SEARCH_CONTENT, COMPUTE_QUOTES)
        }
    }
}

/**
 * Hard guardrails enforced even when AutonomyMode == AUTOPILOT.
 */
data class SafetyCaps(
    val maxAutoPrintPages: Int = 30,
    val maxAutoPrintTotalZmw: Double = 100.0,
    val requireApprovalForColorAbovePages: Int = 5,
    val preSpoolCancelSeconds: Int = 3,
    val allowDeleteOrRefund: Boolean = false,
)

enum class CopilotTaskStatus {
    IDLE,
    WORKING,
    WAITING_APPROVAL,
    DONE,
    ERROR,
}

data class PrintPlan(
    val id: String = UUID.randomUUID().toString(),
    val documentPath: String,
    val documentName: String,
    val matchedTopic: String? = null,
    val selectedPages: List<Int>,
    val bwPages: List<Int>,
    val colorPages: List<Int>,
    val copies: Int = 1,
    val duplex: Boolean = true,
    val bwPrinterName: String? = null,
    val colorPrinterName: String? = null,
    val estimatedTotalZmw: Double,
    val savingsVsAllColorZmw: Double,
    val summary: String,
)

data class CopilotActionRequest(
    val id: String = UUID.randomUUID().toString(),
    val permission: CopilotPermission,
    val title: String,
    val detail: String,
    val reasonRequiredApproval: String,
    val printPlan: PrintPlan? = null,
    val approved: Boolean? = null,
)

data class CopilotChatMessage(
    val id: String = UUID.randomUUID().toString(),
    val isUser: Boolean,
    val text: String,
    val timestampMs: Long = System.currentTimeMillis(),
    val printPlan: PrintPlan? = null,
    val pendingAction: CopilotActionRequest? = null,
)

data class CopilotAuditEntry(
    val timestampMs: Long = System.currentTimeMillis(),
    val sessionId: String,
    val operatorRole: DesktopRole,
    val toolName: String,
    val summary: String,
    val decision: String, // "AUTO_RUN" | "APPROVED" | "DENIED" | "BLOCKED_BY_CAP" | "READ_ONLY"
)

data class CopilotSessionState(
    val id: String = UUID.randomUUID().toString(),
    val title: String,
    val role: DesktopRole,
    val mode: AutonomyMode = AutonomyMode.INTERACTIVE,
    val allowedPermissions: Set<CopilotPermission> = CopilotPermission.roleDefaults(role),
    val safetyCaps: SafetyCaps = SafetyCaps(),
    val attachedFilePath: String? = null,
    val status: CopilotTaskStatus = CopilotTaskStatus.IDLE,
    val statusDetail: String = "Ready",
    val minimized: Boolean = false,
    val unreadCount: Int = 0,
    val messages: List<CopilotChatMessage> = emptyList(),
    val pendingApproval: CopilotActionRequest? = null,
)

data class CopilotNotificationEvent(
    val sessionId: String,
    val title: String,
    val message: String,
    val isApprovalNeeded: Boolean = false,
    val timestampMs: Long = System.currentTimeMillis(),
)

/**
 * Result of checking whether a Copilot tool action may run right now.
 */
sealed class PermissionDecision {
    data object AllowAuto : PermissionDecision()
    data class RequireApproval(val reason: String) : PermissionDecision()
    data class Deny(val reason: String) : PermissionDecision()
}

object PermissionGate {
    fun evaluate(
        session: CopilotSessionState,
        permission: CopilotPermission,
        plan: PrintPlan? = null,
    ): PermissionDecision {
        val roleMax = CopilotPermission.roleMaximum(session.role)
        if (permission !in roleMax) {
            return PermissionDecision.Deny("${permission.label} is not allowed for ${session.role.label}.")
        }
        if (session.mode == AutonomyMode.ASK && permission.highImpact) {
            return PermissionDecision.Deny("Ask mode is read-only — switch to Interactive or Autopilot to run ${permission.label}.")
        }
        if (permission !in session.allowedPermissions) {
            return PermissionDecision.RequireApproval("${permission.label} is not granted in this session.")
        }
        if (session.mode == AutonomyMode.INTERACTIVE && permission.highImpact) {
            return PermissionDecision.RequireApproval("Interactive mode waits for your confirmation before ${permission.label.lowercase()}.")
        }

        // Enforce safety caps even in Autopilot mode.
        if (permission == CopilotPermission.TRIGGER_PRINT_JOB && plan != null) {
            val totalSheets = plan.selectedPages.size * plan.copies
            if (totalSheets > session.safetyCaps.maxAutoPrintPages) {
                return PermissionDecision.RequireApproval(
                    "Job has $totalSheets pages (above auto-print cap of ${session.safetyCaps.maxAutoPrintPages}).",
                )
            }
            if (plan.estimatedTotalZmw > session.safetyCaps.maxAutoPrintTotalZmw) {
                return PermissionDecision.RequireApproval(
                    "Job total K%.2f exceeds auto-print cap of K%.2f.".format(
                        plan.estimatedTotalZmw,
                        session.safetyCaps.maxAutoPrintTotalZmw,
                    ),
                )
            }
            if (plan.colorPages.size > session.safetyCaps.requireApprovalForColorAbovePages) {
                return PermissionDecision.RequireApproval(
                    "Job has ${plan.colorPages.size} color pages (approval required above ${session.safetyCaps.requireApprovalForColorAbovePages}).",
                )
            }
        }
        return PermissionDecision.AllowAuto
    }
}
