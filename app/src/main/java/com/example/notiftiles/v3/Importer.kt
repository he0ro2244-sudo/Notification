package com.example.notiftiles.v3

import com.example.notiftiles.v2.Layout

/** Turns what the app already has (a v2 layout, plus the insides of each merged shape) into a v3 Board, and back. Plain Kotlin. */
object Importer {
    /**
     * [shapes] maps a shape's key ("merge", "merge2".."merge4") to its parts, each placed relative to the shape's corner.
     * A shape with no parts keeps the box it had. Other items become plain tiles.
     */
    fun fromV2(l: Layout, shapes: Map<String, List<Part>>): Board = Board(
        width = l.width,
        messageGap = l.messageGap,
        nodes = l.items.map { i ->
            val parts = shapes[i.key].orEmpty()
            if (parts.isEmpty()) Node(i.key, i.x, i.y, maxOf(1f, i.w), maxOf(1f, i.h), i.visible)
            else Node.shape(i.key, i.x, i.y, parts, i.visible)
        },
    )

    /** The layout for the existing widget drawing: one box per node. */
    fun toV2(b: Board): Layout = Layout(
        b.width,
        b.nodes.map { com.example.notiftiles.v2.Item(it.id, it.x, it.y, it.w, it.h, it.visible) },
        b.messageGap,
    )
}
