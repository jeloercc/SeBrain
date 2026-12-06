// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 julian M

package com.sebrain.app

import android.os.Bundle
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.sebrain.app.profile.DeviceSpec
import com.sebrain.app.profile.ModelAdvisor
import com.sebrain.app.profile.Role
import org.junit.Test
import org.junit.runner.RunWith

/** Returns the same two model filenames as Profile to the host running the evaluation. */
@RunWith(AndroidJUnit4::class)
class DeviceModelProfileTest {
    @Test
    fun reportRecommendedFiles() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val advice = ModelAdvisor.advise(DeviceSpec.current(instrumentation.targetContext))
        instrumentation.addResults(Bundle().apply {
            putString("chat", advice.single { it.recommended && it.role == Role.CHAT }.model.fileName)
            putString("embedding", advice.single { it.recommended && it.role == Role.SEARCH }.model.fileName)
        })
    }
}
