package com.ryangustafson.kotmol.data.model

import androidx.compose.ui.graphics.Color

data class Element(
    val symbol: String,
    val name: String,
    val atomicNumber: Int,
    val color: Long, // 0xAARRGGBB
    val vdwRadius: Float, // in Angstroms
    val covRadius: Float, // in Angstroms
    val mass: Float
) {
    val composeColor: Color get() = Color(color)

    val red: Float get() = ((color shr 16) and 0xFF) / 255.0f
    val green: Float get() = ((color shr 8) and 0xFF) / 255.0f
    val blue: Float get() = (color and 0xFF) / 255.0f

    companion object {
        // CPK atomic color scheme matching OxideMol
        val HYDROGEN = Element("H", "Hydrogen", 1, 0xFFFFFFFF, 1.20f, 0.31f, 1.008f)
        val CARBON = Element("C", "Carbon", 6, 0xFF475569, 1.70f, 0.76f, 12.011f) // Dark slate-grey
        val NITROGEN = Element("N", "Nitrogen", 7, 0xFF3B82F6, 1.55f, 0.71f, 14.007f) // Vibrant blue
        val OXYGEN = Element("O", "Oxygen", 8, 0xFFEF4444, 1.52f, 0.66f, 15.999f) // Vibrant red
        val FLUORINE = Element("F", "Fluorine", 9, 0xFF10B981, 1.47f, 0.57f, 18.998f) // Green
        val SODIUM = Element("NA", "Sodium", 11, 0xFF9333EA, 2.27f, 1.66f, 22.990f) // Purple
        val MAGNESIUM = Element("MG", "Magnesium", 12, 0xFF15803D, 1.73f, 1.41f, 24.305f) // Dark green
        val PHOSPHORUS = Element("P", "Phosphorus", 15, 0xFFF97316, 1.80f, 1.07f, 30.974f) // Orange
        val SULFUR = Element("S", "Sulfur", 16, 0xFFEAB308, 1.80f, 1.05f, 32.065f) // Yellow
        val CHLORINE = Element("CL", "Chlorine", 17, 0xFF22C55E, 1.75f, 1.02f, 35.453f) // Green
        val POTASSIUM = Element("K", "Potassium", 19, 0xFF7E22CE, 2.75f, 2.03f, 39.098f)
        val CALCIUM = Element("CA", "Calcium", 20, 0xFF64748B, 2.31f, 1.76f, 40.078f)
        val IRON = Element("FE", "Iron", 26, 0xFFD97706, 2.00f, 1.32f, 55.845f) // Rust orange
        val ZINC = Element("ZN", "Zinc", 30, 0xFF7C3AED, 1.39f, 1.22f, 65.380f)
        val BROMINE = Element("BR", "Bromine", 35, 0xFF991B1B, 1.85f, 1.20f, 79.904f)
        val IODINE = Element("I", "Iodine", 53, 0xFF581C87, 1.98f, 1.39f, 126.904f)

        val UNKNOWN = Element("X", "Unknown", 0, 0xFFEC4899, 1.50f, 0.80f, 0.0f) // Hot pink

        private val REGISTRY = listOf(
            HYDROGEN, CARBON, NITROGEN, OXYGEN, FLUORINE, SODIUM, MAGNESIUM,
            PHOSPHORUS, SULFUR, CHLORINE, POTASSIUM, CALCIUM, IRON, ZINC, BROMINE, IODINE
        ).associateBy { it.symbol.uppercase() }

        fun fromSymbol(symbol: String): Element {
            val clean = symbol.trim().uppercase()
            return REGISTRY[clean] ?: UNKNOWN
        }
    }
}
