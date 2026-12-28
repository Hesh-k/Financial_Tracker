package com.financialtracker.app

import android.app.Application
import com.financialtracker.app.data.AppDatabase

class FinancialTrackerApp : Application() {
    val database: AppDatabase by lazy { AppDatabase.create(this) }
}
