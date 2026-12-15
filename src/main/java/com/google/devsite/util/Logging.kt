/*
 * Copyright 2026 The Android Open Source Project
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package com.google.devsite.util

import com.google.devsite.className
import com.google.devsite.renderer.converters.getExpectOrCommonSourceSet
import java.util.Locale
import org.jetbrains.dokka.DokkaConfiguration
import org.jetbrains.dokka.model.Documentable
import org.jetbrains.dokka.model.WithSources
import org.jetbrains.dokka.model.doc.NamedTagWrapper
import org.jetbrains.dokka.model.doc.TagWrapper
import org.jetbrains.dokka.utilities.DokkaLogger

internal fun DokkaLogger.printWarningFor(
    baseMessage: String,
    documentableWithError: Documentable,
    containingDocumentable: Documentable? = null,
    brokenDocTag: TagWrapper? = null,
    additionalContext: String = "",
) {
    var containingInfo = ""
    if (brokenDocTag != null) {
        var tagName = brokenDocTag.className
        // we want Params to show up as `@param` with a lowercase p.
        if (baseMessage.endsWith("@")) tagName = tagName?.lowercase(Locale.getDefault())
        containingInfo += tagName
        if (brokenDocTag is NamedTagWrapper) containingInfo += " ${brokenDocTag.name}"
    }
    containingInfo += " in ${documentableWithError.className} ${documentableWithError.name}"
    val location =
        containingDocumentable?.getErrorLocation() ?: documentableWithError.getErrorLocation()
    warn("$location $baseMessage$containingInfo$additionalContext")
}

@JvmName("This is internal and will never be used from JVM")
internal fun Documentable.getErrorLocation() =
    if (this is WithSources) {
        this.getErrorLocation()
    } else {
        "File location could not be determined."
    }

/** For use when generating error messages. Is slow. */
internal fun <T> T.getErrorLocation(
    sourceSet: DokkaConfiguration.DokkaSourceSet = getExpectOrCommonSourceSet()
): String where T : WithSources, T : Documentable {
    val sourceFilePath: String = this.sources[sourceSet]!!.path
    if (".tmp" in sourceFilePath) return "Error occurred in an unreadable temporary file!"
    val index = this.sources[sourceSet]!!.computeLineNumber()
    if (index != null) return "$sourceFilePath:$index"
    // If this happens, we should probably file an upstream bug.
    return "$sourceFilePath:UnknownLine"
}
