package com.example.notiftiles

/**
 * When the helper cannot do what was asked, this writes a ready-to-paste request that says exactly what is needed to add it
 * (what was asked, the closest settings that exist, and where in the app each part goes). No Android code, so it is tested on a computer.
 */
object RequestPrompt {
    fun build(sentence: String, closest: List<String>, version: String): String {
        val said = sentence.replace(Regex("\\s+"), " ").trim().take(300)
        val sb = StringBuilder()
        sb.append("I use my Android app Notif Tiles")
        if (version.isNotBlank()) sb.append(" (version ").append(version).append(')')
        sb.append(". I told its Settings helper:\n\n\"").append(said).append("\"\n\n")
        sb.append("The helper could not do it, so this setting probably does not exist yet.")
        val near = closest.map { it.trim() }.filter { it.isNotEmpty() }.distinct().take(5)
        if (near.isNotEmpty()) sb.append(" The closest settings it has are: ").append(near.joinToString("; ")).append('.')
        sb.append("\n\nPlease:\n")
        sb.append("1. First check whether I can already do this some other way. If I can, tell me how, and change nothing.\n")
        sb.append("2. If not, add it as a new setting without changing anything that already works: ")
        sb.append("a control in the right section of SettingsActivity.kt, the saved value in Prefs.kt, ")
        sb.append("and where it is used (TilesWidget.kt for the widget, PanelActivity.kt for the panel).\n")
        sb.append("3. Make the helper understand it: run tools/helper/gen_settings.py so the setting is declared once, ")
        sb.append("and add a few example sentences (including mine above) to tests/helper/sentences.tsv.\n")
        sb.append("4. Bump the version, add a line to RELEASE_NOTES.md, and give me the new NotifTiles zip with the Termux push commands.\n")
        return sb.toString()
    }
}
