# Keep models for serialization
-keep class org.eclipse.tm4e.languageconfiguration.internal.model.* { *; }
-keep class io.github.rosemoe.sora.langs.textmate.registry.model.* { *; }
# Fix R8 unexpectedly removed class
-keep class org.joni.ast.QuantifierNode { *; }
# Ignore optional component
-dontwarn io.github.rosemoe.oniguruma.OnigNative
# Preserve the reachability fence on Android versions before API 28.
-keepclassmembers,allowobfuscation class org.eclipse.tm4e.core.internal.oniguruma.impl.onig.NativeOnigReachability {
    private static volatile java.lang.Object legacyFence;
}
