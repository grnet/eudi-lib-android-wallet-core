/*
 * Copyright (c) 2026 European Commission
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package eu.europa.ec.eudi.wallet.provider

import eu.europa.ec.eudi.openid4vci.HttpsUrl
import kotlinx.coroutines.test.runTest
import org.junit.Test
import org.junit.runner.RunWith
import org.multipaz.crypto.Algorithm
import org.multipaz.securearea.KeyInfo
import org.multipaz.securearea.software.SoftwareCreateKeySettings
import org.multipaz.securearea.software.SoftwareSecureArea
import org.multipaz.storage.ephemeral.EphemeralStorage
import org.robolectric.RobolectricTestRunner
import kotlin.test.assertEquals
import kotlin.test.assertFails

@RunWith(RobolectricTestRunner::class)
class WalletAttestationKeyTest {

    @Test
    fun `the client id reaches the wallet attestation provider`() = runTest {
        val provider = RecordingProvider()

        provisionWith(provider, CLIENT_ID)

        assertEquals(listOf(CLIENT_ID), provider.clientIds)
    }

    @Test
    fun `a provider that ignores the client id is still asked by key`() = runTest {
        val provider = KeyOnlyProvider()

        provisionWith(provider, CLIENT_ID)

        assertEquals(1, provider.calls)
    }

    private suspend fun provisionWith(provider: WalletInstanceAttestationProvider, clientId: String) {
        val secureArea = SoftwareSecureArea.create(EphemeralStorage())
        val keyInfo = secureArea.createKey(
            "client-attestation",
            SoftwareCreateKeySettings.Builder().setAlgorithm(Algorithm.ESP256).build(),
        )
        val key = WalletAttestationKey(keyInfo) { error("not signed in this test") }
        val authentication = with(key) { provider.toClientAuthentication(clientId) }.getOrThrow()

        // The providers fail, so provisioning stops after asking them.
        assertFails {
            authentication.provisionClientAttestation(
                HttpsUrl("https://auth.example.com").getOrThrow(),
                null,
            )
        }
    }

    private class RecordingProvider : WalletInstanceAttestationProvider {
        val clientIds = mutableListOf<String>()

        override suspend fun getWalletAttestation(keyInfo: KeyInfo): Result<String> =
            Result.failure(AssertionError("the client id form must be called"))

        override suspend fun getWalletAttestation(keyInfo: KeyInfo, clientId: String): Result<String> {
            clientIds += clientId
            return Result.failure(IllegalStateException("no attestation in this test"))
        }
    }

    private class KeyOnlyProvider : WalletInstanceAttestationProvider {
        var calls = 0

        override suspend fun getWalletAttestation(keyInfo: KeyInfo): Result<String> {
            calls++
            return Result.failure(IllegalStateException("no attestation in this test"))
        }
    }

    private companion object {
        const val CLIENT_ID = "client-a"
    }
}
