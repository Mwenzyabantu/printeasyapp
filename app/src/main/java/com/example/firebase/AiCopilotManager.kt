package com.example.firebase

import android.content.Context
import androidx.compose.runtime.Immutable
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

@Immutable
data class AiChatThread(
    val id: String = UUID.randomUUID().toString().take(12),
    val title: String = "New Chat",
    val updatedAtMillis: Long = System.currentTimeMillis(),
    val messages: List<RoleAiMessage> = emptyList(),
)

@Immutable
data class CopilotRoleUiState(
    val threads: List<AiChatThread> = emptyList(),
    val activeThreadId: String = "",
    val isOpen: Boolean = false,
    val isMinimized: Boolean = false,
    val isFullScreen: Boolean = false,
    val isGenerating: Boolean = false,
    val hasUnreadReply: Boolean = false,
    val generatingThreadId: String? = null,
) {
    val activeThread: AiChatThread?
        get() = threads.firstOrNull { it.id == activeThreadId } ?: threads.firstOrNull()
}

/**
 * Persistent, background-capable session manager for PrintEasy Copilot across all roles.
 * Keeps chat history across minimize/close/theme changes, continues AI generation in the
 * background when minimized, and exposes a mini-banner state to resume seamlessly.
 */
object AiCopilotManager {
    private const val PREFS_NAME = "print_easy_copilot_history"
    private val bgScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private val roleFlows = mutableMapOf<AiRoleScope, MutableStateFlow<CopilotRoleUiState>>()

    fun stateFor(context: Context, role: AiRoleScope): StateFlow<CopilotRoleUiState> {
        return getOrCreate(context, role).asStateFlow()
    }

    private fun getOrCreate(context: Context, role: AiRoleScope): MutableStateFlow<CopilotRoleUiState> {
        return roleFlows.getOrPut(role) {
            val loaded = loadThreads(context.applicationContext, role)
            MutableStateFlow(
                CopilotRoleUiState(
                    threads = loaded,
                    activeThreadId = loaded.firstOrNull()?.id.orEmpty(),
                ),
            )
        }
    }

    fun open(context: Context, role: AiRoleScope, startNewIfEmpty: Boolean = true) {
        val flow = getOrCreate(context, role)
        flow.update { cur ->
            var list = cur.threads
            var targetId = cur.activeThreadId
            if (list.isEmpty() && startNewIfEmpty) {
                val created = AiChatThread()
                list = listOf(created)
                targetId = created.id
            } else if (targetId.isBlank() || list.none { it.id == targetId }) {
                targetId = list.firstOrNull()?.id.orEmpty()
            }
            cur.copy(
                threads = list,
                activeThreadId = targetId,
                isOpen = true,
                isMinimized = false,
                hasUnreadReply = false,
            )
        }
    }

    fun minimize(context: Context, role: AiRoleScope) {
        getOrCreate(context, role).update { cur ->
            val hasActivity = cur.isGenerating || (cur.activeThread?.messages?.isNotEmpty() == true)
            cur.copy(
                isOpen = false,
                isMinimized = hasActivity,
            )
        }
    }

    fun close(context: Context, role: AiRoleScope) {
        getOrCreate(context, role).update { cur ->
            cur.copy(
                isOpen = false,
                isMinimized = cur.isGenerating,
                isFullScreen = false,
                hasUnreadReply = false,
            )
        }
    }

    fun toggleFullScreen(context: Context, role: AiRoleScope, fullScreen: Boolean? = null) {
        getOrCreate(context, role).update { cur ->
            cur.copy(isFullScreen = fullScreen ?: !cur.isFullScreen)
        }
    }

    fun startNewChat(context: Context, role: AiRoleScope) {
        val fresh = AiChatThread()
        val flow = getOrCreate(context, role)
        flow.update { cur ->
            val next = listOf(fresh) + cur.threads.filter { it.messages.isNotEmpty() }
            persistThreads(context.applicationContext, role, next)
            cur.copy(
                threads = next,
                activeThreadId = fresh.id,
                hasUnreadReply = false,
            )
        }
    }

    fun selectThread(context: Context, role: AiRoleScope, threadId: String) {
        getOrCreate(context, role).update { cur ->
            cur.copy(activeThreadId = threadId, hasUnreadReply = false)
        }
    }

    fun deleteThread(context: Context, role: AiRoleScope, threadId: String) {
        val flow = getOrCreate(context, role)
        flow.update { cur ->
            val remaining = cur.threads.filterNot { it.id == threadId }
            persistThreads(context.applicationContext, role, remaining)
            val nextActive = if (cur.activeThreadId == threadId) remaining.firstOrNull()?.id.orEmpty() else cur.activeThreadId
            cur.copy(threads = remaining, activeThreadId = nextActive)
        }
    }

    fun sendQuestionInBackground(
        context: Context,
        role: AiRoleScope,
        question: String,
        onAsk: suspend (String) -> Result<RoleAiReply>,
    ) {
        val clean = question.trim()
        if (clean.isEmpty()) return
        val appCtx = context.applicationContext
        val flow = getOrCreate(appCtx, role)
        if (flow.value.isGenerating) return

        val threadId = flow.value.activeThreadId.takeIf { id -> flow.value.threads.any { it.id == id } }
            ?: run {
                val created = AiChatThread(title = clean.take(44))
                flow.update { it.copy(threads = listOf(created) + it.threads, activeThreadId = created.id) }
                created.id
            }

        val userMsg = RoleAiMessage(id = System.currentTimeMillis(), isUser = true, text = clean)
        flow.update { cur ->
            val updated = cur.threads.map { t ->
                if (t.id == threadId) {
                    val newTitle = if (t.messages.isEmpty() || t.title == "New Chat") clean.take(46) else t.title
                    t.copy(title = newTitle, updatedAtMillis = System.currentTimeMillis(), messages = t.messages + userMsg)
                } else t
            }.sortedByDescending { it.updatedAtMillis }
            persistThreads(appCtx, role, updated)
            cur.copy(
                threads = updated,
                activeThreadId = threadId,
                isGenerating = true,
                generatingThreadId = threadId,
            )
        }

        bgScope.launch {
            val result = onAsk(clean)
            val replyMsg = result.fold(
                onSuccess = { reply ->
                    RoleAiMessage(
                        id = System.currentTimeMillis() + 1L,
                        isUser = false,
                        text = if (reply.inScope) reply.answer else reply.answer.ifBlank { reply.refusalReason },
                        bulletPoints = if (reply.inScope) reply.bulletPoints else emptyList(),
                        markdownTable = if (reply.inScope) reply.markdownTable else "",
                        links = if (reply.inScope) reply.links else emptyList(),
                        suggestedDraft = if (reply.inScope) reply.suggestedDraft else "",
                        isRefusal = !reply.inScope,
                    )
                },
                onFailure = { err ->
                    RoleAiMessage(
                        id = System.currentTimeMillis() + 1L,
                        isUser = false,
                        text = err.message ?: "Could not reach PrintEasy Copilot right now. Check internet and try again.",
                        isRefusal = true,
                    )
                },
            )

            flow.update { cur ->
                val updated = cur.threads.map { t ->
                    if (t.id == threadId) {
                        t.copy(updatedAtMillis = System.currentTimeMillis(), messages = t.messages + replyMsg)
                    } else t
                }.sortedByDescending { it.updatedAtMillis }
                persistThreads(appCtx, role, updated)
                cur.copy(
                    threads = updated,
                    isGenerating = false,
                    generatingThreadId = null,
                    hasUnreadReply = !cur.isOpen,
                    isMinimized = if (!cur.isOpen) true else cur.isMinimized,
                )
            }
        }
    }

    private fun prefsKey(role: AiRoleScope) = "threads_${role.name.lowercase()}"

    private fun persistThreads(context: Context, role: AiRoleScope, threads: List<AiChatThread>) {
        runCatching {
            val arr = JSONArray()
            threads.take(25).forEach { t ->
                val msgArr = JSONArray()
                t.messages.takeLast(60).forEach { m ->
                    val linkArr = JSONArray()
                    m.links.forEach { l ->
                        linkArr.put(JSONObject().put("type", l.type).put("id", l.id).put("label", l.label))
                    }
                    val bullets = JSONArray()
                    m.bulletPoints.forEach { bullets.put(it) }
                    msgArr.put(
                        JSONObject()
                            .put("id", m.id)
                            .put("isUser", m.isUser)
                            .put("text", m.text)
                            .put("bullets", bullets)
                            .put("table", m.markdownTable)
                            .put("links", linkArr)
                            .put("draft", m.suggestedDraft)
                            .put("refusal", m.isRefusal),
                    )
                }
                arr.put(
                    JSONObject()
                        .put("id", t.id)
                        .put("title", t.title)
                        .put("updatedAt", t.updatedAtMillis)
                        .put("messages", msgArr),
                )
            }
            context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .putString(prefsKey(role), arr.toString())
                .apply()
        }
    }

    private fun loadThreads(context: Context, role: AiRoleScope): List<AiChatThread> {
        val raw = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(prefsKey(role), null) ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val msgArr = obj.optJSONArray("messages") ?: JSONArray()
                    val msgs = buildList {
                        for (j in 0 until msgArr.length()) {
                            val m = msgArr.optJSONObject(j) ?: continue
                            val bArr = m.optJSONArray("bullets") ?: JSONArray()
                            val bullets = (0 until bArr.length()).mapNotNull { bArr.optString(it).takeIf(String::isNotBlank) }
                            val lArr = m.optJSONArray("links") ?: JSONArray()
                            val links = (0 until lArr.length()).mapNotNull { idx ->
                                val lo = lArr.optJSONObject(idx) ?: return@mapNotNull null
                                val type = lo.optString("type")
                                val label = lo.optString("label")
                                if (type.isNotBlank() && label.isNotBlank()) AiLinkAction(type, lo.optString("id"), label) else null
                            }
                            add(
                                RoleAiMessage(
                                    id = m.optLong("id", j.toLong()),
                                    isUser = m.optBoolean("isUser", false),
                                    text = m.optString("text"),
                                    bulletPoints = bullets,
                                    markdownTable = m.optString("table"),
                                    links = links,
                                    suggestedDraft = m.optString("draft"),
                                    isRefusal = m.optBoolean("refusal", false),
                                ),
                            )
                        }
                    }
                    add(
                        AiChatThread(
                            id = obj.optString("id", UUID.randomUUID().toString().take(12)),
                            title = obj.optString("title", "Chat"),
                            updatedAtMillis = obj.optLong("updatedAt", 0L),
                            messages = msgs,
                        ),
                    )
                }
            }.sortedByDescending { it.updatedAtMillis }
        }.getOrDefault(emptyList())
    }
}
