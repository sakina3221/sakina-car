package com.sakina.car.data

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.StateFlow

/** A provider of live vehicle data: either a real ELM327 adapter or the built-in demo simulator. */
interface VehicleSource {
    val state: StateFlow<VehicleState>
    fun start(scope: CoroutineScope)
    fun stop()
    suspend fun rescanFaults()
    suspend fun clearFaults()
}
