package com.smartx.cinema

import android.app.Application
import com.smartx.cinema.services.CinemaHostManager

class SmartXCinemaApp : Application() {
  val hostManager: CinemaHostManager by lazy { CinemaHostManager(this) }
}
