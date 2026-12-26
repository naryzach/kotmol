import Foundation

public struct Element: Equatable, Hashable, Sendable {
    public let symbol: String
    public let name: String
    public let atomicNumber: Int
    public let colorHex: Int
    /// Van der Waals and covalent radius, in Å.
    public let vdwRadius: Float
    public let covRadius: Float
    public let mass: Float

    public var isHydrogen: Bool { atomicNumber == 1 }

    /// Alkali and alkaline earth metals: they sit near other atoms as ions, without a covalent bond.
    public var isIon: Bool {
        switch atomicNumber {
        case 3, 11, 12, 19, 20, 37, 38, 55, 56: return true
        default: return false
        }
    }

    /// Metals have bonds with nitrogen, oxygen or sulfur, but hardly ever with carbon.
    public var isMetal: Bool {
        switch atomicNumber {
        case 13, 21...31, 39...50, 57...83: return true
        default: return isIon
        }
    }

    public static let hydrogen = Element(symbol: "H", name: "Hydrogen", atomicNumber: 1, colorHex: 0xFFFFFF, vdwRadius: 1.20, covRadius: 0.31, mass: 1.008)
    public static let carbon = Element(symbol: "C", name: "Carbon", atomicNumber: 6, colorHex: 0x475569, vdwRadius: 1.70, covRadius: 0.76, mass: 12.011)
    public static let nitrogen = Element(symbol: "N", name: "Nitrogen", atomicNumber: 7, colorHex: 0x3B82F6, vdwRadius: 1.55, covRadius: 0.71, mass: 14.007)
    public static let oxygen = Element(symbol: "O", name: "Oxygen", atomicNumber: 8, colorHex: 0xEF4444, vdwRadius: 1.52, covRadius: 0.66, mass: 15.999)
    public static let fluorine = Element(symbol: "F", name: "Fluorine", atomicNumber: 9, colorHex: 0x10B981, vdwRadius: 1.47, covRadius: 0.57, mass: 18.998)
    public static let sodium = Element(symbol: "Na", name: "Sodium", atomicNumber: 11, colorHex: 0x9333EA, vdwRadius: 2.27, covRadius: 1.66, mass: 22.990)
    public static let magnesium = Element(symbol: "Mg", name: "Magnesium", atomicNumber: 12, colorHex: 0x15803D, vdwRadius: 1.73, covRadius: 1.41, mass: 24.305)
    public static let phosphorus = Element(symbol: "P", name: "Phosphorus", atomicNumber: 15, colorHex: 0xF97316, vdwRadius: 1.80, covRadius: 1.07, mass: 30.974)
    public static let sulfur = Element(symbol: "S", name: "Sulfur", atomicNumber: 16, colorHex: 0xEAB308, vdwRadius: 1.80, covRadius: 1.05, mass: 32.065)
    public static let chlorine = Element(symbol: "Cl", name: "Chlorine", atomicNumber: 17, colorHex: 0x22C55E, vdwRadius: 1.75, covRadius: 1.02, mass: 35.453)
    public static let potassium = Element(symbol: "K", name: "Potassium", atomicNumber: 19, colorHex: 0x7E22CE, vdwRadius: 2.75, covRadius: 2.03, mass: 39.098)
    public static let calcium = Element(symbol: "Ca", name: "Calcium", atomicNumber: 20, colorHex: 0x64748B, vdwRadius: 2.31, covRadius: 1.76, mass: 40.078)
    public static let iron = Element(symbol: "Fe", name: "Iron", atomicNumber: 26, colorHex: 0xD97706, vdwRadius: 2.00, covRadius: 1.32, mass: 55.845)
    public static let zinc = Element(symbol: "Zn", name: "Zinc", atomicNumber: 30, colorHex: 0x7C3AED, vdwRadius: 1.39, covRadius: 1.22, mass: 65.380)
    public static let bromine = Element(symbol: "Br", name: "Bromine", atomicNumber: 35, colorHex: 0x991B1B, vdwRadius: 1.85, covRadius: 1.20, mass: 79.904)
    public static let iodine = Element(symbol: "I", name: "Iodine", atomicNumber: 53, colorHex: 0x581C87, vdwRadius: 1.98, covRadius: 1.39, mass: 126.904)
    public static let unknown = Element(symbol: "X", name: "Unknown", atomicNumber: 0, colorHex: 0xEC4899, vdwRadius: 1.50, covRadius: 0.80, mass: 0.0)

    /// Symbol, name, number, color, van der Waals radius (2.00 where none is known), covalent radius, mass
    private static let others = """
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

    private static let registry: [String: Element] = {
        var all = [hydrogen, carbon, nitrogen, oxygen, fluorine, sodium, magnesium, phosphorus, sulfur, chlorine, potassium, calcium, iron, zinc, bromine, iodine]
        for line in others.split(separator: "\n") {
            let parts = line.split(separator: " ").map(String.init)
            guard parts.count == 7, let number = Int(parts[2]), let color = Int(parts[3], radix: 16),
                  let vdw = Float(parts[4]), let covalent = Float(parts[5]), let mass = Float(parts[6]) else { continue }
            all.append(Element(symbol: parts[0], name: parts[1], atomicNumber: number, colorHex: color, vdwRadius: vdw, covRadius: covalent, mass: mass))
        }
        return Dictionary(uniqueKeysWithValues: all.map { ($0.symbol.uppercased(), $0) })
    }()

    /// Nil for something that is not an element.
    public static func known(_ symbol: String) -> Element? {
        registry[symbol.trimmingCharacters(in: .whitespacesAndNewlines).uppercased()]
    }

    public static func fromSymbol(_ symbol: String) -> Element { known(symbol) ?? unknown }
}
