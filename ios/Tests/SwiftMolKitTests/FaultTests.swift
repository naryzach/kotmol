import XCTest
@testable import SwiftMolKit

/// Only here to show what is wrong today. The repaired version gets tests of its own.
final class FaultTests: XCTestCase {
    private func read(_ lines: String...) -> Molecule { PdbParser.parse(lines.joined(separator: "\n"), defaultId: "TEST") }

    func testModels() {
        func model(_ n: Int, _ s: Double) -> String {
            "MODEL        \(n)\n" + Pdb.atom(1, "CA", "GLY", 1, s, 0, 0, "C") + "\n" + Pdb.atom(2, "C", "GLY", 1, 1.5 + s, 0, 0, "C") + "\nENDMDL"
        }
        XCTAssertEqual(read(model(1, 0), model(2, 0.3), model(3, 0.6)).totalAtoms, 2)
    }

    func testAlternatePlaces() {
        XCTAssertEqual(read(
            Pdb.atom(1, "CA", "SER", 1, 0, 0, 0, "C"),
            Pdb.atom(2, "CB", "SER", 1, 1.5, 0, 0, "C", alternate: "A", occupancy: 0.4),
            Pdb.atom(3, "CB", "SER", 1, 1.4, 0.7, 0, "C", alternate: "B", occupancy: 0.6)
        ).totalAtoms, 2)
    }

    func testElements() {
        XCTAssertEqual(read(Pdb.atom(1, "CA", "ALA", 1, 0, 0, 0)).atoms[0].element.name, "Carbon")
        XCTAssertEqual(read(Pdb.atom(1, "SE", "MSE", 1, 0, 0, 0, "SE")).atoms[0].element.name, "Selenium")
        XCTAssertEqual(read(Pdb.atom(1, "CU", "CU", 1, 0, 0, 0, "CU", isHetero: true)).atoms[0].element.name, "Copper")
        XCTAssertEqual(read(Pdb.atom(1, "CA", "CA", 1, 0, 0, 0, "CA", isHetero: true)).totalResidues, 0)
    }

    func testLongNumbersInConect() {
        XCTAssertEqual(read(
            Pdb.atom(10001, "C1", "LIG", 1, 0, 0, 0, "C", isHetero: true), Pdb.atom(10002, "ZN", "LIG", 1, 4, 0, 0, "ZN", isHetero: true), "CONECT1000110002"
        ).totalBonds, 1)
    }

    func testNegativeHelix() {
        XCTAssertEqual(read(
            "HELIX    1   1 ALA A   -2  ALA A    0  1                                   3",
            Pdb.atom(1, "CA", "ALA", -2, 0, 0, 0, "C"), Pdb.atom(2, "CA", "ALA", -1, 3.8, 0, 0, "C"), Pdb.atom(3, "CA", "ALA", 0, 7.6, 0, 0, "C")
        ).helixResidueCount, 3)
    }

    func testBridgesOfTwoChainsHaveTheirOwnIds() {
        func pair(_ n: Int, _ chain: String, _ y: Double) -> String {
            Pdb.atom(n, "SG", "CYS", 3, 0, y, 0, "S", chain: chain) + "\n" + Pdb.atom(n + 1, "SG", "CYS", 40, 2, y, 0, "S", chain: chain)
        }
        let bridges = read(pair(1, "A", 0), pair(3, "B", 30)).disulfideBonds
        XCTAssertEqual(bridges.count, 2)
        XCTAssertEqual(Set(bridges.map(\.id)).count, 2)
    }

    func testCaffeine() {
        let caffeine = SampleMolecules.samples[1].parseMolecule()
        XCTAssertEqual(caffeine.totalBonds, 25)
        XCTAssertEqual(caffeine.bonds.filter { b in
            let (p, q) = (caffeine.atoms[b.atom1Index], caffeine.atoms[b.atom2Index])
            return sqrt((p.x - q.x) * (p.x - q.x) + (p.y - q.y) * (p.y - q.y) + (p.z - q.z) * (p.z - q.z)) > 1.6
        }.count, 0)
    }

    func testLargeStructure() {
        let text = Pdb.protein(2500)
        let start = Date()
        let mol = PdbParser.parse(text, defaultId: "BIG")
        XCTAssertLessThan(Date().timeIntervalSince(start), 2)
        XCTAssertEqual(mol.totalAtoms, 20_000)
        XCTAssertEqual(Set(mol.bonds.flatMap { [$0.atom1Index, $0.atom2Index] }).count, 20_000)
        XCTAssertGreaterThan(mol.polarContacts.count, 200)
    }

    func testNothingInAFileOfAnotherKind() {
        XCTAssertNotEqual(PdbParser.parse("data_1CRN\nloop_\n_atom_site.group_PDB\nATOM 1 N N . THR A 1 1 17.047 14.099 3.625").totalAtoms, 1)
    }
}
