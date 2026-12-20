package dev.arnv.bluke.bluetooth

import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Test

/** Virtual time in ms. A callback and a proxy update are independent observations. */
@OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
private class Replay(private val clock: TestScope) : BluetoothConnectionFacade {
    private val links = mutableMapOf<String, HostLinkState>()
    private val rejected = mutableSetOf<String>()
    private val coordinator = HidConnectionCoordinator(this, 200, 100, 20)
    private val registered = MutableStateFlow(false)
    private val registration = HidRegistrationCoordinator(
        object : BluetoothRegistrationFacade {
            override val registrationState = registered
            override suspend fun unregisterApp(): Boolean {
                if (!command("unregister", "HID")) return false
                registered.value = false
                return true
            }
            override suspend fun registerApp() = command("register", "HID")
        },
        RetryPolicy(initialDelayMillis = 20), callbackTimeoutMillis = 100,
        initialCleanupDelayMillis = 0, jitter = { 0.0 },
    )
    private var request: Job? = null
    private val commands = mutableListOf<String>()
    private val log = mutableListOf<String>()
    private var result: String? = null
    private var assertedAtEnd = false

    override fun state(address: String) = links[address] ?: HostLinkState.DISCONNECTED
    override fun busyAddresses() = links.filterValues { it != HostLinkState.DISCONNECTED }.keys.toList()
    override fun connect(address: String) = command("connect", address)
    override fun disconnect(address: String) = command("disconnect", address)
    private fun command(action: String, host: String): Boolean {
        commands += "$action:$host"
        log += "${clock.currentTime} -> $action $host $links"
        return "$action:$host" !in rejected
    }

    fun run(script: String): List<String> {
        try {
            for (line in script.lineSequence()) {
                val row = line.substringBefore('#').trim()
                if (row.isEmpty()) continue
                val parts = row.split(Regex("\\s+"))
                val opName = parts.getOrNull(1) ?: error("Missing operation")
                val expectedSize = when (opName) {
                    "both", "proxy", "callback" -> 4
                    "tick", "cancel", "teardown" -> 2
                    "expect" -> parts.size
                    else -> 3
                }
                require(parts.size == expectedSize) { "Malformed row: $row" }
                assertedAtEnd = opName == "expect" || opName == "result"
                val time = parts[0].toLong()
                require(time >= clock.currentTime)
                clock.advanceTimeBy(time - clock.currentTime)
                log += row
                val host = parts.getOrNull(2).orEmpty()
                when (val op = parts[1]) {
                    "proxy", "callback", "both" -> {
                        val state = HostLinkState.valueOf(parts[3])
                        if (op != "callback") links[host] = state
                        if (op != "proxy") coordinator.onStateChanged(host, state)
                    }
                    "reject", "allow" -> {
                        require(host.matches(Regex("(connect|disconnect):[A-Za-z0-9_-]+|(unregister|register):HID")))
                        if (op == "reject") rejected += host else rejected -= host
                    }
                    "cancel" -> {
                        check(request?.isActive == true)
                        request?.cancel()
                        result = "cancelled"
                    }
                    "registered" -> registered.value = host.toBooleanStrict()
                    "select", "auto", "fresh", "teardown", "start" -> {
                        request?.cancel()
                        result = null
                        request = clock.launch {
                            result = when (op) {
                                "teardown" -> coordinator.disconnectAll().toString()
                                "start" -> when (val state = registration.register(forceReset = false)) {
                                    is RegistrationResult.Registered -> coordinator.connect(host).name
                                    else -> state.javaClass.simpleName
                                }
                                else -> coordinator.connect(host, op == "fresh", op != "auto").name
                            }
                            log += "${clock.currentTime} <- $result"
                        }
                    }
                    "expect" -> check(commands == parts.drop(2)) { "Commands: $commands" }
                    "result" -> check((result ?: "pending") == host) { "Result: $result" }
                    "tick" -> Unit
                    else -> error("Unknown event: $op")
                }
                clock.runCurrent()
            }
            check(assertedAtEnd) { "End the trace with an assertion" }
            check(request != null && request?.isActive == false) { "Request missing or still active" }
            val count = commands.size
            clock.advanceUntilIdle()
            check(count == commands.size) { "Unexpected command after final assertion" }
            return log
        } catch (failure: Exception) {
            throw AssertionError("Replay:\n$script\nTrace:\n" + log.joinToString("\n"), failure)
        } finally {
            request?.cancel()
        }
    }
}

class BluetoothReplayTest {
    @Test fun hostAliasesAreStableDistinctAndBounded() {
        val logs = dev.arnv.bluke.utils.DeveloperLogManager
        val first = logs.redact("AA:BB:CC:DD:EE:01")
        check(first.startsWith("[host-"))
        check(first == logs.redact("aa-bb-cc-dd-ee-01"))
        check(first != logs.redact("AA:BB:CC:DD:EE:02"))
        val row = logs.redact("host=AA:BB:CC:DD:EE:01\n" + "x".repeat(2000))
        check(row.length == 1024 && '\n' !in row && "AA:" !in row)
    }

    @Test fun slowSenderDropsMotionButPreservesEdgesAndNewSession() {
        val budget = MouseReportBudget(2)
        val down = byteArrayOf(1, 1, 0, 0)
        check(budget.reserve(1, down))
        val motion = byteArrayOf(1, 1, 0, 0)
        check(budget.reserve(1, motion))
        repeat(100) { check(!budget.reserve(1, byteArrayOf(1, 1, 0, 0))) }
        check(motion[1].toInt() == 101)
        check(down[1].toInt() == 1)
        budget.begin(motion)
        repeat(1000) { check(!budget.reserve(1, byteArrayOf(1, 1, 0, 0))) }
        check(motion[1].toInt() == 101)
        check(budget.reserve(1, ByteArray(4)))
        check(budget.reserve(2, ByteArray(4)))
        repeat(4) { budget.complete() }
        check(budget.reserve(2, ByteArray(4)))
    }

    @Test fun malformedOrIncompleteTracesFailClosed() {
        for (script in listOf("", "0 select", "0 select A extra", "0 registered yes", "0 reject connet:A\n0 select A\n1 cancel\n1 result cancelled",
            "0 select A\n1 result pending", "1 select A\n0 cancel", "0 select A\n1 cancel\n2 result pending")) {
            runTest {
                val failure = runCatching { Replay(this).run(script) }.exceptionOrNull()
                check(failure is AssertionError && failure.cause != null) { "Accepted invalid trace: $script" }
            }
        }
    }

    @Test fun staleDisconnectNeverStartsSecondHostEarly() {
        for (callback in listOf(1, 49, 50, 51, 99)) {
            for (state in listOf("CONNECTED", "CONNECTING", "DISCONNECTING")) {
                runTest {
                    val commands = if (state == "DISCONNECTING") "" else " disconnect:A"
                    Replay(this).run("""
                        0 proxy A $state
                        0 select B
                        $callback callback A DISCONNECTED
                        101 result DISCONNECT_TIMED_OUT
                        101 expect$commands
                    """.trimIndent())
                }
            }
        }
    }

    @Test fun recordedScenarios() {
        val traces = checkNotNull(javaClass.getResource("/bluetooth.replay")).readText()
        for (script in traces.split("---")) {
            var baseline: List<String>? = null
            repeat(3) {
                runTest {
                    val trace = Replay(this).run(script)
                    check(baseline == null || trace == baseline) { "Unstable replay for $script" }
                    baseline = trace
                }
            }
        }
    }

    @Test fun replaySeededDuplicateBursts() {
        repeat(64) { seed ->
            val random = kotlin.random.Random(seed)
            val script = buildString {
                appendLine("0 select A")
                val events = mutableListOf(random.nextInt(1, 190) to "proxy")
                repeat(random.nextInt(1, 12)) { events.add(random.nextInt(1, 190) to "callback") }
                events.sortedBy { it.first }.forEach { (time, type) -> appendLine("$time $type A CONNECTED") }
                appendLine("201 result CONNECTED")
                appendLine("201 expect connect:A")
            }
            try {
                runTest { Replay(this).run(script) }
            } catch (failure: AssertionError) {
                throw AssertionError("seed=$seed\n$script", failure)
            }
        }
    }

    @Test fun everyFourCallbackBurstAcrossTwoHostsBeforeFirstPoll() {
        val events = listOf("A", "B").flatMap { host -> HostLinkState.entries.map { host to it } }
        for (a in events) for (b in events) for (c in events) for (d in events) {
            val burst = listOf(a, b, c, d)
            val target = burst.filter { it.first == "A" }.map { it.second }
            val dropped = HostLinkState.CONNECTED in target && target.last() == HostLinkState.DISCONNECTED
            val script = buildString {
                appendLine("0 select A")
                burst.forEachIndexed { index, (host, state) ->
                    appendLine("${index + 1} callback $host $state")
                }
                appendLine("10 proxy A CONNECTED")
                appendLine(if (dropped) "201 result LINK_DROPPED" else "201 result CONNECTED")
                appendLine("201 expect connect:A")
            }
            runTest { Replay(this).run(script) }
        }
    }

    @Test fun simultaneousIncomingHostWinsOverRejectedOutgoingCommand() = runTest {
        val facade = object : BluetoothConnectionFacade {
            var raced = false
            override fun state(address: String) =
                if (raced) HostLinkState.CONNECTED else HostLinkState.DISCONNECTED
            override fun busyAddresses() = if (raced) listOf("A", "B") else emptyList()
            override fun connect(address: String): Boolean { raced = true; return false }
            override fun disconnect(address: String) = error("Unexpected disconnect")
        }
        check(HidConnectionCoordinator(facade).connect("A") == ConnectionResult.HOST_ALREADY_CONNECTED)
    }

    @Test fun callbackAndProxyPermutations() {
        val times = listOf(1, 49, 50, 51, 99, 100, 101, 199)
        for (proxy in times) for (callback in times) for (duplicate in listOf(false, true)) {
            val events = mutableListOf(proxy to "proxy A CONNECTED", callback to "callback A CONNECTED")
            if (duplicate) events += callback + 1 to "callback A CONNECTED"
            val script = buildString {
                appendLine("0 select A")
                for ((time, event) in events.sortedBy { it.first }) appendLine("$time $event")
                appendLine("201 result CONNECTED")
                appendLine("201 expect connect:A")
            }
            runTest { Replay(this).run(script) }
        }
    }
}
