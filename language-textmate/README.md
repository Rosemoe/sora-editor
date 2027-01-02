# TextMate Support

## Overview

This module provide language support and theme configuration based
on [TextMate](https://macromates.com/) rule files.

The core TextMate implementation uses
[kotlin-textmate](https://github.com/ivan-magda/kotlin-textmate).
Language configuration support is a Kotlin implementation maintained in this module,
based on [VS Code](https://github.com/microsoft/vscode)'s language configuration model and behavior.
See [REFERENCES.md](REFERENCES.md) for the fixed upstream versions and source attribution.

XML property list (PList) and JSON grammars are supported; themes must be JSON. YAML is not supported.
`IGrammarSource` and `IThemeSource` live in `io.github.rosemoe.sora.langs.textmate.registry`.
Language configuration classes live in `io.github.rosemoe.sora.langs.configuration`.

### Language configuration behavior notes

- The parser preserves the historical tolerant handling of trailing commas, comment lines,
  string pattern wrappers (`{ "pattern": "...", "flags": "..." }`) and unknown fields.
- Indentation rule patterns follow VS Code semantics and are tested as partial matches
  (`RegExp.test` behavior) rather than requiring the whole line to match.
- An optional Oniguruma/Joni fallback is registered by `language-textmate` for patterns
  that the Java regular expression engine cannot compile.

## Features

* MultiLanguage Registry
* Syntax Highlighting based on TextMate Grammars
* TextMate Themes
* Folding Regions
* Indentation Rules
* Symbol Pair Auto-Completion

## Language Bundles and Themes

We do not currently maintain a repository of TextMate language bundles and themes.

- You can obtain relevant documents from [TextMate Projects](https://github.com/textmate).
- Eclipse also uses TextMate, and you can also get files from its related repository.
- TextMate is also used in [VSCode](https://github.com/microsoft/vscode/tree/main/extensions).
  You can get the configuration file from its source code
    - We don't guarantee that all language bundles can be correctly analyzed, due to regex library
      difference
    - Include `oniguruma-native` module to use the same regex library as VSCode

Read
our [documentation](https://project-sora.github.io/sora-editor-docs/guide/using-language#language-textmate)
for more information.