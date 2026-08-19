package com.codeoxy.kicktv.network

import java.security.KeyStore
import java.security.cert.CertPathValidator
import java.security.cert.CertificateException
import java.security.cert.CertificateFactory
import java.security.cert.PKIXParameters
import java.security.cert.TrustAnchor
import java.security.cert.X509Certificate
import javax.net.ssl.TrustManagerFactory
import javax.net.ssl.X509TrustManager

/**
 * System trust first. Kick's CDN staples OCSP; if the box clock is off
 * (common on TV firmware and the emulator) Android rejects a still-valid
 * chain with "validity interval is out-of-date". In that case only, re-check
 * the same chain against system CAs with revocation disabled. OkHttp still
 * verifies the hostname.
 */
internal class OcspFallbackTrustManager(
    private val delegate: X509TrustManager = systemTrustManager(),
) : X509TrustManager {

    override fun checkClientTrusted(chain: Array<X509Certificate>, authType: String) =
        delegate.checkClientTrusted(chain, authType)

    override fun checkServerTrusted(chain: Array<X509Certificate>, authType: String) {
        try {
            delegate.checkServerTrusted(chain, authType)
        } catch (e: CertificateException) {
            if (!isStaleOcsp(e)) throw e
            try {
                validateChainWithoutRevocation(chain)
            } catch (_: Exception) {
                throw e
            }
        }
    }

    override fun getAcceptedIssuers(): Array<X509Certificate> = delegate.acceptedIssuers

    private fun isStaleOcsp(error: Throwable): Boolean =
        generateSequence(error) { it.cause }
            .any { it.message.orEmpty().contains("validity interval is out-of-date") }

    private fun validateChainWithoutRevocation(chain: Array<X509Certificate>) {
        val anchors = delegate.acceptedIssuers.map { TrustAnchor(it, null) }.toSet()
        val path = CertificateFactory.getInstance("X.509").generateCertPath(chain.toList())
        val params = PKIXParameters(anchors).apply { isRevocationEnabled = false }
        CertPathValidator.getInstance("PKIX").validate(path, params)
    }
}

private fun systemTrustManager(): X509TrustManager {
    val factory = TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm())
    factory.init(null as KeyStore?)
    return factory.trustManagers.filterIsInstance<X509TrustManager>().first()
}
