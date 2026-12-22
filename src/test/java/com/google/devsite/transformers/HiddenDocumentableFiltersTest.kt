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
import com.google.devsite.hasBeenHidden
import com.google.devsite.testing.defaultPluginsConfiguration
import org.jetbrains.dokka.links.Callable
import org.jetbrains.dokka.links.DRI
import org.junit.Test

class HiddenDocumentableFiltersTest : BaseTransformerTest() {
    override val defaultConfiguration = createDokkaConfiguration(defaultPluginsConfiguration)

    @Test
    fun `Inherited Kotlin members of hidden subclass are not added to hidden set`() {
        testTransformer(
            """
            /src/com/sample/otherpkg/OtherPkgSuper.kt
            package com.sample.otherpkg
            open class OtherPkgSuper {
                fun otherPkgFun() = Unit
            }

            /src/com/sample/inherited/Classes.kt
            package com.sample.inherited
            import com.sample.otherpkg.OtherPkgSuper
            open class PublicSuper : OtherPkgSuper() {
                fun inheritedFun(param: Int) = Unit
                val inheritedProp: Int = 0
                open fun overriddenFun() = Unit

                /** @hide */
                class HiddenInner : PublicSuper()
            }

            /** @hide */
            class HiddenSub : PublicSuper() {
                fun hiddenOwnFun() = Unit
                override fun overriddenFun() = Unit
            }
            """,
        ) { dModule ->
            val inheritedPkg = dModule.packages.single { it.name == "com.sample.inherited" }
            val publicSuper = inheritedPkg.classlikes.single { it.name == "PublicSuper" }
            val inheritedFun = publicSuper.functions.single { it.name == "inheritedFun" }
            val inheritedProp = publicSuper.properties.single { it.name == "inheritedProp" }
            val overriddenFun = publicSuper.functions.single { it.name == "overriddenFun" }
            val otherPkgFun =
                dModule.packages
                    .single { it.name == "com.sample.otherpkg" }
                    .classlikes
                    .single { it.name == "OtherPkgSuper" }
                    .functions
                    .single { it.name == "otherPkgFun" }

            // Public superclass members (same-package, cross-package, and outer class) are not
            // hidden.
            assertThat(hasBeenHidden(publicSuper.dri)).isFalse()
            assertThat(hasBeenHidden(inheritedFun.dri)).isFalse()
            assertThat(hasBeenHidden(inheritedFun.parameters.single().dri)).isFalse()
            assertThat(hasBeenHidden(inheritedProp.dri)).isFalse()
            assertThat(hasBeenHidden(inheritedProp.getter!!.dri)).isFalse()
            assertThat(hasBeenHidden(overriddenFun.dri)).isFalse()
            assertThat(hasBeenHidden(otherPkgFun.dri)).isFalse()

            // Hidden subclasses and their own declared/overridden members are hidden.
            assertThat(hasBeenHidden(DRI("com.sample.inherited", "HiddenSub"))).isTrue()
            assertThat(
                    hasBeenHidden(
                        DRI(
                            "com.sample.inherited",
                            "HiddenSub",
                            Callable(name = "hiddenOwnFun", params = emptyList()),
                        ),
                    ),
                )
                .isTrue()
            assertThat(
                    hasBeenHidden(
                        DRI(
                            "com.sample.inherited",
                            "HiddenSub",
                            Callable(name = "overriddenFun", params = emptyList()),
                        ),
                    ),
                )
                .isTrue()
            assertThat(hasBeenHidden(DRI("com.sample.inherited", "PublicSuper.HiddenInner")))
                .isTrue()
        }
    }

    @Test
    fun `Inherited Java static and instance members of hidden subclass are not added to hidden set`() {
        testTransformer(
            """
            /src/com/sample/inheritedjava/PublicJavaSuper.java
            package com.sample.inheritedjava;
            public class PublicJavaSuper {
                public static final int STATIC_CONST = 1;
                public static void staticMethod() {}
                public void instanceMethod() {}
            }

            /src/com/sample/inheritedjava/HiddenJavaSub.java
            package com.sample.inheritedjava;
            /** @hide */
            public class HiddenJavaSub extends PublicJavaSuper {
                public void hiddenMethod() {}
            }
            """,
        ) { dModule ->
            val pkg = dModule.packages.single { it.name == "com.sample.inheritedjava" }
            val publicSuper = pkg.classlikes.single { it.name == "PublicJavaSuper" }
            val staticConst = publicSuper.properties.single { it.name == "STATIC_CONST" }
            val staticMethod = publicSuper.functions.single { it.name == "staticMethod" }
            val instanceMethod = publicSuper.functions.single { it.name == "instanceMethod" }

            assertThat(hasBeenHidden(staticConst.dri)).isFalse()
            assertThat(hasBeenHidden(staticMethod.dri)).isFalse()
            assertThat(hasBeenHidden(instanceMethod.dri)).isFalse()

            assertThat(hasBeenHidden(DRI("com.sample.inheritedjava", "HiddenJavaSub"))).isTrue()
            assertThat(
                    hasBeenHidden(
                        DRI(
                            "com.sample.inheritedjava",
                            "HiddenJavaSub",
                            Callable(name = "hiddenMethod", params = emptyList()),
                        ),
                    ),
                )
                .isTrue()
        }
    }

    @Test
    fun `Nested classes and companion members of hidden class are added to hidden set`() {
        testTransformer(
            """
            /src/com/sample/HiddenOuter.kt
            package com.sample
            /** @hide */
            class HiddenOuter {
                class Nested {
                    fun nestedFun() = Unit
                }

                companion object {
                    val COMPANION_VAL: Int = 1
                    fun companionFun() = Unit
                }
            }
            class Foo
            """,
        ) { _ ->
            assertThat(hasBeenHidden(DRI("com.sample", "HiddenOuter"))).isTrue()
            assertThat(hasBeenHidden(DRI("com.sample", "HiddenOuter.Nested"))).isTrue()
            assertThat(
                    hasBeenHidden(
                        DRI(
                            "com.sample",
                            "HiddenOuter.Nested",
                            Callable(name = "nestedFun", params = emptyList()),
                        ),
                    ),
                )
                .isTrue()
            assertThat(hasBeenHidden(DRI("com.sample", "HiddenOuter.Companion"))).isTrue()
            assertThat(
                    hasBeenHidden(
                        DRI(
                            "com.sample",
                            "HiddenOuter.Companion",
                            Callable(
                                name = "COMPANION_VAL",
                                params = emptyList(),
                                isProperty = true,
                            ),
                        ),
                    ),
                )
                .isTrue()
            assertThat(
                    hasBeenHidden(
                        DRI(
                            "com.sample",
                            "HiddenOuter.Companion",
                            Callable(name = "companionFun", params = emptyList()),
                        ),
                    ),
                )
                .isTrue()
        }
    }

    @Test
    fun `Classes and members inside a hidden package are added to hidden set`() {
        testTransformer(
            """
            /src/com/sample/hiddenpkg/package-info.java
            /** @hide */
            package com.sample.hiddenpkg;

            /src/com/sample/hiddenpkg/HiddenPkgJava.java
            package com.sample.hiddenpkg;
            public class HiddenPkgJava {}

            /src/com/sample/hiddenpkg/HiddenPkgKotlin.kt
            package com.sample.hiddenpkg
            class HiddenPkgKotlin {
                fun kotlinFun() = Unit
            }

            /src/com/sample/hiddenpkg/sub/SubPkgClass.kt
            package com.sample.hiddenpkg.sub
            class SubPkgClass
            """,
        ) { dModule ->
            assertThat(dModule.packages).isEmpty()
            assertThat(hasBeenHidden(DRI(packageName = "com.sample.hiddenpkg"))).isTrue()
            assertThat(hasBeenHidden(DRI("com.sample.hiddenpkg", "HiddenPkgJava"))).isTrue()
            assertThat(hasBeenHidden(DRI("com.sample.hiddenpkg", "HiddenPkgKotlin"))).isTrue()
            assertThat(
                    hasBeenHidden(
                        DRI(
                            "com.sample.hiddenpkg",
                            "HiddenPkgKotlin",
                            Callable(name = "kotlinFun", params = emptyList()),
                        ),
                    ),
                )
                .isTrue()
            assertThat(hasBeenHidden(DRI("com.sample.hiddenpkg.sub", "SubPkgClass"))).isTrue()
        }
    }
}
