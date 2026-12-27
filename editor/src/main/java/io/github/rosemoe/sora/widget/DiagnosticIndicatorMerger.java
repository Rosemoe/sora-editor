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
package io.github.rosemoe.sora.widget;

import androidx.annotation.NonNull;

import java.util.Arrays;
import java.util.List;

import io.github.rosemoe.sora.lang.diagnostic.DiagnosticRegion;

/**
 * Turns possibly overlapping diagnostic regions into regions that do not overlap, so that each
 * part of the text gets at most one diagnostic indicator.
 * <p>
 * Where several regions cover the same text, the highest severity wins. Empty regions
 * ({@code startIndex == endIndex}) are kept as point regions, one per index, and are dropped when
 * a non-empty region of the same or higher severity covers them. Only the severities from
 * {@link DiagnosticRegion#SEVERITY_TYPO} to {@link DiagnosticRegion#SEVERITY_ERROR} are taken
 * into account, since other values have no indicator color.
 * <p>
 * Buffers are kept between calls, so merging on every frame does not allocate once the buffers
 * are large enough. Not thread-safe: use one instance per renderer, on the drawing thread.
 */
final class DiagnosticIndicatorMerger {

    private static final int MIN_SEVERITY = DiagnosticRegion.SEVERITY_TYPO;
    private static final int MAX_SEVERITY = DiagnosticRegion.SEVERITY_ERROR;
    /**
     * Low bits of an event key: the severity, plus one bit telling whether the event is a start
     */
    private static final int KEY_SHIFT = 3;
    private static final long KEY_START_FLAG = 4;
    private static final long KEY_SEVERITY_MASK = 3;

    private final int[] activeCount = new int[MAX_SEVERITY + 1];
    private long[] events = new long[16];
    private long[] points = new long[8];
    private int[] starts = new int[8];
    private int[] ends = new int[8];
    private short[] severities = new short[8];
    private int size;

    /**
     * Merge the given regions, replacing the previous result.
     *
     * @param regions Source regions. The list and its regions are not modified.
     */
    void merge(@NonNull List<DiagnosticRegion> regions) {
        size = 0;
        int count = regions.size();
        if (count == 0) {
            return;
        }
        if (events.length < count * 2) {
            events = new long[Math.max(count * 2, events.length * 2)];
        }
        if (points.length < count) {
            points = new long[Math.max(count, points.length * 2)];
        }
        int eventCount = 0;
        int pointCount = 0;
        for (int i = 0; i < count; i++) {
            var region = regions.get(i);
            // Read each field once, so that a region shifted by text edits meanwhile stays consistent
            int start = Math.max(0, region.startIndex);
            int end = region.endIndex;
            int severity = region.severity;
            if (severity < MIN_SEVERITY || severity > MAX_SEVERITY || end < start) {
                continue;
            }
            if (start == end) {
                points[pointCount++] = ((long) start << KEY_SHIFT) | severity;
            } else {
                events[eventCount++] = ((long) start << KEY_SHIFT) | KEY_START_FLAG | severity;
                events[eventCount++] = ((long) end << KEY_SHIFT) | severity;
            }
        }
        mergeRanges(eventCount);
        mergePoints(pointCount);
    }

    private void mergeRanges(int eventCount) {
        Arrays.sort(events, 0, eventCount);
        Arrays.fill(activeCount, 0);
        int i = 0;
        while (i < eventCount) {
            int position = (int) (events[i] >> KEY_SHIFT);
            // Apply every event at this position before looking at the result
            while (i < eventCount && (int) (events[i] >> KEY_SHIFT) == position) {
                var key = events[i];
                activeCount[(int) (key & KEY_SEVERITY_MASK)] += (key & KEY_START_FLAG) != 0 ? 1 : -1;
                i++;
            }
            if (i == eventCount) {
                break;
            }
            int next = (int) (events[i] >> KEY_SHIFT);
            int severity = 0;
            for (int s = MAX_SEVERITY; s >= MIN_SEVERITY; s--) {
                if (activeCount[s] > 0) {
                    severity = s;
                    break;
                }
            }
            if (severity == 0) {
                continue;
            }
            if (size > 0 && ends[size - 1] == position && severities[size - 1] == severity) {
                ends[size - 1] = next;
            } else {
                add(position, next, severity);
            }
        }
    }

    private void mergePoints(int pointCount) {
        if (pointCount == 0) {
            return;
        }
        int rangeCount = size;
        // Sorted by index, then severity, so the last key of each index has the highest severity
        Arrays.sort(points, 0, pointCount);
        for (int i = 0; i < pointCount; i++) {
            int index = (int) (points[i] >> KEY_SHIFT);
            if (i + 1 < pointCount && (int) (points[i + 1] >> KEY_SHIFT) == index) {
                continue;
            }
            int severity = (int) (points[i] & KEY_SEVERITY_MASK);
            int covering = findRangeContaining(index, rangeCount);
            if (covering >= 0 && severities[covering] >= severity) {
                continue;
            }
            add(index, index, severity);
        }
    }

    /**
     * Binary search in the merged ranges, which are sorted and do not overlap
     */
    private int findRangeContaining(int index, int rangeCount) {
        int low = 0, high = rangeCount - 1;
        while (low <= high) {
            int mid = (low + high) >>> 1;
            if (ends[mid] <= index) {
                low = mid + 1;
            } else if (starts[mid] > index) {
                high = mid - 1;
            } else {
                return mid;
            }
        }
        return -1;
    }

    private void add(int start, int end, int severity) {
        if (size == starts.length) {
            int newLength = size * 2;
            starts = Arrays.copyOf(starts, newLength);
            ends = Arrays.copyOf(ends, newLength);
            severities = Arrays.copyOf(severities, newLength);
        }
        starts[size] = start;
        ends[size] = end;
        severities[size] = (short) severity;
        size++;
    }

    /**
     * Count of merged regions. Non-empty regions come first, sorted by start index, followed by
     * the point regions, sorted by index.
     */
    int size() {
        return size;
    }

    int getStart(int i) {
        return starts[i];
    }

    int getEnd(int i) {
        return ends[i];
    }

    short getSeverity(int i) {
        return severities[i];
    }

    void clear() {
        size = 0;
    }
}
