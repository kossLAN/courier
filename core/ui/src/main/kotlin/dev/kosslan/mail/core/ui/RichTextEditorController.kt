package dev.kosslan.mail.core.ui

import android.util.Log
import android.webkit.JavascriptInterface
import android.webkit.WebView
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicLong
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONException
import org.json.JSONObject

/** Formatting command supported by the isolated compose editor. */
public enum class RichTextCommand {
    /** Toggles bold text. */
    BOLD,

    /** Toggles italic text. */
    ITALIC,

    /** Toggles underlined text. */
    UNDERLINE,

    /** Toggles struck-through text. */
    STRIKE_THROUGH,

    /** Toggles an unordered list. */
    UNORDERED_LIST,

    /** Toggles an ordered list. */
    ORDERED_LIST,

    /** Applies a block quote. */
    BLOCK_QUOTE,

    /** Applies a level-one heading. */
    HEADING_ONE,

    /** Applies a level-two heading. */
    HEADING_TWO,

    /** Aligns the current block left. */
    ALIGN_LEFT,

    /** Centers the current block. */
    ALIGN_CENTER,

    /** Aligns the current block right. */
    ALIGN_RIGHT,
}

/** Formatting state at the editor selection. */
public data class RichTextSelection(
    public val bold: Boolean = false,
    public val italic: Boolean = false,
    public val underline: Boolean = false,
    public val strikeThrough: Boolean = false,
    public val unorderedList: Boolean = false,
    public val orderedList: Boolean = false,
    public val blockQuote: Boolean = false,
    public val heading1: Boolean = false,
    public val heading2: Boolean = false,
    public val alignLeft: Boolean = false,
    public val alignCenter: Boolean = false,
    public val alignRight: Boolean = false,
    public val link: Boolean = false,
)

/** Replaceable command/readback boundary for the WebView rich-text editor. */
public interface RichTextEditorController {
    /** Current formatting state at the selection. */
    public val selection: StateFlow<RichTextSelection>

    /** Executes one formatting [command]. */
    public fun execute(command: RichTextCommand)

    /** Replaces the complete editable HTML document body. */
    public fun setHtml(html: String)

    /** Inserts trusted app-generated [html] at the selection. */
    public fun insertHtml(html: String)

    /** Inserts or applies a safe [url] link. */
    public fun insertLink(url: String, label: String? = null)

    /** Removes the link surrounding the selection. */
    public fun removeLink()

    /** Inserts an app-provided image source at the selection. */
    public fun insertImage(src: String, contentId: String?, alt: String)

    /** Moves keyboard focus into the editor. */
    public fun focus()

    /** Reads live HTML directly from the editor. */
    public suspend fun getHtml(): String
}

/** Remembers one controller for a compose editor instance. */
@Composable
public fun rememberRichTextEditorController(initialHtml: String = ""): RichTextEditorController =
    remember { DefaultRichTextEditorController(initialHtml) }

@Suppress("TooManyFunctions") // Atomic editor command and bridge state must share one owner.
internal class DefaultRichTextEditorController(initialHtml: String) : RichTextEditorController {
    private val mutableSelection = MutableStateFlow(RichTextSelection())
    private val snapshotIds = AtomicLong()
    private val snapshots = ConcurrentHashMap<String, CompletableDeferred<String>>()
    private val commandLock = Any()
    private val pendingCommands = mutableListOf<String>()

    @Volatile
    private var webView: WebView? = null

    @Volatile
    private var ready: Boolean = false

    @Volatile
    private var lastHtml: String = initialHtml

    @Volatile
    private var onHtmlChange: (String) -> Unit = {}

    @Volatile
    private var onHeightChange: (Int) -> Unit = {}

    override val selection: StateFlow<RichTextSelection> = mutableSelection.asStateFlow()

    override fun execute(command: RichTextCommand) {
        val wire = command.toWireCommand()
        evaluate(
            "window.__rne.exec(${JSONObject.quote(wire.name)}, ${wire.value.toJson()});",
        )
    }

    override fun setHtml(html: String) {
        lastHtml = html
        evaluate("window.__rne.setHtml(${JSONObject.quote(html)});")
    }

    override fun insertHtml(html: String) {
        evaluate("window.__rne.insertHtml(${JSONObject.quote(html)});")
    }

    override fun insertLink(url: String, label: String?) {
        evaluate(
            "window.__rne.insertLink(${JSONObject.quote(url)}, ${label.toJson()});",
        )
    }

    override fun removeLink() {
        evaluate("window.__rne.unsetLink();")
    }

    override fun insertImage(src: String, contentId: String?, alt: String) {
        evaluate(
            """
            window.__rne.insertImage(
              ${JSONObject.quote(src)},
              ${contentId.toJson()},
              ${JSONObject.quote(alt)}
            );
            """.trimIndent(),
        )
    }

    override fun focus() {
        evaluate("window.__rne.focus();")
    }

    override suspend fun getHtml(): String {
        val attached = webView ?: return lastHtml
        val id = snapshotIds.incrementAndGet().toString()
        val deferred = CompletableDeferred<String>()
        snapshots[id] = deferred
        if (ready) {
            attached.requestSnapshot(id)
        }
        // A broken page must degrade to the last known HTML, never hang the send.
        return withTimeoutOrNull(SNAPSHOT_TIMEOUT_MILLIS) { deferred.await() }
            ?: run {
                snapshots.remove(id)
                lastHtml
            }
    }

    internal fun attach(
        webView: WebView,
        onHtmlChange: (String) -> Unit,
        onHeightChange: (Int) -> Unit,
    ) {
        if (this.webView !== webView) {
            ready = false
        }
        this.webView = webView
        this.onHtmlChange = onHtmlChange
        this.onHeightChange = onHeightChange
    }

    internal fun detach(webView: WebView) {
        if (this.webView === webView) {
            this.webView = null
            ready = false
            snapshots.values.forEach { snapshot -> snapshot.complete(lastHtml) }
            snapshots.clear()
        }
    }

    // The page JS resolves this bridge method by its JVM name; internal visibility
    // would mangle it to postMessage$module and silently break the editor.
    @JavascriptInterface
    @JvmName("postMessage")
    internal fun postMessage(message: String) {
        try {
            val root = JSONObject(message)
            when (root.getString("type")) {
                "change" -> onChange(root.getString("payload"))
                "height" -> onHeight(root.getInt("payload"))
                "selection" -> onSelection(root.getJSONObject("payload"))
                "htmlSnapshot" -> onSnapshot(root.getJSONObject("payload"))
                "focus", "blur" -> Unit
            }
        } catch (error: JSONException) {
            Log.w(LOG_TAG, "Ignored invalid editor bridge message", error)
        }
    }

    private fun onChange(html: String) {
        lastHtml = html
        onHtmlChange(html)
    }

    private fun onHeight(height: Int) {
        onHeightChange(height)
        if (!ready) {
            ready = true
            flushPendingCommands()
            snapshots.keys.forEach { id -> webView?.requestSnapshot(id) }
        }
    }

    private fun onSelection(payload: JSONObject) {
        mutableSelection.value =
            RichTextSelection(
                bold = payload.optBoolean("bold"),
                italic = payload.optBoolean("italic"),
                underline = payload.optBoolean("underline"),
                strikeThrough = payload.optBoolean("strikeThrough"),
                unorderedList = payload.optBoolean("ul"),
                orderedList = payload.optBoolean("ol"),
                blockQuote = payload.optBoolean("blockquote"),
                heading1 = payload.optBoolean("h1"),
                heading2 = payload.optBoolean("h2"),
                alignLeft = payload.optBoolean("alignLeft"),
                alignCenter = payload.optBoolean("alignCenter"),
                alignRight = payload.optBoolean("alignRight"),
                link = payload.optBoolean("link"),
            )
    }

    private fun onSnapshot(payload: JSONObject) {
        val id = payload.getString("id")
        val html = payload.getString("html")
        lastHtml = html
        snapshots.remove(id)?.complete(html)
    }

    private fun evaluate(script: String) {
        val attached = webView
        if (attached != null && ready) {
            attached.evaluate(script)
        } else {
            synchronized(commandLock) { pendingCommands += script }
        }
    }

    private fun flushPendingCommands() {
        val commands =
            synchronized(commandLock) {
                pendingCommands.toList().also { pendingCommands.clear() }
            }
        commands.forEach { script -> webView?.evaluate(script) }
    }
}

private fun WebView.evaluate(script: String) {
    post { evaluateJavascript(script, null) }
}

private fun WebView.requestSnapshot(id: String) {
    evaluate("window.__rne.getHtml(${JSONObject.quote(id)});")
}

private fun String?.toJson(): String = this?.let(JSONObject::quote) ?: "null"

private fun RichTextCommand.toWireCommand(): WireCommand = when (this) {
    RichTextCommand.BOLD -> WireCommand("bold")
    RichTextCommand.ITALIC -> WireCommand("italic")
    RichTextCommand.UNDERLINE -> WireCommand("underline")
    RichTextCommand.STRIKE_THROUGH -> WireCommand("strikeThrough")
    RichTextCommand.UNORDERED_LIST -> WireCommand("insertUnorderedList")
    RichTextCommand.ORDERED_LIST -> WireCommand("insertOrderedList")
    RichTextCommand.BLOCK_QUOTE -> WireCommand("formatBlock", "BLOCKQUOTE")
    RichTextCommand.HEADING_ONE -> WireCommand("formatBlock", "H1")
    RichTextCommand.HEADING_TWO -> WireCommand("formatBlock", "H2")
    RichTextCommand.ALIGN_LEFT -> WireCommand("justifyLeft")
    RichTextCommand.ALIGN_CENTER -> WireCommand("justifyCenter")
    RichTextCommand.ALIGN_RIGHT -> WireCommand("justifyRight")
}

private data class WireCommand(val name: String, val value: String? = null)

private const val LOG_TAG = "RichTextEditor"
private const val SNAPSHOT_TIMEOUT_MILLIS = 2_000L
