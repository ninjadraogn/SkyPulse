package com.example.data.weather

import com.example.data.ai.CustomEndpointValidator
import com.example.data.ai.EndpointValidationResult

/**
 * Extracted community network coordination helper keeping credential validation,
 * network toggle state, and key hygiene decoupled from SkyPulseViewModel.
 */
class CommunityNetworkHelper(
    private val localTuningStore: LocalTuningStore,
    private val secureCommunityStore: SecureCommunityCredentialStore?
) {
    fun configuredIds(): Set<CommunityNetworkId> =
        secureCommunityStore?.configuredNetworkIds().orEmpty()

    fun toggleNetwork(
        currentEnabled: Set<CommunityNetworkId>,
        network: CommunityNetworkId,
        enabled: Boolean
    ): Set<CommunityNetworkId> {
        val next = if (enabled) currentEnabled + network else currentEnabled - network
        localTuningStore.saveEnabledCommunityNetworks(next)
        return next
    }

    fun removeCredentials(
        currentEnabled: Set<CommunityNetworkId>,
        network: CommunityNetworkId
    ): Pair<Set<CommunityNetworkId>, Set<CommunityNetworkId>> {
        secureCommunityStore?.clearNetwork(network)
        val updatedEnabled = currentEnabled - network
        localTuningStore.saveEnabledCommunityNetworks(updatedEnabled)
        return updatedEnabled to configuredIds()
    }

    fun validateHostIfPresent(rawHost: String): Boolean {
        val trimmed = rawHost.trim()
        if (trimmed.isEmpty()) return true
        val candidate = if (trimmed.contains("://")) trimmed else "https://$trimmed"
        return CustomEndpointValidator.validateAndNormalize(candidate) is EndpointValidationResult.Valid
    }
}
