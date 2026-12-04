/*
 * SPDX-License-Identifier: EPL-2.0
 */
package org.eclipse.tm4e.core.internal.oniguruma.impl.onig;

import android.os.Build;

import java.lang.ref.Reference;

final class NativeOnigReachability {

    // The consumer rules preserve these writes when the app is optimized.
    private static volatile Object legacyFence;

    private NativeOnigReachability() {
    }

    /**
     * Keeps the regex owners reachable until their raw pointers are no longer in use.
     */
    static void keepAlive(Object owner) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            Reference.reachabilityFence(owner);
        } else {
            legacyFence = owner;
            legacyFence = null;
        }
    }
}
