package com.kairo.agent.remote

import android.content.Context
import android.os.Build
import com.kairo.agent.agent.AgentPersona
import com.kairo.agent.agent.AgentRunner
import com.kairo.agent.agent.AgentStreamEvent
import com.kairo.agent.agent.AndroidAgentTools
import com.kairo.agent.data.AgentSettingsStore
import com.kairo.agent.data.MemoryStore
import com.kairo.agent.engine.GemmaAssistantEngine
import com.kairo.agent.service.KairoAccessibilityService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedInputStream
import java.io.ByteArrayOutputStream
import java.net.Inet4Address
import java.net.NetworkInterface
import java.net.ServerSocket
import java.net.Socket
import java.nio.charset.StandardCharsets
import java.util.concurrent.CopyOnWriteArrayList
import javax.net.ssl.SSLSocket

data class RemoteTurnDto(
    val prompt: String,
    val response: String,
    val actionSummary: String? = null,
    val isStreaming: Boolean = false
)

object KairoRemoteBridge {
    @Volatile var submitPrompt: ((String) -> Unit)? = null
    @Volatile var getTurnsSnapshot: (() -> List<RemoteTurnDto>)? = null
    @Volatile var clearChat: (() -> Unit)? = null
    @Volatile var speakText: ((String) -> Unit)? = null
    @Volatile var isGenerating: (() -> Boolean)? = null
    @Volatile var isRunning: Boolean = false
    @Volatile var activeUrl: String? = null

    val backgroundTurns = CopyOnWriteArrayList<RemoteTurnDto>()
}

/**
 * Lightweight embedded HTTPS LAN server for controlling Kairo and the device
 * from a browser that has verified the handset certificate fingerprint.
 */
class KairoRemoteServer(
    private val context: Context,
    private val port: Int = 8765
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val sessions = RemoteSessionManager()
    @Volatile private var serverSocket: ServerSocket? = null
    @Volatile private var running = false

    fun start() {
        if (running) return
        running = true
        scope.launch {
            runCatching {
                val socket = KairoRemoteTls.createServerSocket(port)
                serverSocket = socket
                KairoRemoteBridge.isRunning = true
                KairoRemoteBridge.activeUrl = buildLocalUrl(port)
                while (running && !socket.isClosed) {
                    val client = runCatching { socket.accept() }.getOrNull() ?: break
                    launch { handleClient(client) }
                }
            }
            KairoRemoteBridge.isRunning = false
            KairoRemoteBridge.activeUrl = null
        }
    }

    fun stop() {
        running = false
        KairoRemoteBridge.isRunning = false
        KairoRemoteBridge.activeUrl = null
        sessions.clear()
        runCatching { serverSocket?.close() }
        serverSocket = null
    }

    private fun handleClient(client: Socket) {
        client.use { sock ->
            sock.soTimeout = 15000
            val tlsSocket = sock as? SSLSocket ?: return
            tlsSocket.startHandshake()
            val input = BufferedInputStream(sock.getInputStream())
            val headerBytes = ByteArrayOutputStream()
            var prev4 = 0
            while (headerBytes.size() < 16384) {
                val b = input.read()
                if (b == -1) break
                headerBytes.write(b)
                prev4 = ((prev4 shl 8) or (b and 0xFF))
                if (prev4 == 0x0D0A0D0A) break
            }
            val headerText = headerBytes.toString(StandardCharsets.UTF_8.name())
            val lines = headerText.split("\r\n")
            val requestLine = lines.firstOrNull().orEmpty().split(" ")
            val method = requestLine.getOrNull(0)?.uppercase() ?: "GET"
            val rawPath = requestLine.getOrNull(1) ?: "/"
            val path = rawPath.substringBefore('?')

            var contentLength = 0
            var authorizationHeader = ""
            for (line in lines.drop(1)) {
                val idx = line.indexOf(':')
                if (idx > 0) {
                    val key = line.substring(0, idx).trim().lowercase()
                    val value = line.substring(idx + 1).trim()
                    if (key == "content-length") contentLength = value.toIntOrNull() ?: 0
                    if (key == "authorization") authorizationHeader = value
                }
            }

            val bodyBytes = if (contentLength in 1..262144) {
                val buf = ByteArray(contentLength)
                var readTotal = 0
                while (readTotal < contentLength) {
                    val r = input.read(buf, readTotal, contentLength - readTotal)
                    if (r <= 0) break
                    readTotal += r
                }
                String(buf, 0, readTotal, StandardCharsets.UTF_8)
            } else ""

            val settings = AgentSettingsStore(context).load()
            val requiredPin = settings.remoteControlPin.trim()

            if (path.startsWith("/api/") &&
                path != "/api/session" &&
                !sessions.isAuthorized(authorizationHeader, requiredPin)
            ) {
                writeJson(sock, 401, JSONObject().put("error", "Invalid or expired session"))
                return
            }

            when {
                method == "GET" && path == "/" -> {
                    writeHtml(sock, 200, buildWebUiHtml())
                }
                method == "POST" && path == "/api/session" -> {
                    val req = runCatching { JSONObject(bodyBytes) }.getOrNull() ?: JSONObject()
                    val suppliedPin = req.optString("pin").trim()
                    if (requiredPin.isNotEmpty() && !constantTimePinMatches(requiredPin, suppliedPin)) {
                        writeJson(sock, 401, JSONObject().put("error", "Invalid or missing PIN"))
                        return
                    }
                    val session = sessions.issue(requiredPin)
                    writeJson(
                        sock,
                        200,
                        JSONObject()
                            .put("token", session.token)
                            .put("expiresAt", session.expiresAtEpochMs)
                    )
                }
                method == "GET" && path == "/api/status" -> {
                    val turns = KairoRemoteBridge.getTurnsSnapshot?.invoke() ?: KairoRemoteBridge.backgroundTurns.toList()
                    val turnsArr = JSONArray()
                    turns.forEach { t ->
                        turnsArr.put(
                            JSONObject()
                                .put("prompt", t.prompt)
                                .put("response", t.response)
                                .put("actionSummary", t.actionSummary ?: JSONObject.NULL)
                                .put("isStreaming", t.isStreaming)
                        )
                    }
                    val pkgVer = runCatching {
                        context.packageManager.getPackageInfo(context.packageName, 0).versionName
                    }.getOrNull() ?: "1.6.0"
                    val json = JSONObject()
                        .put("device", "${Build.MANUFACTURER} ${Build.MODEL}")
                        .put("version", pkgVer)
                        .put("backend", settings.backendMode.name)
                        .put("pinRequired", requiredPin.isNotEmpty())
                        .put("generating", KairoRemoteBridge.isGenerating?.invoke() ?: false)
                        .put("accessibilityEnabled", KairoAccessibilityService.isEnabled())
                        .put("turns", turnsArr)
                    writeJson(sock, 200, json)
                }
                method == "POST" && path == "/api/chat" -> {
                    val req = runCatching { JSONObject(bodyBytes) }.getOrNull() ?: JSONObject()
                    val prompt = req.optString("prompt").trim()
                    if (prompt.isEmpty()) {
                        writeJson(sock, 400, JSONObject().put("error", "Prompt is empty"))
                        return
                    }
                    val liveSubmit = KairoRemoteBridge.submitPrompt
                    if (liveSubmit != null) {
                        liveSubmit(prompt)
                        writeJson(sock, 200, JSONObject().put("queued", true).put("mode", "live"))
                    } else {
                        val turn = runBackgroundPrompt(prompt)
                        writeJson(
                            sock,
                            200,
                            JSONObject()
                                .put("queued", false)
                                .put("mode", "background")
                                .put("response", turn.response)
                                .put("actionSummary", turn.actionSummary ?: JSONObject.NULL)
                        )
                    }
                }
                method == "POST" && path == "/api/action" -> {
                    val req = runCatching { JSONObject(bodyBytes) }.getOrNull() ?: JSONObject()
                    val action = req.optString("action").trim()
                    val arg = req.optString("arg").trim()
                    val res = handleRemoteAction(action, arg)
                    writeJson(sock, 200, res)
                }
                else -> {
                    writeJson(sock, 404, JSONObject().put("error", "Not found"))
                }
            }
        }
    }

    private fun runBackgroundPrompt(prompt: String): RemoteTurnDto {
        val settings = AgentSettingsStore(context).load()
        val tools = AndroidAgentTools(context, MemoryStore(context))
        val runner = AgentRunner(GemmaAssistantEngine(), tools)
        var finalResponse = ""
        var actionSummary: String? = null
        runBlocking {
            runCatching {
                runner.run(
                    userPrompt = prompt,
                    settings = settings,
                    persona = AgentPersona.DEFAULT
                ).collect { event ->
                    when (event) {
                        is AgentStreamEvent.PartialText -> finalResponse = event.text
                        is AgentStreamEvent.ToolCompleted -> actionSummary = event.summary
                        is AgentStreamEvent.Finished -> {
                            finalResponse = event.finalText
                            if (event.actionSummary != null) actionSummary = event.actionSummary
                        }
                        else -> Unit
                    }
                }
            }.onFailure { err ->
                finalResponse = "Error: ${err.localizedMessage ?: "Failed to run prompt"}"
            }
        }
        val dto = RemoteTurnDto(prompt = prompt, response = finalResponse.trim(), actionSummary = actionSummary)
        KairoRemoteBridge.backgroundTurns.add(dto)
        return dto
    }

    private fun handleRemoteAction(action: String, arg: String): JSONObject {
        val tools = AndroidAgentTools(context, MemoryStore(context))
        return when (action) {
            "clear" -> {
                KairoRemoteBridge.clearChat?.invoke()
                KairoRemoteBridge.backgroundTurns.clear()
                JSONObject().put("ok", true).put("message", "Chat cleared")
            }
            "speak" -> {
                val lastResp = KairoRemoteBridge.getTurnsSnapshot?.invoke()?.lastOrNull()?.response
                    ?: KairoRemoteBridge.backgroundTurns.lastOrNull()?.response
                    ?: arg
                if (lastResp.isNotBlank()) KairoRemoteBridge.speakText?.invoke(lastResp)
                JSONObject().put("ok", true).put("message", "Speaking")
            }
            "home", "back", "recents", "notifications" -> {
                val svc = KairoAccessibilityService.instance
                val ok = svc?.performGlobal(action) ?: false
                JSONObject().put("ok", ok).put(
                    "message",
                    if (ok) "Performed $action" else "Enable Kairo UI Automation in Android Accessibility first"
                )
            }
            "read_screen" -> {
                val svc = KairoAccessibilityService.instance
                val text = svc?.readScreenElements() ?: "Enable Kairo UI Automation in Android Accessibility first"
                JSONObject().put("ok", svc != null).put("message", text)
            }
            "device_status" -> {
                val result = runBlocking { tools.dispatchTool("get_device_status", JSONObject()) }
                JSONObject().put("ok", result.success).put("message", result.resultData)
            }
            else -> JSONObject().put("ok", false).put("message", "Unknown action: $action")
        }
    }

    private fun writeHtml(sock: Socket, status: Int, html: String) {
        val bytes = html.toByteArray(StandardCharsets.UTF_8)
        val headers = "HTTP/1.1 $status OK\r\nContent-Type: text/html; charset=utf-8\r\nContent-Length: ${bytes.size}\r\nCache-Control: no-store\r\nX-Content-Type-Options: nosniff\r\nConnection: close\r\n\r\n"
        sock.getOutputStream().apply {
            write(headers.toByteArray(StandardCharsets.UTF_8))
            write(bytes)
            flush()
        }
    }

    private fun writeJson(sock: Socket, status: Int, json: JSONObject) {
        val bytes = json.toString().toByteArray(StandardCharsets.UTF_8)
        val statusText = if (status == 200) "OK" else if (status == 401) "Unauthorized" else "Error"
        val headers = "HTTP/1.1 $status $statusText\r\nContent-Type: application/json; charset=utf-8\r\nContent-Length: ${bytes.size}\r\nCache-Control: no-store\r\nX-Content-Type-Options: nosniff\r\nConnection: close\r\n\r\n"
        sock.getOutputStream().apply {
            write(headers.toByteArray(StandardCharsets.UTF_8))
            write(bytes)
            flush()
        }
    }

    private fun buildWebUiHtml(): String = """
<!doctype html>
<html lang="en">
<head>
<meta charset="utf-8"/>
<meta name="viewport" content="width=device-width,initial-scale=1"/>
<title>Kairo Remote Control</title>
<style>
  :root{--bg:#0b0d10;--card:#17191d;--border:#2b2f38;--text:#e8eaed;--muted:#9aa0a6;--accent:#387aff;}
  *{box-sizing:border-box} body{margin:0;background:var(--bg);color:var(--text);font:15px/1.5 system-ui,-apple-system,sans-serif;display:flex;flex-direction:column;height:100vh}
  header{padding:14px 18px;border-bottom:1px solid var(--border);display:flex;justify-content:space-between;align-items:center;background:var(--card)}
  .title{font-weight:700;font-size:17px} .meta{font-size:12px;color:var(--muted)}
  .actions{display:flex;gap:8px;flex-wrap:wrap;padding:10px 18px;border-bottom:1px solid var(--border);background:#121418}
  button{background:#232730;color:var(--text);border:1px solid var(--border);border-radius:10px;padding:7px 12px;font-size:13px;cursor:pointer}
  button.primary{background:var(--accent);border-color:var(--accent);color:#fff;font-weight:600}
  main{flex:1;overflow:auto;padding:18px;display:flex;flex-direction:column;gap:14px}
  .turn{display:flex;flex-direction:column;gap:8px}
  .user{align-self:flex-end;background:#242936;padding:10px 14px;border-radius:16px;max-width:80%}
  .ai{align-self:flex-start;background:var(--card);border:1px solid var(--border);padding:12px 15px;border-radius:16px;max-width:85%;white-space:pre-wrap}
  .badge{font-size:12px;color:#81c995;margin-bottom:4px}
  footer{padding:12px 18px;border-top:1px solid var(--border);background:var(--card);display:flex;gap:8px}
  input{flex:1;background:var(--bg);color:var(--text);border:1px solid var(--border);border-radius:12px;padding:10px 14px;font-size:15px}
  #pinBar{display:none;padding:10px 18px;background:#231b14;border-bottom:1px solid #593e25;gap:8px;align-items:center}
</style>
</head>
<body>
<header>
  <div><div class="title">Kairo Remote Control</div><div class="meta" id="meta">Connecting...</div></div>
  <button onclick="refreshStatus()">Refresh</button>
</header>
<div id="pinBar">
  <span style="font-size:13px">PIN required:</span>
  <input id="pinInput" type="password" placeholder="Enter PIN" style="max-width:160px;padding:6px 10px"/>
  <button class="primary" onclick="savePin()">Unlock</button>
</div>
<div class="actions">
  <button onclick="runAction('home')">Home</button>
  <button onclick="runAction('back')">Back</button>
  <button onclick="runAction('recents')">Recents</button>
  <button onclick="runAction('notifications')">Notifications</button>
  <button onclick="runAction('read_screen')">Read Screen</button>
  <button onclick="runAction('device_status')">Device Status</button>
  <button onclick="runAction('speak')">Read Aloud</button>
  <button onclick="runAction('clear')">Clear Chat</button>
</div>
<main id="chat"></main>
<footer>
  <input id="prompt" placeholder="Send a command or message to Kairo..." onkeydown="if(event.key==='Enter')sendPrompt()"/>
  <button class="primary" onclick="sendPrompt()">Send</button>
</footer>
<script>
let sessionToken = '';
function hdrs(){ return {'Content-Type':'application/json','Authorization':'Bearer ' + sessionToken}; }
async function createSession(pin){
  const r = await fetch('/api/session', {method:'POST', headers:{'Content-Type':'application/json'}, body:JSON.stringify({pin})});
  if(r.status === 401){ document.getElementById('pinBar').style.display='flex'; document.getElementById('meta').textContent='Locked (Enter PIN)'; return false; }
  if(!r.ok){ document.getElementById('meta').textContent='Secure session failed'; return false; }
  const d = await r.json(); sessionToken = d.token || ''; return sessionToken.length > 0;
}
async function savePin(){
  const input = document.getElementById('pinInput');
  const unlocked = await createSession(input.value); input.value = '';
  if(unlocked) refreshStatus();
}
async function refreshStatus(){
  if(!sessionToken){ if(await createSession('')) return refreshStatus(); return; }
  const r = await fetch('/api/status', {headers: hdrs()});
  if(r.status === 401){ sessionToken=''; document.getElementById('pinBar').style.display='flex'; document.getElementById('meta').textContent='Session expired (Enter PIN)'; return; }
  document.getElementById('pinBar').style.display='none';
  const d = await r.json();
  document.getElementById('meta').textContent = d.device + ' • v' + d.version + ' • ' + d.backend + (d.accessibilityEnabled ? ' • UI Automation ON' : '');
  const chat = document.getElementById('chat');
  chat.innerHTML = '';
  (d.turns || []).forEach(t => {
    const wrap = document.createElement('div'); wrap.className='turn';
    const u = document.createElement('div'); u.className='user'; u.textContent=t.prompt; wrap.appendChild(u);
    const a = document.createElement('div'); a.className='ai';
    if(t.actionSummary){ const b=document.createElement('div'); b.className='badge'; b.textContent=t.actionSummary; a.appendChild(b); }
    const txt = document.createElement('div'); txt.textContent = t.response || (t.isStreaming ? 'Thinking...' : ''); a.appendChild(txt);
    wrap.appendChild(a); chat.appendChild(wrap);
  });
  chat.scrollTop = chat.scrollHeight;
}
async function sendPrompt(){
  const inp = document.getElementById('prompt');
  const p = inp.value.trim(); if(!p) return;
  inp.value = '';
  await fetch('/api/chat', {method:'POST', headers: hdrs(), body: JSON.stringify({prompt: p})});
  setTimeout(refreshStatus, 400);
}
async function runAction(action){
  const r = await fetch('/api/action', {method:'POST', headers: hdrs(), body: JSON.stringify({action})});
  const d = await r.json();
  if(d.message) alert(d.message);
  refreshStatus();
}
refreshStatus();
setInterval(refreshStatus, 2500);
</script>
</body>
</html>
    """.trimIndent()

    companion object {
        fun buildLocalUrl(port: Int): String {
            val ip = getLocalIpAddress() ?: "127.0.0.1"
            return buildSecureLocalUrl(ip, port)
        }

        fun certificateFingerprint(): String? = runCatching {
            KairoRemoteTls.certificateFingerprint()
        }.getOrNull()

        fun getLocalIpAddress(): String? = runCatching {
            NetworkInterface.getNetworkInterfaces()?.toList().orEmpty()
                .filter { it.isUp && !it.isLoopback }
                .flatMap { it.inetAddresses.toList() }
                .firstOrNull { it is Inet4Address && !it.isLoopbackAddress && it.isSiteLocalAddress }
                ?.hostAddress
        }.getOrNull()
    }
}
