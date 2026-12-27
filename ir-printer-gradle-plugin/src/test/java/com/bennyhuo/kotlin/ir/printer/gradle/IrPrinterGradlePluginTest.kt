package com.bennyhuo.kotlin.ir.printer.gradle

import com.bennyhuo.kotlin.ir.printer.BuildConfig
import com.bennyhuo.kotlin.ir.printer.gradle.tasks.WasmDisTask
import com.bennyhuo.kotlin.ir.printer.gradle.utils.EXIT_CODE_ERROR
import com.bennyhuo.kotlin.ir.printer.gradle.utils.executeCommand
import com.bennyhuo.kotlin.ir.printer.gradle.utils.output
import java.io.File
import java.nio.file.Files
import org.gradle.testfixtures.ProjectBuilder
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class IrPrinterGradlePluginTest {

    @Test
    fun pluginAppliesExtensionAndExposesArtifactMetadata() {
        val project = ProjectBuilder.builder().build()
        val plugin = IrPrinterGradlePlugin()
        plugin.apply(project)

        val extension = project.extensions.getByType(PrinterExtension::class.java)
        assertTrue(extension.isEnabled)
        assertFalse(extension.isOptimizedKotlinIrEnabled)
        assertTrue(extension.isLlvmIrEnabled)
        assertTrue(extension.isWasmWatEnabled)
        assertNull(extension.llvmDisPath)
        assertEquals("  ", extension.indent)
        assertNull(extension.outputDir)
        assertEquals(OutputType.RAW_IR, extension.outputType)

        assertEquals(BuildConfig.KOTLIN_PLUGIN_ID, plugin.getCompilerPluginId())
        val artifact = plugin.getPluginArtifact()
        assertEquals(BuildConfig.KOTLIN_PLUGIN_GROUP, artifact.groupId)
        assertEquals(BuildConfig.KOTLIN_PLUGIN_NAME, artifact.artifactId)
        assertEquals(BuildConfig.KOTLIN_PLUGIN_VERSION, artifact.version)
    }

    @Test
    fun outputPathUsesBuildDirByDefaultAndRespectsCustomOutputDir() {
        val project = ProjectBuilder.builder().build()
        val extension = PrinterExtension()

        val defaultPath = project.output(extension, "ir", "jvm")
        assertTrue(
            defaultPath.endsWith(listOf("build", "outputs", "kotlin", "ir", "jvm").joinToString(File.separator)),
            "Unexpected default output path: $defaultPath"
        )

        extension.outputDir = "   "
        assertEquals(defaultPath, project.output(extension, "ir", "jvm"))

        extension.outputDir = "/custom/output"
        assertEquals(
            File("/custom/output", listOf("ir", "jvm").joinToString(File.separator)).path,
            project.output(extension, "ir", "jvm")
        )
    }

    @Test
    fun executeCommandReportsSuccessFailureAndMissingBinary() {
        val tempDir = Files.createTempDirectory("ir-printer-shell-test").toFile()
        try {
            val ok = executeCommand("/bin/echo hello-ir-printer", tempDir)
            assertTrue(ok.isOk)
            assertEquals(0, ok.exitCode)
            assertEquals(listOf("hello-ir-printer"), ok.stdout)

            val nonZero = executeCommand("/usr/bin/false", tempDir)
            assertFalse(nonZero.isOk)
            assertTrue(nonZero.exitCode != 0)

            val missing = executeCommand("/nonexistent/binary/ir-printer-missing", tempDir)
            assertFalse(missing.isOk)
            assertEquals(EXIT_CODE_ERROR, missing.exitCode)
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun wasmDisTaskSanitizesNullSourcesContentAndMovesWatOutput() {
        val project = ProjectBuilder.builder().build()
        val workDir = Files.createTempDirectory("wasm-dis-task-test").toFile()
        try {
            val inputDir = File(workDir, "input").apply { mkdirs() }
            val outputDir = File(workDir, "output")
            val argsLog = File(workDir, "args.log")

            File(inputDir, "demo.wasm").writeBytes(byteArrayOf(0, 97, 115, 109))
            File(inputDir, "demo.wasm.map").writeText(
                """{"version":3,"sources":["a.kt"],"sourcesContent":[null, null],"mappings":""}"""
            )

            // Fake wasm-dis script that records sanitized source map and writes demo.wat.
            val fakeWasmDis = File(workDir, "fake-wasm-dis.sh").apply {
                writeText(
                    $$"""
                    #!/bin/sh
                    echo "$@" > "$${argsLog.absolutePath}"
                    OUT=""
                    SM=""
                    while [ $# -gt 0 ]; do
                      if [ "$1" = "-o" ]; then
                        OUT="$2"
                        shift 2
                      elif [ "$1" = "-sm" ]; then
                        SM="$2"
                        shift 2
                      else
                        shift
                      fi
                    done
                    cat "$SM" > "$${workDir.absolutePath}/sanitized.map"
                    echo "(module)" > "$OUT"
                    """.trimIndent()
                )
                setExecutable(true)
            }

            val task = project.tasks.register("testWasmDis", WasmDisTask::class.java) {
                it.wasmDisPath.set(lazy { fakeWasmDis.absolutePath })
                it.inputPath.set(inputDir.absolutePath)
                it.outputPath.set(outputDir.absolutePath)
            }.get()

            task.run()

            val generatedWat = File(outputDir, "demo.wat")
            assertTrue(generatedWat.exists(), "Expected demo.wat in outputDir")
            assertEquals("(module)", generatedWat.readText().trim())

            val sanitizedMap = File(workDir, "sanitized.map").readText()
            assertTrue(sanitizedMap.contains(""""sourcesContent":[]"""), "Expected sanitized sourcesContent: $sanitizedMap")
            assertFalse(sanitizedMap.contains("null"), "Null entries should be stripped: $sanitizedMap")
        } finally {
            workDir.deleteRecursively()
        }
    }
}
