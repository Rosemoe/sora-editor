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
package io.github.rosemoe.sora.langs.textmate.registry;

import android.util.Pair;

import androidx.annotation.Nullable;

import org.eclipse.tm4e.languageconfiguration.internal.model.LanguageConfiguration;

import java.io.InputStreamReader;
import java.io.Reader;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import dev.textmate.grammar.Grammar;
import dev.textmate.grammar.StandardTokenType;
import dev.textmate.grammar.TokenMetadataConfig;
import dev.textmate.grammar.raw.GrammarReader;
import dev.textmate.grammar.raw.RawGrammar;
import dev.textmate.registry.Registry;
import io.github.rosemoe.sora.langs.textmate.TextMateLanguage;
import io.github.rosemoe.sora.langs.textmate.onig.TextMateOnigLib;
import io.github.rosemoe.sora.langs.textmate.registry.dsl.LanguageDefinitionListBuilder;
import io.github.rosemoe.sora.langs.textmate.registry.model.GrammarDefinition;
import io.github.rosemoe.sora.langs.textmate.registry.model.ThemeModel;
import io.github.rosemoe.sora.langs.textmate.registry.provider.FileResolver;
import io.github.rosemoe.sora.langs.textmate.registry.reader.LanguageDefinitionReader;

public class GrammarRegistry {

    private static GrammarRegistry instance;

    private Registry registry = new Registry(scopeName -> null, TextMateOnigLib.getInstance());

    private GrammarRegistry parent;

    private final Map</* scopeName */String, LanguageConfiguration> languageConfigurationMap = new LinkedHashMap<>();

    private final Map<String/* */, Integer> scopeName2GrammarId = new LinkedHashMap<>();

    private final Map</* name */String, String /* scopeName */> grammarFileName2ScopeName = new LinkedHashMap<>();

    private final Map<String, GrammarDefinition> scopeName2GrammarDefinition = new LinkedHashMap<>();

    private final Map<String, Map<String, Integer>> embeddedLanguageIds = new LinkedHashMap<>();

    public synchronized static GrammarRegistry getInstance() {
        if (instance == null) {
            instance = new GrammarRegistry();
        }
        return instance;
    }

    private GrammarRegistry() {
    }

    public GrammarRegistry(GrammarRegistry parent) {
        this.parent = parent;
    }

    @Nullable
    public Grammar findGrammar(String scopeName) {
        return findGrammar(scopeName, true);
    }

    @Nullable
    public Grammar findGrammar(String scopeName, boolean findInParent) {

        if (registry != null) {
            var grammar = registry.loadGrammar(scopeName);

            if (grammar != null) {
                return grammar;
            }
        }

        if (!findInParent) {
            return null;
        }

        if (parent == null) {
            return null;
        }

        return parent.findGrammar(scopeName, true);
    }

    /**
     * Adapted to use streams to read and load language configuration files by yourself.
     *
     * @param languageConfiguration loaded language configuration
     * @param grammar               Binding to grammar
     * @deprecated The grammar file and language configuration file should in most cases be on local file, use {@link GrammarDefinition#getLanguageConfiguration()} and {@link FileResolver} to read the language configuration file
     */
    @Deprecated
    public synchronized void languageConfigurationToGrammar(LanguageConfiguration languageConfiguration, Grammar grammar) {
        languageConfigurationMap.put(grammar.getScopeName(), languageConfiguration);
    }

    @Nullable
    public LanguageConfiguration findLanguageConfiguration(String scopeName) {
        return findLanguageConfiguration(scopeName, true);
    }

    @Nullable
    public LanguageConfiguration findLanguageConfiguration(String scopeName, boolean findInParent) {
        var languageConfiguration = languageConfigurationMap.get(scopeName);

        if (languageConfiguration != null) {
            return languageConfiguration;
        }

        if (!findInParent) {
            return null;
        }

        if (parent == null) {
            return null;
        }

        return parent.findLanguageConfiguration(scopeName, true);
    }

    public Pair<Grammar, LanguageConfiguration> loadLanguageAndLanguageConfiguration(GrammarDefinition grammarDefinition) {
        var grammar = loadGrammar(grammarDefinition);
        var languageConfiguration = findLanguageConfiguration(grammar.getScopeName(), false);
        return Pair.create(grammar, languageConfiguration);
    }

    public List<Grammar> loadGrammars(LanguageDefinitionListBuilder builder) {
        return loadGrammars(builder.build());
    }

    public List<Grammar> loadGrammars(List<GrammarDefinition> list) {
        prepareLoadGrammars(list);
        var result = new ArrayList<Grammar>(list.size());
        for (var definition : list) {
            result.add(loadGrammar(definition));
        }
        return result;
    }

    public List<Grammar> loadGrammars(String jsonPath) {
        return loadGrammars(LanguageDefinitionReader.read(jsonPath));
    }

    public synchronized Grammar loadGrammar(GrammarDefinition grammarDefinition) {
        var languageName = grammarDefinition.getName();

        if (grammarFileName2ScopeName.containsKey(languageName) && grammarDefinition.getScopeName() != null) {
            var loaded = registry == null ? null : registry.loadGrammar(grammarDefinition.getScopeName());
            if (loaded != null) {
                return loaded;
            }
        }

        var grammar = doLoadGrammar(grammarDefinition);

        grammarFileName2ScopeName.put(languageName, grammar.getScopeName());
        scopeName2GrammarDefinition.put(grammar.getScopeName(), grammarDefinition);

        return grammar;
    }

    private synchronized Grammar doLoadGrammar(GrammarDefinition grammarDefinition) {

        var languageConfigurationPath = grammarDefinition.getLanguageConfiguration();
        LanguageConfiguration loadedLanguageConfiguration = null;

        if (languageConfigurationPath != null) {
            var languageConfigurationStream = FileProviderRegistry.getInstance()
                    .tryGetInputStream(languageConfigurationPath);

            if (languageConfigurationStream != null) {
                try (var reader = new InputStreamReader(languageConfigurationStream)) {
                    loadedLanguageConfiguration = LanguageConfiguration.load(reader);
                } catch (Exception e) {
                    throw new RuntimeException("Failed to load language configuration " + languageConfigurationPath, e);
                }
            }
        }

        var source = grammarDefinition.getGrammar();
        var contentType = source.getContentType();
        if (contentType != IGrammarSource.ContentType.JSON
                && contentType != IGrammarSource.ContentType.XML) {
            throw new IllegalArgumentException("Only JSON and XML property list (PList) TextMate grammars are supported, got "
                    + contentType + " for " + source.getFilePath());
        }

        final RawGrammar rawGrammar;
        try (Reader reader = source.getReader()) {
            if (contentType == IGrammarSource.ContentType.JSON) {
                rawGrammar = GrammarReader.INSTANCE.readGrammar(reader);
            } else {
                rawGrammar = GrammarReader.INSTANCE.readGrammarFromPlist(reader);
            }
        } catch (Exception e) {
            throw new RuntimeException("Failed to read grammar " + source.getFilePath(), e);
        }
        if (rawGrammar == null) {
            throw new IllegalArgumentException("Failed to read grammar " + source.getFilePath());
        }

        if (registry == null) {
            throw new IllegalStateException("GrammarRegistry has been disposed");
        }

        registry.addGrammar(rawGrammar);
        var grammar = registry.loadGrammar(rawGrammar.getScopeName());
        if (grammar == null) {
            throw new IllegalStateException("Failed to compile grammar " + rawGrammar.getScopeName());
        }

        if (grammarDefinition.getScopeName() != null && !grammar.getScopeName().equals(grammarDefinition.getScopeName())) {
            throw new IllegalStateException(
                    String.format("The scope name loaded by the grammar file does not match the declared scope name, it should be %s instead of %s",
                            grammar.getScopeName(), grammarDefinition.getScopeName()));
        }

        if (loadedLanguageConfiguration != null) {
            languageConfigurationMap.put(grammar.getScopeName(), loadedLanguageConfiguration);
        }
        getOrPullGrammarId(grammar.getScopeName());
        embeddedLanguageIds.put(grammar.getScopeName(), findGrammarIds(grammarDefinition.getEmbeddedLanguages()));

        return grammar;
    }

    private void prepareLoadGrammars(List<GrammarDefinition> grammarDefinitions) {
        for (var grammar : grammarDefinitions) {
            getOrPullGrammarId(grammar.getScopeName());
        }
    }

    public synchronized TokenMetadataConfig createTokenMetadataConfig(String scopeName) {
        var initialLanguageId = getOrPullGrammarId(scopeName);
        var embedded = embeddedLanguageIds.get(scopeName);
        if (embedded == null) {
            embedded = Collections.emptyMap();
        }
        return new TokenMetadataConfig(initialLanguageId, embedded, Collections.emptyMap());
    }

    @Deprecated
    public synchronized void setTheme(ThemeModel themeModel) throws Exception {
        if (!themeModel.isLoaded()) {
            themeModel.load();
        }
    }

    private synchronized int getOrPullGrammarId(String scopeName) {
        var id = scopeName2GrammarId.get(scopeName);

        if (id == null) {
            id = scopeName2GrammarId.size() + 2;
        }

        scopeName2GrammarId.put(scopeName, id);

        return id;
    }

    private synchronized Map<String, Integer> findGrammarIds(Map<String, String> scopeName2LanguageName) {
        var result = new HashMap<String, Integer>();
        for (var entry : scopeName2LanguageName.entrySet()) {
            // scopeName (entry#getKey)
            result.put(entry.getKey(), getOrPullGrammarId(
                    getGrammarScopeName(entry.getValue())));
        }
        return result;
    }

    private String getGrammarScopeName(String name) {
        if (scopeName2GrammarDefinition.containsKey(name)) {
            return name;
        }
        var grammarName = grammarFileName2ScopeName.get(name);
        return grammarName == null ? name : grammarName;
    }

    public synchronized void dispose(boolean closeParent) {

        if (registry == null) {
            return;
        }

        registry = null;
        grammarFileName2ScopeName.clear();
        languageConfigurationMap.clear();
        scopeName2GrammarId.clear();
        scopeName2GrammarDefinition.clear();
        embeddedLanguageIds.clear();

        if (parent != null && closeParent) {
            parent.dispose(true);
        }
    }

    public void dispose() {
        dispose(false);
    }
}
