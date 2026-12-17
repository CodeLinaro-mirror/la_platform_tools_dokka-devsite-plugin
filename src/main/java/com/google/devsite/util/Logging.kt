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
    // Skip printing the warning for a synthetic element
    val location =
        containingDocumentable?.getErrorLocation()
            ?: documentableWithError.getErrorLocation()
            ?: return
    var containingInfo = ""
    if (brokenDocTag != null) {
        var tagName = brokenDocTag.className
        // we want Params to show up as `@param` with a lowercase p.
        if (baseMessage.endsWith("@")) tagName = tagName?.lowercase(Locale.getDefault())
        containingInfo += tagName
        if (brokenDocTag is NamedTagWrapper) containingInfo += " ${brokenDocTag.name}"
    }
    containingInfo += " in ${documentableWithError.className} ${documentableWithError.name}"
    warn("$location $baseMessage$containingInfo$additionalContext")
}

/**
 * For use when generating error messages. Is slow. Returns `null` if the [Documentable] is
 * [WithSources] but the file location could not be determined, which indicates the element is
 * synthetic.
 */
internal fun Documentable.getErrorLocation(
    sourceSet: DokkaConfiguration.DokkaSourceSet = getExpectOrCommonSourceSet(),
): String? {
    // If this isn't WithSources, it is expected that there is no file location
    if (this !is WithSources) return "File location could not be determined."
    // If this is WithSources, no file location indicates it is synthetic
    val sourceLocation = sources[sourceSet] ?: return null
    val sourceFilePath: String = sourceLocation.path
    if (".tmp" in sourceFilePath) return "Error occurred in an unreadable temporary file!"
    val index = sourceLocation.computeLineNumber()
    if (index != null) return "$sourceFilePath:$index"
    // If this happens, we should probably file an upstream bug.
    return "$sourceFilePath:UnknownLine"
}
