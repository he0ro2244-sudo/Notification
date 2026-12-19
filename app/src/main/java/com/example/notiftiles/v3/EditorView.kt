package com.example.notiftiles.v3

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.view.MotionEvent
import android.view.View

/**
 * The v3 editing surface. It draws every node of a Board as a box (a merged shape also shows its parts) and turns
 * touches into Engine calls. It holds no layout logic of its own: drag = Engine.move, corner handle = Engine.spread.
 * [onChange] is called once when a finger lifts (not on every pixel), so undo steps are whole gestures.
 */
class EditorView(context: Context) : View(context) {
    var board: Board = Board(360f, emptyList())
        set(v) { field = v; invalidate() }
    var selected: String? = null
        set(v) { field = v; invalidate(); onSelect?.invoke(v) }
    var onChange: ((before: Board, after: Board, what: String) -> Unit)? = null
    var onSelect: ((String?) -> Unit)? = null

    private val dp = resources.displayMetrics.density
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val line = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 1.5f * dp }
    private val text = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE; textSize = 11f * dp }
    private val grid = Paint().apply { color = 0x22FFFFFF; strokeWidth = 1f }
    private val handle = 28f // dp, the size of the corner handle
    private val rect = RectF()

    private var dragging: String? = null
    private var handleDrag = false
    private var downX = 0f
    private var downY = 0f
    private var startBoard: Board? = null
    private var startNode: Node? = null

    private fun px(v: Float) = v * dp

    override fun onMeasure(w: Int, h: Int) {
        val width = px(board.width).toInt()
        val height = maxOf(px(board.messagesTop + 240f).toInt(), px(320f).toInt())
        setMeasuredDimension(resolveSize(width, w), resolveSize(height, h))
    }

    override fun onDraw(c: Canvas) {
        var gx = 0f
        while (gx <= board.width) { c.drawLine(px(gx), 0f, px(gx), height.toFloat(), grid); gx += 20f }
        var gy = 0f
        while (gy <= height / dp) { c.drawLine(0f, px(gy), width.toFloat(), px(gy), grid); gy += 20f }
        for (n in board.nodes) {
            if (!n.visible) continue
            val on = n.id == selected
            fill.color = if (n.isShape) 0x553B82F6 else 0x55FFFFFF
            rect.set(px(n.x), px(n.y), px(n.right), px(n.bottom))
            c.drawRoundRect(rect, px(6f), px(6f), fill)
            line.color = if (on) 0xFF3B82F6.toInt() else 0x88FFFFFF.toInt()
            c.drawRoundRect(rect, px(6f), px(6f), line)
            for (p in n.parts) {
                fill.color = 0x88FFFFFF.toInt()
                rect.set(px(n.x + p.dx), px(n.y + p.dy), px(n.x + p.right), px(n.y + p.bottom))
                c.drawRoundRect(rect, px(p.h / 2f), px(p.h / 2f), fill)
            }
            c.drawText(n.id, px(n.x) + px(3f), px(n.y) + px(12f), text)
            if (on && n.isShape) {
                fill.color = 0xFF3B82F6.toInt()
                c.drawRect(px(n.right) - px(handle), px(n.bottom) - px(handle), px(n.right), px(n.bottom), fill)
                c.drawText("\u2194", px(n.right) - px(handle) + px(6f), px(n.bottom) - px(8f), text)
            }
        }
        // The line where messages start
        fill.color = 0xFF3B82F6.toInt()
        c.drawRect(0f, px(board.messagesTop) - px(1f), width.toFloat(), px(board.messagesTop) + px(1f), fill)
        c.drawText("Messages start here", px(4f), px(board.messagesTop) - px(4f), text)
    }

    private fun hit(x: Float, y: Float): Node? =
        board.visibleNodes.filter { x >= px(it.x) && x <= px(it.right) && y >= px(it.y) && y <= px(it.bottom) }
            .minByOrNull { it.w * it.h }

    override fun onTouchEvent(e: MotionEvent): Boolean {
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                parent?.requestDisallowInterceptTouchEvent(true)
                val sel = selected?.let { board.node(it) }
                handleDrag = sel != null && sel.isShape &&
                    e.x >= px(sel.right) - px(handle) - px(8f) && e.x <= px(sel.right) + px(8f) &&
                    e.y >= px(sel.bottom) - px(handle) - px(8f) && e.y <= px(sel.bottom) + px(8f)
                val n = if (handleDrag) sel else hit(e.x, e.y)
                if (n == null) { selected = null; dragging = null; return true }
                selected = n.id
                dragging = n.id
                downX = e.x; downY = e.y
                startBoard = board
                startNode = n
            }
            MotionEvent.ACTION_MOVE -> {
                val id = dragging ?: return true
                val s = startBoard ?: return true
                val n = startNode ?: return true
                val dx = (e.x - downX) / dp
                val dy = (e.y - downY) / dp
                board = if (handleDrag) Engine.resize(s, id, n.w + dx, n.h)
                else Engine.move(s, id, n.x + dx, n.y + dy)
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                parent?.requestDisallowInterceptTouchEvent(false)
                val s = startBoard
                if (dragging != null && s != null && s != board) onChange?.invoke(s, board, if (handleDrag) "Parts spread" else "Moved")
                dragging = null; handleDrag = false; startBoard = null; startNode = null
            }
        }
        return true
    }
}
