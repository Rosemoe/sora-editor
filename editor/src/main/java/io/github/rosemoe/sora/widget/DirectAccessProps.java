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

import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.ExtractedTextRequest;
import android.widget.OverScroller;

import androidx.annotation.FloatRange;
import androidx.annotation.IntRange;
import androidx.annotation.NonNull;

import java.io.Serializable;

import io.github.rosemoe.sora.annotations.Experimental;
import io.github.rosemoe.sora.annotations.InvalidateRequired;
import io.github.rosemoe.sora.widget.minimap.MinimapConfig;

/**
 * Direct-access properties.
 * <p>
 * This object saves some feature settings of editor. These features are not accessed unless the user
 * does something that requires to check the state of the feature. So we save them here by public fields
 * so that you can modify them easily and do not have to call so many methods.
 */
public class DirectAccessProps implements Serializable {

    /**
     * Rendering behavior for {@link #cursorLineBgOverlapBehavior}.
     * <p>
     * If the cursor line has a custom background set, then draw the cursor line background on top
     * of the custom background. For backwards compatibility, this is the default behavior.
     */
    public static final int CURSOR_LINE_BG_OVERLAP_CUSTOM = 0;

    /**
     * Rendering behavior for {@link #cursorLineBgOverlapBehavior}.
     * <p>
     * If the cursor line has a custom background set, then don't draw the cursor line background.
     */
    public static final int CURSOR_LINE_BG_OVERLAP_CURSOR = 1;

    /**
     * Rendering behavior for {@link #cursorLineBgOverlapBehavior}.
     * <p>
     * If the cursor line has a custom background set, then draw the cursor line background on top
     * of the custom background, but make the cursor line background partly transparent so that both
     * background colors are visible.
     */
    public static final int CURSOR_LINE_BG_OVERLAP_MIXED = 2;

    /**
     * The default rendering behavior for {@link #cursorLineBgOverlapBehavior}.
     */
    public static final int CURSOR_LINE_BG_OVERLAP_DEFAULT = CURSOR_LINE_BG_OVERLAP_CUSTOM;

    /**
     * Define symbol pairs for any language,
     * Override language settings.
     */
    @NonNull
    public final SymbolPairMatch overrideSymbolPairs = new SymbolPairMatch();
    /**
     * If set to be true, the editor will delete the whole line if the current line is empty (only tabs or spaces)
     * when the users press the DELETE key.
     * <p>
     * Default value is {@code true}
     */
    public boolean deleteEmptyLineFast = true;
    /**
     * Delete multiple spaces at a time when the user press the DELETE key.
     * This only takes effect when selection is in leading spaces.
     * <p>
     * Default Value: {@code 1}  -> The editor will always delete only 1 space.
     * Special Value: {@code -1} -> Follow tab size
     */
    public int deleteMultiSpaces = 1;
    /**
     * Set to {@code false} if you don't want the editor to go fullscreen on devices with smaller screen size.
     * Otherwise, set to {@code true}
     * <p>
     * Default value is {@code false}
     */
    public boolean allowFullscreen = false;
    /**
     * Control whether auto-completes for symbol pairs.
     * <p>
     * Such as automatically adding a ')' when '(' is entered
     */
    public boolean symbolPairAutoCompletion = true;
    /**
     * Show auto-completion even when there is composing text set by the IME in editor.
     * <p>
     * Note: composing text is usually a small piece of text you are typing. It is displayed with an
     * underline in editor.
     * This is useful when the user uses an input method that does not support the attitude {@link EditorInfo#TYPE_TEXT_FLAG_NO_SUGGESTIONS}.
     * When this switch is set to false, the editor will not provide auto-completion
     * when there is any composing text in editor.
     */
    public boolean autoCompletionOnComposing = true;
    /**
     * Set whether auto indent should be executed when user enters
     * a NEWLINE.
     * <p>
     * Enabling this will automatically copy the leading spaces on this line to the new line.
     */
    public boolean autoIndent = true;
    /**
     * Disallow suggestions from keyboard forcibly by preventing
     * {@link android.view.inputmethod.InputConnection#setComposingText(CharSequence, int)} and
     * {@link android.view.inputmethod.InputConnection#setComposingRegion(int, int)} taking effects.
     * <p>
     * This may not be always good for all IMEs, as keyboards' strategy varies.
     * <p>
     * Update: this will cause input connection to be negative and forcibly reject composing texts by
     * restarting inputs.
     */
    public boolean disallowSuggestions = false;

    /**
     * Max text length that can be extracted by {@link android.view.inputmethod.InputConnection#getExtractedText(ExtractedTextRequest, int)}
     * and other methods related to text content.
     * <p>
     * Usually you need to make it big enough so that the IME does it work for its symbol pair match (at least
     * some Chinese keyboards need it).
     * Text exceeds the limit will be cut, but editor will make sure the selection region is in the extracted text.
     * Some IMEs ignore the {@link android.view.inputmethod.ExtractedText#startOffset} and if the length exceeds this
     * limit, they may not work properly.
     * <p>
     * Set it to 0 to send no text to IME.
     */
    @IntRange(from = 0)
    public int maxIPCTextLength = 32768;

    /**
     * Max text length for accessibility node info. The text is packed into an
     * {@link android.os.Parcel} and transferred to accessibility services.
     * <p>
     * By default, we use the PARCEL_SAFE_TEXT_LENGTH value (100K) in {@link android.text.TextUtils}.
     * <p>
     * If set to {@code 0}, the editor will not send any text related information to accessibility services.
     */
    @IntRange(from = 0)
    public int maxAccessibilityTextLength = 100000;

    /**
     * Whether over scroll is permitted.
     * When over scroll is enabled, the user will be able to scroll out of displaying
     * bounds if the user scroll fast enough.
     * This is implemented by {@link OverScroller#fling(int, int, int, int, int, int, int, int, int, int)}
     */
    public boolean overScrollEnabled = false;

    /**
     * Allow fling scroll
     */
    public boolean scrollFling = true;

    /**
     * Duration in milliseconds for smooth scrolling animations triggered by the editor.
     * Controls how long programmatic scrolls take to reach their destination.
     * Default value is {@code 250}.
     */
    @IntRange(from = 0)
    public int scrollAnimationDurationMs = 250;

    /**
     * If the two completion requests are sent within this time, the completion will not
     * show.
     */
    public long cancelCompletionNs = 70 * 1000000;

    /**
     * Whether the editor should adjust its scroll position to make selection visible when its
     * layout height decreases.
     */
    public boolean adjustToSelectionOnResize = true;

    /**
     * Show scroll bars even when the scroll is caused by editor's adjustment but not user interaction
     */
    public boolean awareScrollbarWhenAdjust = false;

    /**
     * Wave length of problem indicators.
     * <p>
     * Unit DIP.
     */
    @InvalidateRequired
    @FloatRange(from = 0.0f, fromInclusive = false)
    public float indicatorWaveLength = 18f;

    /**
     * Wave width of problem indicators.
     * <p>
     * Unit DIP.
     */
    @InvalidateRequired
    @FloatRange(from = 0.0f, fromInclusive = false)
    public float indicatorWaveWidth = 0.9f;

    /**
     * Wave amplitude of problem indicators.
     * <p>
     * Unit DIP.
     */
    @InvalidateRequired
    @FloatRange(from = 0.0f, fromInclusive = false)
    public float indicatorWaveAmplitude = 4f;

    /**
     * Compare the text to commit with composing text.
     * <p>
     * See detailed issue: #155
     */
    public boolean trackComposingTextOnCommit = true;

    /**
     * Try to simplify composing text update as a single insertion or deletion.
     * <p>
     * See detailed issue: #357
     */
    public boolean minimizeComposingTextUpdate = true;

    /**
     * Draw side block line when in wordwrap mode
     */
    @InvalidateRequired
    public boolean drawSideBlockLine = true;

    /**
     * Cache RenderNode of long text lines
     * This costs some memory, but improves performance when the line is not too long.
     */
    public boolean cacheRenderNodeForLongLines = false;

    /**
     * Use the ICU library to find range of words on double tap or long press.
     */
    public boolean useICULibToSelectWords = true;

    /**
     * Highlight matching delimiters. This requires language support.
     */
    @InvalidateRequired
    public boolean highlightMatchingDelimiters = true;

    /**
     * Make matching delimiters bold
     */
    @InvalidateRequired
    public boolean boldMatchingDelimiters = true;

    /**
     * Whether the editor will use round rectangle for text background
     */
    @InvalidateRequired
    public boolean enableRoundTextBackground = true;

    /**
     * The text background wraps the actual text, but not the whole line
     */
    @InvalidateRequired
    public boolean textBackgroundWrapTextOnly = false;

    /**
     * The new cursor position when the user exits selecting mode.
     * {@code true} for the current right cursor
     * {@code false} for the current left cursor
     */
    public boolean positionOfCursorWhenExitSelecting = true;

    /**
     * Draw custom line background color (specified by {@link io.github.rosemoe.sora.lang.styling.line.LineBackground})
     * on current line
     */
    @InvalidateRequired
    public boolean drawCustomLineBgOnCurrentLine = false;

    /**
     * The factor of round rectangle, affecting the corner radius of the resulting display
     */
    @InvalidateRequired
    public float roundTextBackgroundFactor = 0.13f;

    /**
     * Specify the icon size factor. result size = row height * sideIconSizeFactor
     */
    @InvalidateRequired
    @FloatRange(from = 0.0f, to = 1.0f)
    public float sideIconSizeFactor = 0.7f;

    /**
     * Specify the shared padding around side icons, including custom action icons.
     * This value is retained for compatibility and is added to both side-specific paddings.
     */
    @InvalidateRequired
    @FloatRange(from = -1.0f, to = 1.0f)
    public float sideIconPadding = 0f;

    /**
     * Specify the start padding before side icons, including custom action icons.
     */
    @InvalidateRequired
    @FloatRange(from = -1.0f, to = 1.0f)
    public float sideIconStartPadding = 0f;

    /**
     * Specify the end padding after side icons, including custom action icons.
     */
    @InvalidateRequired
    @FloatRange(from = -1.0f, to = 1.0f)
    public float sideIconEndPadding = 0f;

    /**
     * Specify the marker text size factor, such as line-break markers.
     * not available for setting now
     */
    @InvalidateRequired
    @FloatRange(from = 0.0f, to = 1.0f)
    public final float miniMarkerSizeFactor = 0.5f;

    /**
     * Specify the code folding icon size factor of {@link #FOLD_STYLE_ICON}.
     * result box size = row height * foldIconSizeFactor; the strip adds
     * {@link #foldIndicatorPadding} as start clearance around it.
     *
     * @see CodeEditor#measureFoldIndicatorWidth()
     */
    @InvalidateRequired
    @FloatRange(from = 0.0f, to = 1.0f)
    public float foldIconSizeFactor = 0.77f;

    /**
     * Specify the code folding mark size factor of {@link #FOLD_STYLE_MARK}.
     * result box size = row height * foldMarkSizeFactor
     *
     * @see CodeEditor#measureFoldIndicatorWidth()
     */
    @InvalidateRequired
    @FloatRange(from = 0.0f, to = 1.0f)
    public float foldMarkSizeFactor = 0.55f;

    /**
     * Opacity of the chevron icons of {@link #FOLD_STYLE_ICON}, from 0f (invisible)
     * to 1f (fully opaque). Only affects the icon style.
     */
    @InvalidateRequired
    @FloatRange(from = 0.0f, to = 1.0f)
    public float foldIconAlpha = 1f;

    /**
     * Specify the start padding of the fold indicator column. Negative values move the
     * fold mark towards the preceding side icon or line number column.
     * Result column width = row height * (size factor of the active style +
     * foldIndicatorPadding).
     *
     * @see CodeEditor#measureFoldIndicatorWidth()
     */
    @InvalidateRequired
    @FloatRange(from = -1.0f, to = 1.0f)
    public float foldIndicatorPadding = 0.25f;

    /**
     * Fold mark style drawn in the fold indicator strip:
     * {@link #FOLD_STYLE_MARK} draws the house-shaped pentagon marks, the legacy style
     * Android Studio used a few years ago, {@link #FOLD_STYLE_ICON} draws the xml chevron
     * arrows of current Android Studio versions, the default.
     *
     * @see CodeEditor#measureFoldIndicatorWidth()
     */
    @InvalidateRequired
    public int foldIndicatorStyle = FOLD_STYLE_ICON;

    /**
     * Fold marks drawn as house-shaped pentagon marks, the legacy style
     */
    public static final int FOLD_STYLE_MARK = 0;

    /**
     * Fold marks drawn as the xml chevron arrow icons, the default style
     */
    public static final int FOLD_STYLE_ICON = 1;

    /**
     * Whether to draw the fold stroke (the divider at the end of the line numbers
     * that the {@link #FOLD_STYLE_MARK} pentagons straddle). When false the marks
     * are drawn without the stroke. Only affects the mark style.
     *
     * @see CodeEditor#measureFoldIndicatorWidth()
     */
    @InvalidateRequired
    public boolean foldStrokeEnabled = true;

    /**
     * Whether the fold stroke of {@link #FOLD_STYLE_MARK} stops at the bottom of the
     * last line of the document, instead of running over the empty space below the
     * code. Only affects the mark style; the default keeps the full-height stroke.
     */
    @InvalidateRequired
    public boolean foldStrokeEndsAtContent = false;

    /**
     * Specify the breakpoint indicator size factor.
     * result size = row height * breakpointIndicatorSizeFactor
     *
     * @see CodeEditor#measureBreakpointIndicatorWidth()
     */
    @InvalidateRequired
    @FloatRange(from = 0.0f, to = 1.0f)
    public float breakpointIndicatorSizeFactor = 0.7f;

    /**
     * Specify the internal padding around breakpoint markers.
     *
     * @see CodeEditor#measureBreakpointIndicatorWidth()
     */
    @InvalidateRequired
    @FloatRange(from = 0.0f, to = 1.0f)
    public float breakpointIndicatorPadding = 0.1f;

    /**
     * Specify the start padding before breakpoint markers. Negative values move the markers
     * towards the edge of the editor.
     */
    @InvalidateRequired
    @FloatRange(from = -1.0f, to = 1.0f)
    public float breakpointIndicatorStartPadding = 0f;

    /**
     * Specify the end padding after breakpoint markers. Negative values move the markers
     * towards the line number column.
     */
    @InvalidateRequired
    @FloatRange(from = -1.0f, to = 1.0f)
    public float breakpointIndicatorEndPadding = 0f;


    /**
     * Specify the text size factor for function characters
     * not available for setting now
     */
    @InvalidateRequired
    @FloatRange(from = 0.0f, to = 1.0f)
    public final float functionCharacterSizeFactor = 0.85f;

    /**
     * Specify editor behavior when line number is clicked.
     *
     * @see #LN_ACTION_NOTHING
     * @see #LN_ACTION_SELECT_LINE
     * @see #LN_ACTION_PLACE_SELECTION_HOME
     */
    public int actionWhenLineNumberClicked = LN_ACTION_PLACE_SELECTION_HOME;
    /**
     * Do nothing
     */
    public final static int LN_ACTION_NOTHING = 0;
    /**
     * Select the whole line
     */
    public final static int LN_ACTION_SELECT_LINE = 1;
    /**
     * Set selection to line start
     */
    public final static int LN_ACTION_PLACE_SELECTION_HOME = 2;

    /**
     * Format pasted text (when text is pasted by {@link CodeEditor#pasteText()})
     */
    public boolean formatPastedText = false;

    /**
     * Use enhanced function of home and end. When it is enabled, clicking home will place
     * the selection to actually text start on the line if the selection is currently at the start
     * of line. End works in similar way, too.
     */
    public boolean enhancedHomeAndEnd = true;

    /**
     * Show hard wrap marker near the column. (a reminder for starting a new line)
     * Use 0 or negative number for no marker
     */
    @InvalidateRequired
    public int hardwrapColumn = 0;

    /**
     * Select words even if some texts are already selected when the editor is
     * long-pressed.
     * If true, new text under the new long-press will be selected. Otherwise, the old text is kept
     * selected.
     */
    public boolean reselectOnLongPress = true;

    /**
     * Enable drag-select after a long-press. When true (default), the editor suppresses selection
     * handles during the drag gesture and lets the magnifier follow the finger until the drag
     * completes.
     */
    public boolean dragSelectAfterLongPress = true;

    /**
     * Show selection above selection handle when text is selected
     */
    @InvalidateRequired
    public boolean showSelectionWhenSelected = false;

    /**
     * Limit length for copying text to clipboard. When the length of copying text exceeded the limit,
     * copying is aborted and a toast tip is shown to notify user that the action is failed.
     * <p>
     * Default size is 512*1024 Java characters, which is 1MB in UTF-16 encoding
     */
    public int clipboardTextLengthLimit = 512 * 1024;

    /**
     * Scrolling speed multiplier when ALT key is pressed (for mouse wheel only).
     * <p>
     * 5.0f by default
     */
    @FloatRange(from = 1f)
    public float fastScrollSensitivity = 5f;

    /**
     * Enable/disable sticky scroll mode
     */
    @InvalidateRequired
    public boolean stickyScroll = false;

    /**
     * Control the count of lines that can be stuck to the top of the editor
     */
    @IntRange(from = 1)
    @InvalidateRequired
    public int stickyScrollMaxLines = 3;

    /**
     * Prefer inner scopes if true.
     * When set to false, editor abandons inner scopes if {@link #stickyScrollMaxLines} is exceeded.
     * When set to true, editor push the top stuck line out to show the new scope
     * if {@link #stickyScrollMaxLines} is exceeded.
     */
    @InvalidateRequired
    public boolean stickyScrollPreferInnerScope = false;

    /**
     * Hide partially or all of the stuck lines when text is selected
     */
    @InvalidateRequired
    public boolean stickyScrollAutoCollapse = true;

    /**
     * Fling scroll in single direction (vertical or horizontal)
     */
    public boolean singleDirectionFling = true;

    /**
     * Dragging scroll in single direction (vertical or horizontal)
     */
    public boolean singleDirectionDragging = true;

    /**
     * Report cursor anchor info to system.
     * <p>
     * Enable this if the IME needs to get the position of cursor on screen. For example, the
     * IME dialog follows our insert marker (selection).
     */
    public boolean reportCursorAnchor = true;

    /**
     * Place selection on previous line after cutting line
     */
    public boolean placeSelOnPreviousLineAfterCut = false;

    /**
     * Enable mouse mode if a mouse is currently hovering in editor
     */
    public final static int MOUSE_MODE_AUTO = 0;

    /**
     * Always use mouse mode
     */
    public final static int MOUSE_MODE_ALWAYS = 1;

    /**
     * Do not use mouse mode
     */
    public final static int MOUSE_MODE_NEVER = 2;

    /**
     * When to enable mouse mode. This affects editor windows and selection handles.
     *
     * @see #MOUSE_MODE_AUTO
     * @see #MOUSE_MODE_ALWAYS
     * @see #MOUSE_MODE_NEVER
     */
    public int mouseMode = MOUSE_MODE_AUTO;

    /**
     * Try to show context menu for mouse
     */
    public boolean mouseContextMenu = true;

    /**
     * Always show scrollbars when the editor is in mouse mode
     */
    public boolean mouseModeAlwaysShowScrollbars = true;

    /**
     * Adjust scrolling speed in mouse wheel scrolling
     */
    public float mouseWheelScrollFactor = 1.2f;

    /**
     * Disable {@link android.view.inputmethod.InputConnection#getExtractedText(ExtractedTextRequest, int)}
     * for IME
     */
    public boolean disableTextExtracting = false;

    /**
     * Specifies the cursor line background rendering behavior when the cursor is at a line which
     * also has a custom line background set.
     */
    @InvalidateRequired
    public int cursorLineBgOverlapBehavior = CURSOR_LINE_BG_OVERLAP_DEFAULT;

    /**
     * If {@code true}, Home and End shortcuts will be based on visual lines (editor rows)
     * instead of physical lines.
     */
    public boolean rowBasedHomeEnd = true;

    /**
     * Check thread when the text in editor is changed. Note that the text should be modified from
     * UI thread only, because the editor need to update itself in UI thread.
     * <p>
     * You may set it to {@code true} for debugging purpose to detect possible violations
     */
    @Experimental
    public boolean checkModificationThread = false;

    /**
     * Show direction indicator on selection for bidirectional text.
     */
    @InvalidateRequired
    public boolean showBidiDirectionIndicator = true;

    /**
     * Show divider line
     *
     * @see #stickyLineIndicator
     */
    public final static int STICKY_LINE_INDICATOR_LINE = 1;

    /**
     * Show shadow
     *
     * @see #stickyLineIndicator
     */
    public final static int STICKY_LINE_INDICATOR_SHADOW = 1;


    /**
     * How to show the sticky line divider
     *
     * @see #STICKY_LINE_INDICATOR_LINE
     * @see #STICKY_LINE_INDICATOR_SHADOW
     */
    @InvalidateRequired
    public int stickyLineIndicator = STICKY_LINE_INDICATOR_LINE | STICKY_LINE_INDICATOR_SHADOW;

    /**
     * The completion window will automatically move selection to first item if physical
     * keyboard is connected when it is going to show up.
     */
    public boolean moveSelectionToFirstForKeyboard = true;

    /**
     * Select the first completion item on enter for software keyboard
     */
    public boolean selectCompletionItemOnEnterForSoftKbd = true;

    /**
     * Show minimap for content
     */
    @Experimental
    @InvalidateRequired
    public boolean showMinimap = false;

    /**
     * Minimap config
     */
    @Experimental
    @InvalidateRequired
    @NonNull
    public MinimapConfig minimapConfig = MinimapConfig.Companion.getDefaultConfig();

    /**
     * Number of rows to keep between a position made visible by
     * {@link CodeEditor#ensurePositionVisible(int, int, boolean)} and the bottom edge of the
     * editor.
     * <p>
     * The default value is {@code 1}.
     */
    @IntRange(from = 0)
    public int bottomCursorMarginRows = 1;

}
