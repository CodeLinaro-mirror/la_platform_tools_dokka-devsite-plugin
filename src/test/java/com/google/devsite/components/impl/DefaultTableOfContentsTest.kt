/*
 * Copyright 2020 The Android Open Source Project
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

package com.google.devsite.components.impl

import com.google.common.truth.Truth.assertThat
import com.google.devsite.components.pages.TableOfContents.Params
import com.google.devsite.components.testing.NoopTocPackage
import org.junit.Test

class DefaultTableOfContentsTest {
    @Test
    fun `Toc renders correctly`() {
        val component =
            DefaultTableOfContents(
                Params(
                    classesUrl = "classes.html",
                    packagesUrl = "packages.html",
                    composablesUrl = null,
                    modifiersUrl = null,
                    packages = listOf(NoopTocPackage, NoopTocPackage),
                ),
            )

        val output = buildString { component.render(this) }.trim()

        assertThat(output)
            .isEqualTo(
                """
toc:
- title: "Class Index"
  path: "classes.html"

- title: "Package Index"
  path: "packages.html"

noop

noop
            """
                    .trim(),
            )
    }

    @Test
    fun `Toc renders correctly with composables`() {
        val component =
            DefaultTableOfContents(
                Params(
                    classesUrl = "classes.html",
                    packagesUrl = "packages.html",
                    composablesUrl = "composables.html",
                    modifiersUrl = null,
                    packages = listOf(NoopTocPackage, NoopTocPackage),
                ),
            )

        val output = buildString { component.render(this) }.trim()

        assertThat(output)
            .isEqualTo(
                """
toc:
- title: "Class Index"
  path: "classes.html"

- title: "Package Index"
  path: "packages.html"

- title: "Composable Index"
  path: "composables.html"

noop

noop
            """
                    .trim(),
            )
    }

    @Test
    fun `Toc renders correctly with modifiers`() {
        val component =
            DefaultTableOfContents(
                Params(
                    classesUrl = "classes.html",
                    packagesUrl = "packages.html",
                    composablesUrl = null,
                    modifiersUrl = "modifiers.html",
                    packages = listOf(NoopTocPackage, NoopTocPackage),
                ),
            )

        val output = buildString { component.render(this) }.trim()

        assertThat(output)
            .isEqualTo(
                """
toc:
- title: "Class Index"
  path: "classes.html"

- title: "Package Index"
  path: "packages.html"

- title: "Modifier Index"
  path: "modifiers.html"

noop

noop
            """
                    .trim(),
            )
    }

    @Test
    fun `Toc renders correctly with composables and modifiers`() {
        val component =
            DefaultTableOfContents(
                Params(
                    classesUrl = "classes.html",
                    packagesUrl = "packages.html",
                    composablesUrl = "composables.html",
                    modifiersUrl = "modifiers.html",
                    packages = listOf(NoopTocPackage, NoopTocPackage),
                ),
            )

        val output = buildString { component.render(this) }.trim()

        assertThat(output)
            .isEqualTo(
                """
toc:
- title: "Class Index"
  path: "classes.html"

- title: "Package Index"
  path: "packages.html"

- title: "Composable Index"
  path: "composables.html"

- title: "Modifier Index"
  path: "modifiers.html"

noop

noop
            """
                    .trim(),
            )
    }
}
