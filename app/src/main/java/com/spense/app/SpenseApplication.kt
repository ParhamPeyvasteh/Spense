package com.spense.app

import android.app.Application
import com.spense.app.data.BankRepository
import com.spense.app.sms.TransactionNotifications

class SpenseApplication : Application() {
    val repository: BankRepository by lazy { BankRepository(this) }

    override fun onCreate() {
        super.onCreate()
        TransactionNotifications.createChannel(this)
    }
}
