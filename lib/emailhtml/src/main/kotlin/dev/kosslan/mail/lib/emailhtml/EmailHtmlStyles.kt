package dev.kosslan.mail.lib.emailhtml

// Emails keep their natural layout width; the WebView zooms out to fit wide
// content instead of CSS squeezing multi-column designs into the screen.
internal const val BASE_EMAIL_STYLES: String =
    """
    html { background: #ffffff; }
    *, *::before, *::after { box-sizing: border-box; }
    body {
      margin: 0;
      padding: 16px;
      font-family: -apple-system, BlinkMacSystemFont, "Segoe UI", Roboto, sans-serif;
      font-size: 14px;
      line-height: 1.6;
      color: #1a1a1a;
      background: #ffffff;
      word-wrap: break-word;
      overflow-wrap: break-word;
      -webkit-text-size-adjust: 100%;
    }
    img { max-width: 100%; height: auto; }
    a { color: #1a73e8; }
    pre { white-space: pre-wrap; word-wrap: break-word; }
    """

internal const val DARK_INVERSION_STYLES: String =
    """
    html { background: #121212; }
    body { filter: invert(1) hue-rotate(180deg); background: #ededed; }
    img, video, svg, canvas, object, embed, input[type="image"] {
      filter: invert(1) hue-rotate(180deg);
    }
    [style*="background-image"]:not(:has(img, video, svg, canvas, object, embed)),
    [style*="background:"]:not(:has(img, video, svg, canvas, object, embed)),
    [background]:not(:has(img, video, svg, canvas, object, embed)),
    [bgcolor]:not(:has(img, video, svg, canvas, object, embed)),
    td[background]:not(:has(img, video, svg, canvas, object, embed)),
    table[background]:not(:has(img, video, svg, canvas, object, embed)) {
      filter: invert(1) hue-rotate(180deg);
    }
    :where([style*="background-image"], [style*="background:"], [background], [bgcolor])
      :where([style*="background-image"], [style*="background:"], [background], [bgcolor]):not(:has(img, video, svg, canvas, object, embed)) {
      filter: none !important;
    }
    """

internal const val PLAIN_TEXT_STYLES: String =
    """
    html, body {
      width: 100%;
      max-width: 100%;
      background: {background};
      overflow-x: hidden;
    }
    *, *::before, *::after { box-sizing: border-box; }
    body {
      margin: 0;
      padding: 16px;
      font-family: ui-monospace, Menlo, Consolas, "SF Mono", monospace;
      font-size: 14px;
      line-height: 1.6;
      color: {foreground};
      white-space: pre-wrap;
      word-break: break-word;
      overflow-wrap: anywhere;
      -webkit-text-size-adjust: 100%;
    }
    a { color: {link}; text-decoration: underline; }
    """
