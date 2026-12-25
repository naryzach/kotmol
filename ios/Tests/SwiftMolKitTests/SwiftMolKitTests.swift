import XCTest
@testable import SwiftMolKit

final class SwiftMolKitTests: XCTestCase {

    func testParseSimpleWaterMolecule() {
        let pdb = """
        HEADER    TEST                                    01-OCT-26   TEST
        TITLE     WATER MOLECULE
        HETATM    1  O   HOH W   1       0.000   0.000   0.000  1.00 10.00           O
        HETATM    2  H1  HOH W   1      -0.757   0.586   0.000  1.00 10.00           H
        HETATM    3  H2  HOH W   1       0.757   0.586   0.000  1.00 10.00           H
        CONECT    1    2    3
        END
        """

        let mol = PdbParser.parse(pdb, defaultId: "TEST")
        XCTAssertEqual(mol.id, "TEST")
        XCTAssertEqual(mol.title, "WATER MOLECULE")
        XCTAssertEqual(mol.totalAtoms, 3)
        XCTAssertEqual(mol.totalBonds, 2)
        XCTAssertEqual(mol.formula, "H2O")
        XCTAssertTrue(mol.molecularWeight > 17.9 && mol.molecularWeight < 18.1)
    }

    func testParseCaffeine() {
        let sample = SampleMolecules.samples.first(where: { $0.id == "CAFF" })
        XCTAssertNotNil(sample)
        let mol = sample!.parseMolecule()

        XCTAssertEqual(mol.id, "CAFF")
        XCTAssertEqual(mol.totalAtoms, 24)
        XCTAssertEqual(mol.formula, "C8H10N4O2")
        XCTAssertTrue(mol.molecularWeight > 194.0 && mol.molecularWeight < 195.0)
        XCTAssertTrue(mol.totalBonds >= 24)
    }

    func testParseCrambinDisulfides() {
        let sample = SampleMolecules.samples.first(where: { $0.id == "1CRN" })
        XCTAssertNotNil(sample)
        let mol = sample!.parseMolecule()

        XCTAssertEqual(mol.id, "1CRN")
        XCTAssertEqual(mol.atoms.filter { !$0.isHetero }.count, 327) // 327 protein atoms
        XCTAssertEqual(mol.totalAtoms, 331) // 327 protein + 4 solvent heteroatoms
        XCTAssertEqual(mol.totalResidues, 46)
        XCTAssertEqual(mol.disulfideBonds.count, 3) // Crambin has exactly 3 disulfide bridges
        XCTAssertTrue(mol.helixResidueCount > 0)
        XCTAssertTrue(mol.sheetResidueCount > 0)
    }

    func testElementLookup() {
        let carbon = Element.fromSymbol("C")
        XCTAssertEqual(carbon.atomicNumber, 6)
        XCTAssertEqual(carbon.name, "Carbon")

        let unknown = Element.fromSymbol("Zzz")
        XCTAssertEqual(unknown.atomicNumber, 0)
        XCTAssertEqual(unknown.name, "Unknown")
    }

    func testCenteringCoordinates() {
        let pdb = """
        ATOM      1  CA  MET A   1      10.000  20.000  30.000  1.00 15.00           C
        ATOM      2  CA  ALA A   2      20.000  40.000  60.000  1.00 15.00           C
        END
        """
        let mol = PdbParser.parse(pdb, defaultId: "TWO")
        XCTAssertEqual(mol.totalAtoms, 2)
        // Center was (15, 30, 45). Centered atoms should have sum 0
        let sumX = mol.atoms.reduce(0.0) { $0 + $1.x }
        let sumY = mol.atoms.reduce(0.0) { $0 + $1.y }
        let sumZ = mol.atoms.reduce(0.0) { $0 + $1.z }
        XCTAssertEqual(sumX, 0.0, accuracy: 0.001)
        XCTAssertEqual(sumY, 0.0, accuracy: 0.001)
        XCTAssertEqual(sumZ, 0.0, accuracy: 0.001)
    }
}
