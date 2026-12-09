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

import com.google.common.truth.Truth.assertThat
import com.google.devsite.testing.defaultPluginsConfiguration
import org.jetbrains.dokka.model.Documentable
import org.jetbrains.dokka.model.asPrintableTree
import org.jetbrains.dokka.model.doc.CustomDocTag
import org.jetbrains.dokka.model.doc.DocTag
import org.jetbrains.dokka.model.doc.DocumentationLink
import org.jetbrains.dokka.model.doc.DocumentationNode
import org.jetbrains.dokka.model.doc.TagWrapper
import org.jetbrains.dokka.model.doc.Text
import org.junit.Test

class DocumentationContentsTransformerTest : BaseTransformerTest() {
    override val defaultConfiguration = createDokkaConfiguration(defaultPluginsConfiguration)

    @Test
    fun `docRoot is handled in html link in java`() {
        testTransformer(
            """
            /src/com/sample/Foo.java
            package com.example;
            /** Click <a href="{@docRoot}guide">here</a>. */
            public class Foo {}
            """
        ) { dModule ->
            val fooClass = dModule.packages[0].classlikes.single()
            fooClass.assertDocumentationContents(
                """
                DocumentationNode
                └─ Description
                   └─ P(params={})
                      ├─ Text(body="Click ", params={})
                      ├─ A(params={href=/guide})
                      │  └─ Text(body="here", params={})
                      └─ Text(body=".", params={})
                """
                    .trimIndent()
            )
        }
    }

    @Test
    fun `docRoot is handled in html link in kotlin`() {
        testTransformer(
            """
            /src/com/sample/Foo.kt
            package com.example
            /** Click <a href="{@docRoot}guide">here</a>. */
            class Foo
            """
        ) { dModule ->
            val fooClass = dModule.packages[0].classlikes.single()
            fooClass.assertDocumentationContents(
                """
                DocumentationNode
                └─ Description
                   └─ P(params={})
                      ├─ Text(body="Click ", params={})
                      ├─ Text(body="<a href="/guide">", params={content-type=html})
                      ├─ Text(body="here", params={})
                      ├─ Text(body="</a>", params={content-type=html})
                      └─ Text(body=".", params={})
                """
                    .trimIndent()
            )
        }
    }

    /** Checks that the structure of the item's documentation is as expected. */
    private fun Documentable.assertDocumentationContents(expectedContents: String) {
        // Customize printing to reduce duplicate contents (the default includes an element's
        // children on each line).
        val actualContents =
            documentation.values
                .single()
                .asPrintableTree { item ->
                    when (item) {
                        is DocumentationNode -> append("DocumentationNode")
                        is TagWrapper -> append(item.javaClass.simpleName)
                        is Text -> append("Text(body=\"${item.body}\", params=${item.params})")
                        is DocumentationLink ->
                            append("DocumentationLink(dri=${item.dri}, params=${item.params})")
                        is CustomDocTag ->
                            append("CustomDocTag(name=${item.name}, params=${item.params})")
                        is DocTag -> append(item.javaClass.simpleName + "(params=${item.params})")
                        else -> append(item.toString())
                    }
                }
                .trim()
        assertThat(actualContents).isEqualTo(expectedContents)
    }
}
