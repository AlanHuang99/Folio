package com.folio.reader.ui.components

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performTouchInput
import org.junit.Rule
import org.junit.Test

class TooltipIconButtonTest {

    @get:Rule
    val compose = createComposeRule()

    @Test
    fun longPressShowsTheButtonLabel() {
        compose.setContent {
            MaterialTheme {
                TooltipIconButton(label = "Search", onClick = {}) {
                    Icon(Icons.Default.Search, contentDescription = null)
                }
            }
        }

        compose.onNodeWithContentDescription("Search").performTouchInput { longClick() }

        compose.onNodeWithText("Search").assertIsDisplayed()
    }
}
