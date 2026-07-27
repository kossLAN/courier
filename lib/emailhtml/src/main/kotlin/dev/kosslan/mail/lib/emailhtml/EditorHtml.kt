package dev.kosslan.mail.lib.emailhtml

/** Colors embedded in the isolated rich-text editor document. */
public data class EditorColorPalette(
    public val background: String,
    public val text: String,
    public val textMuted: String,
    public val textSecondary: String,
    public val border: String,
    public val primary: String,
    public val surfaceActive: String,
)

/** Inputs required to build a self-contained rich-text editor page. */
public data class EditorHtmlOptions(
    public val initialHtml: String,
    public val placeholder: String,
    public val colors: EditorColorPalette,
)

/**
 * Builds the isolated contenteditable document used only by the compose UI.
 *
 * The page communicates through the `AndroidEditor` JavaScript interface and
 * exposes live HTML readback so sending never relies on a delayed change event.
 */
public fun buildEditorHtml(options: EditorHtmlOptions): String {
    val initialJson = options.initialHtml.toJsonString()
    val placeholderJson = options.placeholder.toJsonString()
    val script =
        EDITOR_SCRIPT
            .replace(INITIAL_TOKEN, initialJson)
            .replace(MIN_HEIGHT_TOKEN, MIN_EDITOR_HEIGHT.toString())
    return """
        <!DOCTYPE html>
        <html>
        <head>
        <meta charset="utf-8" />
        <meta
          name="viewport"
          content="width=device-width, initial-scale=1, maximum-scale=1, user-scalable=no"
        />
        <style>
        ${editorCss(options.colors)}
        </style>
        </head>
        <body>
        <div id="editor" contenteditable="true" data-placeholder=$placeholderJson></div>
        <script>
        $script
        </script>
        </body>
        </html>
    """.trimIndent()
}

private fun editorCss(colors: EditorColorPalette): String =
    """
    * { box-sizing: border-box; -webkit-tap-highlight-color: transparent; }
    html, body { margin: 0; padding: 0; background: ${colors.background}; color: ${colors.text}; }
    body {
      font-family: Roboto, Arial, sans-serif;
      font-size: 16px;
      line-height: 1.5;
      overflow-y: hidden;
      -webkit-text-size-adjust: 100%;
    }
    #editor {
      outline: none;
      padding: 12px 16px 24px;
      min-height: ${MIN_EDITOR_HEIGHT}px;
      word-wrap: break-word;
      overflow-wrap: anywhere;
    }
    #editor[data-empty="true"]::before {
      content: attr(data-placeholder);
      color: ${colors.textMuted};
      pointer-events: none;
      position: absolute;
    }
    #editor p { margin: 0 0 12px 0; }
    #editor p:last-child { margin-bottom: 0; }
    #editor h1 { font-size: 1.4em; font-weight: 700; margin: 0 0 12px 0; }
    #editor h2 { font-size: 1.2em; font-weight: 700; margin: 0 0 10px 0; }
    #editor ul, #editor ol { margin: 0 0 12px 0; padding-left: 24px; }
    #editor li { margin-bottom: 4px; }
    #editor blockquote {
      margin: 0 0 12px 0;
      padding: 4px 0 4px 12px;
      border-left: 3px solid ${colors.border};
      color: ${colors.textSecondary};
    }
    #editor a { color: ${colors.primary}; text-decoration: underline; }
    #editor img { max-width: 100%; height: auto; border-radius: 4px; }
    #editor pre, #editor code {
      background: ${colors.surfaceActive};
      border-radius: 4px;
      padding: 2px 4px;
      font-family: monospace;
      font-size: 0.92em;
    }
    #editor pre { padding: 8px 12px; overflow-x: auto; }
    ::selection { background: ${colors.primary}33; }
    """.trimIndent()

private fun String.toJsonString(): String = buildString {
    append('"')
    this@toJsonString.forEach { character ->
        when (character) {
            '\\' -> append("""\\""")
            '"' -> append("""\"""")
            '\n' -> append("""\n""")
            '\r' -> append("""\r""")
            '\t' -> append("""\t""")
            else -> append(character)
        }
    }
    append('"')
}

/** Minimum visible editor height before content-driven growth. */
public const val MIN_EDITOR_HEIGHT: Int = 220

private const val INITIAL_TOKEN = "{{INITIAL_HTML}}"
private const val MIN_HEIGHT_TOKEN = "{{MIN_EDITOR_HEIGHT}}"
private const val EDITOR_SCRIPT =
    """(function () {
  var editor = document.getElementById('editor');
  var lastHtml = null;
  var lastHeight = 0;

  function refreshEmpty() {
    var html = editor.innerHTML;
    var isEmpty =
      html === '' ||
      html === '<br>' ||
      html === '<p></p>' ||
      html === '<p><br></p>' ||
      editor.textContent.trim() === '' && editor.querySelectorAll('img').length === 0;
    editor.setAttribute('data-empty', isEmpty ? 'true' : 'false');
  }

  function post(type, payload) {
    if (window.AndroidEditor && window.AndroidEditor.postMessage) {
      window.AndroidEditor.postMessage(JSON.stringify({ type: type, payload: payload }));
    }
  }

  function reportHeight() {
    var h = Math.max({{MIN_EDITOR_HEIGHT}}, editor.scrollHeight + 8);
    if (Math.abs(h - lastHeight) < 2) return;
    lastHeight = h;
    post('height', h);
  }

  function reportChange() {
    refreshEmpty();
    var html = editor.innerHTML;
    if (html === lastHtml) return;
    lastHtml = html;
    post('change', html);
  }

  function active(name) {
    try { return document.queryCommandState(name); } catch (e) { return false; }
  }

  function inBlock(tag) {
    var selection = window.getSelection();
    if (!selection || !selection.rangeCount) return false;
    var node = selection.anchorNode;
    while (node && node !== editor) {
      if (node.nodeType === 1 && node.tagName === tag) return true;
      node = node.parentNode;
    }
    return false;
  }

  function reportSelection() {
    post('selection', {
      bold: active('bold'),
      italic: active('italic'),
      underline: active('underline'),
      strikeThrough: active('strikeThrough'),
      ul: active('insertUnorderedList'),
      ol: active('insertOrderedList'),
      blockquote: inBlock('BLOCKQUOTE'),
      h1: inBlock('H1'),
      h2: inBlock('H2'),
      alignLeft: active('justifyLeft'),
      alignCenter: active('justifyCenter'),
      alignRight: active('justifyRight'),
      link: inBlock('A')
    });
  }

  var initial = {{INITIAL_HTML}};
  if (initial && typeof initial === 'string') editor.innerHTML = initial;
  refreshEmpty();
  lastHtml = editor.innerHTML;

  editor.addEventListener('input', function () {
    reportChange();
    reportHeight();
  });
  editor.addEventListener('blur', function () { post('blur', null); });
  editor.addEventListener('focus', function () { post('focus', null); });
  document.addEventListener('selectionchange', function () {
    if (document.activeElement === editor) reportSelection();
  });

  window.__rne = {
    exec: function (command, value) {
      editor.focus();
      try {
        if (command === 'formatBlock' && value) {
          document.execCommand('formatBlock', false, '<' + value.toLowerCase() + '>');
        } else {
          document.execCommand(command, false, value);
        }
      } catch (e) {}
      reportChange();
      reportHeight();
      reportSelection();
    },
    setHtml: function (html) {
      editor.innerHTML = html || '';
      lastHtml = editor.innerHTML;
      refreshEmpty();
      reportChange();
      reportHeight();
    },
    insertHtml: function (html) {
      editor.focus();
      try { document.execCommand('insertHTML', false, html); } catch (e) {}
      reportChange();
      reportHeight();
    },
    insertLink: function (url, label) {
      editor.focus();
      var trimmed = (url || '').trim();
      var first = trimmed.charAt(0);
      var safeScheme = /^(https?:|mailto:|tel:|sms:)/i.test(trimmed)
        || first === '/' || first === '?' || first === '#';
      if (!trimmed || !safeScheme) return;
      var selection = window.getSelection();
      var selected = selection && selection.rangeCount && !selection.getRangeAt(0).collapsed;
      if (selected) {
        try { document.execCommand('createLink', false, trimmed); } catch (e) {}
      } else {
        var text = label && label.trim() ? label : trimmed;
        var safe = text.replace(/&/g, '&amp;').replace(/</g, '&lt;').replace(/>/g, '&gt;');
        var safeUrl = trimmed
          .replace(/&/g, '&amp;')
          .replace(/"/g, '&quot;')
          .replace(/</g, '&lt;')
          .replace(/>/g, '&gt;');
        var html = '<a href="' + safeUrl + '" rel="noopener noreferrer nofollow">' + safe + '</a>';
        try { document.execCommand('insertHTML', false, html); } catch (e) {}
      }
      reportChange();
      reportHeight();
      reportSelection();
    },
    unsetLink: function () {
      editor.focus();
      try { document.execCommand('unlink', false, null); } catch (e) {}
      reportChange();
      reportSelection();
    },
    insertImage: function (src, cid, alt) {
      editor.focus();
      var safeSrc = (src || '').replace(/"/g, '&quot;');
      var safeAlt = (alt || '').replace(/&/g, '&amp;').replace(/"/g, '&quot;');
      var safeCid = cid ? cid.replace(/"/g, '&quot;') : '';
      var html = '<img src="' + safeSrc + '" alt="' + safeAlt + '"' +
        (safeCid ? ' data-cid="' + safeCid + '"' : '') + ' />';
      try { document.execCommand('insertHTML', false, html); } catch (e) {}
      reportChange();
      reportHeight();
    },
    getHtml: function (id) {
      post('htmlSnapshot', { id: id, html: editor.innerHTML });
    },
    focus: function () { editor.focus(); }
  };

  reportHeight();
  reportChange();
  window.addEventListener('load', function () {
    setTimeout(reportHeight, 50);
    setTimeout(reportHeight, 200);
    setTimeout(reportHeight, 600);
  });
  if (window.ResizeObserver) {
    new ResizeObserver(reportHeight).observe(editor);
  }
})();
true;"""
