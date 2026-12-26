package com.danielealbano.androidremotecontrolmcp.services.chat

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/** Pure chat/STT helpers used by the native Chat tab (no WebView / LongCat). */
object PhoneMcpChatLogic {
    private val json =
        Json {
            ignoreUnknownKeys = true
            isLenient = true
        }

    private val secretKeys =
        setOf("api_key", "apikey", "token", "password", "secret", "auth_token", "authorization")

    private val COMPUTER_WORDS = listOf("电脑", "配对", "口令", "加密传输", "computer", "pair", "password", "encrypted connection")

    fun formatChatError(raw: String): String {
        val t = raw.trim()
        val lower = t.lowercase()
        // What went wrong with a paired computer is already said in plain words.
        if (COMPUTER_WORDS.any { it in t }) return t
        return when {
            // A provider from 设置 → 服务商 answered with an HTTP error: show it as is, it is not provider.json.
            t.startsWith("HTTP ") -> "Provider error: ${t.take(PROVIDER_ERROR_PREVIEW)}"
            "503" in t || "10110" in t || "overload" in lower || "繁忙" in t || "engine busy" in lower ->
                "The model service is busy. Try again later."
            "wake su timeout" in lower || ("wake" in lower && "timeout" in lower) ->
                "On-device control timed out. Check that Magisk granted this app root access and that the NetHunter chroot is available."
            "timeout" in lower || "超时" in t ->
                "The chat request timed out. Try again later."
            "401" in t || "unauthorized" in lower || "api key" in lower || "未配置" in t ->
                "The on-device language model is not configured. Check Magisk /data/adb/phonemcp-voice/provider.json."
            "bad request" in lower || "http verb" in lower || "{}post" in lower ->
                "The local chat service returned an invalid request. Try again."
            t.isBlank() -> "Chat failed."
            else -> "Chat failed: ${t.take(220)}"
        }
    }

    fun newBubble(role: String, content: String): ChatBubble =
        ChatBubble(role = role, content = content, id = java.util.UUID.randomUUID().toString())

    fun canSendDraft(draft: String, sending: Boolean, listening: Boolean): Boolean =
        draft.isNotBlank() && !sending && !listening

    /**
     * Short UI-control commands should go to Magisk [agent_runner] via `/phonemcp/v1/wake`,
     * not the chat-only LLM (which has no MCP tools and would only *claim* to act).
     *
     * Polite lead-ins ("帮我", "请", "麻烦你", "我想"…) are stripped first, so "帮我打开美团" is judged
     * as "打开美团". Questions ("怎么打开…") stay with the chat model.
     */
    fun isPhoneControlIntent(text: String): Boolean {
        val t = text.trim()
        val core = t.replaceFirst(POLITE_PREFIX, "").replaceFirst(EN_POLITE_PREFIX, "").trimStart('，', ',', ' ')
        val isQuestion = QA_PREFIX.containsMatchIn(t) || QA_PREFIX.containsMatchIn(core)
        val isCommand =
            CONTROL_PREFIX.containsMatchIn(core) ||
                CONTROL_VERB.containsMatchIn(core) ||
                IN_APP_TASK.containsMatchIn(core)
        return t.isNotEmpty() && t.length <= MAX_CONTROL_LENGTH && !isQuestion && isCommand
    }

    fun wakeRequestJson(text: String, source: String = "native-chat"): String =
        """{"text":${quote(text)},"source":${quote(source)}}"""

    fun parseWakeResponse(body: String): WakeResult {
        val obj = parseObject(body) ?: return WakeResult(ok = false, error = body.take(220))
        return if (obj.bool("ok")) {
            WakeResult(
                ok = true,
                wakeId = obj.str("wake_id"),
                message = obj.str("message"),
            )
        } else {
            WakeResult(ok = false, error = obj.str("error").ifBlank { body.take(220) })
        }
    }

    /** What a task's message says in the stored history (the chat shows its card, not this text). */
    const val TASK_ACK = "Started the task on your phone. Check the screen."

    /** The task id of a task handed to the helper process on rooted phones: never shown, only kept. */
    fun wakeTaskId(wakeId: String): String = "wake:${wakeId.ifBlank { "unknown" }}"

    /** The assistant's message for a phone task; [taskId] ties it to the task's progress. */
    fun taskBubble(taskId: String): ChatBubble = newBubble(role = "assistant", content = TASK_ACK).copy(task = taskId)

    fun ensureBubbleIds(messages: List<ChatBubble>): List<ChatBubble> {
        val seen = HashSet<String>()
        return messages.mapIndexed { index, bubble ->
            var id =
                bubble.id.ifBlank {
                    "i$index-${bubble.role}-${bubble.content.hashCode()}-${bubble.content.length}"
                }
            if (!seen.add(id)) {
                id = "$id-$index"
                seen.add(id)
            }
            if (id == bubble.id) bubble else bubble.copy(id = id)
        }
    }

    fun lazyColumnKey(index: Int, bubble: ChatBubble): String {
        val id = bubble.id
        return if (id.isNotBlank()) id else "i$index-${bubble.role}-${bubble.content.hashCode()}-${bubble.content.length}"
    }

    fun chatRequestJson(
        messages: List<Pair<String, String>>,
        timeoutS: Int,
    ): String {
        val items =
            messages.joinToString(",") { (role, content) ->
                """{"role":${quote(role)},"content":${quote(content)}}"""
            }
        return """{"messages":[$items],"timeout_s":$timeoutS}"""
    }

    fun parseChatResponse(body: String): ChatApiResult {
        val obj = parseObject(body) ?: return ChatApiResult(ok = false, error = body.take(220))
        val ok = obj.bool("ok")
        val content = obj.str("content")
        val error = obj.str("error")
        return if (ok && content.isNotBlank()) {
            ChatApiResult(ok = true, content = content)
        } else {
            ChatApiResult(ok = false, error = error.ifBlank { body.take(220) })
        }
    }

    fun summarizeProvider(raw: String): ProviderSummary {
        val obj = parseObject(raw) ?: return ProviderSummary()
        val kind = obj.str("provider").ifBlank { obj.str("kind") }
        val model = obj.str("model")
        val endpoint = obj.str("base_url").ifBlank { obj.str("endpoint") }
        val authEnv = obj.str("auth_env")
        val configured = kind.isNotBlank() || model.isNotBlank()
        return ProviderSummary(
            configured = configured,
            kind = kind,
            model = model,
            endpoint = endpoint,
            authEnv = authEnv,
        )
    }

    fun parseStatus(body: String): LoopbackStatus {
        val obj = parseObject(body) ?: return LoopbackStatus()
        val providerEl = obj["provider"]
        val provider =
            if (providerEl is JsonObject) {
                summarizeProvider(providerEl.toString())
            } else {
                ProviderSummary()
            }
        return LoopbackStatus(
            httpOk = obj.bool("ok"),
            sttListening = obj.bool("stt_listening"),
            agentWatch = obj.bool("agent_watch"),
            agentRunner = obj.bool("agent_runner"),
            provider = provider,
        )
    }

    private val LANG_CODE = Regex("[a-z]{2}(-[a-z]{2})?")

    /** @param lang recognizer language ("zh", "en", "en-in", "hi"); null keeps the server default. */
    fun buildVoskWsUrl(
        base: String,
        lang: String? = null,
    ): String {
        val origin = base.substringBefore('?').trimEnd('/')
        require(lang == null || LANG_CODE.matches(lang)) { "invalid language code" }
        return origin +
            "?no_wake=1&partial=true" +
            "&content-type=audio/x-raw,+layout=(string)interleaved," +
            "+rate=(int)16000,+format=(string)S16LE,+channels=(int)1" +
            (lang?.let { "&lang=$it" } ?: "")
    }

    /** The server's error text for a non-zero status message, e.g. a language model not installed. */
    fun parseVoskError(text: String): String? =
        parseObject(text)?.let { obj ->
            obj["status"]?.jsonPrimitive?.contentOrNull?.takeIf { it != "0" }?.let { status ->
                val message = obj["message"]?.jsonPrimitive?.contentOrNull.orEmpty()
                when {
                    "没有装" in message -> {
                        val language = Regex("「([^」]+)」").find(message)?.groupValues?.get(1) ?: "requested"
                        "The $language speech model is not installed on the phone."
                    }
                    message.isNotBlank() -> message
                    else -> "Speech recognition failed ($status)"
                }
            }
        }

    fun parseVoskMessage(text: String): VoskHypothesis? {
        val obj = parseObject(text) ?: return null
        val status = obj["status"]?.jsonPrimitive?.contentOrNull
        if (status != null && status != "0") return null
        val result = obj["result"] as? JsonObject ?: return null
        val hyps = result["hypotheses"]?.jsonArray ?: return null
        val first = hyps.firstOrNull() as? JsonObject ?: return null
        val transcript = first.str("transcript").trim()
        if (transcript.isEmpty()) return null
        val isFinal = result.bool("final")
        return VoskHypothesis(transcript = transcript, isFinal = isFinal)
    }

    private fun parseObject(raw: String): JsonObject? {
        if (raw.isBlank()) return null
        return runCatching { json.parseToJsonElement(raw).jsonObject }.getOrNull()
    }

    private fun JsonObject.str(key: String): String {
        if (key in secretKeys) return ""
        return this[key]?.jsonPrimitive?.contentOrNull.orEmpty()
    }

    private fun JsonObject.bool(key: String): Boolean {
        val p = this[key]?.jsonPrimitive ?: return false
        return p.booleanOrNull == true || p.content.equals("true", ignoreCase = true)
    }

    private fun quote(value: String): String =
        buildString {
            append('"')
            for (c in value) {
                when (c) {
                    '\\' -> append("\\\\")
                    '"' -> append("\\\"")
                    '\n' -> append("\\n")
                    '\r' -> append("\\r")
                    '\t' -> append("\\t")
                    else -> append(c)
                }
            }
            append('"')
        }

    private const val MAX_CONTROL_LENGTH = 80
    private const val PROVIDER_ERROR_PREVIEW = 220

    /** Politeness and "I want" lead-ins that carry no meaning for routing. */
    private val POLITE_PREFIX =
        Regex("""^(你)?(请你|请|麻烦你|麻烦|劳驾|能不能|能否|可不可以|可以)?(帮我|替我|给我|帮忙)?(我想要|我想|我要)?""")

    private val EN_POLITE_PREFIX =
        Regex(
            """^(?:(?:please|kindly)\s+|(?:could|can|would)\s+you\s+|help\s+me\s+|I\s+(?:want|need)\s+you\s+to\s+)+""",
            RegexOption.IGNORE_CASE,
        )

    /** Tasks inside a named app, in Chinese or English. */
    private val IN_APP_TASK =
        Regex(
            """^(在|用|去|到)\S{1,10}?(里|上)?(点|买|搜索?|查|看|订|叫|下单|找)|^(?:in|on|using|with|through)\s+.{1,40}?\s+(?:tap|click|search|look up|find|order|buy|book|check|view|open|send|message|call|download|install|share|copy|paste|delete|edit|update)\b""",
            RegexOption.IGNORE_CASE,
        )

    private val QA_PREFIX =
        Regex("""^(如何|怎么|怎样|什么是|为什么|能否告诉|可不可以告诉|帮我看看|解释一下|how do i|how can i|what is|what are|why|when|where|who|can you tell me|can you explain|could you explain|explain)""", RegexOption.IGNORE_CASE)
    private val CONTROL_PREFIX =
        Regex(
            """^(打开|开启|启动|进入|切换到|关掉|关闭|退出|回到|返回|点击|点一下|滑动|上滑|下滑|左滑|右滑|截图|锁屏|解锁|拨打|打电话|发短信|去设置|open|launch|start|enter|switch to|close|quit|exit|go back|back|return|tap|click|swipe|scroll|take screenshot|screenshot|lock|unlock|call|dial|text|send sms|send message|send a message|send text|send email|go to settings|turn on|turn off|enable|disable|connect|disconnect|search|find|compare|draft|order|buy|book|download|install|share|copy|paste|delete|rename|create|save|set)""",
            RegexOption.IGNORE_CASE,
        )
    private val CONTROL_VERB =
        Regex("""(打开|开启|启动|关掉|关闭|open|launch|start|close|enable|disable|turn on|turn off).{0,40}(应用|设置|相机|蓝牙|Wi-?Fi|wifi|相册|浏览器|文件|电话|短信|app|settings|camera|bluetooth|gallery|browser|files|phone|messages|whatsapp|telegram)""", RegexOption.IGNORE_CASE)
}

data class WakeResult(
    val ok: Boolean,
    val wakeId: String = "",
    val message: String = "",
    val error: String = "",
)

data class ChatApiResult(
    val ok: Boolean,
    val content: String = "",
    val error: String = "",
    /** What a reasoning model thought before answering, when the service sends it; never part of [content]. */
    val reasoning: String = "",
)

data class ProviderSummary(
    val configured: Boolean = false,
    val kind: String = "",
    val model: String = "",
    val endpoint: String = "",
    val authEnv: String = "",
)

data class LoopbackStatus(
    val httpOk: Boolean = false,
    val sttListening: Boolean = false,
    val agentWatch: Boolean = false,
    val agentRunner: Boolean = false,
    val provider: ProviderSummary = ProviderSummary(),
)

data class VoskHypothesis(
    val transcript: String,
    val isFinal: Boolean,
)
