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

package com.google.devsite.renderer.converters

import com.google.common.truth.Truth.assertThat
import com.google.devsite.testing.ConverterTestBase
import org.jetbrains.dokka.links.DRI
import org.junit.Test

internal class DocumentablesHelpersTest : ConverterTestBase() {

    @Test
    fun `explodedClasslikes and explodedNestedClasslikes collect nested types without outer type`() {
        val module =
            """
            |public class Outer {
            |    public void outerMethod() {}
            |    public static class Inner {
            |        public static class Deep {}
            |    }
            |    public enum Mode {
            |        FAST;
            |        public static class InEnum {}
            |    }
            |}
            """
                .render(java = true)

        val pkg = module.packages.single()
        val allNames = pkg.explodedClasslikes.map { it.name }
        assertThat(allNames).containsAtLeast("Outer", "Inner", "Deep", "Mode", "InEnum")

        val outer = module.explicitClasslike("Outer")
        val nestedNames = outer.explodedNestedClasslikes.map { it.name }
        assertThat(nestedNames).containsExactly("Inner", "Deep", "Mode", "InEnum")
    }

    @Test
    fun `modifiers and getExtraModifiers extract visibility, modality, and extra modifiers`() {
        val ktModule =
            """
            |suspend inline fun transform(vararg items: String): Int = items.size
            """
                .render()

        val fn = ktModule.function("transform")!!
        val sourceSet = fn.getExpectOrCommonSourceSet()
        assertThat(fn.modifiers(sourceSet)).containsAtLeast("public", "suspend", "inline")
        val param = fn.parameters.single()
        assertThat(param.getExtraModifiers(sourceSet)).contains("vararg")
    }

    @Test
    fun `DRI fullName uses dot when needed`() {
        val packageOnly = DRI(packageName = "test.pkg")
        assertThat(packageOnly.fullName).isEqualTo("test.pkg")
        val classOnly = DRI(classNames = "Foo")
        assertThat(classOnly.fullName).isEqualTo("Foo")
        val packageAndClass = DRI(packageName = "test.pkg", classNames = "Foo")
        assertThat(packageAndClass.fullName).isEqualTo("test.pkg.Foo")
    }
}
