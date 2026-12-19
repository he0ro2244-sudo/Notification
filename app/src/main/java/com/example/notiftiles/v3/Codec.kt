package com.example.notiftiles.v3

/**
 * The saved form of a Board, one text line. Format:
 *   3|width|messageGap;id,x,y,w,h,visible[,partId:dx:dy:w:h|partId:dx:dy:w:h...];...
 * Ids may not contain the separators; they are replaced with "_" when saving. Anything unreadable gives null, never a half layout.
 */
object Codec {
    const val VERSION = "3"
    private val bad = Regex("[;,|:\\s]")

    private fun clean(id: String) = id.replace(bad, "_")

    fun encode(b: Board): String = buildString {
        append(VERSION).append('|').append(b.width).append('|').append(b.messageGap)
        for (n in b.nodes) {
            append(';')
            append(listOf(clean(n.id), n.x, n.y, n.w, n.h, n.visible).joinToString(","))
            if (n.parts.isNotEmpty()) {
                append(',')
                append(n.parts.joinToString("|") { listOf(clean(it.id), it.dx, it.dy, it.w, it.h).joinToString(":") })
            }
        }
    }

    fun decode(text: String): Board? = try {
        val sections = text.trim().split(';')
        val head = sections[0].split('|')
        require(head.size == 3 && head[0] == VERSION)
        val width = finite(head[1])
        val gap = finite(head[2])
        require(width > 0f)
        val nodes = sections.drop(1).filter { it.isNotBlank() }.map { s ->
            val f = s.split(',')
            require(f.size == 6 || f.size == 7)
            val parts = if (f.size == 7) f[6].split('|').map { p ->
                val q = p.split(':')
                require(q.size == 5)
                Part(q[0], finite(q[1]), finite(q[2]), finite(q[3]), finite(q[4])).also { require(it.w > 0f && it.h > 0f) }
            } else emptyList()
            val n = Node(f[0], finite(f[1]), finite(f[2]), finite(f[3]), finite(f[4]), f[5].toBooleanStrict(), parts)
            require(n.w > 0f && n.h > 0f)
            n
        }
        require(nodes.map { it.id }.toSet().size == nodes.size)
        Board(width, nodes, gap)
    } catch (e: Exception) {
        null
    }

    private fun finite(s: String): Float = s.toFloat().also { require(it.isFinite()) }
}

/** Undo and redo for any state. [push] before each change; [undo] and [redo] give back the state to show. */
class History<T>(private val limit: Int = 50) {
    private val past = ArrayDeque<T>()
    private val future = ArrayDeque<T>()

    val canUndo: Boolean get() = past.isNotEmpty()
    val canRedo: Boolean get() = future.isNotEmpty()

    fun push(state: T) {
        past.addLast(state)
        while (past.size > limit) past.removeFirst()
        future.clear()
    }

    fun undo(current: T): T? {
        val prev = past.removeLastOrNull() ?: return null
        future.addLast(current)
        return prev
    }

    fun redo(current: T): T? {
        val next = future.removeLastOrNull() ?: return null
        past.addLast(current)
        return next
    }
}
