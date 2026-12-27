/*******************************************************************************
 *    sora-editor - the awesome code editor for Android
 *    https://github.com/Rosemoe/sora-editor
 *    Copyright (C) 2020-2024  Rosemoe
 *
 *     This library is free software; you can redistribute it and/or
 *     modify it under the terms of the GNU Lesser General Public
 *     License as published by the Free Software Foundation; either
 *     version 2.1 of the License, or (at your option) any later version.
 *
 *     This library is distributed in the hope that it will be useful,
 *     but WITHOUT ANY WARRANTY; without even the implied warranty of
 *     MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the GNU
 *     Lesser General Public License for more details.
 *
 *     You should have received a copy of the GNU Lesser General Public
 *     License along with this library; if not, write to the Free Software
 *     Foundation, Inc., 51 Franklin Street, Fifth Floor, Boston, MA  02110-1301
 *     USA
 *
 *     Please contact Rosemoe by email 2073412493@qq.com if you need
 *     additional information or have any questions
 ******************************************************************************/

package io.github.rosemoe.sora.editor.ts

import android.os.Message
import android.util.Log
import com.itsaky.androidide.treesitter.TSInputEdit
import com.itsaky.androidide.treesitter.TSParser
import com.itsaky.androidide.treesitter.TSQueryCursor
import com.itsaky.androidide.treesitter.TSTree
import com.itsaky.androidide.treesitter.string.UTF16String
import com.itsaky.androidide.treesitter.string.UTF16StringFactory
import io.github.rosemoe.sora.editor.ts.spans.DefaultSpanFactory
import io.github.rosemoe.sora.editor.ts.spans.TsSpanFactory
import io.github.rosemoe.sora.lang.analysis.StyleReceiver
import io.github.rosemoe.sora.lang.styling.CodeBlock
import io.github.rosemoe.sora.lang.styling.Styles
import io.github.rosemoe.sora.lang.util.BaseAnalyzeManager
import io.github.rosemoe.sora.text.CharPosition
import io.github.rosemoe.sora.text.ContentReference
import java.util.concurrent.LinkedBlockingQueue

open class TsAnalyzeManager(val languageSpec: TsLanguageSpec, var theme: TsTheme) :
    BaseAnalyzeManager() {

    val currentReceiver: StyleReceiver?
        get() = receiver
    val reference: ContentReference?
        get() = contentRef
    var thread: TsLooperThread? = null
    var spanFactory : TsSpanFactory = DefaultSpanFactory()

    open var styles = Styles()

    @Volatile
    private var lastParsedVersion: Long = -1L

    @Volatile
    private var bracketTree: SafeTsTree? = null

    private val bracketTreeLock = Any()

    private fun replaceBracketTree(newTree: SafeTsTree?, version: Long): SafeTsTree? =
        synchronized(bracketTreeLock) {
            val prev = bracketTree
            bracketTree = newTree
            lastParsedVersion = version
            prev
        }

    @Volatile
    var bracketPairColorization: Boolean = false
        set(value) {
            if (field == value) return
            field = value
            val tree = bracketTree ?: (styles.spans as? LineSpansGenerator)?.safeTree ?: return
            currentReceiver?.updateBracketProvider(
                this,
                TsBracketPairs(tree, languageSpec, lastParsedVersion, value)
            )
        }

    fun updateTheme(theme: TsTheme) {
        this.theme = theme
        val spans = styles.spans
        spans?.let {
            if (it is LineSpansGenerator)
                it.theme = theme
        }
    }

    override fun insert(start: CharPosition, end: CharPosition, insertedContent: CharSequence) {
        thread?.offerMessage(
            MSG_MOD,
            TextModification(
                start.index,
                end.index,
                newTSInputEdit(start, start, end),
                insertedContent.toString(),
                reference?.reference?.documentVersion ?: -1L
            )
        )
        (styles.spans as LineSpansGenerator?)?.apply {
            lineCount = reference!!.lineCount
            safeTree.accessTreeIfAvailable {
                it.edit(newTSInputEdit(start, start, end))
            }
        }
    }

    override fun delete(start: CharPosition, end: CharPosition, deletedContent: CharSequence) {
        thread?.offerMessage(
            MSG_MOD,
            TextModification(
                start.index,
                end.index,
                newTSInputEdit(start, end, start),
                null,
                reference?.reference?.documentVersion ?: -1L
            )
        )
        (styles.spans as LineSpansGenerator?)?.apply {
            lineCount = reference!!.lineCount
            safeTree.accessTreeIfAvailable {
                it.edit(newTSInputEdit(start, end, start))
            }
        }
    }

    override fun rerun() {
        destroyPreviousRes()
        styles = Styles()
        lastParsedVersion = -1L
        val content = reference?.reference
        val initText = content?.toString() ?: ""
        val initVersion = content?.documentVersion ?: -1L
        thread = TsLooperThread().also {
            it.name = "TsDaemon-${nextThreadId()}"
            it.offerMessage(MSG_INIT, InitPayload(initText, initVersion))
            it.start()
        }
    }

    override fun destroy() {
        destroyPreviousRes()
        spanFactory.close()
        super.destroy()
    }

    /**
     * Destroy resources related to previous worker thread, and reset spans.
     */
    protected fun destroyPreviousRes() {
        thread?.let {
            if (it.isAlive) {
                it.interrupt()
                it.abort = true
            }
        }
        val spans = styles.spans
        // IMPORTANT avoid access to the tree after destruction
        styles.spans = null
        if (spans is LineSpansGenerator) {
            spans.safeTree.close()
        }
        replaceBracketTree(null, -1L)?.close()
    }

    companion object {
        private const val MSG_BASE = 11451400
        private const val MSG_INIT = MSG_BASE + 1
        private const val MSG_MOD = MSG_BASE + 2

        @Volatile
        private var threadId = 0

        @Synchronized
        fun nextThreadId() = ++threadId
    }

    inner class TsLooperThread : Thread() {

        private val messageQueue = LinkedBlockingQueue<Message>()

        @Volatile
        var abort: Boolean = false
        val localText: UTF16String = UTF16StringFactory.newString()
        private val parser = TSParser.create().also {
            it.language = languageSpec.language
        }
        var tree: TSTree? = null
        private var parsedVersion: Long = -1L

        fun offerMessage(what: Int, obj: Any?) {
            val msg = Message.obtain()
            msg.what = what
            msg.obj = obj
            offerMessage(msg)
        }

        fun offerMessage(msg: Message) {
            // Result ignored: capacity is enough as it is INT_MAX
            messageQueue.offer(msg)
        }

        fun publishBrackets() {
            if (thread != this || !messageQueue.isEmpty() || abort || isInterrupted) {
                return
            }
            val newBracketTree = SafeTsTree(tree!!.copy())
            val prevBracketTree = replaceBracketTree(newBracketTree, parsedVersion)
            currentReceiver?.updateBracketProvider(
                this@TsAnalyzeManager,
                TsBracketPairs(newBracketTree, languageSpec, parsedVersion, bracketPairColorization)
            )
            prevBracketTree?.close()
        }

        fun updateStyles() {
            if (thread != this || !messageQueue.isEmpty() || abort || isInterrupted) {
                return
            }
            runCatching {
                TsScopedVariables(tree!!, localText, languageSpec) {
                    messageQueue.isNotEmpty()
                }
            }.onSuccess { scopedVariables ->
                if (thread == this && messageQueue.isEmpty() && !abort && !isInterrupted) {
                    val oldTree = (styles.spans as LineSpansGenerator?)?.safeTree
                    val newTree = SafeTsTree(tree!!.copy())
                    val newSpans = LineSpansGenerator(
                        newTree,
                        reference!!.lineCount,
                        reference!!.reference,
                        theme,
                        languageSpec,
                        scopedVariables,
                        spanFactory
                    )
                    if (!updateCodeBlocks()) {
                        newTree.close()
                        return
                    }
                    currentReceiver?.setStyles(this@TsAnalyzeManager, styles) {
                        styles.spans = newSpans
                        oldTree?.close()
                    }
                }
            }
        }

        fun updateCodeBlocks(): Boolean {
            if (languageSpec.blocksQuery.patternCount == 0 || !languageSpec.blocksQuery.canAccess()) {
                return true
            }
            val blocks = mutableListOf<CodeBlock>()
            TSQueryCursor.create().use {
                it.exec(languageSpec.blocksQuery, tree!!.rootNode)
                var match = it.nextMatch()
                while (match != null) {
                    if (messageQueue.isNotEmpty() || abort || isInterrupted) {
                        return false
                    }
                    if (languageSpec.blocksPredicator.doPredicate(
                            languageSpec.predicates,
                            localText,
                            match
                        )
                    ) {
                        match.captures.forEach {
                            val block = CodeBlock().also { block ->
                                var node = it.node
                                val start = node.startPoint
                                block.startLine = start.row
                                block.startColumn = start.column / 2
                                val end = if (languageSpec.blocksQuery.getCaptureNameForId(it.index)
                                        .endsWith(".marked")
                                ) {
                                    // Goto last terminal element
                                    while (node.childCount > 0) {
                                        node = node.getChild(node.childCount - 1)
                                    }
                                    node.startPoint
                                } else {
                                    node.endPoint
                                }
                                block.endLine = end.row
                                block.endColumn = end.column / 2
                            }
                            if (block.endLine - block.startLine > 1) {
                                blocks.add(block)
                            }
                        }
                    }
                    match = it.nextMatch()
                }
            }
            if (messageQueue.isNotEmpty() || abort || isInterrupted) {
                return false
            }
            // sequence should be preferred here in order to avoid allocating multiple lists and sets
            val distinct = blocks.asSequence().distinct().toMutableList()
            styles.blocks = distinct
            styles.finishBuilding()
            return true
        }

        override fun run() {
            try {
                while (!abort && !isInterrupted) {
                    val msg = messageQueue.take()
                    if (!handleMessage(msg)) {
                        break
                    }
                    msg.recycle()
                }
            } catch (e: InterruptedException) {
                // ignored
            }
            releaseThreadResources()
        }

        fun handleMessage(msg: Message): Boolean {
            try {
                when (msg.what) {
                    MSG_INIT -> {
                        val payload = msg.obj!! as InitPayload
                        localText.append(payload.text)
                        parsedVersion = payload.documentVersion
                        if (!abort && !isInterrupted) {
                            tree = parser.parseString(localText)
                            publishBrackets()
                            updateStyles()
                        }
                    }

                    MSG_MOD -> {
                        if (!abort && !isInterrupted) {
                            val modification = msg.obj!! as TextModification
                            val newText = modification.changedText
                            val t = tree!!
                            t.edit(modification.tsEdition)
                            if (newText == null) {
                                localText.delete(modification.start, modification.end)
                            } else {
                                if (modification.start == localText.length) {
                                    localText.append(newText)
                                } else {
                                    localText.insert(modification.start, newText)
                                }
                            }
                            tree = parser.parseString(t, localText)
                            t.close()
                            parsedVersion = modification.documentVersion
                            publishBrackets()
                            updateStyles()
                        }
                    }
                }
                return true
            } catch (e: Exception) {
                Log.w(
                    "TsAnalyzeManager",
                    "Thread $name exited with an error",
                    e
                )
            }
            return false
        }

        fun releaseThreadResources() {
            parser.close()
            tree?.close()
            localText.close()
        }

    }

    private data class InitPayload(
        val text: String,
        val documentVersion: Long
    )

    data class TextModification(
        val start: Int,
        val end: Int,
        val tsEdition: TSInputEdit,
        /**
         * null for deletion
         */
        val changedText: String?,
        val documentVersion: Long = -1L
    )
}