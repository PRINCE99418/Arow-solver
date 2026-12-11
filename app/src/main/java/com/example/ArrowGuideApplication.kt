package com.example

import android.app.Application
import com.example.data.GuideRuntimeStore
import com.example.data.SettingsRepository
import com.example.solver.ArrowSolver
import com.example.vision.BoardDiffTracker
import com.example.vision.BoardVisionDetector
import com.example.vision.ZeroFlickerTapTracker

class ArrowGuideApplication : Application() {

    lateinit var settingsRepository: SettingsRepository
        private set

    lateinit var runtimeStore: GuideRuntimeStore
        private set

    val visionDetector: BoardVisionDetector by lazy { BoardVisionDetector() }
    val arrowSolver: ArrowSolver by lazy { ArrowSolver() }
    val diffTracker: BoardDiffTracker by lazy { BoardDiffTracker(arrowSolver) }
    val tapTracker: ZeroFlickerTapTracker by lazy { ZeroFlickerTapTracker(arrowSolver) }

    override fun onCreate() {
        super.onCreate()
        settingsRepository = SettingsRepository(applicationContext)
        runtimeStore = GuideRuntimeStore()
    }
}
