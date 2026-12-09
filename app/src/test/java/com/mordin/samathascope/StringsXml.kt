package com.mordin.samathascope

import java.io.File

/**
 * The app's English strings as a person reads them, read from strings.xml so the words can be
 * tested without Android: escapes undone, `%1$d` and friends filled with [fill].
 */
internal object StringsXml {
  val raw: String = listOf("src/main/res/values/strings.xml", "app/src/main/res/values/strings.xml")
    .map(::File)
    .first { it.exists() }
    .readText()

  /** Every `<string>` by name, as written in the file. */
  val values: Map<String, String> = Regex("""<string name="([^"]+)"[^>]*>(.*?)</string>""", RegexOption.DOT_MATCHES_ALL)
    .findAll(raw)
    .associate { it.groupValues[1] to it.groupValues[2] }

  /** [name]'s text as shown: placeholders filled with [fill], XML and Android escapes undone. */
  fun shown(name: String, fill: String = "60"): String {
    val value = checkNotNull(values[name]) { "no string named $name" }
    return value
      .replace(Regex("""%\d\$[ds]"""), fill)
      .replace("\\'", "'")
      .replace("\\\"", "\"")
      .replace("\\n", "\n")
      .replace("&amp;", "&")
      .replace("&lt;", "<")
      .replace("&gt;", ">")
  }
}
