package com.wulinlee.musicmeta

import java.security.KeyPair
import java.security.KeyPairGenerator
import java.security.Signature
import java.security.spec.ECGenParameterSpec
import java.util.Base64
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RemoteProviderRulesTest {
    @Test
    fun signedAllowlistedRuleIsAcceptedAsInertMetadata() {
        val pair = newKeyPair()
        val store = MemoryStore()
        val rule = parser(pair, store).acceptSignedEnvelope(sign(pair, validPayload()))
        assertEquals("sample.rule", rule.ruleId)
        assertEquals(1L, rule.revision)
        assertEquals(listOf("netease"), rule.platforms)
        assertEquals(DeclarativeRuleOperation.SEARCH, rule.operations.single().operation)
        assertEquals("api.example.com", rule.operations.single().endpoint.host)
        assertEquals(1L, store.read("sample.rule")?.revision)
        assertFalse(rule.payloadSha256.isBlank())
    }

    @Test
    fun emptyTrustConfigurationRejectsEverySigner() {
        val pair = newKeyPair()
        val parser = RemoteProviderRuleParser(emptyMap(), emptySet(), MemoryStore())
        val error = runCatching { parser.acceptSignedEnvelope(sign(pair, validPayload())) }.exceptionOrNull()
        assertTrue(error is IllegalArgumentException)
        assertTrue(error?.message.orEmpty().contains("not trusted"))
    }

    @Test
    fun invalidSignatureIsRejected() {
        val pair = newKeyPair()
        val parser = parser(pair, MemoryStore())
        val badEnvelope = JSONObject(sign(pair, validPayload()))
            .put("signature", Base64.getEncoder().encodeToString(byteArrayOf(1, 2, 3)))
            .toString()
        val error = runCatching { parser.acceptSignedEnvelope(badEnvelope) }.exceptionOrNull()
        assertTrue(error is IllegalArgumentException)
        assertTrue(error?.message.orEmpty().contains("signature"))
    }

    @Test
    fun revisionCannotRollbackOrChangeWithoutIncreasing() {
        val pair = newKeyPair()
        val store = MemoryStore()
        val parser = parser(pair, store)
        parser.acceptSignedEnvelope(sign(pair, validPayload(revision = 3)))

        val rollback = runCatching {
            parser.acceptSignedEnvelope(sign(pair, validPayload(revision = 2)))
        }.exceptionOrNull()
        assertTrue(rollback is IllegalArgumentException)
        assertTrue(rollback?.message.orEmpty().contains("rollback"))
        assertEquals(3L, store.read("sample.rule")?.revision)

        val changed = validPayload(revision = 3).replace("Sample provider", "Changed provider")
        val mutation = runCatching { parser.acceptSignedEnvelope(sign(pair, changed)) }.exceptionOrNull()
        assertTrue(mutation is IllegalArgumentException)
        assertTrue(mutation?.message.orEmpty().contains("revision"))
    }

    @Test
    fun endpointRequiresHttpsAndAnExactAllowlistedHost() {
        val pair = newKeyPair()
        val parser = parser(pair, MemoryStore())
        val disallowed = validPayload().replace("api.example.com", "other.example.com")
        val http = validPayload().replace("https://api.example.com", "http://api.example.com")
        assertTrue(runCatching { parser.acceptSignedEnvelope(sign(pair, disallowed)) }.exceptionOrNull() is IllegalArgumentException)
        assertTrue(runCatching { parser.acceptSignedEnvelope(sign(pair, http)) }.exceptionOrNull() is IllegalArgumentException)
    }

    @Test
    fun cookieParametersAndUnknownExecutableFieldsAreRejected() {
        val pair = newKeyPair()
        val parser = parser(pair, MemoryStore())
        val cookie = validPayload().replace(
            "\"name\":\"q\",\"from\":\"keyword\"",
            "\"name\":\"cookie\",\"from\":\"keyword\"",
        )
        val script = validPayload().replace(
            "\"schemaVersion\":1,",
            "\"schemaVersion\":1,\"javascript\":\"run()\",",
        )
        assertTrue(runCatching { parser.acceptSignedEnvelope(sign(pair, cookie)) }.exceptionOrNull() is IllegalArgumentException)
        assertTrue(runCatching { parser.acceptSignedEnvelope(sign(pair, script)) }.exceptionOrNull() is IllegalArgumentException)
    }

    @Test
    fun endpointQueryAndUnknownResponseMappingAreRejected() {
        val pair = newKeyPair()
        val parser = parser(pair, MemoryStore())
        val query = validPayload().replace(
            "https://api.example.com/search",
            "https://api.example.com/search?token=leak",
        )
        val mapping = validPayload().replace(
            "\"items\":[\"data\",\"songs\"]",
            "\"javascript\":[\"data\",\"code\"],\"items\":[\"data\",\"songs\"]",
        )
        assertTrue(runCatching { parser.acceptSignedEnvelope(sign(pair, query)) }.exceptionOrNull() is IllegalArgumentException)
        assertTrue(runCatching { parser.acceptSignedEnvelope(sign(pair, mapping)) }.exceptionOrNull() is IllegalArgumentException)
    }

    @Test
    fun identicalRevisionAndDigestIsIdempotent() {
        val pair = newKeyPair()
        val store = MemoryStore()
        val parser = parser(pair, store)
        val envelope = sign(pair, validPayload(revision = 4))
        val first = parser.acceptSignedEnvelope(envelope)
        val second = parser.acceptSignedEnvelope(envelope)
        assertEquals(first.payloadSha256, second.payloadSha256)
        assertEquals(4L, store.read("sample.rule")?.revision)
    }

    @Test
    fun oversizedEnvelopeIsRejectedBeforeJsonParsing() {
        val pair = newKeyPair()
        val parser = RemoteProviderRuleParser(
            mapOf("test-root" to Base64.getEncoder().encodeToString(pair.public.encoded)),
            setOf("api.example.com"),
            MemoryStore(),
            maxEnvelopeBytes = 128,
        )
        val error = runCatching { parser.acceptSignedEnvelope(" ".repeat(129)) }.exceptionOrNull()
        assertTrue(error is IllegalArgumentException)
        assertTrue(error?.message.orEmpty().contains("size limit"))
    }

    private fun parser(pair: KeyPair, store: MemoryStore) = RemoteProviderRuleParser(
        mapOf("test-root" to Base64.getEncoder().encodeToString(pair.public.encoded)),
        setOf("api.example.com"),
        store,
    )

    private fun newKeyPair(): KeyPair =
        KeyPairGenerator.getInstance("EC").apply {
            initialize(ECGenParameterSpec("secp256r1"))
        }.generateKeyPair()

    private fun sign(pair: KeyPair, payload: String): String {
        val bytes = payload.toByteArray(Charsets.UTF_8)
        val signer = Signature.getInstance("SHA256withECDSA")
        signer.initSign(pair.private)
        signer.update(bytes)
        return JSONObject()
            .put("keyId", "test-root")
            .put("payload", Base64.getEncoder().encodeToString(bytes))
            .put("signature", Base64.getEncoder().encodeToString(signer.sign()))
            .toString()
    }

    private fun validPayload(revision: Int = 1): String =
        """{"schemaVersion":1,"ruleId":"sample.rule","revision":$revision,"displayName":"Sample provider","platforms":["netease"],"operations":[{"operation":"search","method":"GET","endpoint":"https://api.example.com/search","parameters":[{"name":"q","from":"keyword"},{"name":"platform","from":"platform"}],"responseFields":{"items":["data","songs"],"id":["id"],"title":["name"],"artist":["artist"]}}]}"""

    private class MemoryStore : RemoteRuleRevisionStore {
        private val states = mutableMapOf<String, RemoteRuleRevisionState>()
        override fun read(ruleId: String) = states[ruleId]
        override fun write(ruleId: String, state: RemoteRuleRevisionState) {
            states[ruleId] = state
        }
    }
}
