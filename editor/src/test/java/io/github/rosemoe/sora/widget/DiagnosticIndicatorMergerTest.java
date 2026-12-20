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

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Random;

import io.github.rosemoe.sora.lang.diagnostic.DiagnosticRegion;

public class DiagnosticIndicatorMergerTest {

    private static DiagnosticRegion region(int start, int end, int severity) {
        return new DiagnosticRegion(start, end, (short) severity);
    }

    private static String describe(DiagnosticIndicatorMerger merger) {
        var sb = new StringBuilder();
        for (int i = 0; i < merger.size(); i++) {
            if (i > 0) {
                sb.append(' ');
            }
            sb.append('[').append(merger.getStart(i)).append(',').append(merger.getEnd(i))
                    .append("):").append(merger.getSeverity(i));
        }
        return sb.toString();
    }

    private static String merge(DiagnosticRegion... regions) {
        var merger = new DiagnosticIndicatorMerger();
        merger.merge(Arrays.asList(regions));
        return describe(merger);
    }

    @Test
    public void emptyInput() {
        assertEquals("", merge());
    }

    @Test
    public void sameRangeKeepsHighestSeverity() {
        assertEquals("[2,5):3", merge(region(2, 5, 2), region(2, 5, 3), region(2, 5, 1)));
    }

    @Test
    public void partialOverlapIsSplit() {
        assertEquals("[0,3):2 [3,6):3 [6,8):2", merge(region(0, 8, 2), region(3, 6, 3)));
        assertEquals("[0,4):1 [4,10):3", merge(region(0, 6, 1), region(4, 10, 3)));
        // A weaker region inside a stronger one disappears
        assertEquals("[0,8):3", merge(region(0, 8, 3), region(3, 6, 1)));
    }

    @Test
    public void adjacentPartsWithSameSeverityAreJoined() {
        assertEquals("[0,10):3", merge(region(0, 5, 3), region(5, 10, 3), region(2, 8, 1)));
    }

    @Test
    public void disjointRegionsAreKeptInOrder() {
        assertEquals("[0,2):1 [5,7):2", merge(region(5, 7, 2), region(0, 2, 1)));
    }

    @Test
    public void severitiesWithoutColorAreIgnored() {
        assertEquals("[3,4):2", merge(region(0, 10, 0), region(3, 4, 2), region(1, 9, 7), region(2, 8, -1)));
    }

    @Test
    public void invalidRangesAreIgnored() {
        assertEquals("[0,3):2", merge(region(5, 4, 3), region(-2, 3, 2)));
    }

    @Test
    public void emptyRegions() {
        // Covered by a region of the same or higher severity: dropped
        assertEquals("[0,5):3", merge(region(0, 5, 3), region(2, 2, 2)));
        assertEquals("[0,5):2", merge(region(0, 5, 2), region(2, 2, 2)));
        // Covered by a weaker region: kept, after the ranges
        assertEquals("[0,5):1 [2,2):3", merge(region(0, 5, 1), region(2, 2, 3)));
        // Several at the same index: only the highest is kept
        assertEquals("[4,4):3", merge(region(4, 4, 1), region(4, 4, 3), region(4, 4, 2)));
        // At the end of a range, which does not contain its end: kept
        assertEquals("[0,5):3 [5,5):1", merge(region(0, 5, 3), region(5, 5, 1)));
    }

    @Test
    public void reuseReplacesPreviousResult() {
        var merger = new DiagnosticIndicatorMerger();
        var many = new ArrayList<DiagnosticRegion>();
        for (int i = 0; i < 100; i++) {
            many.add(region(i * 3, i * 3 + 2, 1 + i % 3));
            many.add(region(i * 3 + 2, i * 3 + 2, 3));
        }
        merger.merge(many);
        assertEquals(200, merger.size());
        merger.merge(List.of(region(1, 2, 2)));
        assertEquals("[1,2):2", describe(merger));
        merger.clear();
        assertEquals(0, merger.size());
    }

    @Test
    public void sourceRegionsAreNotModified() {
        var a = region(0, 8, 2);
        var b = region(3, 6, 3);
        var merger = new DiagnosticIndicatorMerger();
        merger.merge(List.of(a, b));
        assertEquals(0, a.startIndex);
        assertEquals(8, a.endIndex);
        assertEquals(2, a.severity);
        assertEquals(3, b.startIndex);
        assertEquals(6, b.endIndex);
    }

    @Test
    public void randomRegionsMatchBruteForce() {
        var random = new Random(911);
        var merger = new DiagnosticIndicatorMerger();
        final int length = 60;
        for (int round = 0; round < 5000; round++) {
            var regions = new ArrayList<DiagnosticRegion>();
            int count = random.nextInt(10);
            for (int i = 0; i < count; i++) {
                int a = random.nextInt(40);
                int b = a + (random.nextInt(4) == 0 ? 0 : random.nextInt(15));
                regions.add(region(a, b, random.nextInt(5)));
            }
            merger.merge(regions);
            // Expected severity for each character and for each empty region index
            int[] expected = new int[length];
            int[] expectedPoint = new int[length];
            for (var r : regions) {
                if (r.severity < 1 || r.severity > 3) {
                    continue;
                }
                if (r.startIndex == r.endIndex) {
                    expectedPoint[r.startIndex] = Math.max(expectedPoint[r.startIndex], r.severity);
                }
                for (int i = r.startIndex; i < r.endIndex; i++) {
                    expected[i] = Math.max(expected[i], r.severity);
                }
            }
            int[] actual = new int[length];
            int[] actualPoint = new int[length];
            int previousEnd = Integer.MIN_VALUE;
            int previousSeverity = -1;
            boolean inPoints = false;
            int previousPoint = Integer.MIN_VALUE;
            for (int k = 0; k < merger.size(); k++) {
                int s = merger.getStart(k), e = merger.getEnd(k), sev = merger.getSeverity(k);
                assertTrue(sev >= 1 && sev <= 3);
                if (s == e) {
                    inPoints = true;
                    assertTrue("points sorted and unique", s > previousPoint);
                    previousPoint = s;
                    actualPoint[s] = sev;
                    continue;
                }
                assertTrue("ranges come before points", !inPoints);
                assertTrue("ranges sorted and not overlapping", s >= previousEnd);
                assertTrue("same-severity neighbors are joined", s > previousEnd || sev != previousSeverity);
                previousEnd = e;
                previousSeverity = sev;
                for (int i = s; i < e; i++) {
                    actual[i] = sev;
                }
            }
            for (int i = 0; i < length; i++) {
                assertEquals("severity at " + i, expected[i], actual[i]);
                int point = expectedPoint[i] > expected[i] ? expectedPoint[i] : 0;
                assertEquals("point at " + i, point, actualPoint[i]);
            }
        }
    }
}
