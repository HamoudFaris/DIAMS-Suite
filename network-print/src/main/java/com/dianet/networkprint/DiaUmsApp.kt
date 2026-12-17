package com.dianet.networkprint

import android.app.Application
import com.dianet.core.db.CoreRepository

class DiaUmsApp : Application() {
    val coreRepository by lazy { CoreRepository(this) }
}