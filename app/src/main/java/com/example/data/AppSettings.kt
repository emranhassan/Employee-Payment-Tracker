package com.example.data

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "app_settings")
data class AppSettings(
    @PrimaryKey val id: Int = 1,
    val currency: String = "BDT",
    val rateBefore: Double = 25.0,
    val rateAfter: Double = 50.0,
    val threshold: Int = 100,
    val theme: String = "System", // "System", "Light", "Dark"
    val accentColor: String = "Natural", // "Natural", "Blue", "Green", "Orange", "Slate"
    val totalRevenue: Double = 0.0,
    val footerNote: String = "If you notice any mistakes in the task count or payment calculation, please contact us as soon as possible so we can resolve the issue."
)
