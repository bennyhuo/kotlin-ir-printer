package com.bennyhuo.kotlin.printer.compiler

import com.bennyhuo.kotlin.compiletesting.extensions.module.KotlinModule
import com.bennyhuo.kotlin.compiletesting.extensions.source.TextBasedModuleInfoLoader
import com.bennyhuo.kotlin.ir.printer.compiler.IrPrinterCompilerPluginRegistrar
import com.bennyhuo.kotlin.ir.printer.compiler.OUTPUT_TYPE_KOTLIN_LIKE
import com.bennyhuo.kotlin.ir.printer.compiler.OUTPUT_TYPE_KOTLIN_LIKE_JC
import com.bennyhuo.kotlin.ir.printer.compiler.OUTPUT_TYPE_RAW_IR
import com.bennyhuo.kotlin.ir.printer.compiler.options.Options
import com.tschuchort.compiletesting.KotlinCompilation
import java.io.File
import org.jetbrains.kotlin.compiler.plugin.ExperimentalCompilerApi
import org.junit.After
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

@OptIn(ExperimentalCompilerApi::class)
class IrPrinterOutputModesTest {

    @After
    fun resetOptions() {
        Options.isOptimizedIrEnabled.set(false)
        Options.indent.set("  ")
        Options.outputType.set(OUTPUT_TYPE_KOTLIN_LIKE_JC)
        Options.outputDirPath.set("")
        Options.outputDirOptPath.set("")
    }

    private fun compileWithPrinter(
        source: String,
        outputType: Int,
        indent: String = "  ",
        enableOptimized: Boolean = false,
        blankOutputDir: Boolean = false
    ): Pair<KotlinModule, Pair<File, File>> {
        val loader = TextBasedModuleInfoLoader(source)
        val moduleInfo = loader.loadSourceModuleInfos().single()
        val module = KotlinModule(
            moduleInfo,
            compilerPluginRegistrars = listOf(IrPrinterCompilerPluginRegistrar())
        )

        val irDir = module.workingDir.resolve("ir-out")
        val irOptDir = module.workingDir.resolve("ir-opt-out")

        Options.outputType.set(outputType)
        Options.indent.set(indent)
        Options.isOptimizedIrEnabled.set(enableOptimized)
        Options.outputDirPath.set(if (blankOutputDir) "" else irDir.path)
        Options.outputDirOptPath.set(if (enableOptimized) irOptDir.path else "")

        module.compile()
        assertEquals(KotlinCompilation.ExitCode.OK, module.compileResult?.exitCode, module.compileResult?.messages)
        return module to (irDir to irOptDir)
    }

    @Test
    fun printsJcStyleForRichKotlinConstructsAndPackages() {
        val source = """
            // SOURCE
            // FILE: Rich.kt
            package com.example.demo

            data class User(val name: String, val age: Int = 18) {
                companion object {
                    fun guest(): User = User("guest")
                }
            }

            fun List<User>.adultNames(): List<String> = filter { it.age >= 18 }.map { it.name }
        """.trimIndent()

        val (_, dirs) = compileWithPrinter(source, OUTPUT_TYPE_KOTLIN_LIKE_JC, indent = "    ")
        val outputFile = dirs.first.resolve("default-module/com/example/demo/Rich.kt")
        assertTrue(outputFile.exists(), "Expected IR file at ${outputFile.path}")

        val printed = outputFile.readText()
        assertTrue(printed.contains("package com.example.demo"), printed)
        assertTrue(printed.contains("class User"), printed)
        assertTrue(printed.contains("fun guest()"), printed)
        assertTrue(printed.contains("fun List<User>.adultNames()"), printed)
        assertTrue(printed.contains("    "), "Expected 4-space indentation in printed output:\n$printed")
    }

    @Test
    fun printsBuiltinKotlinLikeIr() {
        val source = """
            // SOURCE
            // FILE: Builtin.kt
            package sample.builtin

            fun greet(name: String = "world"): String = "hello ${'$'}name"
        """.trimIndent()

        val (_, dirs) = compileWithPrinter(source, OUTPUT_TYPE_KOTLIN_LIKE, indent = "  ")
        val outputFile = dirs.first.resolve("default-module/sample/builtin/Builtin.kt")
        assertTrue(outputFile.exists(), "Expected builtin Kotlin-like IR file at ${outputFile.path}")

        val printed = outputFile.readText()
        assertTrue(printed.contains("package sample.builtin"), printed)
        assertTrue(printed.contains("fun greet"), printed)
    }

    @Test
    fun printsRawIrDump() {
        val source = """
            // SOURCE
            // FILE: Raw.kt
            package sample.raw

            class Box(val value: Int)
        """.trimIndent()

        val (_, dirs) = compileWithPrinter(source, OUTPUT_TYPE_RAW_IR)
        val outputFile = dirs.first.resolve("default-module/sample/raw/Raw.kt")
        assertTrue(outputFile.exists(), "Expected raw IR file at ${outputFile.path}")

        val printed = outputFile.readText()
        assertTrue(printed.contains("FILE fqName:sample.raw fileName:"), printed)
        assertTrue(printed.contains("/Raw.kt"), printed)
        assertTrue(printed.contains("CLASS CLASS name:Box"), printed)
    }

    @Test
    fun printsBothUnoptimizedAndOptimizedJvmIrWhenEnabled() {
        val source = """
            // SOURCE
            // FILE: Lowered.kt
            package sample.opt

            fun compute(x: Int, y: Int = 10): Int = x + y
        """.trimIndent()

        val (_, dirs) = compileWithPrinter(
            source,
            OUTPUT_TYPE_KOTLIN_LIKE_JC,
            enableOptimized = true
        )
        val irFile = dirs.first.resolve("default-module/sample/opt/Lowered.kt")
        val optFile = dirs.second.resolve("default-module/sample/opt/Lowered.kt")

        assertTrue(irFile.exists(), "Expected unoptimized IR file at ${irFile.path}")
        assertTrue(optFile.exists(), "Expected optimized IR file at ${optFile.path}")

        val optPrinted = optFile.readText()
        assertTrue(optPrinted.contains("compute\$default"), "Expected JVM lowered default stub in optimized IR:\n$optPrinted")
    }

    @Test
    fun blankOutputDirSkipsWritingWithoutError() {
        val source = """
            // SOURCE
            // FILE: Empty.kt
            fun noop() {}
        """.trimIndent()

        val (_, dirs) = compileWithPrinter(source, OUTPUT_TYPE_KOTLIN_LIKE_JC, blankOutputDir = true)
        assertFalse(dirs.first.exists())
    }
}
