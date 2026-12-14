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

/** Known names of [org.jetbrains.dokka.model.doc.CustomDocTag]s used by dackka clients. */
enum class CustomDocTags(val tag: String) {
    DOC_ROOT("docRoot"),
    USES_MATH_JAX("usesMathJax");

    override fun toString() = tag

    companion object {
        /** Regex to parse usages custom doc tags. Group 1 is the name of the tag. */
        val DOC_TAG_PATTERN = Regex("\\{@([a-z][A-z]+)}").toPattern()
    }
}
