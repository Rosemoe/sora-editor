/*
 * Copyright (c) 2022 Sebastian Thomschke and others.
 * This program and the accompanying materials are made
 * available under the terms of the Eclipse Public License 2.0
 * which is available at https://www.eclipse.org/legal/epl-2.0/
 *
 * SPDX-License-Identifier: EPL-2.0
 */
package org.eclipse.tm4e.languageconfiguration.internal.utils

object NullSafetyHelper {

    @JvmStatic
    fun <T> castNullable(value: T): T = value

    @JvmStatic
    @Suppress("UNCHECKED_CAST")
    fun <T> lazyNonNull(): T = null as T
}
