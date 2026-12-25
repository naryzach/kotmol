package com.ryangustafson.kotmol.data.model

data class Element(
    val symbol: String,
    val name: String,
    val atomicNumber: Int,
    val color: Int, // 0xRRGGBB
    val vdwRadius: Float, // in Angstroms
    val covRadius: Float, // in Angstroms
    val mass: Float
) {
    val isHydrogen: Boolean get() = atomicNumber == 1

    /** Alkali and alkaline earth metals: they sit near other atoms as ions, without a covalent bond. */
    val isIon: Boolean get() = atomicNumber in IONS

    /** Metals have bonds with nitrogen, oxygen or sulfur, but hardly ever with carbon. */
    val isMetal: Boolean get() = isIon || atomicNumber == 13 || atomicNumber in 21..31 || atomicNumber in 39..50 || atomicNumber in 57..83

    companion object {
        // CPK atomic color scheme matching OxideMol
        val HYDROGEN = Element("H", "Hydrogen", 1, 0xFFFFFF, 1.20f, 0.31f, 1.008f)
        val CARBON = Element("C", "Carbon", 6, 0x475569, 1.70f, 0.76f, 12.011f) // Dark slate-gray
        val NITROGEN = Element("N", "Nitrogen", 7, 0x3B82F6, 1.55f, 0.71f, 14.007f) // Vibrant blue
        val OXYGEN = Element("O", "Oxygen", 8, 0xEF4444, 1.52f, 0.66f, 15.999f) // Vibrant red
        val FLUORINE = Element("F", "Fluorine", 9, 0x10B981, 1.47f, 0.57f, 18.998f) // Green
        val SODIUM = Element("Na", "Sodium", 11, 0x9333EA, 2.27f, 1.66f, 22.990f) // Purple
        val MAGNESIUM = Element("Mg", "Magnesium", 12, 0x15803D, 1.73f, 1.41f, 24.305f) // Dark green
        val PHOSPHORUS = Element("P", "Phosphorus", 15, 0xF97316, 1.80f, 1.07f, 30.974f) // Orange
        val SULFUR = Element("S", "Sulfur", 16, 0xEAB308, 1.80f, 1.05f, 32.065f) // Yellow
        val CHLORINE = Element("Cl", "Chlorine", 17, 0x22C55E, 1.75f, 1.02f, 35.453f) // Green
        val POTASSIUM = Element("K", "Potassium", 19, 0x7E22CE, 2.75f, 2.03f, 39.098f)
        val CALCIUM = Element("Ca", "Calcium", 20, 0x64748B, 2.31f, 1.76f, 40.078f)
        val IRON = Element("Fe", "Iron", 26, 0xD97706, 2.00f, 1.32f, 55.845f) // Rust orange
        val ZINC = Element("Zn", "Zinc", 30, 0x7C3AED, 1.39f, 1.22f, 65.380f)
        val BROMINE = Element("Br", "Bromine", 35, 0x991B1B, 1.85f, 1.20f, 79.904f)
        val IODINE = Element("I", "Iodine", 53, 0x581C87, 1.98f, 1.39f, 126.904f)

        val UNKNOWN = Element("X", "Unknown", 0, 0xEC4899, 1.50f, 0.80f, 0.0f) // Hot pink

        private val IONS = setOf(3, 11, 12, 19, 20, 37, 38, 55, 56)

        // Symbol, name, number, color, van der Waals radius (2.00 where none is known), covalent radius, mass
        private const val OTHERS = """
            D Deuterium 1 FFFFFF 1.20 0.31 2.014
            He Helium 2 D9FFFF 1.40 0.28 4.003
            Li Lithium 3 CC80FF 1.82 1.28 6.94
            Be Beryllium 4 C2FF00 1.53 0.96 9.012
            B Boron 5 FFB5B5 1.92 0.84 10.81
            Ne Neon 10 B3E3F5 1.54 0.58 20.180
            Al Aluminum 13 BFA6A6 1.84 1.21 26.982
            Si Silicon 14 F0C8A0 2.10 1.11 28.085
            Ar Argon 18 80D1E3 1.88 1.06 39.948
            Sc Scandium 21 E6E6E6 2.00 1.70 44.956
            Ti Titanium 22 BFC2C7 2.00 1.60 47.867
            V Vanadium 23 A6A6AB 2.00 1.53 50.942
            Cr Chromium 24 8A99C7 2.00 1.39 51.996
            Mn Manganese 25 9C7AC7 2.00 1.39 54.938
            Co Cobalt 27 F090A0 2.00 1.26 58.933
            Ni Nickel 28 50D050 1.63 1.24 58.693
            Cu Copper 29 C88033 1.40 1.32 63.546
            Ga Gallium 31 C28F8F 1.87 1.22 69.723
            Ge Germanium 32 668F8F 2.11 1.20 72.630
            As Arsenic 33 BD80E3 1.85 1.19 74.922
            Se Selenium 34 FFA100 1.90 1.20 78.971
            Kr Krypton 36 5CB8D1 2.02 1.16 83.798
            Rb Rubidium 37 702EB0 3.03 2.20 85.468
            Sr Strontium 38 00FF00 2.49 1.95 87.62
            Y Yttrium 39 94FFFF 2.00 1.90 88.906
            Zr Zirconium 40 94E0E0 2.00 1.75 91.224
            Nb Niobium 41 73C2C9 2.00 1.64 92.906
            Mo Molybdenum 42 54B5B5 2.00 1.54 95.95
            Tc Technetium 43 3B9E9E 2.00 1.47 98.0
            Ru Ruthenium 44 248F8F 2.00 1.46 101.07
            Rh Rhodium 45 0A7D8C 2.00 1.42 102.91
            Pd Palladium 46 006985 1.63 1.39 106.42
            Ag Silver 47 C0C0C0 1.72 1.45 107.87
            Cd Cadmium 48 FFD98F 1.58 1.44 112.41
            In Indium 49 A67573 1.93 1.42 114.82
            Sn Tin 50 668080 2.17 1.39 118.71
            Sb Antimony 51 9E63B5 2.06 1.39 121.76
            Te Tellurium 52 D47A00 2.06 1.38 127.60
            Xe Xenon 54 429EB0 2.16 1.40 131.29
            Cs Cesium 55 57178F 3.43 2.44 132.91
            Ba Barium 56 00C900 2.68 2.15 137.33
            La Lanthanum 57 70D4FF 2.00 2.07 138.91
            Ce Cerium 58 FFFFC7 2.00 2.04 140.12
            Pr Praseodymium 59 D9FFC7 2.00 2.03 140.91
            Nd Neodymium 60 C7FFC7 2.00 2.01 144.24
            Sm Samarium 62 8FFFC7 2.00 1.98 150.36
            Eu Europium 63 61FFC7 2.00 1.98 151.96
            Gd Gadolinium 64 45FFC7 2.00 1.96 157.25
            Tb Terbium 65 30FFC7 2.00 1.94 158.93
            Dy Dysprosium 66 1FFFC7 2.00 1.92 162.50
            Ho Holmium 67 00FF9C 2.00 1.92 164.93
            Er Erbium 68 00E675 2.00 1.89 167.26
            Tm Thulium 69 00D452 2.00 1.90 168.93
            Yb Ytterbium 70 00BF38 2.00 1.87 173.05
            Lu Lutetium 71 00AB24 2.00 1.87 174.97
            Hf Hafnium 72 4DC2FF 2.00 1.75 178.49
            Ta Tantalum 73 4DA6FF 2.00 1.70 180.95
            W Tungsten 74 2194D6 2.00 1.62 183.84
            Re Rhenium 75 267DAB 2.00 1.51 186.21
            Os Osmium 76 266696 2.00 1.44 190.23
            Ir Iridium 77 175487 2.00 1.41 192.22
            Pt Platinum 78 D0D0E0 1.75 1.36 195.08
            Au Gold 79 FFD123 1.66 1.36 196.97
            Hg Mercury 80 B8B8D0 1.55 1.32 200.59
            Tl Thallium 81 A6544D 1.96 1.45 204.38
            Pb Lead 82 575961 2.02 1.46 207.2
            Bi Bismuth 83 9E4FB5 2.07 1.48 208.98
            Th Thorium 90 00BAFF 2.00 2.06 232.04
            U Uranium 92 008FFF 1.86 1.96 238.03
        """

        private val REGISTRY: Map<String, Element> = (
            listOf(
                HYDROGEN, CARBON, NITROGEN, OXYGEN, FLUORINE, SODIUM, MAGNESIUM,
                PHOSPHORUS, SULFUR, CHLORINE, POTASSIUM, CALCIUM, IRON, ZINC, BROMINE, IODINE
            ) + OTHERS.trim().lines().map { line ->
                val (symbol, name, number, color, vdw) = line.trim().split(' ')
                val (covalent, mass) = line.trim().split(' ').takeLast(2)
                Element(symbol, name, number.toInt(), color.toInt(16), vdw.toFloat(), covalent.toFloat(), mass.toFloat())
            }
        ).associateBy { it.symbol.uppercase() }

        fun ofSymbol(symbol: String): Element? = REGISTRY[symbol.trim().uppercase()]
    }
}
