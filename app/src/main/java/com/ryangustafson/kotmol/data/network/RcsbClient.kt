package com.ryangustafson.kotmol.data.network

import com.ryangustafson.kotmol.data.model.Molecule
import com.ryangustafson.kotmol.data.parser.PdbParser
import com.ryangustafson.kotmol.data.parser.UnreadableStructure
import kotlinx.coroutines.suspendCancellableCoroutine
import okhttp3.Call
import okhttp3.Callback
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import java.io.IOException
import java.net.SocketTimeoutException
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resumeWithException

/** Gets structures from the Protein Data Bank. */
class RcsbClient(private val address: String = "https://files.rcsb.org/download") {
    private val client by lazy {
        OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .build()
    }

    /** Throws [UnreadableStructure] with an explanation when there is nothing to show. Can be cancelled at any time. */
    suspend fun fetch(id: String): Molecule {
        if (!isId(id)) throw UnreadableStructure("A PDB ID is a digit and three letters or digits, such as 1CRN.")
        val request = Request.Builder().url("$address/$id.pdb").header("User-Agent", "KotMol-Android").build()
        val call = client.newCall(request)
        return suspendCancellableCoroutine { waiting ->
            waiting.invokeOnCancellation { call.cancel() }
            call.enqueue(object : Callback {
                override fun onFailure(call: Call, e: IOException) = waiting.resumeWithException(explain(e))

                override fun onResponse(call: Call, response: Response) = waiting.resumeWith(
                    runCatching { response.use { read(id, it) } }.recoverCatching { throw if (it is IOException) explain(it) else it }
                )
            })
        }
    }

    private fun read(id: String, response: Response): Molecule {
        if (response.code == 404) throw UnreadableStructure("$id was not found. Check the ID. Very large structures are not available in the PDB format.")
        if (!response.isSuccessful) throw UnreadableStructure("The Protein Data Bank has a problem at the moment (${response.code}). Try again later.")
        return PdbParser.parse(response.body!!.charStream().buffered().lineSequence(), id)
    }

    private fun explain(e: IOException) = UnreadableStructure(
        if (e is SocketTimeoutException) "The Protein Data Bank did not answer in time. Try again."
        else "The Protein Data Bank could not be reached. Check the internet connection."
    )

    companion object {
        private val ID = Regex("[0-9][A-Z0-9]{3}")

        fun isId(text: String) = ID.matches(text)
    }
}
