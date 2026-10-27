package com.ryangustafson.kotmol.data.network

import com.ryangustafson.kotmol.data.model.Molecule
import com.ryangustafson.kotmol.data.parser.PdbParser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException
import java.util.concurrent.TimeUnit

class RcsbClient {
    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .build()

    suspend fun fetchPdb(pdbId: String): Result<Molecule> = withContext(Dispatchers.IO) {
        val cleanId = pdbId.trim().uppercase()
        if (cleanId.length != 4) {
            return@withContext Result.failure(IllegalArgumentException("PDB ID must be a 4-character code (e.g. 1CRN, 1UBQ)"))
        }

        val url = "https://files.rcsb.org/download/$cleanId.pdb"
        val request = Request.Builder()
            .url(url)
            .header("User-Agent", "KotMol-Android/0.1.0")
            .build()

        try {
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    return@withContext Result.failure(
                        IOException("RCSB server returned HTTP ${response.code}: Structure '$cleanId' not found or unavailable")
                    )
                }
                val body = response.body?.string() ?: ""
                if (body.isBlank()) {
                    return@withContext Result.failure(IOException("Empty response from RCSB server for '$cleanId'"))
                }
                val molecule = PdbParser.parse(body, defaultId = cleanId)
                Result.success(molecule)
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
}
