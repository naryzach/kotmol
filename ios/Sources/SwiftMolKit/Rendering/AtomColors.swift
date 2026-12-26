import Foundation

/// The color of every atom, as 0xRRGGBB.
struct AtomColors {
    private let molecule: Molecule
    private let scheme: ColorScheme
    private let isOnDark: Bool
    private let chains: [String: Int]

    init(_ molecule: Molecule, scheme: ColorScheme, background: BackgroundTheme) {
        self.molecule = molecule
        self.scheme = scheme
        isOnDark = background.isDark
        chains = Dictionary(uniqueKeysWithValues: molecule.chains.enumerated().map { ($1.id, Self.chainPalette[$0 % Self.chainPalette.count]) })
    }

    func of(_ index: Int) -> Int {
        let a = molecule.atoms[index]
        switch scheme {
        case .cpk:
            return element(a)
        case .rainbow:
            guard !a.isHetero, let range = molecule.chainRanges[a.chainId] else { return element(a) }
            return Self.blend(Self.rainbow, Self.part(Float(a.resSeq), Float(range.lowerBound), Float(range.upperBound)))
        case .secondaryStructure:
            if a.isHelix { return 0xBF26D4 } // Magenta
            if a.isSheet { return 0xEBB308 } // Gold
            return a.isHetero ? element(a) : (isOnDark ? 0x8494AC : 0x64748B) // Slate
        case .hydrophobicity:
            if Self.hydrophobic.contains(a.resName) { return 0xFA7317 } // Warm orange
            return a.isHetero ? element(a) : 0x05B5D4 // Cool cyan
        case .chain:
            return chains[a.chainId] ?? Self.chainPalette[0]
        case .bFactor:
            return Self.blend(Self.heat, Self.part(a.tempFactor, molecule.minB, molecule.maxB))
        case .residue:
            return Self.residues[a.resName] ?? element(a)
        }
    }

    /// The usual dark gray of carbon cannot be made out on a dark background.
    private func element(_ a: Atom) -> Int { a.element == .carbon && isOnDark ? 0x8494AC : a.element.colorHex }

    private static func part(_ value: Float, _ from: Float, _ to: Float) -> Float { to > from ? min(max((value - from) / (to - from), 0), 1) : 0.5 }

    private static let chainPalette = [
        0x3B82F6, 0x10B981, 0xF59E0B, 0xEC4899, 0x8B5CF6, 0x06B6D4, 0xEF4444, 0x84CC16, 0xE2E8F0, 0xF97316, 0x0D9488, 0xD946EF
    ]
    private static let rainbow = [0x2659F2, 0x00D9F2, 0x26D959, 0xFABF1A, 0xF23333]
    private static let heat = [0x1D4ED8, 0x22D3EE, 0x22C55E, 0xFACC15, 0xEF4444]
    private static let hydrophobic: Set<String> = ["ALA", "VAL", "LEU", "ILE", "MET", "MSE", "PHE", "TRP", "PRO"]
    private static let residues: [String: Int] = [
        "ASP": 0xEF4444, "GLU": 0xEF4444, // Acidic: red
        "LYS": 0x3B82F6, "ARG": 0x3B82F6, "HIS": 0x3B82F6, // Basic: blue
        "SER": 0x22C55E, "THR": 0x22C55E, "ASN": 0x22C55E, "GLN": 0x22C55E, // Polar: green
        "ALA": 0x94A3B8, "VAL": 0x94A3B8, "LEU": 0x94A3B8, "ILE": 0x94A3B8, "MET": 0x94A3B8, "MSE": 0x94A3B8, // Aliphatic: gray
        "PHE": 0xA855F7, "TYR": 0xA855F7, "TRP": 0xA855F7, // Aromatic: purple
        "CYS": 0xEBB308, // Yellow
        "GLY": 0xFA7317, "PRO": 0xFA7317 // Orange
    ]

    /// The color at `part` of the way through `stops`.
    static func blend(_ stops: [Int], _ part: Float) -> Int {
        let at = part * Float(stops.count - 1)
        let i = min(Int(at), stops.count - 2)
        func mix(_ shift: Int) -> Int {
            let a = Float(stops[i] >> shift & 0xFF), b = Float(stops[i + 1] >> shift & 0xFF)
            return Int((a + (b - a) * (at - Float(i))).rounded()) << shift
        }
        return mix(16) | mix(8) | mix(0)
    }
}
