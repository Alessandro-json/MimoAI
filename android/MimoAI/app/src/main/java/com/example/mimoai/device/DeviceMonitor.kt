
package com.example.mimoai.device

import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.os.Build
import android.os.PowerManager
import android.os.SystemClock

class DeviceMonitor(context: Context) {

    private val appContext = context.applicationContext

    private val batteryManager =
        appContext.getSystemService(
            Context.BATTERY_SERVICE
        ) as BatteryManager

    private val powerManager =
        appContext.getSystemService(
            Context.POWER_SERVICE
        ) as PowerManager

    fun snapshot(): DeviceSnapshot {

        // ACTION_BATTERY_CHANGED è un intent sticky:
        // possiamo leggerne l'ultimo valore senza
        // registrare un receiver permanente.
        val batteryIntent = appContext.registerReceiver(
            null,
            IntentFilter(Intent.ACTION_BATTERY_CHANGED)
        )

        // Percentuale di batteria normalizzata [0,1]
        val level = batteryIntent?.getIntExtra(
            BatteryManager.EXTRA_LEVEL, -1
        ) ?: -1

        val scale = batteryIntent?.getIntExtra(
            BatteryManager.EXTRA_SCALE, -1
        ) ?: -1

        val batteryLevel =
            if (level >= 0 && scale > 0) {
                (level.toDouble() / scale)
                    .coerceIn(0.0, 1.0)
            } else {
                null
            }

        // Stato di ricarica
        val batteryStatus = batteryIntent?.getIntExtra(
            BatteryManager.EXTRA_STATUS,
            BatteryManager.BATTERY_STATUS_UNKNOWN
        ) ?: BatteryManager.BATTERY_STATUS_UNKNOWN

        val isCharging = when (batteryStatus) {
            BatteryManager.BATTERY_STATUS_CHARGING,
            BatteryManager.BATTERY_STATUS_FULL -> true

            BatteryManager.BATTERY_STATUS_DISCHARGING,
            BatteryManager.BATTERY_STATUS_NOT_CHARGING -> false

            else -> null
        }

        // Temperatura della batteria in °C
        // Android la fornisce in decimi di grado.
        val temperatureRaw = batteryIntent?.getIntExtra(
            BatteryManager.EXTRA_TEMPERATURE,
            Int.MIN_VALUE
        ) ?: Int.MIN_VALUE

        val temperatureC =
            temperatureRaw.takeUnless {
                it == Int.MIN_VALUE
            }?.div(10.0)

        // Tensione della batteria in millivolt
        val voltageRaw = batteryIntent?.getIntExtra(
            BatteryManager.EXTRA_VOLTAGE,
            -1
        ) ?: -1

        val voltageMv =
            voltageRaw.takeIf { it > 0 }

        // Stato termico del dispositivo
        // Disponibile da Android 10 (API 29).
        val thermalStatus =
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                powerManager.currentThermalStatus
            } else {
                null
            }

        // Corrente istantanea in microampere
        val currentRaw = batteryManager.getIntProperty(
            BatteryManager.BATTERY_PROPERTY_CURRENT_NOW
        )

        val currentMicroAmps = currentRaw.takeUnless {
            it == Int.MIN_VALUE
        }

        // Carica residua in microampere-ora
        val chargeRaw = batteryManager.getIntProperty(
            BatteryManager.BATTERY_PROPERTY_CHARGE_COUNTER
        )

        val chargeMicroAh = chargeRaw.takeUnless {
            it == Int.MIN_VALUE
        }

        // Energia residua in nanowattora
        val energyRaw = batteryManager.getLongProperty(
            BatteryManager.BATTERY_PROPERTY_ENERGY_COUNTER
        )

        val energyNanoWh = energyRaw.takeUnless {
            it == Long.MIN_VALUE
        }

        return DeviceSnapshot(
            timestampMs = System.currentTimeMillis(),
            elapsedRealtimeNs = SystemClock.elapsedRealtimeNanos(),

            batteryLevel = batteryLevel,
            isCharging = isCharging,
            isPowerSaveMode = powerManager.isPowerSaveMode,

            thermalStatus = thermalStatus,
            batteryTemperatureC = temperatureC,

            batteryCurrentMicroAmps = currentMicroAmps,
            batteryVoltageMilliVolts = voltageMv,
            batteryChargeMicroAh = chargeMicroAh,
            batteryEnergyNanoWh = energyNanoWh
        )
    }
}
