package com.example.ai

import com.example.data.ActionType
import com.example.data.ParsedAiReply
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

enum class AutomationTool(val wireName: String, val label: String, val isExternal: Boolean) {
    PROJECT_DB("PROJECT_DB", "Projects DB", false),
    TASK_DB("TASK_DB", "Tasks DB", false),
    JOB_LOG("JOB_LOG", "Job History", false),
    AI_SCRIPT("AI_SCRIPT", "Zero-Cost AI Script", false),
    N8N_WEBHOOK("N8N_WEBHOOK", "n8n Webhook", true),
    HYPERFRAMES_RENDER("HYPERFRAMES_RENDER", "HyperFrames Render", true),
    CLOUD_STORAGE("CLOUD_STORAGE", "Cloud Storage", true),
    YOUTUBE_UPLOAD("YOUTUBE_UPLOAD", "YouTube Upload", true);

    companion object {
        fun safeParse(raw: String): AutomationTool? {
            val clean = raw.trim().uppercase()
            return when (clean) {
                "FIRESTORE_TASKS" -> TASK_DB
                "YOUTUBE_DRAFT", "YOUTUBE_PUBLISH" -> YOUTUBE_UPLOAD
                else -> entries.firstOrNull { it.name.equals(clean, ignoreCase = true) }
            }
        }
    }
}

enum class PlanStepStatus(val label: String) {
    READY_FOR_APPROVAL("Ready for Approval"),
    BLOCKED_DISCONNECTED("Blocked — Disconnected"),
    APPROVED("Approved"),
    CANCELLED("Cancelled"),
    COMPLETED("Completed"),
    FAILED("Failed");

    companion object {
        fun safeParse(raw: String): PlanStepStatus =
            entries.firstOrNull { it.name.equals(raw.trim(), ignoreCase = true) } ?: READY_FOR_APPROVAL
    }
}

data class AutomationStep(
    val id: String,
    val order: Int,
    val tool: AutomationTool,
    val title: String,
    val detail: String,
    val status: PlanStepStatus,
    val dependsOn: List<String> = emptyList(),
    val requiresApproval: Boolean = true,
    val estimatedResource: String = "",
    val freeTierEligible: Boolean = true
)

data class AutomationPlan(
    val cleanMessage: String,
    val primaryAction: ParsedAiReply,
    val steps: List<AutomationStep>
) {
    val hasBlockedSteps: Boolean
        get() = steps.any { it.status == PlanStepStatus.BLOCKED_DISCONNECTED }
}

data class StructuredWorkflowPlan(
    val command: String,
    val summary: String,
    val estimatedResources: String,
    val freeTierEligible: Boolean,
    val unavailableDependencies: List<String>,
    val steps: List<AutomationStep>,
    val hasCycle: Boolean = false,
    val cycleError: String = ""
) {
    val canExecuteAll: Boolean
        get() = !hasCycle && unavailableDependencies.isEmpty() && steps.none { it.status == PlanStepStatus.BLOCKED_DISCONNECTED }
}

/**
 * Shared command interpreter & structured plan builder used by BOTH
 * built-in Firebase AI Logic and the external Zero-Cost AI Gateway.
 *
 * Never marks disconnected external tools as ready or working.
 */
object AutomationPlanEngine {

    private val ACTION_REGEX = Regex(
        "\\[\\[ACTION:(CREATE_PROJECT|CREATE_TASK|LOG_JOB)\\|([^|\\]]+)\\|([^\\]]*)\\]\\]"
    )

    private val PLAN_STEP_REGEX = Regex(
        "\\[\\[PLAN_STEP:(PROJECT_DB|TASK_DB|JOB_LOG|AI_SCRIPT|N8N_WEBHOOK|HYPERFRAMES_RENDER|CLOUD_STORAGE|YOUTUBE_UPLOAD)\\|([^|\\]]+)\\|([^\\]]*)\\]\\]"
    )

    fun stripTagsForStreaming(raw: String): String {
        val actionIdx = raw.indexOf("[[ACTION:")
        val stepIdx = raw.indexOf("[[PLAN_STEP:")
        val cut = listOf(actionIdx, stepIdx).filter { it >= 0 }.minOrNull()
        return if (cut != null) raw.substring(0, cut).trim() else raw.trim()
    }

    /**
     * Parses a single confirmable action block (`[[ACTION:...|...|...]]`) from any AI provider.
     */
    fun parseActionProposal(raw: String): ParsedAiReply {
        val match = ACTION_REGEX.find(raw)
        val cleanText = raw
            .replace(ACTION_REGEX, "")
            .replace(PLAN_STEP_REGEX, "")
            .trim()
            .ifEmpty { "I prepared an action proposal below for your confirmation." }

        return if (match != null) {
            val type = ActionType.safeParse(match.groupValues[1])
            val title = match.groupValues[2].trim().take(160)
            val detail = match.groupValues[3].trim().take(400)
            ParsedAiReply(cleanText, type, title, detail)
        } else {
            ParsedAiReply(cleanText)
        }
    }

    /**
     * Converts raw LLM output into a structured multi-step AutomationPlan.
     * Any external tool not present in [connectedTools] is strictly marked BLOCKED_DISCONNECTED.
     */
    fun parseStructuredPlan(
        raw: String,
        connectedTools: Set<AutomationTool>
    ): AutomationPlan {
        val primary = parseActionProposal(raw)
        val steps = mutableListOf<AutomationStep>()

        PLAN_STEP_REGEX.findAll(raw).forEachIndexed { idx, match ->
            val tool = AutomationTool.safeParse(match.groupValues[1]) ?: return@forEachIndexed
            val title = match.groupValues[2].trim().take(140)
            val detail = match.groupValues[3].trim().take(300)
            val ready = !tool.isExternal || tool in connectedTools
            steps.add(
                AutomationStep(
                    id = "step_${idx + 1}_${tool.wireName.lowercase()}",
                    order = idx + 1,
                    tool = tool,
                    title = title,
                    detail = detail,
                    status = if (ready) PlanStepStatus.READY_FOR_APPROVAL else PlanStepStatus.BLOCKED_DISCONNECTED
                )
            )
        }

        // If the model emitted only a single [[ACTION:...]] tag, lift it into a 1-step plan.
        if (steps.isEmpty() && primary.actionType != ActionType.NONE && primary.actionTitle.isNotBlank()) {
            val mappedTool = when (primary.actionType) {
                ActionType.CREATE_PROJECT -> AutomationTool.PROJECT_DB
                ActionType.CREATE_TASK -> AutomationTool.TASK_DB
                ActionType.LOG_JOB -> AutomationTool.JOB_LOG
                ActionType.NONE -> AutomationTool.JOB_LOG
            }
            steps.add(
                AutomationStep(
                    id = "step_1_${mappedTool.wireName.lowercase()}",
                    order = 1,
                    tool = mappedTool,
                    title = primary.actionTitle,
                    detail = primary.actionDetail,
                    status = PlanStepStatus.READY_FOR_APPROVAL
                )
            )
        }

        return AutomationPlan(
            cleanMessage = primary.message,
            primaryAction = primary,
            steps = steps
        )
    }

    /**
     * Performs Kahn's topological sort over [steps] using `dependsOn` IDs.
     * Detects dependency cycles safely so cyclic plans are never executed.
     */
    fun topologicalSort(steps: List<AutomationStep>): Pair<List<AutomationStep>, Boolean> {
        if (steps.isEmpty()) return emptyList<AutomationStep>() to false
        val byId = steps.associateBy { it.id }
        val inDegree = steps.associate { it.id to 0 }.toMutableMap()
        val adjacency = steps.associate { it.id to mutableListOf<String>() }.toMutableMap()

        steps.forEach { step ->
            step.dependsOn.distinct().forEach { dep ->
                if (dep in byId && dep != step.id) {
                    adjacency[dep]?.add(step.id)
                    inDegree[step.id] = (inDegree[step.id] ?: 0) + 1
                } else if (dep == step.id) {
                    return steps to true
                }
            }
        }

        val queue = ArrayDeque<String>()
        inDegree.forEach { (id, deg) -> if (deg == 0) queue.add(id) }

        val ordered = mutableListOf<AutomationStep>()
        while (queue.isNotEmpty()) {
            val currentId = queue.removeFirst()
            val node = byId[currentId] ?: continue
            ordered.add(node.copy(order = ordered.size + 1))
            adjacency[currentId].orEmpty().forEach { nextId ->
                val updated = (inDegree[nextId] ?: 1) - 1
                inDegree[nextId] = updated
                if (updated == 0) queue.add(nextId)
            }
        }

        val hasCycle = ordered.size != steps.size
        return if (hasCycle) steps to true else ordered to false
    }

    /**
     * Deterministic natural-language workflow planner that decomposes creator requests
     * into dependency-ordered steps with honest service availability and free-tier checks.
     */
    fun planFromNaturalLanguageCommand(
        command: String,
        connectedTools: Set<AutomationTool>
    ): StructuredWorkflowPlan {
        val clean = command.trim().take(1200)
        val lower = clean.lowercase()
        val rawSteps = mutableListOf<AutomationStep>()

        fun makeStep(
            id: String,
            tool: AutomationTool,
            title: String,
            detail: String,
            dependsOn: List<String> = emptyList(),
            requiresApproval: Boolean = true,
            estimatedResource: String = "",
            freeTierEligible: Boolean = true
        ): AutomationStep {
            val ready = !tool.isExternal || tool in connectedTools
            return AutomationStep(
                id = id,
                order = 0,
                tool = tool,
                title = title.take(140),
                detail = detail.take(300),
                status = if (ready) PlanStepStatus.READY_FOR_APPROVAL else PlanStepStatus.BLOCKED_DISCONNECTED,
                dependsOn = dependsOn,
                requiresApproval = requiresApproval,
                estimatedResource = estimatedResource,
                freeTierEligible = freeTierEligible
            )
        }

        val wantsVideo = lower.contains("video") || lower.contains("edit") || lower.contains("reel") ||
            lower.contains("short") || lower.contains("anime") || lower.contains("hyperframes") || lower.contains("mp4")
        val wantsYoutube = lower.contains("youtube") || lower.contains("upload") || lower.contains("publish") || lower.contains("short")
        val wantsN8n = lower.contains("n8n") || lower.contains("webhook") || lower.contains("automat") || lower.contains("notify") || lower.contains("schedule")
        val wantsStorage = wantsVideo || lower.contains("storage") || lower.contains("save") || lower.contains("bucket")

        rawSteps.add(
            makeStep(
                id = "s_project",
                tool = AutomationTool.PROJECT_DB,
                title = "Create or link workspace project",
                detail = "Saves plan metadata and deliverables inside your Firestore workspace.",
                requiresApproval = false,
                estimatedResource = "1 Firestore write (Spark free tier)",
                freeTierEligible = true
            )
        )

        if (wantsVideo || wantsYoutube) {
            rawSteps.add(
                makeStep(
                    id = "s_script",
                    tool = AutomationTool.AI_SCRIPT,
                    title = "Generate script, hook & subtitle cues",
                    detail = "Uses zero-cost AI tier (Gemini/Groq/OpenRouter :free) with narration and timed captions.",
                    dependsOn = listOf("s_project"),
                    requiresApproval = false,
                    estimatedResource = "~600 tokens (free tier rate limits apply)",
                    freeTierEligible = true
                )
            )
        }

        if (wantsVideo) {
            rawSteps.add(
                makeStep(
                    id = "s_render",
                    tool = AutomationTool.HYPERFRAMES_RENDER,
                    title = "Render HyperFrames MP4 composition",
                    detail = "Builds multi-scene HTML/CSS/JS + subtitles and dispatches to /render-server (@hyperframes/producer + FFmpeg).",
                    dependsOn = listOf("s_script"),
                    requiresApproval = true,
                    estimatedResource = "2 vCPU / 2GiB RAM worker (check Cloud Run quota)",
                    freeTierEligible = false
                )
            )
        }

        if (wantsStorage && wantsVideo) {
            rawSteps.add(
                makeStep(
                    id = "s_storage",
                    tool = AutomationTool.CLOUD_STORAGE,
                    title = "Upload MP4 & generate signed URL",
                    detail = "Stores rendered artifact in configured GCS/S3/R2 bucket with job-ID association.",
                    dependsOn = listOf("s_render"),
                    requiresApproval = true,
                    estimatedResource = "5–50MB object storage + egress",
                    freeTierEligible = true
                )
            )
        }

        if (wantsN8n) {
            rawSteps.add(
                makeStep(
                    id = "s_n8n",
                    tool = AutomationTool.N8N_WEBHOOK,
                    title = "Dispatch allowlisted n8n webhook",
                    detail = "Sends HMAC-SHA256 signed HTTPS payload to server-allowlisted workflow.",
                    dependsOn = listOf(if (wantsStorage && wantsVideo) "s_storage" else "s_project"),
                    requiresApproval = true,
                    estimatedResource = "1 webhook invocation",
                    freeTierEligible = true
                )
            )
        }

        if (wantsYoutube) {
            val depId = when {
                wantsStorage && wantsVideo -> "s_storage"
                wantsVideo -> "s_render"
                else -> "s_script"
            }
            rawSteps.add(
                makeStep(
                    id = "s_yt_draft",
                    tool = AutomationTool.YOUTUBE_UPLOAD,
                    title = "Create YouTube draft & await publish approval",
                    detail = "Saves title, description, tags, and privacy as DRAFT. Never publishes without explicit confirmation.",
                    dependsOn = listOf(depId),
                    requiresApproval = true,
                    estimatedResource = "~1,600 YouTube Data API units (10,000/day free)",
                    freeTierEligible = true
                )
            )
        }

        rawSteps.add(
            makeStep(
                id = "s_log",
                tool = AutomationTool.JOB_LOG,
                title = "Record audit entry in Job History",
                detail = "Persists execution outcome, errors, and output references.",
                dependsOn = listOf(rawSteps.last().id),
                requiresApproval = false,
                estimatedResource = "1 Firestore write",
                freeTierEligible = true
            )
        )

        val (sorted, hasCycle) = topologicalSort(rawSteps)
        val unavailable = sorted
            .filter { it.status == PlanStepStatus.BLOCKED_DISCONNECTED }
            .map { it.tool.label }
            .distinct()

        val summary = when {
            wantsVideo && wantsYoutube -> "Video & YouTube publishing pipeline (${sorted.size} steps)"
            wantsVideo -> "HyperFrames video creation pipeline (${sorted.size} steps)"
            wantsN8n -> "n8n automation workflow (${sorted.size} steps)"
            wantsYoutube -> "YouTube content packaging plan (${sorted.size} steps)"
            else -> "Workspace automation plan (${sorted.size} steps)"
        }

        val estResources = if (wantsVideo) {
            "Firestore (free tier) + Zero-cost AI + Cloud Run render worker (heavy CPU/RAM)"
        } else {
            "Firestore writes + Zero-cost AI tokens (within daily free limits)"
        }

        return StructuredWorkflowPlan(
            command = clean,
            summary = summary,
            estimatedResources = estResources,
            freeTierEligible = !wantsVideo,
            unavailableDependencies = unavailable,
            steps = sorted,
            hasCycle = hasCycle,
            cycleError = if (hasCycle) "Dependency cycle detected — execution blocked." else ""
        )
    }

    /**
     * Parses a strict JSON workflow plan (pure Kotlin, zero org.json stubs so JVM tests run cleanly).
     * Never permits disconnected external tools to be marked READY.
     */
    fun parseJsonWorkflowPlan(
        command: String,
        rawJson: String,
        connectedTools: Set<AutomationTool>
    ): StructuredWorkflowPlan {
        val cleaned = rawJson.trim()
            .removePrefix("```json")
            .removePrefix("```")
            .removeSuffix("```")
            .trim()
        val parsed = SimpleJsonParser.parseObject(cleaned)
            ?: return planFromNaturalLanguageCommand(command, connectedTools)

        val summary = (parsed["summary"] as? String)?.trim()?.take(360)
            ?.ifEmpty { "Structured workflow plan" } ?: "Structured workflow plan"
        val estimated = (parsed["estimatedResources"] as? String)?.trim()?.take(240).orEmpty()
        val freeEligible = (parsed["freeTierEligible"] as? Boolean) ?: true
        val rawStepsList = (parsed["steps"] as? List<*>) ?: emptyList<Any?>()

        val parsedSteps = rawStepsList.mapIndexedNotNull { idx, item ->
            val obj = item as? Map<*, *> ?: return@mapIndexedNotNull null
            val toolName = (obj["tool"] as? String).orEmpty()
            val tool = AutomationTool.safeParse(toolName) ?: return@mapIndexedNotNull null
            val id = (obj["id"] as? String)?.replace(Regex("[^a-zA-Z0-9_-]"), "")?.take(40)
                ?.ifBlank { "step_${idx + 1}" } ?: "step_${idx + 1}"
            val title = (obj["title"] as? String)?.trim()?.take(140)?.ifEmpty { tool.label } ?: tool.label
            val detail = (obj["detail"] as? String)?.trim()?.take(300).orEmpty()
            val deps = (obj["dependsOn"] as? List<*>)?.mapNotNull { it as? String } ?: emptyList()
            val explicitApproval = (obj["requiresApproval"] as? Boolean) ?: true
            val forceApproval = explicitApproval || tool == AutomationTool.YOUTUBE_UPLOAD || tool == AutomationTool.N8N_WEBHOOK
            val ready = !tool.isExternal || tool in connectedTools
            AutomationStep(
                id = id,
                order = idx + 1,
                tool = tool,
                title = title,
                detail = detail,
                status = if (ready) PlanStepStatus.READY_FOR_APPROVAL else PlanStepStatus.BLOCKED_DISCONNECTED,
                dependsOn = deps,
                requiresApproval = forceApproval
            )
        }

        if (parsedSteps.isEmpty()) {
            return planFromNaturalLanguageCommand(command, connectedTools)
        }

        val (sorted, hasCycle) = topologicalSort(parsedSteps)
        val unavailable = sorted
            .filter { it.status == PlanStepStatus.BLOCKED_DISCONNECTED }
            .map { it.tool.label }
            .distinct()

        return StructuredWorkflowPlan(
            command = command.trim().take(1200),
            summary = summary,
            estimatedResources = estimated,
            freeTierEligible = freeEligible,
            unavailableDependencies = unavailable,
            steps = sorted,
            hasCycle = hasCycle,
            cycleError = if (hasCycle) "Dependency cycle detected in AI plan — blocked for safety." else ""
        )
    }

    fun serializeStepsJson(steps: List<AutomationStep>): String {
        fun esc(s: String): String = buildString(s.length + 8) {
            for (c in s) {
                when (c) {
                    '\\' -> append("\\\\")
                    '"' -> append("\\\"")
                    '\n' -> append("\\n")
                    '\r' -> append("\\r")
                    '\t' -> append("\\t")
                    else -> append(c)
                }
            }
        }
        return steps.joinToString(prefix = "[", postfix = "]") { st ->
            val deps = st.dependsOn.joinToString(prefix = "[", postfix = "]") { "\"${esc(it)}\"" }
            """{"id":"${esc(st.id)}","order":${st.order},"tool":"${st.tool.wireName}","title":"${esc(st.title)}","detail":"${esc(st.detail)}","status":"${st.status.name}","dependsOn":$deps,"requiresApproval":${st.requiresApproval},"estimatedResource":"${esc(st.estimatedResource)}","freeTierEligible":${st.freeTierEligible}}"""
        }
    }

    fun deserializeStepsJson(json: String): List<AutomationStep> {
        val list = SimpleJsonParser.parseArray(json.trim()) ?: return emptyList()
        return list.mapIndexedNotNull { idx, item ->
            val obj = item as? Map<*, *> ?: return@mapIndexedNotNull null
            val tool = AutomationTool.safeParse((obj["tool"] as? String).orEmpty()) ?: return@mapIndexedNotNull null
            val id = (obj["id"] as? String).orEmpty().ifBlank { "step_${idx + 1}" }
            val order = (obj["order"] as? Number)?.toInt() ?: (idx + 1)
            val title = (obj["title"] as? String).orEmpty()
            val detail = (obj["detail"] as? String).orEmpty()
            val status = PlanStepStatus.safeParse((obj["status"] as? String).orEmpty())
            val deps = (obj["dependsOn"] as? List<*>)?.mapNotNull { it as? String } ?: emptyList()
            val reqApproval = (obj["requiresApproval"] as? Boolean) ?: true
            val est = (obj["estimatedResource"] as? String).orEmpty()
            val free = (obj["freeTierEligible"] as? Boolean) ?: true
            AutomationStep(id, order, tool, title, detail, status, deps, reqApproval, est, free)
        }
    }
}

/**
 * Minimal pure-Kotlin RFC 8259 JSON parser (safe for Android and plain JVM unit tests).
 */
internal object SimpleJsonParser {
    private class Reader(val s: String) {
        var i = 0
        fun skipWs() { while (i < s.length && s[i] <= ' ') i++ }
        fun peek(): Char? = if (i < s.length) s[i] else null
        fun next(): Char = s[i++]

        fun parseValue(): Any? {
            skipWs()
            return when (peek()) {
                '{' -> parseObject()
                '[' -> parseArray()
                '"' -> parseString()
                't' -> if (s.startsWith("true", i)) { i += 4; true } else null
                'f' -> if (s.startsWith("false", i)) { i += 5; false } else null
                'n' -> if (s.startsWith("null", i)) { i += 4; null } else null
                else -> parseNumber()
            }
        }

        fun parseObject(): Map<String, Any?>? {
            skipWs()
            if (peek() != '{') return null
            next()
            val map = linkedMapOf<String, Any?>()
            skipWs()
            if (peek() == '}') { next(); return map }
            while (i < s.length) {
                skipWs()
                val key = parseString() ?: return null
                skipWs()
                if (peek() != ':') return null
                next()
                map[key] = parseValue()
                skipWs()
                when (peek()) {
                    ',' -> next()
                    '}' -> { next(); return map }
                    else -> return null
                }
            }
            return null
        }

        fun parseArray(): List<Any?>? {
            skipWs()
            if (peek() != '[') return null
            next()
            val list = mutableListOf<Any?>()
            skipWs()
            if (peek() == ']') { next(); return list }
            while (i < s.length) {
                list.add(parseValue())
                skipWs()
                when (peek()) {
                    ',' -> next()
                    ']' -> { next(); return list }
                    else -> return null
                }
            }
            return null
        }

        fun parseString(): String? {
            skipWs()
            if (peek() != '"') return null
            next()
            val sb = StringBuilder()
            while (i < s.length) {
                val c = next()
                if (c == '"') return sb.toString()
                if (c == '\\' && i < s.length) {
                    when (val esc = next()) {
                        '"', '\\', '/' -> sb.append(esc)
                        'n' -> sb.append('\n')
                        'r' -> sb.append('\r')
                        't' -> sb.append('\t')
                        'u' -> if (i + 4 <= s.length) {
                            val code = s.substring(i, i + 4).toIntOrNull(16) ?: 0
                            sb.append(code.toChar())
                            i += 4
                        }
                        else -> sb.append(esc)
                    }
                } else {
                    sb.append(c)
                }
            }
            return null
        }

        fun parseNumber(): Double? {
            val start = i
            if (peek() == '-') i++
            while (i < s.length && (s[i].isDigit() || s[i] == '.' || s[i] == 'e' || s[i] == 'E' || s[i] == '+' || s[i] == '-')) {
                i++
            }
            return if (i > start) s.substring(start, i).toDoubleOrNull() else null
        }
    }

    fun parseObject(json: String): Map<String, Any?>? = try {
        Reader(json).parseObject()
    } catch (_: Exception) {
        null
    }

    fun parseArray(json: String): List<Any?>? = try {
        Reader(json).parseArray()
    } catch (_: Exception) {
        null
    }
}

/**
 * Thread-safe in-process idempotency guard to prevent duplicate execution from double-taps
 * or overlapping coroutine launches.
 */
class ActionExecutionGuard {
    private val inFlightKeys = ConcurrentHashMap.newKeySet<String>()

    fun tryAcquire(key: String): Boolean {
        val clean = key.trim()
        if (clean.isEmpty()) return false
        return inFlightKeys.add(clean)
    }

    fun release(key: String) {
        inFlightKeys.remove(key.trim())
    }

    fun isInFlight(key: String): Boolean = inFlightKeys.contains(key.trim())

    companion object {
        fun newIdempotencyKey(prefix: String, scopeId: String): String {
            val safePrefix = prefix.replace(Regex("[^a-zA-Z0-9_-]"), "").take(16).ifEmpty { "op" }
            val safeScope = scopeId.replace(Regex("[^a-zA-Z0-9_-]"), "").take(24).ifEmpty { "item" }
            return "${safePrefix}_${safeScope}_${UUID.randomUUID().toString().replace("-", "").take(12)}"
        }
    }
}
