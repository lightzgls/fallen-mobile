package com.fallen.app

import android.app.Application
import com.fallen.app.di.LearningGraph

/** Owns the object graph for the life of the process; activities, the widget and receivers all reach it here. */
class FallenApplication : Application() {
    val graph: LearningGraph by lazy { LearningGraph(this) }
}
