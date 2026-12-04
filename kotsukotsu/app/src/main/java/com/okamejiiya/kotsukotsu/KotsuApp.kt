package com.okamejiiya.kotsukotsu

import android.app.Application
import com.okamejiiya.kotsukotsu.billing.BillingManager
import com.okamejiiya.kotsukotsu.data.HabitRepository
import com.okamejiiya.kotsukotsu.reminder.Reminders

class KotsuApp : Application() {
    val billing: BillingManager by lazy { BillingManager(this) }

    override fun onCreate() {
        super.onCreate()
        HabitRepository.init(this)
        Reminders.createChannels(this)
    }
}
