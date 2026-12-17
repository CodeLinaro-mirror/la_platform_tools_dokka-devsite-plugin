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

import org.jetbrains.dokka.model.Documentable
import org.jetbrains.dokka.model.WithSources
import org.jetbrains.dokka.model.doc.A
import org.jetbrains.dokka.model.doc.B
import org.jetbrains.dokka.model.doc.Big
import org.jetbrains.dokka.model.doc.BlockQuote
import org.jetbrains.dokka.model.doc.Br
import org.jetbrains.dokka.model.doc.Caption
import org.jetbrains.dokka.model.doc.Cite
import org.jetbrains.dokka.model.doc.CodeBlock
import org.jetbrains.dokka.model.doc.CodeInline
import org.jetbrains.dokka.model.doc.CustomDocTag
import org.jetbrains.dokka.model.doc.Dd
import org.jetbrains.dokka.model.doc.Dfn
import org.jetbrains.dokka.model.doc.Dir
import org.jetbrains.dokka.model.doc.Div
import org.jetbrains.dokka.model.doc.Dl
import org.jetbrains.dokka.model.doc.DocTag
import org.jetbrains.dokka.model.doc.DocumentationLink
import org.jetbrains.dokka.model.doc.Dt
import org.jetbrains.dokka.model.doc.Em
import org.jetbrains.dokka.model.doc.Font
import org.jetbrains.dokka.model.doc.Footer
import org.jetbrains.dokka.model.doc.Frame
import org.jetbrains.dokka.model.doc.FrameSet
import org.jetbrains.dokka.model.doc.H1
import org.jetbrains.dokka.model.doc.H2
import org.jetbrains.dokka.model.doc.H3
import org.jetbrains.dokka.model.doc.H4
import org.jetbrains.dokka.model.doc.H5
import org.jetbrains.dokka.model.doc.H6
import org.jetbrains.dokka.model.doc.Head
import org.jetbrains.dokka.model.doc.Header
import org.jetbrains.dokka.model.doc.HorizontalRule
import org.jetbrains.dokka.model.doc.Html
import org.jetbrains.dokka.model.doc.I
import org.jetbrains.dokka.model.doc.IFrame
import org.jetbrains.dokka.model.doc.Img
import org.jetbrains.dokka.model.doc.Index
import org.jetbrains.dokka.model.doc.Input
import org.jetbrains.dokka.model.doc.Li
import org.jetbrains.dokka.model.doc.Link
import org.jetbrains.dokka.model.doc.Listing
import org.jetbrains.dokka.model.doc.Main
import org.jetbrains.dokka.model.doc.Mark
import org.jetbrains.dokka.model.doc.Menu
import org.jetbrains.dokka.model.doc.Meta
import org.jetbrains.dokka.model.doc.Nav
import org.jetbrains.dokka.model.doc.NoFrames
import org.jetbrains.dokka.model.doc.NoScript
import org.jetbrains.dokka.model.doc.Ol
import org.jetbrains.dokka.model.doc.P
import org.jetbrains.dokka.model.doc.Pre
import org.jetbrains.dokka.model.doc.Script
import org.jetbrains.dokka.model.doc.Section
import org.jetbrains.dokka.model.doc.Small
import org.jetbrains.dokka.model.doc.Span
import org.jetbrains.dokka.model.doc.Strikethrough
import org.jetbrains.dokka.model.doc.Strong
import org.jetbrains.dokka.model.doc.Sub
import org.jetbrains.dokka.model.doc.Sup
import org.jetbrains.dokka.model.doc.TBody
import org.jetbrains.dokka.model.doc.TFoot
import org.jetbrains.dokka.model.doc.THead
import org.jetbrains.dokka.model.doc.Table
import org.jetbrains.dokka.model.doc.Td
import org.jetbrains.dokka.model.doc.Text
import org.jetbrains.dokka.model.doc.Th
import org.jetbrains.dokka.model.doc.Title
import org.jetbrains.dokka.model.doc.Tr
import org.jetbrains.dokka.model.doc.Tt
import org.jetbrains.dokka.model.doc.U
import org.jetbrains.dokka.model.doc.Ul
import org.jetbrains.dokka.model.doc.Var
import org.jetbrains.dokka.utilities.DokkaLogger

/** Known names of [org.jetbrains.dokka.model.doc.CustomDocTag]s used by dackka clients. */
enum class CustomDocTags(val tag: String) {
    DOC_ROOT("docRoot"),
    USES_MATH_JAX("usesMathJax"),
    SAMPLE("sample"),
    INHERIT_DOC("inheritDoc"),
    // This is a javadoc tag that isn't supported by dokka, not a custom doc tag, but we shouldn't
    // warn when it is used.
    VALUE("value");

    override fun toString() = tag

    companion object {
        /**
         * Regex to parse usages custom doc tags, of the form `{@tag}` or `{@tag contents}`.
         *
         * Group 1 is the name of the tag. Group 2 is the contents of the tag, which may or may not
         * exist.
         */
        val DOC_TAG_PATTERN =
            Regex("\\{@([a-z][A-z]+)(?: (.*))?}", RegexOption.DOT_MATCHES_ALL).toPattern()

        val ALL_KNOWN_TAGS = entries.map { it.tag }

        /**
         * Checks that the parsed doc tag [name] is valid. The [documentable] and [withSources]
         * describe the context where the tag was used.
         */
        context(documentable: Documentable, withSources: WithSources?, logger: DokkaLogger)
        fun warnOnInvalidDocTag(name: String) {
            val message =
                if (name !in ALL_KNOWN_TAGS) {
                    "Unknown doc tag '$name'"
                } else {
                    // Warn on misused known tags
                    when (name) {
                        DOC_ROOT.tag -> "'$name' can only be used within HTML links (<a>)"
                        INHERIT_DOC.tag ->
                            "Invalid usage of '$name' (only valid for overriding Java elements)"
                        else -> return
                    }
                }
            logger.printWarningFor(
                message,
                documentableWithError = documentable,
                containingDocumentable = withSources as? Documentable,
            )
        }
    }
}

/**
 * Copies the tag, replacing the existing children with [children] and existing params with
 * [params].
 */
fun DocTag.copy(children: List<DocTag>, params: Map<String, String> = this.params): DocTag {
    val ctor =
        when (this) {
            is A -> ::A
            is B -> ::B
            is Big -> ::Big
            is BlockQuote -> ::BlockQuote
            is Caption -> ::Caption
            is Cite -> ::Cite
            is CodeBlock -> ::CodeBlock
            is CodeInline -> ::CodeInline
            is Dd -> ::Dd
            is Dfn -> ::Dfn
            is Dir -> ::Dir
            is Div -> ::Div
            is Dl -> ::Dl
            is Dt -> ::Dt
            is Em -> ::Em
            is Font -> ::Font
            is Footer -> ::Footer
            is Frame -> ::Frame
            is FrameSet -> ::FrameSet
            is H1 -> ::H1
            is H2 -> ::H2
            is H3 -> ::H3
            is H4 -> ::H4
            is H5 -> ::H5
            is H6 -> ::H6
            is Head -> ::Head
            is Header -> ::Header
            is Html -> ::Html
            is I -> ::I
            is IFrame -> ::IFrame
            is Img -> ::Img
            is Index -> ::Index
            is Input -> ::Input
            is Li -> ::Li
            is Link -> ::Link
            is Listing -> ::Listing
            is Main -> ::Main
            is Mark -> ::Mark
            is Menu -> ::Menu
            is Meta -> ::Meta
            is Nav -> ::Nav
            is NoFrames -> ::NoFrames
            is NoScript -> ::NoScript
            is Ol -> ::Ol
            is P -> ::P
            is Pre -> ::Pre
            is Script -> ::Script
            is Section -> ::Section
            is Small -> ::Small
            is Span -> ::Span
            is Strikethrough -> ::Strikethrough
            is Strong -> ::Strong
            is Sub -> ::Sub
            is Sup -> ::Sup
            is TBody -> ::TBody
            is TFoot -> ::TFoot
            is THead -> ::THead
            is Table -> ::Table
            is Td -> ::Td
            is Th -> ::Th
            is Title -> ::Title
            is Tr -> ::Tr
            is Tt -> ::Tt
            is U -> ::U
            is Ul -> ::Ul
            is Var -> ::Var
            // These types have additional constructor parameters
            is Text -> { children, params ->
                Text(body, children, params)
            }
            is DocumentationLink -> { children, params ->
                DocumentationLink(dri, children, params)
            }
            is CustomDocTag -> { children, params ->
                CustomDocTag(children, params, name)
            }
            // These types don't have constructors
            Br,
            HorizontalRule -> return this
        }
    return ctor(children, params)
}
