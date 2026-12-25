package com.wulinlee.musicmeta

import android.content.Context
import android.content.pm.ApplicationInfo
import android.util.Log
import java.io.IOException
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Proxy
import okhttp3.Call
import okhttp3.EventListener
import okhttp3.Handshake
import okhttp3.Protocol
import okhttp3.Request

internal data class NetworkPhaseTiming(
    val label: String,
    val durationMillis: Long,
)

internal class NetworkPhaseCollector(
    private val clockNanos: () -> Long = { System.nanoTime() },
) {
    private val lock = Any()
    private val activeStarts = mutableMapOf<String, Long>()
    private val completedNanos = linkedMapOf<String, Long>()
    private var callStartedAtNanos: Long? = null
    private var callEndedAtNanos: Long? = null

    fun callStarted() {
        synchronized(lock) {
            callStartedAtNanos = clockNanos()
            callEndedAtNanos = null
            activeStarts.clear()
            completedNanos.clear()
        }
    }

    fun beginPhase(label: String) {
        synchronized(lock) {
            activeStarts[label] = clockNanos()
        }
    }

    fun endPhase(label: String) {
        synchronized(lock) {
            val startedAt = activeStarts.remove(label) ?: return
            val duration = (clockNanos() - startedAt).coerceAtLeast(0L)
            completedNanos[label] = (completedNanos[label] ?: 0L) + duration
        }
    }

    fun callFinished() {
        synchronized(lock) {
            val endedAtNanos = clockNanos()
            finishActivePhasesLocked(endedAtNanos)
            callEndedAtNanos = endedAtNanos
        }
    }

    private fun finishActivePhasesLocked(endedAtNanos: Long) {
        activeStarts.forEach { (label, startedAtNanos) ->
            val duration = (endedAtNanos - startedAtNanos).coerceAtLeast(0L)
            completedNanos[label] = (completedNanos[label] ?: 0L) + duration
        }
        activeStarts.clear()
    }

    fun snapshot(): List<NetworkPhaseTiming> = synchronized(lock) {
        val timings = completedNanos.map { (label, duration) ->
            NetworkPhaseTiming(label, duration / 1_000_000L)
        }.toMutableList()
        val startedAt = callStartedAtNanos
        if (startedAt != null) {
            val endedAt = callEndedAtNanos ?: clockNanos()
            timings += NetworkPhaseTiming(
                "总计",
                ((endedAt - startedAt) / 1_000_000L).coerceAtLeast(0L),
            )
        }
        timings.take(8)
    }
}

internal class NetworkPhaseProbe : EventListener() {
    private val collector = NetworkPhaseCollector()

    fun snapshot(): List<NetworkPhaseTiming> = collector.snapshot()

    override fun callStart(call: Call) {
        collector.callStarted()
    }

    override fun dnsStart(call: Call, domainName: String) {
        collector.beginPhase("DNS")
    }

    override fun dnsEnd(call: Call, domainName: String, inetAddressList: List<InetAddress>) {
        collector.endPhase("DNS")
    }

    override fun connectStart(call: Call, inetSocketAddress: InetSocketAddress, proxy: Proxy) {
        collector.beginPhase("TCP")
    }

    override fun connectEnd(
        call: Call,
        inetSocketAddress: InetSocketAddress,
        proxy: Proxy,
        protocol: Protocol?,
    ) {
        collector.endPhase("TCP")
    }

    override fun connectFailed(
        call: Call,
        inetSocketAddress: InetSocketAddress,
        proxy: Proxy,
        protocol: Protocol?,
        ioe: IOException,
    ) {
        collector.endPhase("TCP")
    }

    override fun secureConnectStart(call: Call) {
        collector.endPhase("TCP")
        collector.beginPhase("TLS")
    }

    override fun secureConnectEnd(call: Call, handshake: Handshake?) {
        collector.endPhase("TLS")
    }

    override fun requestHeadersEnd(call: Call, request: Request) {
        collector.beginPhase("首包")
    }

    override fun responseHeadersStart(call: Call) {
        collector.endPhase("首包")
    }

    override fun responseBodyStart(call: Call) {
        collector.beginPhase("响应体")
    }

    override fun responseBodyEnd(call: Call, byteCount: Long) {
        collector.endPhase("响应体")
    }

    override fun callEnd(call: Call) {
        collector.callFinished()
    }

    override fun callFailed(call: Call, ioe: IOException) {
        collector.callFinished()
    }
}

internal object DiagnosticLog {
    const val TAG = "MusicMetaDiag"
    @Volatile
    private var enabled = false

    fun configure(context: Context) {
        val appInfo = context.applicationInfo
        enabled = (appInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE) != 0 ||
            context.packageName.endsWith(".preview")
    }

    fun write(event: RecentOperationEvent) {
        if (!enabled) return
        runCatching {
            Log.d(TAG, formatRecentOperationEvent(event))
        }
    }
}
