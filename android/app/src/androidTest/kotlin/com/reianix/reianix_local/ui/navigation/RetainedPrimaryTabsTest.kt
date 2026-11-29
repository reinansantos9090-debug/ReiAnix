package com.reianix.reianix_local.ui.navigation

import androidx.compose.foundation.layout.Column
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class RetainedPrimaryTabsTest {
    @get:Rule val compose = createComposeRule()

    @Test fun visitsAreLazyAndStateSurvivesSwitching() {
        val route = mutableStateOf(ReiAnixRoutes.HOME)
        val mounts = mutableMapOf<String, Int>()
        val owners = mutableMapOf<String, androidx.lifecycle.LifecycleOwner>()
        compose.setContent {
            RetainedPrimaryTabs(route.value, route.value) { id ->
                val count = remember { mutableIntStateOf(0) }
                val owner = LocalLifecycleOwner.current
                DisposableEffect(id) {
                    mounts[id] = (mounts[id] ?: 0) + 1
                    owners[id] = owner
                    onDispose { }
                }
                Column {
                    Text("${id}:${count.intValue}")
                    Button(onClick = { count.intValue++ }) { Text("increment") }
                }
            }
        }
        compose.onNodeWithText("home:0").assertIsDisplayed()
        compose.onNodeWithText("increment").performClick()
        compose.runOnIdle { assertEquals(setOf("home"), mounts.keys); route.value = ReiAnixRoutes.LIBRARY }
        compose.onNodeWithText("library:0").assertIsDisplayed()
        compose.runOnIdle {
            assertEquals(Lifecycle.State.CREATED, owners.getValue("home").lifecycle.currentState)
            route.value = ReiAnixRoutes.HOME
        }
        compose.onNodeWithText("home:1").assertIsDisplayed()
        compose.runOnIdle { assertEquals(1, mounts["home"]) }
    }
}
