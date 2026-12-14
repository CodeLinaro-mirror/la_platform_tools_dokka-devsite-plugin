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

package com.google.devsite.transformers

import androidx.tracing.Tracer
import com.google.devsite.util.CustomDocTags
import com.google.devsite.util.trace
import org.jetbrains.dokka.analysis.kotlin.markdown.MARKDOWN_ELEMENT_FILE_NAME
import org.jetbrains.dokka.model.DAnnotation
import org.jetbrains.dokka.model.DClass
import org.jetbrains.dokka.model.DClasslike
import org.jetbrains.dokka.model.DEnum
import org.jetbrains.dokka.model.DEnumEntry
import org.jetbrains.dokka.model.DFunction
import org.jetbrains.dokka.model.DInterface
import org.jetbrains.dokka.model.DModule
import org.jetbrains.dokka.model.DObject
import org.jetbrains.dokka.model.DPackage
import org.jetbrains.dokka.model.DParameter
import org.jetbrains.dokka.model.DProperty
import org.jetbrains.dokka.model.DTypeAlias
import org.jetbrains.dokka.model.DTypeParameter
import org.jetbrains.dokka.model.SourceSetDependent
import org.jetbrains.dokka.model.doc.A
import org.jetbrains.dokka.model.doc.Author
import org.jetbrains.dokka.model.doc.B
import org.jetbrains.dokka.model.doc.Big
import org.jetbrains.dokka.model.doc.BlockQuote
import org.jetbrains.dokka.model.doc.Br
import org.jetbrains.dokka.model.doc.Caption
import org.jetbrains.dokka.model.doc.Cite
import org.jetbrains.dokka.model.doc.CodeBlock
import org.jetbrains.dokka.model.doc.CodeInline
import org.jetbrains.dokka.model.doc.Constructor
import org.jetbrains.dokka.model.doc.CustomDocTag
import org.jetbrains.dokka.model.doc.CustomTagWrapper
import org.jetbrains.dokka.model.doc.Dd
import org.jetbrains.dokka.model.doc.Deprecated
import org.jetbrains.dokka.model.doc.Description
import org.jetbrains.dokka.model.doc.Dfn
import org.jetbrains.dokka.model.doc.Dir
import org.jetbrains.dokka.model.doc.Div
import org.jetbrains.dokka.model.doc.Dl
import org.jetbrains.dokka.model.doc.DocTag
import org.jetbrains.dokka.model.doc.DocumentationLink
import org.jetbrains.dokka.model.doc.DocumentationNode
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
import org.jetbrains.dokka.model.doc.Param
import org.jetbrains.dokka.model.doc.Pre
import org.jetbrains.dokka.model.doc.Property
import org.jetbrains.dokka.model.doc.Receiver
import org.jetbrains.dokka.model.doc.Return
import org.jetbrains.dokka.model.doc.Sample
import org.jetbrains.dokka.model.doc.Script
import org.jetbrains.dokka.model.doc.Section
import org.jetbrains.dokka.model.doc.See
import org.jetbrains.dokka.model.doc.Since
import org.jetbrains.dokka.model.doc.Small
import org.jetbrains.dokka.model.doc.Span
import org.jetbrains.dokka.model.doc.Strikethrough
import org.jetbrains.dokka.model.doc.Strong
import org.jetbrains.dokka.model.doc.Sub
import org.jetbrains.dokka.model.doc.Sup
import org.jetbrains.dokka.model.doc.Suppress
import org.jetbrains.dokka.model.doc.TBody
import org.jetbrains.dokka.model.doc.TFoot
import org.jetbrains.dokka.model.doc.THead
import org.jetbrains.dokka.model.doc.Table
import org.jetbrains.dokka.model.doc.TagWrapper
import org.jetbrains.dokka.model.doc.Td
import org.jetbrains.dokka.model.doc.Text
import org.jetbrains.dokka.model.doc.Th
import org.jetbrains.dokka.model.doc.Throws
import org.jetbrains.dokka.model.doc.Title
import org.jetbrains.dokka.model.doc.Tr
import org.jetbrains.dokka.model.doc.Tt
import org.jetbrains.dokka.model.doc.U
import org.jetbrains.dokka.model.doc.Ul
import org.jetbrains.dokka.model.doc.Var
import org.jetbrains.dokka.model.doc.Version
import org.jetbrains.dokka.plugability.DokkaContext
import org.jetbrains.dokka.transformers.documentation.DocumentableTransformer

/**
 * Transformer that customizes the contents of each element's [DocumentationNode].
 *
 * Transformations applied:
 * * Replaces `{@docRoot}` with `/`
 * * Strips HTML comments (e.g. `<!--comment-->`)
 * * Extracts custom tags into [CustomDocTag]s.
 */
class DocumentationContentsTransformer(private val tracer: Tracer) : DocumentableTransformer {
    override fun invoke(original: DModule, context: DokkaContext): DModule {
        return tracer.trace("DocumentationContentsTransformer") {
            original.copy(
                packages = original.packages.map { it.transform() },
                documentation = transform(original.documentation),
            )
        }
    }

    private fun DPackage.transform(): DPackage {
        return copy(
            functions = functions.map { it.transform() },
            properties = properties.map { it.transform() },
            classlikes = classlikes.map { it.transform() },
            typealiases = typealiases.map { it.transform() },
            documentation = transform(documentation),
        )
    }

    private fun DClasslike.transform(): DClasslike {
        return when (this) {
            is DClass ->
                copy(
                    constructors = constructors.map { it.transform() },
                    functions = functions.map { it.transform() },
                    properties = properties.map { it.transform() },
                    classlikes = classlikes.map { it.transform() },
                    companion = companion?.let { it.transform() as DObject },
                    generics = generics.map { it.transform() },
                    typealiases = typealiases.map { it.transform() },
                    documentation = transform(documentation),
                )
            is DObject ->
                copy(
                    functions = functions.map { it.transform() },
                    properties = properties.map { it.transform() },
                    classlikes = classlikes.map { it.transform() },
                    typealiases = typealiases.map { it.transform() },
                    documentation = transform(documentation),
                )
            is DAnnotation ->
                copy(
                    constructors = constructors.map { it.transform() },
                    functions = functions.map { it.transform() },
                    properties = properties.map { it.transform() },
                    classlikes = classlikes.map { it.transform() },
                    companion = companion?.let { it.transform() as DObject },
                    generics = generics.map { it.transform() },
                    documentation = transform(documentation),
                )
            is DEnum ->
                copy(
                    entries = entries.map { it.transform() },
                    constructors = constructors.map { it.transform() },
                    functions = functions.map { it.transform() },
                    properties = properties.map { it.transform() },
                    classlikes = classlikes.map { it.transform() },
                    companion = companion?.let { it.transform() as DObject },
                    typealiases = typealiases.map { it.transform() },
                    documentation = transform(documentation),
                )
            is DInterface ->
                copy(
                    functions = functions.map { it.transform() },
                    properties = properties.map { it.transform() },
                    classlikes = classlikes.map { it.transform() },
                    companion = companion?.let { it.transform() as DObject },
                    generics = generics.map { it.transform() },
                    typealiases = typealiases.map { it.transform() },
                    documentation = transform(documentation),
                )
        }
    }

    private fun DFunction.transform(): DFunction {
        return copy(
            parameters = parameters.map { it.transform() },
            generics = generics.map { it.transform() },
            receiver = receiver?.let { it.transform() },
            documentation = transform(documentation),
        )
    }

    private fun DProperty.transform(): DProperty {
        return copy(
            receiver = receiver?.transform(),
            getter = getter?.transform(),
            setter = setter?.transform(),
            generics = generics.map { it.transform() },
            documentation = transform(documentation),
        )
    }

    private fun DEnumEntry.transform(): DEnumEntry {
        return copy(
            functions = functions.map { it.transform() },
            properties = properties.map { it.transform() },
            classlikes = classlikes.map { it.transform() },
            documentation = transform(documentation),
        )
    }

    private fun DParameter.transform(): DParameter {
        return copy(documentation = transform(documentation))
    }

    private fun DTypeAlias.transform(): DTypeAlias {
        return copy(
            generics = generics.map { it.transform() },
            documentation = transform(documentation),
        )
    }

    private fun DTypeParameter.transform(): DTypeParameter {
        return copy(documentation = transform(documentation))
    }

    private fun transform(
        documentation: SourceSetDependent<DocumentationNode>
    ): SourceSetDependent<DocumentationNode> {
        return documentation.mapValues { transform(it.value) }
    }

    private fun transform(documentationNode: DocumentationNode): DocumentationNode {
        return documentationNode.copy(children = documentationNode.children.mapNotNull(::transform))
    }

    /**
     * Updates the [DocTag]s inside the [tagWrapper], returning the new wrapper.
     *
     * If the root [DocTag] is dropped and the wrapper doesn't have additional data, returns `null`
     * to drop the wrapper.
     */
    private fun transform(tagWrapper: TagWrapper): TagWrapper? {
        val transformedRoot = transform(tagWrapper.root)
        if (transformedRoot == tagWrapper.root) return tagWrapper
        // Create an empty root to use if the wrapper can't be dropped but there are no children.
        val newRoot = transformedRoot ?: tagWrapper.root.copy(emptyList(), emptyMap())
        return when (tagWrapper) {
            // These wrappers have additional data or meaning besides the root.
            is Deprecated -> tagWrapper.copy(root = newRoot)
            is CustomTagWrapper -> tagWrapper.copy(root = newRoot)
            is Sample -> tagWrapper.copy(root = newRoot)
            is See -> tagWrapper.copy(root = newRoot)
            is Throws -> tagWrapper.copy(root = newRoot)
            is Suppress -> tagWrapper.copy(root = newRoot)
            else -> {
                // These wrappers have no data other than the root, so if the root was dropped the
                // wrapper will be too.
                transformedRoot ?: return null
                when (tagWrapper) {
                    is Description -> tagWrapper.copy(root = transformedRoot)
                    is Author -> tagWrapper.copy(root = transformedRoot)
                    is Constructor -> tagWrapper.copy(root = transformedRoot)
                    is Param -> tagWrapper.copy(root = transformedRoot)
                    is Property -> tagWrapper.copy(root = transformedRoot)
                    is Receiver -> tagWrapper.copy(root = transformedRoot)
                    is Return -> tagWrapper.copy(root = transformedRoot)
                    is Since -> tagWrapper.copy(root = transformedRoot)
                    is Version -> tagWrapper.copy(root = transformedRoot)
                }
            }
        }
    }

    /**
     * Updates the contents of the [docTag] and all of its children, returning the new tag.
     *
     * If the contents of the tag are fully removed, returns `null` to drop the tag.
     */
    private fun transform(docTag: DocTag): DocTag? {
        if (docTag is Text && docTag.params["content-type"] == "html") {
            // Remove any comments and replace the `{@docRoot}` tag
            val newBody = docTag.body.replace(htmlCommentRegex, "").handleDocRoot()
            return when {
                newBody == docTag.body -> docTag
                // Drop the tag if the contents have been completely removed
                newBody.isBlank() -> null
                else -> docTag.copy(body = newBody)
            }
        } else if (docTag is Text) {
            return extractCustomDocTags(docTag)
        }

        val transformedParams =
            docTag.params.mapValues { (key, value) ->
                when (key) {
                    // Replace the `{@docRoot}` tag in links
                    "href" -> value.handleDocRoot()
                    else -> value
                }
            }
        val transformedChildren = transformDocTagsMergingText(docTag.children)
        // If the children or params have been updated, copy them to a new doc tag
        return when {
            transformedChildren == docTag.children && transformedParams == docTag.params -> docTag
            // Drop the tag is now empty, unless it is a cell in a table, since dropping these will
            // shift the rest of the table.
            transformedChildren.isEmpty() &&
                docTag.children.isNotEmpty() &&
                docTag !is Td &&
                docTag !is Th -> null
            else -> docTag.copy(transformedChildren, transformedParams)
        }
    }

    /** Pulls out any custom tags from the [text] into [CustomDocTag]s. */
    private fun extractCustomDocTags(text: Text): DocTag {
        val results = CustomDocTags.DOC_TAG_PATTERN.matcher(text.body).results().toList()
        // If there are
        if (results.isEmpty()) return text

        // Index (exclusive) of the end of the last range that was added to the list
        var lastCharIndex = 0
        val splitTags = buildList {
            for (match in results) {
                // Pull out the chunk of text between [lastCharIndex] and the start of this match,
                // and add it as a [Text] element.
                val lastText = text.body.substring(lastCharIndex, match.start()).trimEnd()
                if (lastText.isNotEmpty()) {
                    add(Text(body = lastText, params = text.params))
                }
                lastCharIndex = match.end()

                // Add the matched custom tag.
                add(CustomDocTag(name = match.group(1)))
            }
            // Add the final chunk of text after the final match as a [Text] element.
            val lastText = text.body.substring(lastCharIndex)
            if (lastText.isNotEmpty()) {
                add(Text(body = lastText, params = text.params))
            }
        }

        // If multiple tags were pulled out, group them into one. MARKDOWN_ELEMENT_FILE_NAME is used
        // in dokka to group tags together.
        return if (splitTags.size > 1) {
            CustomDocTag(name = MARKDOWN_ELEMENT_FILE_NAME, children = splitTags)
        } else {
            splitTags.single()
        }
    }

    /**
     * Applies the [transform] function to every tag in [docTags]. If a tag is deleted ([transform]
     * returns `null`) and the two surrounding tags are both [Text] with the same `params`, they are
     * merged into a single [Text] tag.
     */
    private fun transformDocTagsMergingText(docTags: List<DocTag>): List<DocTag> {
        return buildList {
            // Track the last tag that was transformed into a non-null new tag
            var prev: DocTag? = null
            // Whether the last inspected tag was transformed into null
            var lastWasSkipped = false
            for (docTag in docTags) {
                val transformedChild = transform(docTag)
                if (transformedChild == null) {
                    // This tag is dropped
                    lastWasSkipped = true
                    continue
                } else if (
                    // The last tag was deleted, check if the surrounding tags can be merged
                    lastWasSkipped &&
                        prev is Text &&
                        transformedChild is Text &&
                        prev.params == transformedChild.params
                ) {
                    // Merge the text tags, leaving the new version as the last processed tag
                    prev = mergeTextTags(prev, transformedChild)
                    lastWasSkipped = false
                } else {
                    // Add the last tag, and set the current as prev
                    prev?.let { add(it) }
                    prev = transformedChild
                    lastWasSkipped = false
                }
            }
            // Add the last tag to the list
            prev?.let { add(it) }
        }
    }

    /**
     * Combines [first] and [second] into a single [Text] tag.
     *
     * It is assumed that the input tags have the same `params`.
     */
    private fun mergeTextTags(first: Text, second: Text): Text {
        val hasWhitespace =
            first.body.lastOrNull()?.isWhitespace() == true ||
                second.body.firstOrNull()?.isWhitespace() == true
        // Include only one space between the text bodies. Often both will have a space, but there
        // shouldn't be two spaces in the final output.
        val mergedBody =
            if (hasWhitespace) {
                first.body.trimEnd() + " " + second.body.trimStart()
            } else {
                first.body + second.body
            }
        return Text(
            body = mergedBody,
            children = first.children + second.children,
            params = first.params,
        )
    }

    /**
     * Copies the tag, replacing the existing children with [children] and existing params with
     * [params].
     */
    private fun DocTag.copy(children: List<DocTag>, params: Map<String, String>): DocTag {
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
                is Text -> { children, params -> Text(body, children, params) }
                is DocumentationLink -> { children, params ->
                        DocumentationLink(dri, children, params)
                    }
                is CustomDocTag -> { children, params -> CustomDocTag(children, params, name) }
                // These types don't have constructors
                Br,
                HorizontalRule -> return this
            }
        return ctor(children, params)
    }

    /**
     * Replaces the [CustomDocTags.DOC_ROOT] tag with `/`. This tag is handled differently than
     * other custom tags because it is used within HTML links, not plain text.
     */
    private fun String.handleDocRoot(): String {
        return replace("{@${CustomDocTags.DOC_ROOT}}", "/")
    }

    /** Matches an HTML comment, including one split on multiple lines. */
    private val htmlCommentRegex = Regex("""<!--.*?-->""", RegexOption.DOT_MATCHES_ALL)
}
