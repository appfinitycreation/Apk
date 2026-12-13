package com.example.engine

import com.example.domain.model.BoardPage

/**
 * Command-snapshot undo/redo manager bounded to [maxHistory] states per page
 * to keep memory predictable even on multi-page boards with many strokes/objects.
 */
class UndoRedoManager(private val maxHistory: Int = 50) {
    private val undoStacks = mutableMapOf<String, ArrayDeque<BoardPage>>()
    private val redoStacks = mutableMapOf<String, ArrayDeque<BoardPage>>()

    fun recordBeforeMutation(page: BoardPage) {
        val undo = undoStacks.getOrPut(page.id) { ArrayDeque() }
        if (undo.lastOrNull() == page) return
        if (undo.size >= maxHistory) {
            undo.removeFirst()
        }
        undo.addLast(page)
        redoStacks[page.id]?.clear()
    }

    fun canUndo(pageId: String): Boolean = undoStacks[pageId]?.isNotEmpty() == true
    fun canRedo(pageId: String): Boolean = redoStacks[pageId]?.isNotEmpty() == true

    fun undo(current: BoardPage): BoardPage? {
        val undo = undoStacks[current.id] ?: return null
        if (undo.isEmpty()) return null
        val previous = undo.removeLast()
        val redo = redoStacks.getOrPut(current.id) { ArrayDeque() }
        if (redo.size >= maxHistory) redo.removeFirst()
        redo.addLast(current)
        return previous
    }

    fun redo(current: BoardPage): BoardPage? {
        val redo = redoStacks[current.id] ?: return null
        if (redo.isEmpty()) return null
        val next = redo.removeLast()
        val undo = undoStacks.getOrPut(current.id) { ArrayDeque() }
        if (undo.size >= maxHistory) undo.removeFirst()
        undo.addLast(current)
        return next
    }

    fun clearPage(pageId: String) {
        undoStacks.remove(pageId)
        redoStacks.remove(pageId)
    }

    fun clearAll() {
        undoStacks.clear()
        redoStacks.clear()
    }
}
