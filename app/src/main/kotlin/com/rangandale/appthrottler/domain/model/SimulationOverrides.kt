package com.rangandale.appthrottler.domain.model

enum class NetworkOverride { NONE, WIFI, MOBILE }

/**
 * Temporary simulation overrides for testing network-type and screen-off block rules
 * without changing the device's real Wi-Fi, mobile data, or screen state.
 */
data class SimulationOverrides(
    val network: NetworkOverride = NetworkOverride.NONE,
    val pretendScreenOff: Boolean = false,
) {
    val isActive: Boolean get() = network != NetworkOverride.NONE || pretendScreenOff
}
