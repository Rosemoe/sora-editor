# Reference Baselines

Language configuration support in `language-textmate` is maintained against the following fixed upstream references.

| Reference | Version / commit | Used for |
| --- | --- | --- |
| [microsoft/vscode](https://github.com/microsoft/vscode) | `1.151.1` (`5333c1dd678257d8b3d71cbd683e0923ad2d3d0d`) | Authoritative language configuration model, JSON schema, support behavior and editor integration semantics |
| [microsoft/vscode-textmate](https://github.com/microsoft/vscode-textmate) | `v9.3.2` (`25b68dad91920b1ed79d357534b8c4582f62d80d`) | TextMate tokenizer/grammar semantics baseline and parity reference for `kotlin-textmate` |
| [eclipse-tm4e/tm4e](https://github.com/eclipse-tm4e/tm4e) | `0.18.0` (`45d6d5c5b35bd29be7c8948d0e2e8d3af5f6f80c`) | Auxiliary reference only (legacy implementation comparison and compatibility checks) |
| [danipen/TextMateSharp](https://github.com/danipen/TextMateSharp) | `v3.0.2` (`ff31780aee5b9d6aa5597728c6aa2e157cc467bc`) | Auxiliary reference only (cross-language implementation notes) |
| [AvaloniaUI/AvaloniaEdit](https://github.com/AvaloniaUI/AvaloniaEdit) | `12.0.0` (`183fad5c6bf9f1098c4693cb282d251628529793`) | Auxiliary reference only (editor integration patterns) |

`WhiredPlanck/ktm4e` is deliberately not used as a reference baseline.

## Provenance and licensing

- The new language configuration implementation is primarily derived from the VS Code language configuration model and behavior at the commit above. VS Code is licensed under the MIT License.
- The historical `org.eclipse.tm4e.languageconfiguration` code was licensed under the EPL-2.0. It is removed as part of this migration and is not copied into the new implementation.
- Auxiliary references are used only for design/behavior comparison unless a file explicitly states otherwise.

## Upstream paths consulted in VS Code 1.151.1

- `src/vs/editor/common/languages/languageConfiguration.ts`
- `src/vs/editor/common/languages/languageConfigurationRegistry.ts`
- `src/vs/editor/common/languages/autoIndent.ts`
- `src/vs/editor/common/languages/enterAction.ts`
- `src/vs/editor/common/languages/supports/characterPair.ts`
- `src/vs/editor/common/languages/supports/indentRules.ts`
- `src/vs/editor/common/languages/supports/onEnter.ts`
