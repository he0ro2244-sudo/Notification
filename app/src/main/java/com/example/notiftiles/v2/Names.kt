package com.example.notiftiles.v2

/** Human names for layout items and editor buttons, English and Arabic. */
object Names {
    private val words = mapOf(
        "clock" to ("Clock" to "الساعة"), "weather" to ("Weather" to "الطقس"), "date" to ("Date" to "التاريخ"),
        "maps" to ("Where to?" to "إلى أين؟"), "music" to ("Music" to "الموسيقى"), "title" to ("Inbox" to "الوارد"),
        "count" to ("Count" to "العدد"), "bell" to ("Bell" to "الجرس"), "bell" to ("Bell" to "الجرس"), "mic" to ("Mic" to "الميكروفون"), "note" to ("+ Note" to "+ ملاحظة"),
        "clear" to ("Clear all" to "مسح الكل"), "edit" to ("Pencil" to "القلم"), "gear" to ("Settings" to "الإعدادات"),
        "refresh" to ("Refresh" to "تحديث"), "updated" to ("Updated" to "آخر تحديث"),
        "dial" to ("Contact" to "جهة اتصال"), "quick" to ("Shortcut" to "اختصار"), "merge" to ("Group" to "مجموعة"),
        "undo" to ("Undo" to "تراجع"), "redo" to ("Redo" to "إعادة"), "align" to ("Align rows" to "محاذاة الصفوف"), "save" to ("Save" to "حفظ"), "use" to ("Use" to "استخدام"),
    )

    fun of(key: String, arabic: Boolean): String {
        val numbered = Regex("(d|q|merge)(\\d*)").matchEntire(key)
        val base = when (numbered?.groupValues?.get(1)) {
            "d" -> "dial"
            "q" -> "quick"
            "merge" -> "merge"
            else -> key
        }
        val word = words[base]?.let { if (arabic) it.second else it.first } ?: return key
        val digits = numbered?.groupValues?.get(2).orEmpty()
        return when {
            digits.isEmpty() -> word
            base == "merge" -> "$word $digits"
            else -> "$word ${digits.toInt() + 1}"
        }
    }
}
