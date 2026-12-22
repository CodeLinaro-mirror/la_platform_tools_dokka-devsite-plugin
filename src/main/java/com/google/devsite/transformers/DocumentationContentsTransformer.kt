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
import com.google.devsite.className
import com.google.devsite.hasBeenHidden
import com.google.devsite.hiddenDocumentablesGraph
import com.google.devsite.renderer.converters.fullName
import com.google.devsite.renderer.converters.getExpectOrCommonSourceSet
import com.google.devsite.renderer.converters.skipDocumentationChecks
import com.google.devsite.util.CustomDocTags
import com.google.devsite.util.copy
import com.google.devsite.util.printWarningFor
import com.google.devsite.util.trace
import org.jetbrains.dokka.analysis.kotlin.markdown.MARKDOWN_ELEMENT_FILE_NAME
import org.jetbrains.dokka.links.DRI
import org.jetbrains.dokka.links.PointingToDeclaration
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
import org.jetbrains.dokka.model.Documentable
import org.jetbrains.dokka.model.PrimaryConstructorExtra
import org.jetbrains.dokka.model.SourceSetDependent
import org.jetbrains.dokka.model.WithConstructors
import org.jetbrains.dokka.model.WithSources
import org.jetbrains.dokka.model.dfs
import org.jetbrains.dokka.model.doc.A
import org.jetbrains.dokka.model.doc.Author
import org.jetbrains.dokka.model.doc.Code
import org.jetbrains.dokka.model.doc.Constructor
import org.jetbrains.dokka.model.doc.CustomDocTag
import org.jetbrains.dokka.model.doc.CustomTagWrapper
import org.jetbrains.dokka.model.doc.Deprecated
import org.jetbrains.dokka.model.doc.Description
import org.jetbrains.dokka.model.doc.DocTag
import org.jetbrains.dokka.model.doc.DocumentationLink
import org.jetbrains.dokka.model.doc.DocumentationNode
import org.jetbrains.dokka.model.doc.Img
import org.jetbrains.dokka.model.doc.P
import org.jetbrains.dokka.model.doc.Param
import org.jetbrains.dokka.model.doc.Pre
import org.jetbrains.dokka.model.doc.Property
import org.jetbrains.dokka.model.doc.Receiver
import org.jetbrains.dokka.model.doc.Return
import org.jetbrains.dokka.model.doc.Sample
import org.jetbrains.dokka.model.doc.See
import org.jetbrains.dokka.model.doc.Since
import org.jetbrains.dokka.model.doc.Suppress
import org.jetbrains.dokka.model.doc.TagWrapper
import org.jetbrains.dokka.model.doc.Td
import org.jetbrains.dokka.model.doc.Text
import org.jetbrains.dokka.model.doc.Th
import org.jetbrains.dokka.model.doc.Throws
import org.jetbrains.dokka.model.doc.Var
import org.jetbrains.dokka.model.doc.Version
import org.jetbrains.dokka.plugability.DokkaContext
import org.jetbrains.dokka.transformers.documentation.DocumentableTransformer
import org.jetbrains.dokka.utilities.DokkaLogger

/**
 * Transformer that customizes the contents of each element's [DocumentationNode].
 *
 * Transformations applied:
 * * Replaces `{@docRoot}` with `/`
 * * Strips HTML comments (e.g. `<!--comment-->`)
 * * Extracts custom tags into [CustomDocTag]s.
 * * Converts `@author` tags into `@sample` tags for AndroidX's sample parsing workaround
 *   (b/427708573).
 * * Attempts to reroute links to hidden items if there is a visible overload with the same name (it
 *   isn't possible to specify an overload in KDoc links, https://github.com/Kotlin/dokka/issues/80)
 *
 * Warns for issues in docs:
 * * If [unformattedIdentifierAllowlist] is provided, checks the documentation for unformatted
 *   identifiers and warns for any which aren't in the allowlist.
 * * Warns for self-links back to the same item.
 * * Warns for links to hidden items.
 */
class DocumentationContentsTransformer(
    private val unformattedIdentifierAllowlist: Set<String>?,
    private val tracer: Tracer,
) : DocumentableTransformer {
    override fun invoke(original: DModule, context: DokkaContext): DModule {
        return tracer.trace("DocumentationContentsTransformer") {
            ModuleDocumentationContentsTransformer(
                    original,
                    context,
                    unformattedIdentifierAllowlist,
                )
                .invoke()
        }
    }
}

/** Helper class for [DocumentationContentsTransformer] that works with a single [dModule]. */
private class ModuleDocumentationContentsTransformer(
    private val dModule: DModule,
    private val context: DokkaContext,
    private val unformattedIdentifierAllowlist: Set<String>?,
) {
    private val logger: DokkaLogger
        get() = context.logger

    fun invoke(): DModule {
        return context(dModule) {
            dModule.copy(
                packages = dModule.packages.map { it.transform() },
                // No source location available
                documentation = context(null as WithSources?) { transform(dModule.documentation) },
            )
        }
    }

    private fun DPackage.transform(): DPackage {
        return copy(
            functions = functions.map { it.transform() },
            properties = properties.map { it.transform() },
            classlikes = classlikes.map { it.transform() },
            typealiases = typealiases.map { it.transform() },
            // No source location available
            documentation = context(null as WithSources?) { transform(documentation) },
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

    context(withSources: WithSources)
    private fun DEnumEntry.transform(): DEnumEntry {
        return copy(
            functions = functions.map { it.transform() },
            properties = properties.map { it.transform() },
            classlikes = classlikes.map { it.transform() },
            documentation = transform(documentation),
        )
    }

    context(withSources: WithSources)
    private fun DParameter.transform(): DParameter {
        return copy(documentation = transform(documentation))
    }

    private fun DTypeAlias.transform(): DTypeAlias {
        return copy(
            generics = generics.map { it.transform() },
            documentation = transform(documentation),
        )
    }

    context(withSources: WithSources)
    private fun DTypeParameter.transform(): DTypeParameter {
        return copy(documentation = transform(documentation))
    }

    context(documentable: Documentable, withSources: WithSources?)
    private fun transform(
        documentation: SourceSetDependent<DocumentationNode>,
    ): SourceSetDependent<DocumentationNode> {
        val expectOrCommonSourceSet = documentable.getExpectOrCommonSourceSet()
        // Only transform the expect/common source set, because that's the one used for KMP display
        return documentation.mapValues { [sourceSet, documentationNode] ->
            if (sourceSet.sourceSetID == expectOrCommonSourceSet.sourceSetID) {
                transform(documentationNode)
            } else {
                documentationNode
            }
        }
    }

    context(documentable: Documentable, withSources: WithSources?)
    private fun transform(documentationNode: DocumentationNode): DocumentationNode {
        return documentationNode.copy(
            children = documentationNode.children.mapNotNull { transform(it) },
        )
    }

    /**
     * Updates the [DocTag]s inside the [tagWrapper], returning the new wrapper.
     *
     * If the root [DocTag] is dropped and the wrapper doesn't have additional data, returns `null`
     * to drop the wrapper.
     */
    context(documentable: Documentable, withSources: WithSources?)
    private fun transform(tagWrapper: TagWrapper): TagWrapper? {
        // TODO(b/599424944): support attr tag
        if (tagWrapper is CustomTagWrapper && tagWrapper.name == "attr") return tagWrapper

        // Drop wrappers that won't be used for a classlike
        if (documentable is DClasslike) {
            when (tagWrapper) {
                // [Constructor] tags will be rendered through the primary constructor
                is Constructor -> return null
                // [Property] tags will be rendered through the corresponding property as long as it
                // exists
                is Property -> {
                    if (documentable.properties.any { it.name == tagWrapper.name }) {
                        return null
                    }
                }
                // [Parameter] tags will be rendered through the corresponding primary constructor
                // parameter and/or property as long as it exists
                is Param -> {
                    val primaryCtor =
                        (documentable as? WithConstructors)?.constructors?.singleOrNull {
                            it.extra[PrimaryConstructorExtra] != null
                        }
                    val hasMatchingPrimaryCtorParam =
                        primaryCtor?.parameters?.any { it.name == tagWrapper.name } == true
                    if (
                        hasMatchingPrimaryCtorParam ||
                            documentable.properties.any { it.name == tagWrapper.name }
                    ) {
                        return null
                    }
                }
                else -> {}
            }
        }

        // Workaround for not being able to interleave samples: AndroidX replaces `@sample` tags
        // with `@author` tags, convert them back to samples.
        val tagWrapper =
            if (tagWrapper is Author) {
                convertAuthorToSample(tagWrapper)
            } else {
                tagWrapper
            }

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
    context(documentable: Documentable, withSources: WithSources?)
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

        // Skip transforming text within special tags like code blocks.
        val transformedChildren =
            when (docTag) {
                is DocumentationLink -> {
                    return validateDocTag(docTag)
                }
                is Code,
                is Var,
                is A,
                is Img,
                is Pre -> docTag.children
                else -> transformDocTagsMergingText(docTag.children)
            }

        val transformedParams =
            docTag.params.mapValues { (key, value) ->
                when (key) {
                    // Replace the `{@docRoot}` tag in links
                    "href" -> value.handleDocRoot()
                    else -> value
                }
            }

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
    context(documentable: Documentable, withSources: WithSources?)
    private fun extractCustomDocTags(text: Text): DocTag {
        val results = CustomDocTags.DOC_TAG_PATTERN.matcher(text.body).results().toList()
        // If there are no custom tags, return the text as is.
        if (results.isEmpty()) {
            checkForSymbols(text.body)
            return text
        }

        // Index (exclusive) of the end of the last range that was added to the list
        var lastCharIndex = 0
        val splitTags = buildList {
            for (match in results) {
                // Pull out the chunk of text between [lastCharIndex] and the start of this match,
                // and add it as a [Text] element.
                val lastText = text.body.substring(lastCharIndex, match.start()).trimEnd()
                if (lastText.isNotEmpty()) {
                    checkForSymbols(lastText)
                    add(Text(body = lastText, params = text.params))
                }
                lastCharIndex = match.end()

                // Add the matched custom tag.
                val name = match.group(1)
                context(logger) { CustomDocTags.warnOnInvalidDocTag(name) }
                val body = match.group(2)
                val children =
                    body?.let {
                        // If there are leading/trailing spaces, move them from the surrounding text
                        // tags into the custom tag. This way, they'll be displayed if the contents
                        // of this tag are displayed as-is, but if the contents are transformed,
                        // there won't be extra spaces.
                        val hasPrecedingSpace =
                            text.body.getOrNull(match.start() - 1)?.isWhitespace() ?: false
                        val hasFollowingSpace =
                            text.body.getOrNull(lastCharIndex)?.isWhitespace() ?: false
                        val initialSpace = if (hasPrecedingSpace) " " else ""
                        val finalSpace = if (hasFollowingSpace) " " else ""
                        // Remove the following space from the next chunk of text
                        if (hasFollowingSpace) {
                            lastCharIndex += 1
                        }
                        listOf(Text(body = initialSpace + body + finalSpace))
                    } ?: emptyList()
                add(CustomDocTag(name = name, children = children))
            }
            // Add the final chunk of text after the final match as a [Text] element.
            val lastText = text.body.substring(lastCharIndex)
            if (lastText.isNotEmpty()) {
                checkForSymbols(lastText)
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
    context(documentable: Documentable, withSources: WithSources?)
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
     * Dackka does not support the `@author` tag. To work around a parser issue with `@sample` (see
     * b/427708573), these tags are rewritten to `@author #@sample` in a preprocessing step. If the
     * [Author] tag is used for this purpose, convert it to a [Sample].
     *
     * Returns the converted [Sample], or the original [Author] tag if it didn't contain a sample.
     */
    private fun convertAuthorToSample(author: Author): TagWrapper {
        // The first child will contain the sample name
        val firstTag = author.root.children.firstOrNull() ?: return author
        // Find the name, and any additional content in the first child
        val [name, additionalTag] = extractSampleName(firstTag)

        return if (name == null) {
            // This was not a sample tag, return the original
            author
        } else {
            // This was a sample tag, add the remaining non-sample text from the first tag to the
            // remaining child tags
            val newChildren = buildList {
                additionalTag?.let { add(it) }
                addAll(author.root.children.drop(1))
            }
            Sample(name = name, root = author.root.copy(children = newChildren))
        }
    }

    /**
     * Searches the [root] recursively for Kotlin-style samples (`#@sample identifier`), which have
     * been updated in a pre-processing step to be contained within `@author` tags to work around a
     * parsing issue (see b/427708573).
     *
     * Returns a pair with the name of the sample, if found, and a list of other tags which were not
     * part of the sample name.
     */
    private fun extractSampleName(root: DocTag): Pair<String?, DocTag?> {
        when (root) {
            is Text -> {
                // This isn't a workaround for the sample tag
                if (!root.body.startsWith("#@sample")) return null to null

                // Find the sample name, and split out any additional text into its own tag
                val nameAndAdditionalText = root.body.substringAfter("#@sample").trimStart()
                val name = nameAndAdditionalText.substringBefore(" ").removeSuffix("()")
                val additionalText =
                    nameAndAdditionalText.substringAfter(
                        delimiter = " ",
                        missingDelimiterValue = "",
                    )
                val additionalTag =
                    if (additionalText.isNotEmpty()) {
                        Text(additionalText)
                    } else {
                        null
                    }
                return name to additionalTag
            }
            is P -> {
                // Check the first child for the sample tag
                val [sampleName, additionalTag] = extractSampleName(root.children.first())
                if (sampleName == null) {
                    return null to null
                } else {
                    // If this was a sample tag, add the additional text content to the remaining
                    // children of this tag. If there are still contents, use the new P tag
                    val newChildren = buildList {
                        additionalTag?.let { add(it) }
                        addAll(root.children.drop(1))
                    }
                    val newTag =
                        if (newChildren.isNotEmpty()) {
                            root.copy(children = newChildren)
                        } else {
                            null
                        }
                    return sampleName to newTag
                }
            }
            // Having non-text components on the same line as a samples is not supported
            else -> throw RuntimeException("considered invalid type ${root.className} for sample")
        }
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

    private val camelCase = "\\b[a-zA-Z]+(?:[A-Z][a-z0-9]*)+\\b".toRegex()
    private val snakeCase = "\\b[a-zA-Z]+(_[a-zA-Z0-9]*)+\\b".toRegex()
    private val allCaps = "[a-z]?[A-Z][A-Z0-9]*(s|ed)??".toRegex()

    /**
     * When there is an [unformattedIdentifierAllowlist] and the [documentable] should have checks
     * applied, checks the [text] for strings that look like identifiers (camel or snake case).
     */
    context(documentable: Documentable, withSources: WithSources?)
    private fun checkForSymbols(text: String) {
        if (unformattedIdentifierAllowlist == null) return
        if (documentable.skipDocumentationChecks()) return
        val results =
            (camelCase.findAll(text) + snakeCase.findAll(text))
                .filter {
                    // Skip allowlisted identifiers, and allow all-caps strings as these are often
                    // acronyms that don't need formatting.
                    it.value !in unformattedIdentifierAllowlist && !allCaps.matches(it.value)
                }
                .map { it.value }
                .toSet()
        for (result in results) {
            logger.printWarningFor(
                baseMessage = "Use link or code formatting for \"$result\"",
                documentableWithError = documentable,
                containingDocumentable = withSources as? Documentable,
            )
        }
    }

    /**
     * When the [documentable] should have checks applied, checks the [documentationLink] does not
     * point back to the same item or to a hidden item.
     *
     * If the link does point to a hidden item, attempts to reroute it to a visible overload.
     */
    context(documentable: Documentable, withSources: WithSources?)
    private fun validateDocTag(documentationLink: DocumentationLink): DocumentationLink {
        val skipChecks = documentable.skipDocumentationChecks()
        val dri = documentationLink.dri
        if (!skipChecks && dri == documentable.dri) {
            logger.printWarningFor(
                baseMessage =
                    "Doc comment contains a self-link to the same item (use code formatting instead)",
                documentableWithError = documentable,
                containingDocumentable = withSources as? Documentable,
            )
        } else if (hasBeenHidden(dri)) {
            val hiddenItem = hiddenDocumentablesGraph[dri]!!
            // If this link can be rerouted to a visible item instead, return that link
            findVisibleOverload(dri, hiddenItem)?.let { newDri ->
                return documentationLink.copy(dri = newDri)
            }
            // Otherwise, warn on the hidden link
            if (!skipChecks) {
                val driString =
                    dri.fullName +
                        dri.callable?.name?.let { "#$it" }.orEmpty() +
                        if (dri.target != PointingToDeclaration) {
                            "#${hiddenItem.name}"
                        } else {
                            ""
                        }
                logger.printWarningFor(
                    "Reference in documentation to hidden element `$driString`",
                    documentableWithError = documentable,
                    containingDocumentable = withSources as? Documentable,
                )
            }
        }
        return documentationLink
    }

    /**
     * For hidden callables, there might be a visible overload that can be linked to instead, since
     * KDoc link syntax doesn't allow specifying an overload. Returns the [DRI] of a visible
     * overload if one is found.
     */
    context(documentable: Documentable)
    private fun findVisibleOverload(hiddenDri: DRI, hiddenItem: Documentable): DRI? {
        if (hiddenDri.callable != null) {
            // Look for the containing class or package
            val containingElementDri =
                hiddenDri.copy(callable = null, extra = null, target = PointingToDeclaration)
            val containingElement =
                dModule.packages
                    .firstOrNull { it.dri.packageName == containingElementDri.packageName }
                    ?.dfs { it.dri == containingElementDri } ?: return null

            when (hiddenItem) {
                is DParameter -> {
                    // Check if this is a primary constructor parameter. If so, a link might have
                    // been routed here instead of to a property or function with the same name.
                    // Otherwise, it isn't clear how to reroute the link.
                    val hiddenContainingCallable =
                        hiddenDocumentablesGraph[hiddenDri.copy(target = PointingToDeclaration)]
                    if (
                        (hiddenContainingCallable as? DFunction)?.extra[PrimaryConstructorExtra] ==
                            null
                    )
                        return null
                }
            }

            // Look for a visible overload.
            return containingElement.children
                .firstOrNull {
                    it.name == hiddenItem.name && it.dri != documentable.dri
                }
                ?.dri
        }
        return null
    }
}
