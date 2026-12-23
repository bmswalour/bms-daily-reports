package com.example.data

import java.security.MessageDigest

object PinLockManager {
  private const val SALT = "bms_daily_report_pin_v1_"

  fun hashPin(pin: String): String {
    val digest = MessageDigest.getInstance("SHA-256")
      .digest((SALT + pin.trim()).toByteArray(Charsets.UTF_8))
    return digest.joinToString("") { "%02x".format(it) }
  }

  fun verifyPin(pin: String, storedHash: String): Boolean {
    if (storedHash.isBlank()) return true
    return hashPin(pin) == storedHash
  }

  fun isValidPinFormat(pin: String): Boolean =
    pin.length in 4..6 && pin.all { it.isDigit() }
}
