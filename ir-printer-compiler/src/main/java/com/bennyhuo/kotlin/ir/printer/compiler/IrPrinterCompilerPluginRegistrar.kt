package com.bennyhuo.kotlin.ir.printer.compiler

import com.bennyhuo.kotlin.ir.printer.BuildConfig
import com.bennyhuo.kotlin.ir.printer.compiler.options.Option
import com.bennyhuo.kotlin.ir.printer.compiler.options.Options
import com.google.auto.service.AutoService
import org.jetbrains.kotlin.backend.common.extensions.IrGenerationExtension
import org.jetbrains.kotlin.compiler.plugin.CompilerPluginRegistrar
import org.jetbrains.kotlin.compiler.plugin.ExperimentalCompilerApi
import org.jetbrains.kotlin.config.CompilerConfiguration
import org.jetbrains.kotlin.config.MessageCollectorAccess
import org.jetbrains.kotlin.config.messageCollector

lateinit var logger: Logger

@ExperimentalCompilerApi
@AutoService(CompilerPluginRegistrar::class)
class IrPrinterCompilerPluginRegistrar : CompilerPluginRegistrar() {

    override val pluginId: String = BuildConfig.KOTLIN_PLUGIN_ID

    override val supportsK2: Boolean = true

    @OptIn(MessageCollectorAccess::class)
    override fun ExtensionStorage.registerExtensions(configuration: CompilerConfiguration) {
        logger = Logger(configuration.messageCollector)

        Option.initialize(configuration)
        IrGenerationExtension.registerExtension(IrSourcePrinterExtension(configuration))
        if (Options.isOptimizedIrEnabled[configuration]) {
            registerPrinterForOptimizedIr(configuration)
        }
    }
}
