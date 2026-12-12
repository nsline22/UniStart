package com.nsline22.UniStart

/** Reactive state of the vehicle, emitted by MainActivity and rendered by Home. */
data class VehicleState(
    val connected: Boolean = false,
    val connecting: Boolean = false,
    val ignitionOn: Boolean? = null,
    val starterOn: Boolean? = null,
    val ledOn: Boolean? = null,
    val voltage: Float? = null,
    val engineTemp: Float? = null,
    val streetTemp: Float? = null,
    val fuel: Int? = null,
    val time: String = "--:--:--",
    val date: String = "—/—"
)
