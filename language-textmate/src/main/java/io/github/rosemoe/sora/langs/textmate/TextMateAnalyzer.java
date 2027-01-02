/*
 *    sora-editor - the awesome code editor for Android
 *    https://github.com/Rosemoe/sora-editor
 *    Copyright (C) 2020-2026  Rosemoe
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
package io.github.rosemoe.sora.langs.textmate;

import android.annotation.SuppressLint;
import android.os.Bundle;

import androidx.annotation.NonNull;

import org.eclipse.tm4e.languageconfiguration.internal.model.LanguageConfiguration;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;

import dev.textmate.grammar.EncodedTokenAttributes;
import dev.textmate.grammar.Grammar;
import dev.textmate.grammar.StandardTokenType;
import dev.textmate.grammar.TokenMetadataConfig;
import dev.textmate.regex.MatchResult;
import dev.textmate.regex.OnigScanner;
import dev.textmate.theme.FontStyle;
import io.github.rosemoe.sora.lang.analysis.AsyncIncrementalAnalyzeManager;
import io.github.rosemoe.sora.lang.brackets.BracketsProvider;
import io.github.rosemoe.sora.lang.brackets.OnlineBracketsMatcher;
import io.github.rosemoe.sora.lang.completion.IdentifierAutoComplete;
import io.github.rosemoe.sora.lang.styling.CodeBlock;
import io.github.rosemoe.sora.lang.styling.Span;
import io.github.rosemoe.sora.lang.styling.SpanFactory;
import io.github.rosemoe.sora.lang.styling.TextStyle;
import io.github.rosemoe.sora.langs.textmate.folding.FoldingHelper;
import io.github.rosemoe.sora.langs.textmate.folding.IndentRange;
import io.github.rosemoe.sora.langs.textmate.onig.TextMateOnigLib;
import io.github.rosemoe.sora.langs.textmate.registry.GrammarRegistry;
import io.github.rosemoe.sora.langs.textmate.registry.ThemeRegistry;
import io.github.rosemoe.sora.langs.textmate.registry.model.ThemeModel;
import io.github.rosemoe.sora.langs.textmate.utils.ColorUtils;
import io.github.rosemoe.sora.text.Content;
import io.github.rosemoe.sora.text.ContentLine;
import io.github.rosemoe.sora.text.ContentReference;
import io.github.rosemoe.sora.util.MyCharacter;
import io.github.rosemoe.sora.widget.schemes.EditorColorScheme;

public class TextMateAnalyzer extends AsyncIncrementalAnalyzeManager<MyState, Span> implements FoldingHelper, ThemeRegistry.ThemeChangeListener {

    private final Grammar grammar;
    private volatile TokenMetadataConfig metadataConfig;
    private final TextMateLanguage language;
    private final LanguageConfiguration configuration;

    private final ThemeRegistry themeRegistry;

    private OnigScanner foldingScanner;
    private boolean foldingOffside;
    private BracketsProvider bracketsProvider;
    final IdentifierAutoComplete.SyncIdentifiers syncIdentifiers = new IdentifierAutoComplete.SyncIdentifiers();


    public TextMateAnalyzer(TextMateLanguage language, Grammar grammar, LanguageConfiguration languageConfiguration, GrammarRegistry grammarRegistry, ThemeRegistry themeRegistry) {
        this.language = language;
        this.grammar = grammar;
        this.themeRegistry = themeRegistry;

        var currentTheme = themeRegistry.getCurrentThemeModel().getTheme();
        this.metadataConfig = grammarRegistry.createTokenMetadataConfig(grammar.getScopeName()).withTheme(currentTheme);

        if (!themeRegistry.hasListener(this)) {
            themeRegistry.addListener(this);
        }

        if (languageConfiguration != null) {
            configuration = languageConfiguration;
            var pairs = languageConfiguration.getBrackets();
            if (pairs != null && !pairs.isEmpty()) {
                int size = pairs.size();
                for (var pair : pairs) {
                    if (pair.open.length() != 1 || pair.close.length() != 1) {
                        size--;
                    }
                }
                var pairArr = new char[size * 2];
                int i = 0;
                for (var pair : pairs) {
                    if (pair.open.length() != 1 || pair.close.length() != 1) {
                        continue;
                    }
                    pairArr[i * 2] = pair.open.charAt(0);
                    pairArr[i * 2 + 1] = pair.close.charAt(0);
                    i++;
                }
                bracketsProvider = new OnlineBracketsMatcher(pairArr, 100000);
            }
        } else {
            configuration = null;
        }

        createFoldingExp();
    }

    private void createFoldingExp() {
        if (configuration == null) {
            return;
        }
        var markers = configuration.getFolding();
        if (markers == null) return;
        foldingOffside = markers.offSide;
        foldingScanner = TextMateOnigLib.getInstance().createOnigScanner(Collections.singletonList(
                "(" + markers.markersStart + ")|(?:" + markers.markersEnd + ")"
        ));
    }

    @Override
    public MyState getInitialState() {
        return null;
    }

    @Override
    public boolean stateEquals(MyState state, MyState another) {
        if (state == null && another == null) {
            return true;
        }
        if (state != null && another != null) {
            return Objects.equals(state.tokenizeState, another.tokenizeState);
        }
        return false;
    }

    @Override
    public int getIndentFor(int line) {
        return getState(line).state.indent;
    }

    @Override
    public MatchResult getResultFor(int line) {
        return getState(line).state.foldingCache;
    }

    @Override
    public List<CodeBlock> computeBlocks(Content text, CodeBlockAnalyzeDelegate delegate) {
        var list = new ArrayList<CodeBlock>();
        analyzeCodeBlocks(text, list, delegate);
        if (delegate.isNotCancelled()) {
            withReceiver(r -> r.updateBracketProvider(this, bracketsProvider));
        }
        return list;
    }

    public void analyzeCodeBlocks(Content model, ArrayList<CodeBlock> blocks, CodeBlockAnalyzeDelegate delegate) {
        if (foldingScanner == null) {
            return;
        }
        try {
            var foldingRegions = IndentRange.computeRanges(model, language.getTabSize(), foldingOffside, this, delegate);
            blocks.ensureCapacity(foldingRegions.length());
            for (int i = 0; i < foldingRegions.length() && delegate.isNotCancelled(); i++) {
                int startLine = foldingRegions.getStartLineNumber(i);
                int endLine = foldingRegions.getEndLineNumber(i);
                if (startLine != endLine) {
                    CodeBlock codeBlock = new CodeBlock();
                    codeBlock.toBottomOfEndLine = true;
                    codeBlock.startLine = startLine;
                    codeBlock.endLine = endLine;

                    // It's safe here to use raw data because the Content is only held by this thread
                    var length = model.getColumnCount(startLine);
                    var chars = model.getLine(startLine);

                    codeBlock.startColumn = IndentRange.computeStartColumn(chars, length, language.getTabSize());
                    codeBlock.endColumn = codeBlock.startColumn;
                    blocks.add(codeBlock);
                }
            }
            Collections.sort(blocks, CodeBlock.COMPARATOR_END);
        } catch (Exception e) {
            e.printStackTrace();
        }
        getManagedStyles().setIndentCountMode(true);
    }

    @Override
    @SuppressLint("NewApi")
    public synchronized LineTokenizeResult<MyState, Span> tokenizeLine(CharSequence lineC, MyState state, int lineIndex) {
        // kotlin-textmate appends the newline itself and uses UTF-16 offsets.
        String line = lineC.toString();
        var tokens = new ArrayList<Span>();
        var config = metadataConfig;
        var theme = config.getTheme();
        var lineTokens = grammar.tokenizeLine2(line, state == null ? null : state.tokenizeState, config, 2000L);
        final int[] binaryTokens = lineTokens.getTokens();
        int tokensLength = binaryTokens.length / 2;
        var identifiers = language.collectIdentifiers ? new ArrayList<String>() : null;
        final int defaultBackgroundId = theme.getDefaultBackgroundId();
        for (int i = 0; i < tokensLength; i++) {
            int startIndex = binaryTokens[2 * i];
            if (i == 0 && startIndex != 0) {
                tokens.add(SpanFactory.obtainNoExt(0, EditorColorScheme.TEXT_NORMAL));
            }
            int metadata = binaryTokens[2 * i + 1];
            int foreground = EncodedTokenAttributes.getForeground(metadata);
            int background = EncodedTokenAttributes.getBackground(metadata);
            var tokenType = EncodedTokenAttributes.getTokenType(metadata);
            if (language.collectIdentifiers) {
                if (tokenType == StandardTokenType.OTHER) {
                    var end = i + 1 == tokensLength ? lineC.length() : binaryTokens[2 * (i + 1)];
                    if (end > startIndex && startIndex >= 0 && end <= line.length() && MyCharacter.isJavaIdentifierStart(line.charAt(startIndex))) {
                        var flag = true;
                        for (int j = startIndex + 1; j < end; j++) {
                            if (!MyCharacter.isJavaIdentifierPart(line.charAt(j))) {
                                flag = false;
                                break;
                            }
                        }
                        if (flag) {
                            identifiers.add(line.substring(startIndex, end));
                        }
                    }
                }
            }

            int backgroundColorId = defaultBackgroundId == background ? 0 : background + 255;
            boolean needUnderline = EncodedTokenAttributes.hasFontStyle(metadata, FontStyle.UNDERLINE);
            boolean bold = EncodedTokenAttributes.hasFontStyle(metadata, FontStyle.BOLD);
            boolean italic = EncodedTokenAttributes.hasFontStyle(metadata, FontStyle.ITALIC);
            Span span = needUnderline
                    ? SpanFactory.obtain(startIndex, TextStyle.makeStyle(foreground + 255, backgroundColorId, bold, italic, false))
                    : SpanFactory.obtainNoExt(startIndex, TextStyle.makeStyle(foreground + 255, backgroundColorId, bold, italic, false));

            span.setExtra(tokenType.ordinal());

            if (needUnderline) {
                String color = theme.getColor(foreground);
                if (color != null && !"@default".equals(color)) {
                    span.setUnderlineColor(ColorUtils.parseRGBAToARGB(color));
                }
            }

            tokens.add(span);
        }
        MatchResult foldingResult = null;
        if (foldingScanner != null) {
            String lineWithNewline = (lineC instanceof ContentLine) ? ((ContentLine) lineC).toStringWithNewline() : line + "\n";
            foldingResult = foldingScanner.findNextMatchSync(
                    TextMateOnigLib.getInstance().createOnigString(lineWithNewline), 0
            );
        }
        return new LineTokenizeResult<>(
                new MyState(
                        lineTokens.getRuleStack(),
                        foldingResult,
                        IndentRange.computeIndentLevel(lineC, lineC.length(), language.getTabSize()),
                        identifiers
                ),
                null,
                tokens
        );
    }

    @Override
    public void onAddState(MyState state) {
        super.onAddState(state);
        if (language.collectIdentifiers) {
            for (String identifier : state.identifiers) {
                syncIdentifiers.identifierIncrease(identifier);
            }
        }
    }

    @Override
    public void onAbandonState(MyState state) {
        super.onAbandonState(state);
        if (language.collectIdentifiers) {
            for (String identifier : state.identifiers) {
                syncIdentifiers.identifierDecrease(identifier);
            }
        }
    }

    @Override
    public void reset(@NonNull ContentReference content, @NonNull Bundle extraArguments) {
        super.reset(content, extraArguments);
        syncIdentifiers.clear();
    }

    @Override
    public void destroy() {
        super.destroy();
        themeRegistry.removeListener(this);
    }

    @Override
    public List<Span> generateSpansForLine(LineTokenizeResult<MyState, Span> tokens) {
        return null;
    }

    @Override
    public void onChangeTheme(ThemeModel newTheme) {
        synchronized (this) {
            this.metadataConfig = this.metadataConfig.withTheme(newTheme.getTheme());
        }
        rerun();
    }
}
