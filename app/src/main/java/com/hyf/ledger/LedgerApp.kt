package com.hyf.ledger

import android.app.Application
import android.util.Log
import com.hyf.ledger.data.EventRepository
import com.hyf.ledger.data.TxnStore

class LedgerApp : Application() {

    override fun onCreate() {
        super.onCreate()
        repo = EventRepository(this)
        txns = TxnStore(this)
        Log.i(TAG, "LedgerApp started, db ready")
    }

    companion object {
        const val TAG = "Ledger"

        @Volatile
        lateinit var repo: EventRepository
            private set

        @Volatile
        lateinit var txns: TxnStore
            private set
    }
}
