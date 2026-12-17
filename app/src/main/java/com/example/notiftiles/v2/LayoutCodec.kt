package com.example.notiftiles.v2

/** Text form of a Layout for the small v2 store. Format: width;gap;key,x,y,w,h,visible;... */
object LayoutCodec {
    fun encode(layout: Layout): String = buildString {
        append(layout.width.toString()); append(';'); append(layout.messageGap.toString())
        for (item in layout.items) {
            append(';')
            append(listOf(item.key, item.x, item.y, item.w, item.h, item.visible).joinToString(","))
        }
    }

    fun decode(text: String): Layout? {
        return try {
            val parts = text.split(';')
            if (parts.size < 2) return null
            val width = parts[0].toFloat()
            val gap = parts[1].toFloat()
            val items = parts.drop(2).filter { it.isNotBlank() }.map { p ->
                val f = p.split(',')
                require(f.size == 6)
                Item(f[0], f[1].toFloat(), f[2].toFloat(), f[3].toFloat(), f[4].toFloat(), f[5].toBoolean())
            }
            if (items.isEmpty()) null else Layout(width, items, gap)
        } catch (e: Exception) {
            null
        }
    }
}
