@file:Suppress("DEPRECATION")
@file:OptIn(ExperimentalKotlinGradlePluginApi::class)

import org.jetbrains.kotlin.gradle.ExperimentalKotlinGradlePluginApi
import org.jetbrains.kotlin.gradle.plugin.KotlinSourceSetTree
import org.jetbrains.kotlin.gradle.plugin.mpp.KotlinNativeTarget
import org.jetbrains.kotlin.gradle.plugin.mpp.KotlinNativeTargetWithHostTests
import org.jetbrains.kotlin.gradle.plugin.mpp.NativeBuildType
import org.jetbrains.kotlin.gradle.targets.native.tasks.KotlinNativeTest
import javax.xml.parsers.DocumentBuilderFactory

plugins {
    alias(libs.plugins.kotlin.multiplatform)
}


val KotlinSourceSetTree.Companion.baselineTest: KotlinSourceSetTree
    get() = KotlinSourceSetTree("baselineTest")

val KotlinSourceSetTree.Companion.regressedTest: KotlinSourceSetTree
    get() = KotlinSourceSetTree("regressedTest")

fun KotlinNativeTargetWithHostTests.configureTests() {
    val baselineTest = compilations.create("baselineTest")
    val regressedTest = compilations.create("regressedTest")

    binaries.test("baseline", listOf(NativeBuildType.DEBUG, NativeBuildType.RELEASE)) {
        compilation = baselineTest
    }

    binaries.test("regressed", listOf(NativeBuildType.DEBUG, NativeBuildType.RELEASE)) {
        compilation = regressedTest
    }

    testRuns.create("baselineDebug") {
        setExecutionSourceFrom(binaries.getTest("baseline", NativeBuildType.DEBUG))
    }

    testRuns.create("regressedDebug") {
        setExecutionSourceFrom(binaries.getTest("regressed", NativeBuildType.DEBUG))
    }

    testRuns.create("baselineRelease") {
        setExecutionSourceFrom(binaries.getTest("baseline", NativeBuildType.RELEASE))
    }

    testRuns.create("regressedRelease") {
        setExecutionSourceFrom(binaries.getTest("regressed", NativeBuildType.RELEASE))
    }
}

kotlin {
    macosX64()
    macosArm64()
    linuxArm64()
    linuxX64()
    mingwX64()

    targets.withType<KotlinNativeTargetWithHostTests>()
        .configureEach { configureTests() }

    applyDefaultHierarchyTemplate {
        withSourceSetTree(
            KotlinSourceSetTree.baselineTest,
            KotlinSourceSetTree.regressedTest,
        )
    }

    sourceSets {
        val commonBaselineTest by getting
        val commonRegressedTest by getting

        commonBaselineTest.kotlin.srcDir("src/test/kotlin")
        commonRegressedTest.kotlin.srcDir("src/test/kotlin")

        commonBaselineTest.dependencies {
            implementation(libs.kotlin.test)
            implementation(libs.kotlinx.coroutines.test)
            implementation(libs.kotlinx.coroutines.core)
            implementation(libs.atomicfu.baseline)
        }

        commonRegressedTest.dependencies {
            implementation(libs.kotlin.test)
            implementation(libs.kotlinx.coroutines.test)
            implementation(libs.kotlinx.coroutines.core)
            implementation(libs.atomicfu.regressed)
        }
    }
}


tasks.register("printNativeTestSummary") {
    group = "verification"

    val resultsDir = layout.buildDirectory.dir("test-results")

    doLast {
        val resultsDir = resultsDir.get().asFile

        if (!resultsDir.exists()) {
            println("No test results found.")
            return@doLast
        }

        data class Result(
            val testName: String, val prefix: String, val variant: String,
            val suite: String, val time: Double
        )

        val variants = listOf("BaselineDebug", "RegressedDebug", "BaselineRelease", "RegressedRelease")
        val factory = DocumentBuilderFactory.newInstance()

        resultsDir.walkTopDown()
            .filter { it.isFile && it.name.startsWith("TEST-") && it.extension == "xml" }
            .flatMap { file ->
                val suiteNode = factory.newDocumentBuilder().parse(file).documentElement
                val suitePrefix = suiteNode.getAttribute("name").substringBefore(".")

                val variant = variants.firstOrNull { suitePrefix.endsWith("${it}Test") } ?: "Other"
                val prefix = if (variant != "Other") suitePrefix.removeSuffix("${variant}Test") else suitePrefix

                val testCases = suiteNode.getElementsByTagName("testcase")

                // Map the NodeList directly into your Result objects
                (0 until testCases.length).map { i ->
                    val attrs = testCases.item(i).attributes
                    Result(
                        testName = attrs.getNamedItem("name").nodeValue.substringBefore("["),
                        prefix = prefix,
                        variant = variant,
                        suite = suitePrefix,
                        time = attrs.getNamedItem("time").nodeValue.toDouble()
                    )
                }
            }
            .sortedWith(
                compareBy<Result> { it.testName }
                    .thenBy { it.prefix }
                    .thenBy { variants.indexOf(it.variant).takeIf { i -> i != -1 } ?: Int.MAX_VALUE }
            )
            .forEach { r ->
                println("${r.testName}[${r.suite}]: ${r.time}")
            }
    }
}