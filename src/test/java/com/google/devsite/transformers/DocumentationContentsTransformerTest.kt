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
import com.google.devsite.testing.createPluginsConfiguration
import com.google.devsite.testing.defaultDevsiteConfiguration
import com.google.devsite.testing.defaultPluginsConfiguration
import org.jetbrains.dokka.DokkaSourceSetID
import org.jetbrains.dokka.model.DClass
import org.jetbrains.dokka.model.Documentable
import org.jetbrains.dokka.model.asPrintableTree
import org.jetbrains.dokka.model.doc.CustomDocTag
import org.jetbrains.dokka.model.doc.CustomTagWrapper
import org.jetbrains.dokka.model.doc.DocTag
import org.jetbrains.dokka.model.doc.DocumentationLink
import org.jetbrains.dokka.model.doc.DocumentationNode
import org.jetbrains.dokka.model.doc.Sample
import org.jetbrains.dokka.model.doc.See
import org.jetbrains.dokka.model.doc.TagWrapper
import org.jetbrains.dokka.model.doc.Text
import org.jetbrains.dokka.model.doc.Throws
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
            """,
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
                    .trimIndent(),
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
            """,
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
                    .trimIndent(),
            )
        }
    }

    @Test
    fun `docRoot is warned on for markdown link in kotlin`() {
        testTransformer(
            """
                /src/com/sample/Foo.kt
                package com.example
                /**
                 * Click [here]({@docRoot}guide)
                 */
                class Foo
            """,
            expectedWarnings =
                listOf(
                    "/src/com/sample/Foo.kt:5 'docRoot' can only be used within HTML links (<a>) in DClass Foo",
                ),
        ) { dModule ->
            val fooClass = dModule.packages[0].classlikes.single()
            fooClass.assertDocumentationContents(
                """
                DocumentationNode
                └─ Description
                   └─ P(params={})
                      └─ CustomDocTag(name=MARKDOWN_FILE, params={})
                         ├─ Text(body="Click", params={})
                         ├─ CustomDocTag(name=docRoot, params={})
                         └─ Text(body="guide", params={})
                """
                    .trimIndent(),
            )
        }
    }

    @Test
    fun `HTML comments are filtered out from java`() {
        testTransformer(
            """
            /src/com/sample/Foo.java
            package com.example;
            /**
              * <h1>Header<!--comment--></h1>
              *
              * <!--inline comment-->
              *
              * <p>Some normal text
              * <!--comment
              * spans
              * multiple
              * lines
              * -->
              *
              * <!--another comment--> Inline<!--with text-->!
             */
            public class Foo {}
            """,
        ) { dModule ->
            val fooClass = dModule.packages[0].classlikes.single()
            fooClass.assertDocumentationContents(
                """
                DocumentationNode
                └─ Description
                   ├─ H1(params={})
                   │  └─ Text(body="Header", params={})
                   └─ P(params={})
                      └─ Text(body="Some normal text Inline!", params={})
                """
                    .trimIndent(),
            )
        }
    }

    @Test
    fun `HTML comments are filtered out from kotlin`() {
        testTransformer(
            """
            /src/com/sample/Foo.kt
            package com.example
            /**
              * # Header<!--comment-->
              *
              * <!--inline comment-->
              *
              * Some normal text
              * <!--comment
              * spans
              * multiple
              * lines
              * -->
              *
              * <!--another comment--> Inline<!--with text-->!
             */
            class Foo
            """,
        ) { dModule ->
            val fooClass = dModule.packages[0].classlikes.single()
            fooClass.assertDocumentationContents(
                """
                DocumentationNode
                └─ Description
                   ├─ H1(params={})
                   │  └─ Text(body="Header", params={})
                   ├─ P(params={})
                   │  └─ Text(body="Some normal text", params={})
                   └─ Text(body=" Inline!", params={content-type=html})
                """
                    .trimIndent(),
            )
        }
    }

    @Test
    fun `HTML comments are preserved inside of java code block`() {
        testTransformer(
            """
            /src/com/sample/Foo.java
            /**
             * <pre>{@code
             * <!--comment within code block-->
             * <tag>xml contents</tag>
             * }<pre>
             */
            public class Foo {}
            """
                .trimIndent(),
        ) { dModule ->
            val fooClass = dModule.packages[0].classlikes.single()
            fooClass.assertDocumentationContents(
                """
                DocumentationNode
                └─ Description
                   └─ Pre(params={lang=java})
                      ├─ CodeBlock(params={lang=java})
                      │  └─ Text(body="
                <!--comment within code block-->
                <tag>xml contents</tag>
                ", params={})
                      └─ Pre(params={lang=java})
                """
                    .trimIndent(),
            )
        }
    }

    @Test
    fun `HTML comments are preserved inside of kotlin code block`() {
        testTransformer(
            """
            /src/com/sample/Foo.kt
            /**
             * ```xml
             * <!--comment within code block-->
             * <tag>xml contents</tag>
             * ```
             */
            class Foo
            """
                .trimIndent(),
        ) { dModule ->
            val fooClass = dModule.packages[0].classlikes.single()
            fooClass.assertDocumentationContents(
                """
                DocumentationNode
                └─ Description
                   └─ CodeBlock(params={lang=xml})
                      ├─ Text(body="<!--comment within code block-->", params={})
                      ├─ Br(params={})
                      └─ Text(body="<tag>xml contents</tag>", params={})
                """
                    .trimIndent(),
            )
        }
    }

    @Test
    fun `HTML comments are filtered from table`() {
        testTransformer(
            """
            /src/test/pkg/Foo.java
            /**
             * <table><!--comment on table-->
             *   <tr>
             *     <th>header</th>
             *     <th><!--comment on th--></th>
             *   </tr>
             *   <tr>
             *     <td><!--comment on td--></td>
             *     <td>data</td>
             *   </tr>
             * </table>
             */
            public class Foo {}
            """
                .trimIndent(),
        ) { dModule ->
            val fooClass = dModule.packages[0].classlikes.single()
            fooClass.assertDocumentationContents(
                """
                DocumentationNode
                └─ Description
                   └─ Table(params={})
                      └─ TBody(params={})
                         ├─ Tr(params={})
                         │  ├─ Th(params={})
                         │  │  └─ Text(body="header", params={})
                         │  └─ Th(params={})
                         └─ Tr(params={})
                            ├─ Td(params={})
                            └─ Td(params={})
                               └─ Text(body="data", params={})
                """
                    .trimIndent(),
            )
        }
    }

    @Test
    fun `Tag wrappers with contents are preserved after filtering HTML comments`() {
        testTransformer(
            """
            /src/com/sample/Foo.java
            /**
             * @param T <!--param comment-->
             * @throws IllegalStateException <!--throws comment-->
             */
            public class Foo<T> {}
            """
                .trimIndent(),
        ) { dModule ->
            val fooClass = dModule.packages[0].classlikes.single()
            fooClass.assertDocumentationContents(
                """
                DocumentationNode
                └─ Throws(name=java.lang.IllegalStateException, exceptionAddress=java.lang/IllegalStateException///PointingToDeclaration/)
                """
                    .trimIndent(),
            )
        }
    }

    @Test
    fun `Extraction of simple custom doc tags`() {
        testTransformer(
            """
            /src/com/sample/Foo.java
            /**
             * {@usesMathJax}
             * Some {@text} with {@custom} {@doc} tags.
             */
            public class Foo {}
            """,
            expectedWarnings =
                listOf(
                    "/src/com/sample/Foo.java:5 Unknown doc tag 'text' in DClass Foo",
                    "/src/com/sample/Foo.java:5 Unknown doc tag 'custom' in DClass Foo",
                    "/src/com/sample/Foo.java:5 Unknown doc tag 'doc' in DClass Foo",
                ),
        ) { dModule ->
            val fooClass = dModule.packages[0].classlikes.single()
            fooClass.assertDocumentationContents(
                """
                DocumentationNode
                └─ Description
                   └─ P(params={})
                      └─ CustomDocTag(name=MARKDOWN_FILE, params={})
                         ├─ CustomDocTag(name=usesMathJax, params={})
                         ├─ Text(body=" Some", params={})
                         ├─ CustomDocTag(name=text, params={})
                         ├─ Text(body=" with", params={})
                         ├─ CustomDocTag(name=custom, params={})
                         ├─ CustomDocTag(name=doc, params={})
                         └─ Text(body=" tags.", params={})
                """
                    .trimIndent(),
            )
        }
    }

    @Test
    fun `Extraction of custom doc tags with content`() {
        testTransformer(
            """
             /src/com/sample/Foo.java
             /**
              * Uses {@custom tags with} content.
              * <p>
              * {@sample path/to/sample.java name}
              */
             public class Foo {}
             """,
            expectedWarnings =
                listOf("/src/com/sample/Foo.java:6 Unknown doc tag 'custom' in DClass Foo"),
        ) { dModule ->
            val fooClass = dModule.packages[0].classlikes.single()
            fooClass.assertDocumentationContents(
                """
                DocumentationNode
                └─ Description
                   ├─ P(params={})
                   │  └─ CustomDocTag(name=MARKDOWN_FILE, params={})
                   │     ├─ Text(body="Uses", params={})
                   │     ├─ CustomDocTag(name=custom, params={})
                   │     │  └─ Text(body=" tags with ", params={})
                   │     └─ Text(body="content. ", params={})
                   └─ P(params={})
                      └─ CustomDocTag(name=sample, params={})
                         └─ Text(body=" path/to/sample.java name", params={})
                """
                    .trimIndent(),
            )
        }
    }

    @Test
    fun `Warnings for invalid doc tags on elements without sources are correct`() {
        testTransformer(
            """
                /src/com/sample/Foo.java
                package com.sample;
                public class Foo {
                    /**
                     * @param i parameter docs with {@invalid tag}
                     */
                    public void foo(int i) {}
                }

                /src/com/sample/package-info.java
                /**
                 * Package docs with {@invalid tag}
                 */
                package com.sample;
            """,
            expectedWarnings =
                listOf(
                    // Warning ends up logged for the parameter and function
                    "/src/com/sample/Foo.java:6 Unknown doc tag 'invalid' in DParameter i",
                    "/src/com/sample/Foo.java:6 Unknown doc tag 'invalid' in DFunction foo",
                    "File location could not be determined. Unknown doc tag 'invalid' in DPackage com.sample",
                ),
        ) {}
    }

    @Test
    fun `Workaround author sample tag is converted back to sample`() {
        testTransformer(
            """
                /src/com/sample/Foo.kt
                package com.sample
                /**
                 * Example sample tag workaround:
                 * @author #@sample com.sample.samples.sampleFunction1
                 * More text.
                 * @author #@sample com.sample.samples.sampleFunction2
                 */
                class Foo
            """,
        ) { dModule ->
            val fooClass = dModule.packages[0].classlikes.single()
            fooClass.assertDocumentationContents(
                """
                DocumentationNode
                ├─ Description
                │  └─ P(params={})
                │     └─ Text(body="Example sample tag workaround:", params={})
                ├─ Sample(name=com.sample.samples.sampleFunction1)
                │  └─ P(params={})
                │     └─ Text(body="More text.", params={})
                └─ Sample(name=com.sample.samples.sampleFunction2)
                """
                    .trimIndent(),
            )
        }
    }

    @Test
    fun `Doc tags are not parsed inside of code blocks`() {
        testTransformer(
            """
            /src/com/sample/Foo.java
            package com.sample;
            /**
             * {@code Inline code using {@tag}}
             */
            public class Foo {}
            """
                .trimIndent(),
        ) { dModule ->
            val fooClass = dModule.packages[0].classlikes.single()
            fooClass.assertDocumentationContents(
                """
                DocumentationNode
                └─ Description
                   └─ P(params={})
                      └─ CodeInline(params={lang=java})
                         └─ Text(body="Inline code using {@tag}", params={})
                """
                    .trimIndent(),
            )
        }
    }

    @Test
    fun `Only expect or common documentation is transformed for KMP`() {
        val configuration = dokkaConfiguration {
            sourceSets {
                sourceSet {
                    name = "commonMain"
                    displayName = "commonMain"
                    sourceRoots = listOf("src/commonMain")
                    analysisPlatform = "common"
                    skipEmptyPackages = true
                }
                sourceSet {
                    name = "jvmMain"
                    displayName = "jvmMain"
                    sourceRoots = listOf("src/jvmMain")
                    analysisPlatform = "jvm"
                    dependentSourceSets = setOf(DokkaSourceSetID("root", "commonMain"))
                    skipEmptyPackages = true
                }
            }
            pluginsConfigurations = defaultPluginsConfiguration
        }

        testTransformer(
            """
            /src/commonMain/com/sample/Foo.kt
            package com.sample
            /** Common <!--common comment--> {@unknownExpect} */
            expect class Foo

            /src/jvmMain/com/sample/Foo.kt
            package com.sample
            /** Jvm <!--jvm comment--> {@unknownActual} */
            actual class Foo

            /** JvmOnly <!--jvm only comment--> {@unknownJvmOnly} */
            class JvmOnly
            """,
            configuration = configuration,
            expectedWarnings =
                listOf(
                    "/src/commonMain/com/sample/Foo.kt:3 Unknown doc tag 'unknownExpect' in DClass Foo",
                    "/src/jvmMain/com/sample/Foo.kt:6 Unknown doc tag 'unknownJvmOnly' in DClass JvmOnly",
                ),
        ) { dModule ->
            val classlikes = dModule.packages.single().classlikes

            val fooClass = classlikes.single { it.name == "Foo" }
            assertThat(fooClass.documentation.keys.map { it.displayName })
                .containsExactly("commonMain", "jvmMain")

            // The expect documentation is transformed
            fooClass.assertDocumentationContents(
                sourceSetName = "commonMain",
                expectedContents =
                    """
                    DocumentationNode
                    └─ Description
                       └─ P(params={})
                          ├─ Text(body="Common ", params={})
                          └─ CustomDocTag(name=unknownExpect, params={})
                    """
                        .trimIndent(),
            )

            // The actual documentation is untouched
            fooClass.assertDocumentationContents(
                sourceSetName = "jvmMain",
                expectedContents =
                    """
                    DocumentationNode
                    └─ Description
                       └─ P(params={})
                          ├─ Text(body="Jvm ", params={})
                          ├─ Text(body="<!--jvm comment-->", params={content-type=html})
                          └─ Text(body=" {@unknownActual}", params={})
                    """
                        .trimIndent(),
            )

            // Platform-only declarations are transformed
            val jvmOnlyClass = classlikes.single { it.name == "JvmOnly" }
            assertThat(jvmOnlyClass.documentation.keys.map { it.displayName })
                .containsExactly("jvmMain")
            jvmOnlyClass.assertDocumentationContents(
                sourceSetName = "jvmMain",
                expectedContents =
                    """
                    DocumentationNode
                    └─ Description
                       └─ P(params={})
                          ├─ Text(body="JvmOnly ", params={})
                          └─ CustomDocTag(name=unknownJvmOnly, params={})
                    """
                        .trimIndent(),
            )
        }
    }

    @Test
    fun `Warnings for unlinked and unformatted code`() {
        testTransformer(
            """
            /src/com/sample/FooBar.kt
            /**
             * Incorrect: The FooBarWrong class uses property foo_bar_wrong
             * Correct: The [FooBarRight] class uses property `foo_bar`
             *
             * KDoc looks like an identifier but is allowlisted
             */
            class FooBar
            class FooBarRight
            """,
            configuration =
                createDokkaConfiguration(
                    createPluginsConfiguration(
                        defaultDevsiteConfiguration.copy(
                            unformattedIdentifierAllowlist = listOf("KDoc"),
                        ),
                    ),
                ),
            expectedWarnings =
                listOf(
                    "/src/com/sample/FooBar.kt:7 Use link or code formatting for \"FooBarWrong\" in DClass FooBar",
                    "/src/com/sample/FooBar.kt:7 Use link or code formatting for \"foo_bar_wrong\" in DClass FooBar",
                ),
        ) {}
    }

    @Test
    fun `No warnings for attr tag`() {
        testTransformer(
            """
            /src/com/sample/Foo.java
            package com.sample;
            /**
             * @attr ref com.sample.R.styleable#AppCompatTextView_drawableTint
             */
            public class Foo {}

            /src/com/sample/R.kt
            class R {
                class styleable {
                    public final static int AppCompatTextView_drawableTint = 0;
                }
            }
            """,
        ) { dModule ->
            val fooClass = dModule.packages[0].classlikes.single()
            fooClass.assertDocumentationContents(
                """
                DocumentationNode
                └─ CustomTagWrapper(name=attr)
                   └─ P(params={})
                      └─ Text(body="ref com.sample.R.styleable#AppCompatTextView_drawableTint", params={})
                """
                    .trimIndent(),
            )
        }
    }

    @Test
    fun `Property, param, and constructor doc tags aren't applied to class`() {
        testTransformer(
            """
                /src/com/sample/Foo.kt
                package com.sample
                /**
                 * Docs for {@class}
                 *
                 * @param T docs for {@generic}
                 * @property t docs for {@property}
                 * @param t docs for {@param}
                 * @constructor docs for {@constructor}
                 */
                class Foo<T>(val t: T)
            """,
            expectedWarnings =
                listOf(
                    "/src/com/sample/Foo.kt:10 Unknown doc tag 'generic' in DTypeParameter T",
                    // Extra copy as dokka propagates this to the constructor
                    "/src/com/sample/Foo.kt:10 Unknown doc tag 'generic' in DTypeParameter T",
                    "/src/com/sample/Foo.kt:10 Unknown doc tag 'generic' in DClass Foo",
                    "/src/com/sample/Foo.kt:10 Unknown doc tag 'generic' in DFunction Foo",
                    "/src/com/sample/Foo.kt:10 Unknown doc tag 'constructor' in DFunction Foo",
                    "/src/com/sample/Foo.kt:10 Unknown doc tag 'property' in DProperty t",
                    "/src/com/sample/Foo.kt:10 Unknown doc tag 'property' in DFunction getT",
                    "/src/com/sample/Foo.kt:10 Unknown doc tag 'class' in DClass Foo",
                    "/src/com/sample/Foo.kt:10 Unknown doc tag 'param' in DFunction Foo",
                    "/src/com/sample/Foo.kt:10 Unknown doc tag 'property' in DParameter t",
                ),
        ) { dModule ->
            val fooClass = dModule.packages[0].classlikes.single()
            fooClass.assertDocumentationContents(
                """
                DocumentationNode
                ├─ Description
                │  └─ P(params={})
                │     └─ CustomDocTag(name=MARKDOWN_FILE, params={})
                │        ├─ Text(body="Docs for", params={})
                │        └─ CustomDocTag(name=class, params={})
                └─ Param
                   └─ P(params={})
                      └─ CustomDocTag(name=MARKDOWN_FILE, params={})
                         ├─ Text(body="docs for", params={})
                         └─ CustomDocTag(name=generic, params={})
                """
                    .trimIndent(),
            )

            fooClass.properties
                .single()
                .assertDocumentationContents(
                    """
                    DocumentationNode
                    └─ Property
                       └─ P(params={})
                          └─ CustomDocTag(name=MARKDOWN_FILE, params={})
                             ├─ Text(body="docs for", params={})
                             └─ CustomDocTag(name=property, params={})
                    """
                        .trimIndent(),
                )

            (fooClass as DClass)
                .constructors
                .single()
                .assertDocumentationContents(
                    """
                    DocumentationNode
                    ├─ Description
                    │  └─ P(params={})
                    │     └─ CustomDocTag(name=MARKDOWN_FILE, params={})
                    │        ├─ Text(body="docs for", params={})
                    │        └─ CustomDocTag(name=constructor, params={})
                    ├─ Param
                    │  └─ P(params={})
                    │     └─ CustomDocTag(name=MARKDOWN_FILE, params={})
                    │        ├─ Text(body="docs for", params={})
                    │        └─ CustomDocTag(name=generic, params={})
                    └─ Param
                       └─ P(params={})
                          └─ CustomDocTag(name=MARKDOWN_FILE, params={})
                             ├─ Text(body="docs for", params={})
                             └─ CustomDocTag(name=param, params={})
                    """
                        .trimIndent(),
                )
        }
    }

    @Test
    fun `Warning for self-link in KDoc`() {
        testTransformer(
            """
            /src/com/sample/Foo.kt
            package com.sample
            /**
             * This is [Foo].
             */
            class Foo
            """,
            expectedWarnings =
                listOf(
                    "/src/com/sample/Foo.kt:5 Doc comment contains a self-link to the same item (use code formatting instead) in DClass Foo",
                ),
        ) {}
    }

    @Test
    fun `Warning for self-link in JavaDoc`() {
        testTransformer(
            """
            /src/com/sample/Foo.java
            package com.sample;
            /**
             * This is {@link Foo}.
             */
            public class Foo {}
            """,
            expectedWarnings =
                listOf(
                    "/src/com/sample/Foo.java:5 Doc comment contains a self-link to the same item (use code formatting instead) in DClass Foo",
                ),
        ) {}
    }

    @Test
    fun `Link to hidden documentable when there is a visible overload`() {
        testTransformer(
            """
            /src/com/sample/Foo.kt
            package com.sample
            import androidx.annotation.RestrictTo
            /**
             * Has a function [foo] and a property [bar]
             */
            class Foo @RestrictTo constructor(bar: String) {
                val bar: String = bar
                @RestrictTo fun foo() = Unit
                fun foo(i: Int) = Unit
            }

            /src/androidx/annotation/RestrictTo.kt
            package androidx.annotation
            annotation class RestrictTo
            """,
            expectedWarnings =
                listOf(
                    "/src/com/sample/Foo.kt:6 Reference in documentation to hidden element `com.sample.Foo#foo` in DClass Foo",
                    "/src/com/sample/Foo.kt:6 Reference in documentation to hidden element `com.sample.Foo#Foo#bar` in DClass Foo",
                ),
        ) { dModule ->
            val fooClass =
                dModule.packages
                    .single { it.name == "com.sample" }
                    .classlikes
                    .single { it.name == "Foo" }
            // Dokka chooses references which are later hidden by dokka with the @hide tag.
            fooClass.assertDocumentationContents(
                """
                DocumentationNode
                └─ Description
                   └─ P(params={})
                      ├─ Text(body="Has a function ", params={})
                      ├─ DocumentationLink(dri=com.sample/Foo/foo/#/PointingToDeclaration/, params={href=[foo]})
                      │  └─ Text(body="foo", params={})
                      ├─ Text(body=" and a property ", params={})
                      └─ DocumentationLink(dri=com.sample/Foo/Foo/#kotlin.String/PointingToCallableParameters(0)/, params={href=[bar]})
                         └─ Text(body="bar", params={})
                """
                    .trimIndent(),
            )
        }
    }

    @Test
    fun `Warn for link to hidden documentable`() {
        testTransformer(
            """
            /src/com/sample/Foo.kt
            package com.sample
            /**
             * Has a function [foo]
             */
            class Foo {
                /** @hide */
                fun foo() = Unit
            }
            """,
            expectedWarnings =
                listOf(
                    "/src/com/sample/Foo.kt:5 Reference in documentation to hidden element `com.sample.Foo#foo` in DClass Foo",
                ),
        ) {}
    }

    /**
     * Checks that the structure of the item's documentation is as expected.
     *
     * If [sourceSetName] is provided, checks the documentation for the source set with that display
     * name; otherwise expects documentation for a single source set.
     */
    private fun Documentable.assertDocumentationContents(
        expectedContents: String,
        sourceSetName: String? = null,
    ) {
        val documentationNode =
            if (sourceSetName == null) {
                documentation.values.single()
            } else {
                documentation.entries.single { it.key.displayName == sourceSetName }.value
            }
        // Customize printing to reduce duplicate contents (the default includes an element's
        // children on each line).
        val actualContents =
            documentationNode
                .asPrintableTree { item ->
                    when (item) {
                        is DocumentationNode -> append("DocumentationNode")
                        is CustomTagWrapper -> append("CustomTagWrapper(name=${item.name})")
                        is Sample -> append("Sample(name=${item.name})")
                        is See -> append("See(name=${item.name}, address=${item.address})")
                        is Throws ->
                            append(
                                "Throws(name=${item.name}, exceptionAddress=${item.exceptionAddress})",
                            )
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
