package com.bennyhuo.kotlin.printer.compiler

import com.bennyhuo.kotlin.ir.printer.BuildConfig
import com.bennyhuo.kotlin.ir.printer.compiler.IrPrinterCommandLineProcessor
import com.bennyhuo.kotlin.ir.printer.compiler.options.Option
import com.bennyhuo.kotlin.ir.printer.compiler.options.Options
import org.jetbrains.kotlin.compiler.plugin.CliOption
import org.jetbrains.kotlin.compiler.plugin.ExperimentalCompilerApi
import org.jetbrains.kotlin.config.CompilerConfiguration
import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

@OptIn(ExperimentalCompilerApi::class, CompilerConfiguration.Internals::class)
class OptionsTest {

    @Test
    fun commandLineProcessorExposesExpectedPluginIdAndOptions() {
        val processor = IrPrinterCommandLineProcessor()
        assertEquals(BuildConfig.KOTLIN_PLUGIN_ID, processor.pluginId)

        val names = processor.pluginOptions.map { it.optionName }.toSet()
        assertEquals(
            setOf("isOptimizedIrEnabled", "indent", "outputType", "outputDir", "outputDirOpt"),
            names
        )
    }

    @Test
    fun processOptionParsesTypedValuesAndFallsBackOnInvalidInput() {
        val processor = IrPrinterCommandLineProcessor()
        val configuration = CompilerConfiguration()

        processor.processOption(Options.isOptimizedIrEnabled.option, "true", configuration)
        processor.processOption(Options.indent.option, "    ", configuration)
        processor.processOption(Options.outputType.option, "1", configuration)
        processor.processOption(Options.outputDirPath.option, "/tmp/ir", configuration)
        processor.processOption(Options.outputDirOptPath.option, "/tmp/ir-opt", configuration)

        assertTrue(Options.isOptimizedIrEnabled[configuration])
        assertEquals("    ", Options.indent[configuration])
        assertEquals(1, Options.outputType[configuration])
        assertEquals("/tmp/ir", Options.outputDirPath[configuration])
        assertEquals("/tmp/ir-opt", Options.outputDirOptPath[configuration])

        // Invalid boolean / int values fall back to each option's default value.
        val invalidConfig = CompilerConfiguration()
        processor.processOption(Options.isOptimizedIrEnabled.option, "not-a-bool", invalidConfig)
        processor.processOption(Options.outputType.option, "not-an-int", invalidConfig)

        assertFalse(Options.isOptimizedIrEnabled[invalidConfig])
        assertEquals(2, Options.outputType[invalidConfig])
    }

    @Test
    fun unknownCliOptionIsIgnoredWithoutFailure() {
        val processor = IrPrinterCommandLineProcessor()
        val configuration = CompilerConfiguration()
        val unknownOption = CliOption("unknownOption", "", "Unknown")

        processor.processOption(unknownOption, "value", configuration)

        assertFalse(Options.isOptimizedIrEnabled[configuration])
        assertEquals("  ", Options.indent[configuration])
    }

    @Test
    fun isolatedOptionRespectsConfigurationOverStaticOverrideAndDefault() {
        val opt = Option("sampleInt", 42, "desc", "")
        val emptyConfig = CompilerConfiguration()
        assertEquals(42, opt[emptyConfig])
        assertEquals(42, opt[null])

        opt.set(7)
        assertEquals(7, opt[emptyConfig])
        assertEquals(7, opt())

        val configured = CompilerConfiguration()
        opt.config("99", configured)
        assertEquals(99, opt[configured])
    }
}
