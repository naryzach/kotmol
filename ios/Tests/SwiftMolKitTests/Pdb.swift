import Foundation
@testable import SwiftMolKit

/// Writes files in the PDB format, to have something to read.
enum Pdb {
    static func atom(
        _ serial: Int, _ name: String, _ residue: String, _ number: Int, _ x: Double, _ y: Double, _ z: Double, _ element: String = "",
        chain: String = "A", alternate: String = " ", insertion: String = " ", occupancy: Double = 1, isHetero: Bool = false, rawName: String? = nil
    ) -> String {
        func left(_ text: String, _ width: Int) -> String { text + String(repeating: " ", count: max(0, width - text.count)) }
        func right(_ text: String, _ width: Int) -> String { String(repeating: " ", count: max(0, width - text.count)) + text }
        func number3(_ value: Double) -> String { right(String(format: "%.3f", value), 8) }
        let inColumns = rawName ?? left(name.count < 4 && element.count < 2 ? " " + name : name, 4)
        return (isHetero ? "HETATM" : "ATOM  ") + right("\(serial)", 5) + " " + inColumns + alternate + right(residue, 3) + " " + chain
            + right("\(number)", 4) + insertion + "   " + number3(x) + number3(y) + number3(z)
            + right(String(format: "%.2f", occupancy), 6) + " 10.00          " + right(element, 2)
    }

    /// Helices next to each other. Every residue has 8 atoms.
    static func protein(_ residues: Int, perChain: Int = 200) -> String {
        let letters = Array("ABCDEFGHIJKLMNOPQRSTUVWXYZ").map(String.init)
        let parts: [(String, Double, Double)] = [
            ("N", 1.5, -0.9), ("CA", 2.3, 0), ("C", 1.6, 1), ("O", 2, 2.1), ("CB", 3.3, -0.5), ("CG", 4.5, 0.2), ("OD1", 5.3, -0.5), ("ND2", 4.7, 1.5)
        ]
        var lines: [String] = []
        for r in 0..<residues {
            let chain = r / perChain, i = r % perChain
            let angle = 100.0 * Double(i) * .pi / 180
            for (name, radius, height) in parts {
                lines.append(atom(
                    (lines.count + 1) % 100_000, name, "ASN", i + 1,
                    Double(chain % 8) * 16 + radius * cos(angle), Double(chain / 8) * 16 + radius * sin(angle), 1.5 * Double(i) + height,
                    String(name.prefix(1)), chain: letters[chain % 26]
                ))
            }
        }
        return lines.joined(separator: "\n")
    }
}

extension Pdb {
    static func parse(_ lines: String...) throws -> Molecule { try PdbParser.parse(lines.joined(separator: "\n"), defaultId: "TEST") }

    static let crambin = SampleMolecules.samples[0].parseMolecule()
    static let caffeine = SampleMolecules.samples[1].parseMolecule()
    static let water = SampleMolecules.samples[2].parseMolecule()
}
