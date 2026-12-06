package com.bijoy.digime

import android.app.Application
import android.content.Context
import com.bijoy.digime.ai.LocalLlmEngine
import com.bijoy.digime.ai.ModelManager
import com.bijoy.digime.data.local.AppDatabase
import com.bijoy.digime.data.local.PreferencesRepository
import com.bijoy.digime.data.local.entity.AppRuleEntity
import com.bijoy.digime.data.update.AppUpdateChecker
import com.bijoy.digime.domain.prompt.SystemPromptBuilder
import com.bijoy.digime.logging.AppLogger
import com.bijoy.digime.logging.LogcatExporter
import com.bijoy.digime.platform.DistributionSupport
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class AppContainer(context: Context) {
    val logger: AppLogger = AppLogger.getInstance(context)
    val database: AppDatabase = AppDatabase.getInstance(context)
    val preferencesRepository: PreferencesRepository = PreferencesRepository(context)
    val updateChecker: AppUpdateChecker = DistributionSupport.createUpdateChecker(
        context = context,
        logger = logger
    )
    val promptBuilder: SystemPromptBuilder = SystemPromptBuilder()
    val llmEngine: LocalLlmEngine = LocalLlmEngine.getInstance(context, logger)
    val modelManager: ModelManager = ModelManager(
        context = context,
        preferencesRepository = preferencesRepository,
        llmEngine = llmEngine,
        logger = logger
    )
    val logcatExporter: LogcatExporter by lazy {
        LogcatExporter(context = context, appContainer = this)
    }
}

class DigiMeApplication : Application() {
    lateinit var container: AppContainer
        private set

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        installCrashHandler()
        container.logger.info(
            "DigiMeApp",
            "DigiMe started (v${BuildConfig.VERSION_NAME}, code ${BuildConfig.VERSION_CODE})."
        )
        appScope.launch {
            container.database.appRuleDao().insertIfAbsent(AppRuleEntity.DEFAULT_APPS)
        }
    }

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        if (::container.isInitialized) {
            container.llmEngine.onTrimMemory(level)
        }
    }

    override fun onLowMemory() {
        super.onLowMemory()
        if (::container.isInitialized) {
            @Suppress("DEPRECATION")
            container.llmEngine.onTrimMemory(TRIM_MEMORY_RUNNING_CRITICAL)
        }
    }

    private fun installCrashHandler() {
        val defaultHandler = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            runCatching {
                container.logger.writeCrashReport(thread.name, throwable)
                container.logger.error("CrashHandler", "Uncaught exception on ${thread.name}", throwable)
            }
            defaultHandler?.uncaughtException(thread, throwable)
        }
    }
}
