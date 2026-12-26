package com.ryangustafson.kotmol

import com.ryangustafson.kotmol.data.network.RcsbClient
import com.ryangustafson.kotmol.data.parser.UnreadableStructure
import com.sun.net.httpserver.HttpServer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.InetAddress
import java.net.InetSocketAddress
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

/** Asks a small server on this computer, never the real Protein Data Bank. */
class RcsbClientTest {
    private val never = CountDownLatch(1)
    private val asked = CountDownLatch(1)
    private val threads = Executors.newCachedThreadPool()
    private val server = HttpServer.create(InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0).apply {
        executor = threads
        createContext("/") { call ->
            asked.countDown()
            val (code, text) = when (call.requestURI.path) {
                "/1CRN.pdb" -> 200 to Pdb.file("TITLE     FOUND", Pdb.atom(1, "O", "HOH", 1, 0.0, 0.0, 0.0, "O"))
                "/1BAD.pdb" -> 200 to "<html>Sorry</html>"
                "/5XXX.pdb" -> 503 to "busy"
                "/1SLO.pdb" -> {
                    never.await(20, TimeUnit.SECONDS)
                    200 to ""
                }
                else -> 404 to "nothing"
            }
            runCatching { // the client may be gone
                call.sendResponseHeaders(code, text.length.toLong())
                call.responseBody.use { it.write(text.toByteArray()) }
            }
        }
        start()
    }
    private val client = RcsbClient("http://127.0.0.1:${server.address.port}")

    @After
    fun stop() {
        never.countDown()
        server.stop(0)
        threads.shutdownNow()
    }

    private fun problem(id: String, client: RcsbClient = this.client): String = runBlocking {
        try {
            client.fetch(id)
            "none"
        } catch (e: UnreadableStructure) {
            e.message!!
        }
    }

    @Test
    fun `a structure is found by its ID`() = runBlocking {
        val mol = client.fetch("1CRN")
        assertEquals("1CRN", mol.id)
        assertEquals("FOUND", mol.title)
    }

    @Test
    fun `problems are explained`() {
        assertTrue(problem("9ZZZ").startsWith("9ZZZ was not found"))
        assertTrue(problem("5XXX").contains("503"))
        assertTrue(problem("1BAD").contains("no atoms"))
        assertTrue(problem("../x").contains("digit"))
        assertTrue(problem("1CRN", RcsbClient("http://127.0.0.1:1")).contains("internet connection"))
    }

    @Test
    fun `IDs are a digit and three more`() {
        for (id in listOf("1CRN", "4HHB", "7KRR")) assertTrue(RcsbClient.isId(id))
        for (id in listOf("", "1CR", "CRN1", "1CRNN", "1C N", "1crn")) assertFalse(RcsbClient.isId(id))
    }

    @Test
    fun `waiting can be cancelled`() = runBlocking {
        val start = System.nanoTime()
        val job = launch(Dispatchers.Default) { client.fetch("1SLO") }
        while (asked.count > 0) delay(10)
        job.cancel()
        job.join()
        assertTrue(System.nanoTime() - start < 10_000_000_000)
    }
}
