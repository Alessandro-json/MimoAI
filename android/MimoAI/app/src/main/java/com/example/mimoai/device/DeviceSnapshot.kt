
package com.example.mimoai.device

data class DeviceSnapshot(

    // Timestamp per associare la misura a un evento
    val timestampMs: Long,
    val elapsedRealtimeNs: Long,

    // Stato della batteria
    val batteryLevel: Double?,
    val isCharging: Boolean?,
    val isPowerSaveMode: Boolean,

    // Condizioni termiche
    val thermalStatus: Int?,
    val batteryTemperatureC: Double?,

    // Sensori energetici, se disponibili
    val batteryCurrentMicroAmps: Int?,
    val batteryVoltageMilliVolts: Int?,
    val batteryChargeMicroAh: Int?,
    val batteryEnergyNanoWh: Long?
)
