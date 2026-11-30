package com.aivideostudio.app

import android.app.Application
import com.aivideostudio.app.data.JobManager
import com.aivideostudio.app.data.MediaRepository
import com.aivideostudio.app.data.ProjectStore
import com.aivideostudio.app.data.SettingsStore
import com.aivideostudio.app.data.remote.AiRepository
import com.aivideostudio.app.data.remote.AuthRepository
import com.aivideostudio.app.data.remote.CloudProjectRepository
import com.aivideostudio.app.data.remote.TemplatesRepository

/** Simple service locator — one instance of each repository for the whole app. */
object AppGraph {
    lateinit var appContext: android.content.Context
    lateinit var settingsStore: SettingsStore
    lateinit var mediaRepository: MediaRepository
    lateinit var projectStore: ProjectStore
    lateinit var authRepository: AuthRepository
    lateinit var aiRepository: AiRepository
    lateinit var templatesRepository: TemplatesRepository
    lateinit var cloudProjectRepository: CloudProjectRepository
}

class AiVideoStudioApp : Application() {
    override fun onCreate() {
        super.onCreate()
        AppGraph.appContext = this
        AppGraph.settingsStore = SettingsStore(this)
        AppGraph.mediaRepository = MediaRepository(this)
        AppGraph.projectStore = ProjectStore(this)
        AppGraph.authRepository = AuthRepository()
        AppGraph.aiRepository = AiRepository()
        AppGraph.templatesRepository = TemplatesRepository()
        AppGraph.cloudProjectRepository = CloudProjectRepository()
        JobManager.init(this, AppGraph.mediaRepository, AppGraph.settingsStore)
    }
}
