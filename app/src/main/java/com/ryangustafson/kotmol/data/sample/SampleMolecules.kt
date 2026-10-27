package com.ryangustafson.kotmol.data.sample

import android.content.Context
import com.ryangustafson.kotmol.data.model.Molecule
import com.ryangustafson.kotmol.data.parser.PdbParser

data class SampleEntry(
    val id: String,
    val name: String,
    val assetFileName: String,
    val description: String
)

object SampleMolecules {
    val SAMPLES = listOf(
        SampleEntry(
            id = "1CRN",
            name = "Crambin (1CRN)",
            assetFileName = "1crn.pdb",
            description = "High-resolution plant seed protein (46 residues, 327 atoms, 3 disulfide bonds)"
        ),
        SampleEntry(
            id = "CAFF",
            name = "Caffeine",
            assetFileName = "caffeine.pdb",
            description = "Central nervous system stimulant (1,3,7-trimethylxanthine)"
        ),
        SampleEntry(
            id = "H2O",
            name = "Water Cluster",
            assetFileName = "water_box.pdb",
            description = "Hexamer hydrogen-bonding water cluster"
        )
    )

    fun loadSample(context: Context, entry: SampleEntry): Molecule {
        val content = context.assets.open(entry.assetFileName).bufferedReader().use { it.readText() }
        return PdbParser.parse(content, defaultId = entry.id)
    }
}
