/*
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
 */
package io.github.rosemoe.sora.lang.analysis;

import android.os.Message;
import android.util.Log;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.locks.Lock;
import java.util.concurrent.locks.ReentrantLock;

import io.github.rosemoe.sora.annotations.Experimental;
import io.github.rosemoe.sora.lang.styling.CodeBlock;
import io.github.rosemoe.sora.lang.styling.Span;
import io.github.rosemoe.sora.lang.styling.SpanFactory;
import io.github.rosemoe.sora.lang.styling.Spans;
import io.github.rosemoe.sora.lang.styling.Styles;
import io.github.rosemoe.sora.lang.util.BaseAnalyzeManager;
import io.github.rosemoe.sora.text.CharPosition;
import io.github.rosemoe.sora.text.Content;
import io.github.rosemoe.sora.util.IntPair;
import io.github.rosemoe.sora.widget.schemes.EditorColorScheme;

/**
 * Asynchronous base implementation of {@link IncrementalAnalyzeManager}
 * <p>
 * {@inheritDoc}
 *
 * @author Rosemoe
 */
public abstract class AsyncIncrementalAnalyzeManager<S, T> extends BaseAnalyzeManager implements IncrementalAnalyzeManager<S, T> {

    private final static int MSG_BASE = 11451400;
    private final static int MSG_INIT = MSG_BASE + 1;
    private final static int MSG_MOD = MSG_BASE + 2;
    private static int sThreadId = 0;
    private LooperThread thread;
    /**
     * Not guarded by {@code this}: subclasses such as TextMateAnalyzer synchronize
     * {@code tokenizeLine} on the manager, so taking the same monitor here made every edit on the
     * UI thread wait for the analysis thread to finish tokenizing its current line.
     */
    private final AtomicLong runCount = new AtomicLong();
    private final boolean useShallowCopy;

    private static boolean useShallowCopyByDefault = false;

    private static boolean updateStylesDuringAnalysis = true;

    /**
     * Use shallow copy for initial text copying. Memory usage will be much lower than full copy at the beginning.
     * <p>
     * As the text is modified, the memory usage will finally go up to the same usage of full copy when all lines are edited.
     * <p>
     * This function is experimental, and is disabled by default.
     */
    @Experimental
    public static void setUseShallowCopyByDefault(boolean useShallowCopy) {
        useShallowCopyByDefault = useShallowCopy;
    }

    /**
     * @see #setUseShallowCopyByDefault(boolean)
     */
    public static boolean isUseShallowCopyByDefault() {
        return useShallowCopyByDefault;
    }

    /**
     * Update styles during initial styles analysis. This is useful for long files to show analyzed
     * lines quickly, instead of showing the result after initial analysis.
     */
    public static void setUpdateStylesDuringAnalysis(boolean sendStylesAsAnalysis) {
        AsyncIncrementalAnalyzeManager.updateStylesDuringAnalysis = sendStylesAsAnalysis;
    }

    public static boolean isUpdateStylesDuringAnalysis() {
        return updateStylesDuringAnalysis;
    }

    public AsyncIncrementalAnalyzeManager() {
        this(isUseShallowCopyByDefault());
    }

    public AsyncIncrementalAnalyzeManager(boolean useShallowCopy) {
        this.useShallowCopy = useShallowCopy;
    }

    private synchronized static int nextThreadId() {
        sThreadId++;
        return sThreadId;
    }

    /**
     * Run the given code block only when the receiver is currently non-null
     */
    protected void withReceiver(@NonNull ReceiverConsumer consumer) {
        var r = getReceiver();
        if (r != null) {
            consumer.accept(r);
        }
    }

    @Override
    public void insert(@NonNull CharPosition start, @NonNull CharPosition end, @NonNull CharSequence insertedText) {
        if (thread != null) {
            increaseRunCount();
            var ref = getContentRef();
            long ver = ref != null ? ref.getDocumentVersion() : -1L;
            thread.offerMessage(MSG_MOD, new TextModification(IntPair.pack(start.line, start.column), IntPair.pack(end.line, end.column), insertedText, ver));
        }
    }

    @Override
    public void delete(@NonNull CharPosition start, @NonNull CharPosition end, @NonNull CharSequence deletedText) {
        if (thread != null) {
            increaseRunCount();
            var ref = getContentRef();
            long ver = ref != null ? ref.getDocumentVersion() : -1L;
            thread.offerMessage(MSG_MOD, new TextModification(IntPair.pack(start.line, start.column), IntPair.pack(end.line, end.column), null, ver));
        }
    }

    @Override
    public void rerun() {
        if (thread != null) {
            if (thread.isAlive()) {
                thread.interrupt();
                thread.abort = true;
            }
            thread = null;
        }
        var ref = getContentRef();
        if (ref != null) {
            final long initVersion = ref.getDocumentVersion();
            final var text = ref.getReference().copyText(false, useShallowCopy);
            text.setUndoEnabled(false);
            thread = new LooperThread(initVersion);
            thread.setName("AsyncAnalyzer-" + nextThreadId());
            thread.offerMessage(MSG_INIT, text);
            increaseRunCount();
            sendNewStyles(null);
            thread.start();
        }
    }

    @Override
    public LineTokenizeResult<S, T> getState(int line) {
        final var thread = this.thread;
        if (thread == Thread.currentThread()) {
            if (line >= 0 && line < thread.states.size()) {
                return thread.states.get(line);
            }
            return null;
        }
        throw new SecurityException("Can not get state from non-analytical or abandoned thread");
    }

    @Override
    public void onAbandonState(S state) {

    }

    @Override
    public void onAddState(S state) {

    }

    private void increaseRunCount() {
        runCount.incrementAndGet();
    }

    @Override
    public void destroy() {
        if (thread != null) {
            if (thread.isAlive()) {
                thread.interrupt();
            }
            thread.abort = true;
        }
        thread = null;
        super.destroy();
    }

    private void sendNewStyles(Styles styles) {
        final var r = getReceiver();
        if (r != null) {
            r.setStyles(this, styles);
        }
    }

    private void sendUpdate(Styles styles, int startLine, int endLine) {
        final var r = getReceiver();
        if (r != null) {
            r.updateStyles(this, styles, new SequenceUpdateRange(startLine, endLine));
        }
    }

    /**
     * Compute code blocks
     *
     * @param text The text. can be safely accessed.
     */
    public abstract List<CodeBlock> computeBlocks(Content text, CodeBlockAnalyzeDelegate delegate);

    protected void onAnalysisComplete(
            @NonNull Content text,
            @NonNull Spans spans,
            long documentVersion,
            long editStart,
            long editOldEnd,
            long editNewEnd,
            int updatedStartLine,
            int updatedEndLine
    ) {
    }

    public Styles getManagedStyles() {
        var thread = Thread.currentThread();
        if (thread.getClass() != AsyncIncrementalAnalyzeManager.LooperThread.class) {
            throw new IllegalThreadStateException();
        }
        return ((AsyncIncrementalAnalyzeManager<?, ?>.LooperThread) thread).styles;
    }

    private static class LockedSpans implements Spans {

        private static final String LOG_TAG = "LockedSpans";

        private final Lock lock;
        private final List<Line> lines;

        public LockedSpans() {
            lines = new ArrayList<>(128);
            lock = new ReentrantLock();
        }

        @Override
        public void adjustOnDelete(CharPosition start, CharPosition end) {

        }

        @Override
        public void adjustOnInsert(CharPosition start, CharPosition end) {

        }

        @Override
        public int getLineCount() {
            return lines.size();
        }

        @Override
        public Reader read() {
            return new ReaderImpl();
        }

        @Override
        public Modifier modify() {
            return new ModifierImpl();
        }

        @Override
        public boolean supportsModify() {
            return true;
        }

        private static class Line {

            public Lock lock = new ReentrantLock();

            public List<Span> spans;

            public Line(List<Span> s) {
                spans = s;
            }

        }

        private class ReaderImpl implements Spans.Reader {

            private Line line;

            public void moveToLine(int line) {
                if (line < 0 || line >= lines.size()) {
                    if (this.line != null) {
                        this.line.lock.unlock();
                    }
                    this.line = null;
                } else {
                    if (this.line != null) {
                        this.line.lock.unlock();
                    }
                    var locked = false;
                    try {
                        locked = lock.tryLock(100, TimeUnit.MICROSECONDS);
                    } catch (InterruptedException e) {
                        Log.w(LOG_TAG, "failed to acquire the lock", e);
                        Thread.currentThread().interrupt();
                    }
                    if (locked) {
                        try {
                            var obj = lines.get(line);
                            if (obj.lock.tryLock()) {
                                this.line = obj;
                            } else {
                                this.line = null;
                            }
                        } finally {
                            lock.unlock();
                        }
                    } else {
                        this.line = null;
                    }
                }
            }

            @Override
            public int getSpanCount() {
                return line == null ? 1 : line.spans.size();
            }

            @Override
            public Span getSpanAt(int index) {
                return line == null ? SpanFactory.obtainNoExt(0, EditorColorScheme.TEXT_NORMAL) : line.spans.get(index);
            }

            @Override
            public List<Span> getSpansOnLine(int line) {
                var spans = new ArrayList<Span>();
                var locked = false;
                try {
                    locked = lock.tryLock(1, TimeUnit.MILLISECONDS);
                } catch (InterruptedException e) {
                    Log.w(LOG_TAG, "failed to acquire the lock", e);
                }
                if (locked) {
                    Line obj = null;
                    try {
                        if (line < lines.size()) {
                            obj = lines.get(line);
                        }
                    } finally {
                        lock.unlock();
                    }
                    if (obj != null && obj.lock.tryLock()) {
                        try {
                            return Collections.unmodifiableList(obj.spans);
                        } finally {
                            obj.lock.unlock();
                        }
                    } else {
                        spans.add(getSpanAt(0));
                    }
                } else {
                    spans.add(getSpanAt(0));
                }
                return spans;
            }
        }

        private class ModifierImpl implements Modifier {

            @Override
            public void setSpansOnLine(int line, List<Span> spans) {
                lock.lock();
                try {
                    while (lines.size() <= line) {
                        var list = new ArrayList<Span>();
                        list.add(SpanFactory.obtainNoExt(0, EditorColorScheme.TEXT_NORMAL));
                        lines.add(new Line(list));
                    }
                    var obj = lines.get(line);
                    obj.lock.lock();
                    try {
                        obj.spans = spans;
                    } finally {
                        obj.lock.unlock();
                    }
                } finally {
                    lock.unlock();
                }
            }

            @Override
            public void addLineAt(int line, List<Span> spans) {
                lock.lock();
                try {
                    lines.add(line, new Line(spans));
                } finally {
                    lock.unlock();
                }
            }

            @Override
            public void deleteLineAt(int line) {
                lock.lock();
                try {
                    var obj = lines.get(line);
                    obj.lock.lock();
                    try {
                        lines.remove(line);
                    } finally {
                        obj.lock.unlock();
                    }
                } finally {
                    lock.unlock();
                }
            }
        }

    }

    private static class TextModification {

        private final long start;
        private final long end;
        /**
         * null for deletion
         */
        private final CharSequence changedText;
        private final long documentVersion;

        TextModification(long start, long end, CharSequence text, long documentVersion) {
            this.start = start;
            this.end = end;
            changedText = text;
            this.documentVersion = documentVersion;
        }
    }

    /**
     * Helper class for analyzing code block
     */
    public class CodeBlockAnalyzeDelegate {

        private final LooperThread thread;
        int suppressSwitch;

        CodeBlockAnalyzeDelegate(@NonNull LooperThread lp) {
            thread = lp;
        }

        public void setSuppressSwitch(int suppressSwitch) {
            this.suppressSwitch = suppressSwitch;
        }

        void reset() {
            suppressSwitch = Integer.MAX_VALUE;
        }

        public boolean isCancelled() {
            return thread.myRunCount != runCount.get() || thread.abort || thread.isInterrupted();
        }

        public boolean isNotCancelled() {
            return !isCancelled();
        }

    }

    private final class LooperThread extends Thread {

        private static final int INITIAL_EDIT_BUDGET = 32;
        private static final int RESUME_CHUNK_LINES = 64;

        private final BlockingQueue<Message> messageQueue = new LinkedBlockingQueue<>();
        volatile boolean abort;
        Content shadowed;
        long myRunCount;
        long documentVersion;
        int pendingLine = -1;
        int pendingFrontier = -1;
        int pendingBracketStart = -1;
        int pendingBracketEnd = -1;

        List<LineTokenizeResult<S, T>> states = new ArrayList<>();
        Styles styles;
        LockedSpans spans;
        CodeBlockAnalyzeDelegate delegate = new CodeBlockAnalyzeDelegate(this);

        LooperThread(long initVersion) {
            this.documentVersion = initVersion;
        }

        public void offerMessage(int what, @Nullable Object obj) {
            var msg = Message.obtain();
            msg.what = what;
            msg.obj = obj;
            offerMessage(msg);
        }

        public void offerMessage(@NonNull Message msg) {
            // Result ignored: capacity is enough as it is INT_MAX
            //noinspection ResultOfMethodCallIgnored
            messageQueue.offer(msg);
        }

        private void clearPending() {
            pendingLine = -1;
            pendingFrontier = -1;
        }

        private void clearPendingBrackets() {
            pendingBracketStart = -1;
            pendingBracketEnd = -1;
        }

        private void recordPendingBracketRange(int start, int end) {
            if (start > end) return;
            if (pendingBracketStart < 0) {
                pendingBracketStart = start;
                pendingBracketEnd = end;
            } else {
                pendingBracketStart = Math.min(pendingBracketStart, start);
                pendingBracketEnd = Math.max(pendingBracketEnd, end);
            }
        }

        private void flushPendingBrackets() {
            if (pendingBracketStart < 0 || abort || isInterrupted()) {
                clearPendingBrackets();
                return;
            }
            int maxLine = shadowed.getLineCount() - 1;
            if (maxLine < 0) {
                clearPendingBrackets();
                return;
            }
            int start = Math.max(0, Math.min(pendingBracketStart, maxLine));
            int end = Math.max(start, Math.min(pendingBracketEnd, maxLine));
            clearPendingBrackets();
            long pos = IntPair.pack(start, 0);
            onAnalysisComplete(shadowed, spans, documentVersion, pos, pos, pos, start, end);
        }

        private static int adjustDeletePos(int pos, int startLine, int endLine, int delta) {
            if (pos > endLine) return pos - delta;
            if (pos > startLine) return startLine + 1;
            return pos;
        }

        private void adjustPendingOnDelete(int startLine, int endLine) {
            int lineCount = shadowed.getLineCount();
            int delta = endLine - startLine;
            if (pendingLine >= 0) {
                int nextStart = adjustDeletePos(pendingLine, startLine, endLine, delta);
                int nextFrontier = adjustDeletePos(pendingFrontier, startLine, endLine, delta);
                if (nextStart >= lineCount) {
                    clearPending();
                } else {
                    pendingLine = nextStart;
                    pendingFrontier = Math.min(Math.max(nextStart, nextFrontier), lineCount - 1);
                }
            }
            if (pendingBracketStart >= 0) {
                if (lineCount == 0) {
                    clearPendingBrackets();
                } else {
                    int bStart = pendingBracketStart > endLine ? pendingBracketStart - delta : Math.min(pendingBracketStart, startLine);
                    int bEnd = pendingBracketEnd > endLine ? pendingBracketEnd - delta : Math.min(pendingBracketEnd, startLine);
                    pendingBracketStart = Math.max(0, Math.min(bStart, lineCount - 1));
                    pendingBracketEnd = Math.max(pendingBracketStart, Math.min(bEnd, lineCount - 1));
                }
            }
        }

        private void adjustPendingOnInsert(int startLine, int endLine) {
            int lineCount = shadowed.getLineCount();
            int delta = endLine - startLine;
            if (pendingLine >= 0) {
                int nextStart = pendingLine > startLine ? pendingLine + delta : (pendingLine == startLine ? endLine + 1 : pendingLine);
                int nextFrontier = pendingFrontier > startLine ? pendingFrontier + delta : (pendingFrontier == startLine ? endLine + 1 : pendingFrontier);
                if (nextStart >= lineCount) {
                    clearPending();
                } else {
                    pendingLine = nextStart;
                    pendingFrontier = Math.min(Math.max(nextStart, nextFrontier), lineCount - 1);
                }
            }
            if (pendingBracketStart >= 0 && delta > 0) {
                if (pendingBracketStart > startLine) pendingBracketStart += delta;
                if (pendingBracketEnd > startLine) pendingBracketEnd += delta;
            }
        }

        private int propagateFrom(int loopStart, S state, Spans.Modifier mdf, int budget) {
            int line = loopStart;
            int lastTokenized = loopStart - 1;
            int remaining = budget;
            boolean converged = false;
            int lineCount = shadowed.getLineCount();
            while (line < lineCount) {
                if (abort || isInterrupted()) {
                    return lastTokenized;
                }
                if (line > loopStart && (remaining <= 0 || !messageQueue.isEmpty())) {
                    break;
                }
                var res = tokenizeLine(shadowed.getLine(line), state, line);
                mdf.setSpansOnLine(line, res.spans != null ? res.spans : generateSpansForLine(res));
                var old = states.set(line, res.clearSpans());
                if (old != null) {
                    onAbandonState(old.state);
                }
                onAddState(res.state);
                lastTokenized = line;
                state = res.state;
                remaining--;
                if (stateEquals(old == null ? null : old.state, res.state)
                        && (pendingLine < 0 || line < pendingLine || line >= pendingFrontier)) {
                    converged = true;
                    break;
                }
                line++;
            }
            if (converged) {
                if (pendingLine >= 0 && loopStart <= pendingLine && line >= pendingFrontier) {
                    clearPending();
                }
            } else if (line >= lineCount) {
                if (pendingLine >= 0 && loopStart <= pendingLine) {
                    clearPending();
                }
            } else {
                if (pendingLine < 0) {
                    pendingLine = line;
                    pendingFrontier = line;
                } else if (loopStart <= pendingLine) {
                    pendingLine = line;
                    pendingFrontier = Math.max(pendingFrontier, line);
                } else {
                    pendingFrontier = Math.max(pendingFrontier, line);
                }
            }
            return lastTokenized;
        }

        private void updateCodeBlocksIfReady() {
            if (pendingLine >= 0 || abort || isInterrupted() || !messageQueue.isEmpty()) {
                return;
            }
            var blocks = computeBlocks(shadowed, delegate);
            if (delegate.isNotCancelled()) {
                styles.blocks = blocks;
                styles.finishBuilding();
                styles.setSuppressSwitch(delegate.suppressSwitch);
            }
        }

        private void resumePending() {
            try {
                if (pendingLine < 0 || abort || isInterrupted() || !messageQueue.isEmpty()) {
                    return;
                }
                int lineCount = shadowed.getLineCount();
                if (pendingLine >= lineCount) {
                    clearPending();
                    flushPendingBrackets();
                    return;
                }
                myRunCount = runCount.get();
                delegate.reset();
                int chunkStart = pendingLine;
                S state = chunkStart == 0 ? getInitialState() : states.get(chunkStart - 1).state;
                int chunkEnd = propagateFrom(chunkStart, state, spans.modify(), RESUME_CHUNK_LINES);
                if (chunkEnd >= chunkStart) {
                    recordPendingBracketRange(chunkStart, chunkEnd);
                }
                if (pendingLine < 0 && !abort && !isInterrupted()) {
                    flushPendingBrackets();
                    updateCodeBlocksIfReady();
                }
                if (!abort && !isInterrupted() && chunkEnd >= chunkStart) {
                    sendUpdate(styles, chunkStart, chunkEnd);
                }
            } catch (Exception e) {
                Log.w("AsyncAnalysis", "Thread " + Thread.currentThread().getName() + " failed", e);
                clearPending();
                clearPendingBrackets();
            }
        }

        private void initialize() {
            clearPending();
            clearPendingBrackets();
            styles = new Styles(spans = new LockedSpans());
            S state = getInitialState();
            var mdf = spans.modify();
            for (int i = 0; i < shadowed.getLineCount() && !abort && !isInterrupted(); i++) {
                var line = shadowed.getLine(i);
                var result = tokenizeLine(line, state, i);
                state = result.state;
                var spans = result.spans != null ? result.spans : generateSpansForLine(result);
                states.add(result.clearSpans());
                onAddState(result.state);
                mdf.addLineAt(i, spans);
                if (isUpdateStylesDuringAnalysis() && i > 0 && i % 1000 == 0 && !abort) {
                    var tmpStyles = new Styles();
                    tmpStyles.spans = styles.spans;
                    sendNewStyles(tmpStyles);
                }
            }
            styles.blocks = computeBlocks(shadowed, delegate);
            styles.setSuppressSwitch(delegate.suppressSwitch);
            styles.finishBuilding();

            if (!abort && !isInterrupted()) {
                onAnalysisComplete(shadowed, spans, documentVersion, -1L, -1L, -1L, 0, Math.max(0, shadowed.getLineCount() - 1));
                sendNewStyles(styles);
            }
        }

        public boolean handleMessage(@NonNull Message msg) {
            try {
                myRunCount = runCount.get();
                delegate.reset();
                switch (msg.what) {
                    case MSG_INIT:
                        shadowed = (Content) msg.obj;
                        if (!abort && !isInterrupted()) {
                            initialize();
                        }
                        break;
                    case MSG_MOD:
                        int updateStart = 0, updateEnd = 0;
                        TextModification mod = null;
                        if (!abort && !isInterrupted()) {
                            mod = (TextModification) msg.obj;
                            documentVersion = mod.documentVersion;
                            int startLine = IntPair.getFirst(mod.start);
                            int endLine = IntPair.getFirst(mod.end);

                            updateStart = startLine;
                            long oldEnd = mod.changedText == null ? mod.end : mod.start;
                            long newEnd = mod.changedText == null ? mod.start : mod.end;
                            if (mod.changedText == null) {
                                shadowed.delete(IntPair.getFirst(mod.start), IntPair.getSecond(mod.start),
                                        IntPair.getFirst(mod.end), IntPair.getSecond(mod.end));
                                adjustPendingOnDelete(startLine, endLine);
                                S state = startLine == 0 ? getInitialState() : states.get(startLine - 1).state;
                                // Remove states
                                if (endLine >= startLine + 1) {
                                    var subList = states.subList(startLine + 1, endLine + 1);
                                    for (LineTokenizeResult<S, T> stLineTokenizeResult : subList) {
                                        onAbandonState(stLineTokenizeResult.state);
                                    }
                                    subList.clear();
                                }
                                var mdf = spans.modify();
                                for (int i = startLine + 1; i <= endLine; i++) {
                                    mdf.deleteLineAt(startLine + 1);
                                }
                                updateEnd = Math.max(startLine, propagateFrom(startLine, state, mdf, INITIAL_EDIT_BUDGET));
                            } else {
                                shadowed.insert(IntPair.getFirst(mod.start), IntPair.getSecond(mod.start), mod.changedText);
                                adjustPendingOnInsert(startLine, endLine);
                                S state = startLine == 0 ? getInitialState() : states.get(startLine - 1).state;
                                int line = startLine;
                                var mdf = styles.spans.modify();
                                // Add Lines
                                while (line <= endLine) {
                                    var res = tokenizeLine(shadowed.getLine(line), state, line);
                                    if (line == startLine) {
                                        mdf.setSpansOnLine(line, res.spans != null ? res.spans : generateSpansForLine(res));
                                        var old = states.set(line, res.clearSpans());
                                        if (old != null) {
                                            onAbandonState(old.state);
                                        }
                                    } else {
                                        mdf.addLineAt(line, res.spans != null ? res.spans : generateSpansForLine(res));
                                        states.add(line, res.clearSpans());
                                    }
                                    onAddState(res.state);
                                    state = res.state;
                                    line++;
                                }
                                updateEnd = Math.max(endLine, propagateFrom(line, state, mdf, INITIAL_EDIT_BUDGET));
                            }
                            if (!abort && !isInterrupted()) {
                                int finalEnd = Math.min(updateEnd, Math.max(0, shadowed.getLineCount() - 1));
                                onAnalysisComplete(shadowed, spans, documentVersion, mod.start, oldEnd, newEnd,
                                        updateStart, finalEnd);
                                if (pendingLine < 0 && pendingBracketStart >= 0) {
                                    flushPendingBrackets();
                                }
                            }
                        }
                        updateCodeBlocksIfReady();
                        if (!abort) {
                            sendUpdate(styles, updateStart, updateEnd);
                        }
                        break;
                }
                return true;
            } catch (Exception e) {
                Log.w("AsyncAnalysis", "Thread " + Thread.currentThread().getName() + " failed", e);
            }
            return false;
        }

        @Override
        public void run() {
            try {
                while (!abort && !isInterrupted()) {
                    var msg = pendingLine >= 0 ? messageQueue.poll() : messageQueue.take();
                    if (msg != null) {
                        if (!handleMessage(msg)) {
                            break;
                        }
                        msg.recycle();
                    } else if (pendingLine >= 0) {
                        resumePending();
                    }
                }
            } catch (InterruptedException e) {
                // ignored
            } finally {
                if (useShallowCopy && shadowed != null) {
                    shadowed.release();
                }
            }
        }
    }


    public interface ReceiverConsumer {

        void accept(@NonNull StyleReceiver receiver);

    }


}
