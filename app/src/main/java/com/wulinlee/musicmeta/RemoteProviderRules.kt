package com.wulinlee.musicmeta

import android.content.SharedPreferences
import java.net.URI
import java.nio.ByteBuffer
import java.nio.charset.CodingErrorAction
import java.security.KeyFactory
import java.security.MessageDigest
import java.security.Signature
import java.security.spec.X509EncodedKeySpec
import java.util.Base64
import org.json.JSONObject

internal enum class DeclarativeRuleOperation(val wireId: String) {
    SEARCH("search"), PREVIEW_URL("preview_url"), DOWNLOAD_URL("download_url"),
    COVER_URL("cover_url"), LYRICS("lyrics"),
}

internal enum class DeclarativeRuleValueSource(val wireId: String) {
    KEYWORD("keyword"), PLATFORM("platform"), SONG_ID("song_id"), QUALITY("quality"),
}

internal data class DeclarativeRuleParameter(val name: String, val valueFrom: DeclarativeRuleValueSource)

internal data class DeclarativeRuleOperationSpec(
    val operation: DeclarativeRuleOperation,
    val method: String,
    val endpoint: URI,
    val parameters: List<DeclarativeRuleParameter>,
    val responseFields: Map<String, List<String>>,
)

/** Verified inert data only; this type is not a MusicSourceProvider and has no executable hooks. */
internal data class VerifiedRemoteProviderRule(
    val ruleId: String,
    val revision: Long,
    val displayName: String,
    val platforms: List<String>,
    val operations: List<DeclarativeRuleOperationSpec>,
    val payloadSha256: String,
)

internal data class RemoteRuleRevisionState(val revision: Long, val payloadSha256: String)

internal interface RemoteRuleRevisionStore {
    fun read(ruleId: String): RemoteRuleRevisionState?
    fun write(ruleId: String, state: RemoteRuleRevisionState)
}

/** Persists only rule revision and payload digest; no Cookie, token, song or user data is stored. */
internal class SharedPreferencesRemoteRuleRevisionStore(
    private val preferences: SharedPreferences,
) : RemoteRuleRevisionStore {
    override fun read(ruleId: String): RemoteRuleRevisionState? {
        val raw = preferences.getString(preferenceKey(ruleId), null) ?: return null
        val json = try {
            JSONObject(raw)
        } catch (error: Exception) {
            throw IllegalStateException("Stored remote rule revision state is invalid.", error)
        }
        val revisionNumber = json.opt("revision") as? Number
            ?: throw IllegalStateException("Stored remote rule revision state is invalid.")
        val revision = revisionNumber.toLong()
        val digest = json.opt("payloadSha256") as? String
            ?: throw IllegalStateException("Stored remote rule revision state is invalid.")
        if (revision < 1L || revisionNumber.toDouble() != revision.toDouble()) {
            throw IllegalStateException("Stored remote rule revision state is invalid.")
        }
        if (!digest.matches(Regex("[a-f0-9]{64}"))) {
            throw IllegalStateException("Stored remote rule revision state is invalid.")
        }
        return RemoteRuleRevisionState(revision, digest)
    }

    override fun write(ruleId: String, state: RemoteRuleRevisionState) {
        require(ruleId.matches(RULE_ID_PATTERN) && state.revision >= 1L)
        require(state.payloadSha256.matches(Regex("[a-f0-9]{64}")))
        val value = JSONObject().put("revision", state.revision)
            .put("payloadSha256", state.payloadSha256).toString()
        check(preferences.edit().putString(preferenceKey(ruleId), value).commit()) {
            "Could not persist the verified remote rule revision."
        }
    }

    private fun preferenceKey(ruleId: String) = "remote_provider_rule_revision_v1_$ruleId"

    private companion object {
        val RULE_ID_PATTERN = Regex("[a-z0-9][a-z0-9._-]{0,63}")
    }
}

internal object DeclarativeRemoteRuleLimits {
    const val MAX_ENVELOPE_BYTES = 64 * 1024
    const val MAX_PAYLOAD_BYTES = 48 * 1024
    const val MAX_PLATFORMS = 12
    const val MAX_OPERATIONS = 5
    const val MAX_PARAMETERS_PER_OPERATION = 12
    const val MAX_RESPONSE_PATH_DEPTH = 6
    const val MAX_RESPONSE_BYTES = 256 * 1024
    const val CONNECT_TIMEOUT_MILLIS = 5_000
    const val READ_TIMEOUT_MILLIS = 10_000
    const val MAX_REDIRECTS = 0
}

/**
 * Signature/schema/allowlist gate only. It never fetches a rule, sends an HTTP request, creates a
 * Provider instance, interprets a template, or executes code. Empty trust/host configuration
 * rejects every envelope, which is the production default until keys and hosts are explicitly pinned.
 */
internal class RemoteProviderRuleParser(
    trustedPublicKeysBase64: Map<String, String>,
    allowedHosts: Set<String>,
    private val revisionStore: RemoteRuleRevisionStore,
    private val maxEnvelopeBytes: Int = DeclarativeRemoteRuleLimits.MAX_ENVELOPE_BYTES,
    private val maxPayloadBytes: Int = DeclarativeRemoteRuleLimits.MAX_PAYLOAD_BYTES,
) {
    private val trustedPublicKeys = trustedPublicKeysBase64.toMap()
    private val allowedHosts = allowedHosts.toSet()

    init {
        require(maxEnvelopeBytes in 1..DeclarativeRemoteRuleLimits.MAX_ENVELOPE_BYTES)
        require(maxPayloadBytes in 1..DeclarativeRemoteRuleLimits.MAX_PAYLOAD_BYTES)
        require(this.allowedHosts.all {
            it.isNotBlank() && it == it.lowercase() && !it.endsWith(".") &&
                !it.contains('*') && !it.contains('/') && !it.contains(':')
        }) { "Allowed hosts must be exact lowercase hostnames." }
        require(this.trustedPublicKeys.keys.all { it.matches(KEY_ID_PATTERN) }) {
            "Trusted key ids must be canonical identifiers."
        }
    }

    fun acceptSignedEnvelope(envelopeText: String): VerifiedRemoteProviderRule {
        require(envelopeText.toByteArray(Charsets.UTF_8).size <= maxEnvelopeBytes) {
            "Remote rule envelope exceeds the size limit."
        }
        val envelope = parseObject(envelopeText, "Remote rule envelope is not valid JSON.")
        requireExactKeys(envelope, setOf("keyId", "payload", "signature"))
        val keyId = requiredString(envelope, "keyId")
        require(keyId.matches(KEY_ID_PATTERN)) { "Remote rule key id is invalid." }
        val encodedKey = trustedPublicKeys[keyId]
            ?: throw IllegalArgumentException("Remote rule signer is not trusted.")
        val payloadBytes = decodeBase64(requiredString(envelope, "payload"), "Remote rule payload encoding is invalid.")
        require(payloadBytes.isNotEmpty() && payloadBytes.size <= maxPayloadBytes) {
            "Remote rule payload exceeds the size limit."
        }
        val signatureBytes = decodeBase64(
            requiredString(envelope, "signature"),
            "Remote rule signature encoding is invalid.",
        )
        require(signatureBytes.isNotEmpty() && signatureBytes.size <= 256) {
            "Remote rule signature size is invalid."
        }
        verifySignature(payloadBytes, signatureBytes, encodedKey)
        val payload = parseObject(decodeUtf8(payloadBytes), "Signed remote rule payload is not valid JSON.")
        val rule = parsePayload(payload, sha256(payloadBytes))
        enforceMonotonicRevision(rule)
        return rule
    }

    private fun verifySignature(payload: ByteArray, signatureBytes: ByteArray, encodedKey: String) {
        val keyBytes = decodeBase64(encodedKey, "Pinned public key encoding is invalid.")
        val publicKey = try {
            KeyFactory.getInstance("EC").generatePublic(X509EncodedKeySpec(keyBytes))
        } catch (error: Exception) {
            throw IllegalArgumentException("Pinned remote rule public key is invalid.", error)
        }
        val verifier = Signature.getInstance("SHA256withECDSA")
        verifier.initVerify(publicKey)
        verifier.update(payload)
        val valid = try {
            verifier.verify(signatureBytes)
        } catch (error: Exception) {
            throw IllegalArgumentException("Remote rule signature verification failed.", error)
        }
        require(valid) { "Remote rule signature verification failed." }
    }

    private fun parsePayload(payload: JSONObject, digest: String): VerifiedRemoteProviderRule {
        requireExactKeys(payload, setOf("schemaVersion", "ruleId", "revision", "displayName", "platforms", "operations"))
        require(requiredPositiveInteger(payload, "schemaVersion") == 1L) {
            "Unsupported remote rule schema version."
        }
        val ruleId = requiredString(payload, "ruleId")
        require(ruleId.matches(RULE_ID_PATTERN)) { "Remote rule id is invalid." }
        val revision = requiredPositiveInteger(payload, "revision")
        val displayName = requiredString(payload, "displayName").trim()
        require(displayName.isNotBlank() && displayName.length <= 64) { "Remote rule display name is invalid." }

        val platformArray = payload.optJSONArray("platforms")
            ?: throw IllegalArgumentException("Remote rule platforms are missing.")
        require(platformArray.length() in 1..DeclarativeRemoteRuleLimits.MAX_PLATFORMS) {
            "Remote rule platform count is invalid."
        }
        val platforms = (0 until platformArray.length()).map { index ->
            val value = platformArray.opt(index) as? String
                ?: throw IllegalArgumentException("Remote rule platform id must be a string.")
            require(value.matches(PLATFORM_ID_PATTERN)) { "Remote rule platform id is invalid." }
            value
        }
        require(platforms.distinct().size == platforms.size) { "Remote rule platforms must be unique." }

        val operationArray = payload.optJSONArray("operations")
            ?: throw IllegalArgumentException("Remote rule operations are missing.")
        require(operationArray.length() in 1..DeclarativeRemoteRuleLimits.MAX_OPERATIONS) {
            "Remote rule operation count is invalid."
        }
        val operations = (0 until operationArray.length()).map { index ->
            parseOperation(operationArray.optJSONObject(index)
                ?: throw IllegalArgumentException("Remote rule operation must be an object."))
        }
        require(operations.map { it.operation }.distinct().size == operations.size) {
            "Remote rule operations must be unique."
        }
        return VerifiedRemoteProviderRule(ruleId, revision, displayName, platforms, operations, digest)
    }

    private fun parseOperation(json: JSONObject): DeclarativeRuleOperationSpec {
        requireExactKeys(json, setOf("operation", "method", "endpoint", "parameters", "responseFields"))
        val operationId = requiredString(json, "operation")
        val operation = DeclarativeRuleOperation.entries.firstOrNull { it.wireId == operationId }
            ?: throw IllegalArgumentException("Remote rule operation is unsupported.")
        val method = requiredString(json, "method")
        require(method == "GET" || method == "POST") { "Remote rule HTTP method is not allowed." }
        val endpoint = validateEndpoint(requiredString(json, "endpoint"))

        val parameterArray = json.optJSONArray("parameters")
            ?: throw IllegalArgumentException("Remote rule parameters are missing.")
        require(parameterArray.length() <= DeclarativeRemoteRuleLimits.MAX_PARAMETERS_PER_OPERATION) {
            "Remote rule has too many parameters."
        }
        val parameters = (0 until parameterArray.length()).map { index ->
            val item = parameterArray.optJSONObject(index)
                ?: throw IllegalArgumentException("Remote rule parameter must be an object.")
            requireExactKeys(item, setOf("name", "from"))
            val name = requiredString(item, "name")
            require(name in ALLOWED_PARAMETER_NAMES) { "Remote rule parameter name is not allowed." }
            val sourceId = requiredString(item, "from")
            val source = DeclarativeRuleValueSource.entries.firstOrNull { it.wireId == sourceId }
                ?: throw IllegalArgumentException("Remote rule parameter source is not allowed.")
            DeclarativeRuleParameter(name, source)
        }
        require(parameters.map { it.name }.distinct().size == parameters.size) {
            "Remote rule parameter names must be unique."
        }
        val responseFields = parseResponseFields(
            json.optJSONObject("responseFields")
                ?: throw IllegalArgumentException("Remote rule response mapping is missing."),
        )
        val requiredFields = when (operation) {
            DeclarativeRuleOperation.SEARCH -> setOf("items", "id", "title")
            DeclarativeRuleOperation.PREVIEW_URL,
            DeclarativeRuleOperation.DOWNLOAD_URL,
            DeclarativeRuleOperation.COVER_URL -> setOf("url")
            DeclarativeRuleOperation.LYRICS -> setOf("original_lyrics")
        }
        require(responseFields.keys.containsAll(requiredFields)) {
            "Remote rule response mapping is incomplete for its operation."
        }
        return DeclarativeRuleOperationSpec(operation, method, endpoint, parameters, responseFields)
    }

    private fun validateEndpoint(raw: String): URI {
        val uri = try {
            URI(raw)
        } catch (error: Exception) {
            throw IllegalArgumentException("Remote rule endpoint is invalid.", error)
        }
        val host = uri.host ?: throw IllegalArgumentException("Remote rule endpoint host is missing.")
        require(uri.scheme == "https") { "Remote rule endpoints must use HTTPS." }
        require(host == host.lowercase() && host in allowedHosts) {
            "Remote rule endpoint host is not allowlisted."
        }
        require(uri.rawUserInfo == null && uri.port in setOf(-1, 443)) {
            "Remote rule endpoint authority is not allowed."
        }
        require(uri.rawQuery == null && uri.rawFragment == null) {
            "Remote rule endpoint must not contain a query or fragment."
        }
        val path = uri.rawPath.orEmpty()
        require(path.startsWith("/") && !path.contains('\\') &&
            path.split('/').none { it == "." || it == ".." } &&
            !path.contains("%2e", ignoreCase = true)
        ) { "Remote rule endpoint path is not allowed." }
        return uri
    }

    private fun parseResponseFields(json: JSONObject): Map<String, List<String>> {
        val keys = json.keys().asSequence().toSet()
        require(keys.isNotEmpty() && keys.all { it in ALLOWED_RESPONSE_FIELDS }) {
            "Remote rule response mapping contains an unsupported field."
        }
        return keys.associateWith { key ->
            val path = json.optJSONArray(key)
                ?: throw IllegalArgumentException("Remote rule response path must be an array.")
            require(path.length() in 1..DeclarativeRemoteRuleLimits.MAX_RESPONSE_PATH_DEPTH) {
                "Remote rule response path depth is invalid."
            }
            (0 until path.length()).map { index ->
                val field = path.opt(index) as? String
                    ?: throw IllegalArgumentException("Remote rule response path fields must be strings.")
                require(field.matches(JSON_FIELD_PATTERN) && field !in FORBIDDEN_JSON_KEYS) {
                    "Remote rule response path contains an invalid field."
                }
                field
            }
        }
    }

    private fun enforceMonotonicRevision(rule: VerifiedRemoteProviderRule) {
        val current = revisionStore.read(rule.ruleId)
        if (current == null) {
            revisionStore.write(rule.ruleId, RemoteRuleRevisionState(rule.revision, rule.payloadSha256))
            return
        }
        require(rule.revision >= current.revision) { "Remote rule rollback was rejected." }
        if (rule.revision == current.revision) {
            require(rule.payloadSha256 == current.payloadSha256) {
                "Remote rule content changed without increasing its revision."
            }
            return
        }
        revisionStore.write(rule.ruleId, RemoteRuleRevisionState(rule.revision, rule.payloadSha256))
    }

    private fun requiredString(json: JSONObject, key: String): String =
        json.opt(key) as? String ?: throw IllegalArgumentException("Remote rule field type is invalid.")

    private fun requiredPositiveInteger(json: JSONObject, key: String): Long {
        val number = json.opt(key) as? Number
            ?: throw IllegalArgumentException("Remote rule integer field is invalid.")
        val longValue = number.toLong()
        require(longValue >= 1L && number.toDouble() == longValue.toDouble()) {
            "Remote rule integer field is invalid."
        }
        return longValue
    }

    private fun requireExactKeys(json: JSONObject, expected: Set<String>) {
        require(json.keys().asSequence().toSet() == expected) {
            "Remote rule contains missing or unknown fields."
        }
    }

    private fun decodeBase64(value: String, message: String): ByteArray = try {
        Base64.getDecoder().decode(value)
    } catch (error: Exception) {
        throw IllegalArgumentException(message, error)
    }

    private fun decodeUtf8(bytes: ByteArray): String = try {
        Charsets.UTF_8.newDecoder()
            .onMalformedInput(CodingErrorAction.REPORT)
            .onUnmappableCharacter(CodingErrorAction.REPORT)
            .decode(ByteBuffer.wrap(bytes)).toString()
    } catch (error: Exception) {
        throw IllegalArgumentException("Remote rule payload must be valid UTF-8.", error)
    }

    private fun parseObject(value: String, message: String): JSONObject = try {
        JSONObject(value)
    } catch (error: Exception) {
        throw IllegalArgumentException(message, error)
    }

    private fun sha256(bytes: ByteArray): String =
        MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") {
            "%02x".format(it.toInt() and 0xff)
        }

    private companion object {
        val RULE_ID_PATTERN = Regex("[a-z0-9][a-z0-9._-]{0,63}")
        val KEY_ID_PATTERN = Regex("[a-z0-9][a-z0-9._-]{0,47}")
        val PLATFORM_ID_PATTERN = Regex("[a-z0-9][a-z0-9_-]{0,31}")
        val JSON_FIELD_PATTERN = Regex("[A-Za-z][A-Za-z0-9_-]{0,47}")
        val FORBIDDEN_JSON_KEYS = setOf("__proto__", "prototype", "constructor")
        val ALLOWED_PARAMETER_NAMES = setOf(
            "q", "keyword", "platform", "source", "id", "songid", "br",
            "quality", "format", "bitrate", "page", "size", "count", "pages",
        )
        val ALLOWED_RESPONSE_FIELDS = setOf(
            "items", "id", "title", "artist", "album", "url", "cover_url",
            "original_lyrics", "translated_lyrics",
        )
    }
}
