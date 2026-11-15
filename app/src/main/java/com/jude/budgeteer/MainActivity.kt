package com.jude.budgeteer

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.jude.budgeteer.ui.BudgeteerApp
import com.jude.budgeteer.ui.theme.BudgeteerTheme

/** The app's single activity; all screens are Compose destinations inside [BudgeteerApp]. */
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            BudgeteerTheme {
                BudgeteerApp()
            }
        }
    }
}
