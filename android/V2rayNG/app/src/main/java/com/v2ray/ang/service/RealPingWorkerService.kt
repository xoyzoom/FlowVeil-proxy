package com.v2ray.ang.service

import android.content.Context
import com.v2ray.ang.core.SingboxBridge
import com.v2ray.ang.core.SingBatch
import com.v2ray.ang.dto.entities.ProfileItem
import com.v2ray.ang.dto.RealPingEvent
import com.v2ray.ang.enums.EConfigType
import com.v2ray.ang.extension.isComplexType
import com.v2ray.ang.handler.MmkvManager
import com.v2ray.ang.handler.PingPrefs
import com.v2ray.ang.handler.PingProbes
import com.v2ray.ang.handler.ServerUsable
import com.v2ray.ang.net.PingChoice
import com.v2ray.ang.handler.SettingsManager
import kotlinx.coroutines.*
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import org.json.JSONArray

internal object RealPingExecutionLimiter {
    private val customConfigMutex = Mutex()

    /** Isolated TUIC / Hy2 probes can each start their own child process. */
    private const val MAX_PARALLEL_TUIC = 3
    private val tuicPermits = Semaphore(MAX_PARALLEL_TUIC)

    suspend fun <T> run(configType: EConfigType, block: () -> T): T {
        // Custom profiles bypass speed-test trimming and start complete Xray configs.
        // Parallel teardown can abort the native probe process, so serialize their
        // JNI measurements globally across batches.
        return if (configType == EConfigType.CUSTOM) {
            customConfigMutex.withLock { block() }
        } else if (configType == EConfigType.TUIC || configType == EConfigType.HYSTERIA2) {
            tuicPermits.withPermit { block() }
        } else {
            block()
        }
    }
}

/** Quick sockets and lightweight sing-box tests share a bounded pool. Native cores use a smaller limit. */
class RealPingWorkerService(
    private val context: Context,
    private val guids: List<String>,
    onlyTcp: Boolean = false,
    requireReal: Boolean = false,
    private val onEvent: (RealPingEvent) -> Unit = {}
) {
    private val method = when {
        requireReal -> PingChoice.Method.PROXY
        onlyTcp -> PingChoice.Method.TCP
        else -> PingPrefs.method()
    }
    private val timeoutSeconds = PingPrefs.timeoutSeconds()
    private val double = !PingChoice.isQuick(method) && PingPrefs.bestOfTwo()
    private val target = PingPrefs.url()
    val fullProbe = method == PingChoice.Method.PROXY
    private val job = Job()
    private val scope = CoroutineScope(job + Dispatchers.IO)
    private val permits = Semaphore(24)
    private val cores = Semaphore(SettingsManager.getRealPingConcurrency().coerceIn(1, 8))
    private var completed = 0
    private var lastProgress = 0L

    fun start() {
        scope.launch {
            try {
                // One process for up to 96 Hy2 servers. No config generation or DNS on the service main thread.
                for (chunk in guids.chunked(96)) {
                    ensureActive()
                    val profiles = chunk.associateWith { MmkvManager.decodeServerConfig(it) }
                    val chained = profiles.values.filterNotNull().map { it.subscriptionId }
                        .filter { it.isNotBlank() }.distinct().filter { subId ->
                            val sub = MmkvManager.decodeSubscription(subId)
                            !sub?.prevProfile.isNullOrBlank() || !sub?.nextProfile.isNullOrBlank()
                        }.toSet()
                    val batch = JSONArray()
                    val indices = mutableMapOf<String, Int>()
                    if (target.startsWith("https://") && timeoutSeconds <= 32) {
                        for ((id, p) in profiles) {
                            if (p == null || p.subscriptionId in chained || !SingboxBridge.useForHy2(p) || ServerUsable.isPlaceholder(id)) continue
                            val index = batch.length()
                            batch.put(SingboxBridge.outbound(p, "s$index"))
                            indices[id] = index
                        }
                    }
                    val controller = if (batch.length() > 0) runCatching { SingboxBridge.startBatch(batch) }.getOrNull() else null
                    controller.use {
                        coroutineScope {
                            for ((id, p) in profiles) launch {
                                val index = indices[id]
                                val value = try {
                                    when {
                                        p == null || ServerUsable.isPlaceholder(id) -> -1L
                                        p.subscriptionId in chained -> proxy(id)
                                        controller != null && index != null -> batchPing(controller, index, id)
                                        else -> measure(id, p, method)
                                    }
                                } catch (e: CancellationException) {
                                    throw e
                                } catch (_: Exception) {
                                    -1L
                                }
                                ensureActive()
                                report(id, PingChoice.applyTimeout(value, timeoutSeconds))
                            }
                        }
                    }
                }
            } finally {
                if (isActive) onEvent(RealPingEvent.Finish("0"))
                job.complete()
            }
        }
    }

    @Synchronized
    private fun report(id: String, value: Long) {
        if (!job.isActive) return
        onEvent(RealPingEvent.Result(id, value))
        completed++
        val now = android.os.SystemClock.elapsedRealtime()
        if (now - lastProgress >= 150 || completed == guids.size) {
            lastProgress = now
            onEvent(RealPingEvent.Progress("$completed / ${guids.size}"))
        }
    }

    private suspend fun batchPing(controller: SingBatch, index: Int, id: String): Long {
        return try {
            permits.withPermit {
                val started = android.os.SystemClock.elapsedRealtime()
                val first = controller.measure(index, target, timeoutSeconds * 1000)
                currentCoroutineContext().ensureActive()
                val remaining = timeoutSeconds * 1000 - (android.os.SystemClock.elapsedRealtime() - started).toInt()
                val fallback = SettingsManager.getDelayTestUrl(second = true)
                when {
                    first <= 0 && remaining >= 500 && target != fallback ->
                        controller.measure(index, fallback, remaining)
                    double && first > 0 -> PingChoice.bestOfTwo(first, controller.measure(index, target, timeoutSeconds * 1000))
                    else -> first
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            // Only a broken local controller warrants an isolated test. A server timeout is already a result.
            currentCoroutineContext().ensureActive()
            proxy(id)
        }
    }

    fun cancel() = job.cancel()

    private suspend fun startRealPing(guid: String): Long =
        RealPingExecutionLimiter.run(SpeedtestConfig.limiterType(guid)) {
            SpeedtestConfig.measure(context, guid)
        }

    /** One server by the chosen way; servers that cannot be reached by TCP (UDP-based, groups) always go through the core. */
    private suspend fun measure(guid: String, config: ProfileItem, m: PingChoice.Method): Long {
        val port = config.serverPort?.toIntOrNull()
        val host = config.server?.trim().orEmpty()
        val udp = config.configType == EConfigType.HYSTERIA || config.configType == EConfigType.HYSTERIA2 || config.configType == EConfigType.TUIC ||
            config.configType == EConfigType.WIREGUARD || config.configType.isComplexType() ||
            config.alpn?.split(',')?.all { it.trim().startsWith("h3") } == true
        if (m == PingChoice.Method.PROXY || !PingChoice.tcpApplicable(udp, host.isNotEmpty() && port != null)) return proxy(guid)
        val timeoutMs = (timeoutSeconds * 1000L).coerceAtMost(2_000L)
        val result = permits.withPermit {
            when {
                m == PingChoice.Method.ICMP -> PingProbes.icmp(host, timeoutSeconds)
                m == PingChoice.Method.TLS && (config.security == "tls" || config.security == "reality") ->
                    PingProbes.tls(host, port!!, config.sni, timeoutMs)
                else -> PingProbes.tcp(host, port!!, timeoutMs)
            }
        }
        return if (m == PingChoice.Method.SMART && result > 0) proxy(guid) else result
    }

    private suspend fun proxy(guid: String): Long = cores.withPermit {
        val first = startRealPing(guid)
        currentCoroutineContext().ensureActive()
        if (double) PingChoice.bestOfTwo(first, startRealPing(guid)) else first
    }
}
