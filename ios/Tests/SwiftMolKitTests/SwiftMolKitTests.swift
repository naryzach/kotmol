import XCTest
@testable import SwiftMolKit

final class SwiftMolKitTests: XCTestCase {

    func testParseSimpleWaterMolecule() throws {
        let pdb = """
        HEADER    TEST                                    01-OCT-26   TEST
        TITLE     WATER MOLECULE
        HETATM    1  O   HOH W   1       0.000   0.000   0.000  1.00 10.00           O
        HETATM    2  H1  HOH W   1      -0.757   0.586   0.000  1.00 10.00           H
        HETATM    3  H2  HOH W   1       0.757   0.586   0.000  1.00 10.00           H
        CONECT    1    2    3
        END
        """

        let mol = try PdbParser.parse(pdb, defaultId: "TEST")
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

        let fluorine = Element.fromSymbol("F")
        XCTAssertEqual(fluorine.atomicNumber, 9)
        XCTAssertEqual(fluorine.name, "Fluorine")

        let unknown = Element.fromSymbol("Zzz")
        XCTAssertEqual(unknown.atomicNumber, 0)
        XCTAssertEqual(unknown.name, "Unknown")
    }

    func testCenteringCoordinates() throws {
        let pdb = """
        ATOM      1  CA  MET A   1      10.000  20.000  30.000  1.00 15.00           C
        ATOM      2  CA  ALA A   2      20.000  40.000  60.000  1.00 15.00           C
        END
        """
        let mol = try PdbParser.parse(pdb, defaultId: "TWO")
        XCTAssertEqual(mol.totalAtoms, 2)
        // Center was (15, 30, 45). Centered atoms should have sum 0
        let sumX = mol.atoms.reduce(0.0) { $0 + $1.x }
        let sumY = mol.atoms.reduce(0.0) { $0 + $1.y }
        let sumZ = mol.atoms.reduce(0.0) { $0 + $1.z }
        XCTAssertEqual(sumX, 0.0, accuracy: 0.001)
        XCTAssertEqual(sumY, 0.0, accuracy: 0.001)
        XCTAssertEqual(sumZ, 0.0, accuracy: 0.001)
    }

    // MARK: - Residue-Level H-Bonds & Local Interaction Pocket Tests

    func testResidueLevelHBondsAcrossAllPolarAtomsIncludingFluorineAndDistanceBounds() {
        // Focusing on CA (carbon) of residue 1 should still discover H-bonds from residue 1's polar atoms (N, OG)
        let focusedCA = Atom(serial: 1, name: "CA", element: .carbon, resName: "SER", chainId: "A", resSeq: 1, x: 0.0, y: 0.0, z: 0.0)
        let focusedOG = Atom(serial: 2, name: "OG", element: .oxygen, resName: "SER", chainId: "A", resSeq: 1, x: 1.0, y: 0.0, z: 0.0)

        // Partner 1: Fluorine ligand at 2.15 Å (within 2.1–3.6 Å)
        let ligandF = Atom(serial: 10, name: "F1", element: .fluorine, resName: "LIG", chainId: "L", resSeq: 101, x: 3.15, y: 0.0, z: 0.0, isHetero: true)
        // Partner 2: Sulfur at 3.55 Å (within 2.1–3.6 Å)
        let cysSG = Atom(serial: 11, name: "SG", element: .sulfur, resName: "CYS", chainId: "A", resSeq: 5, x: 1.0, y: 3.55, z: 0.0)
        // Partner 3: Too close (1.95 Å < 2.1 Å) -> must be excluded
        let tooCloseO = Atom(serial: 12, name: "OD1", element: .oxygen, resName: "ASP", chainId: "A", resSeq: 6, x: 1.0, y: -1.95, z: 0.0)
        // Partner 4: Too far (3.70 Å > 3.6 Å) -> must be excluded
        let tooFarN = Atom(serial: 13, name: "NZ", element: .nitrogen, resName: "LYS", chainId: "A", resSeq: 7, x: 1.0, y: 0.0, z: 3.70)

        let mol = Molecule(
            id: "HBTEST",
            title: "H-Bond Bounds Test",
            atoms: [focusedCA, focusedOG, ligandF, cysSG, tooCloseO, tooFarN],
            bonds: [],
            chains: [],
            center: [0, 0, 0],
            maxExtent: 5.0,
            formula: "C1F1N1O2S1",
            molecularWeight: 100.0
        )

        let pairs = mol.focusedHBondPairs(for: focusedCA, filterWaters: false)
        XCTAssertEqual(pairs.count, 2)
        // Sorted ascending by distance
        XCTAssertEqual(pairs[0].atomA.serial, 2)
        XCTAssertEqual(pairs[0].atomB.serial, 10) // Fluorine
        XCTAssertEqual(pairs[0].distance, 2.15, accuracy: 0.001)

        XCTAssertEqual(pairs[1].atomA.serial, 2)
        XCTAssertEqual(pairs[1].atomB.serial, 11) // Sulfur
        XCTAssertEqual(pairs[1].distance, 3.55, accuracy: 0.001)
    }

    func testWaterMediatedHBondsRespectFilterWaters() {
        let focusedN = Atom(serial: 1, name: "N", element: .nitrogen, resName: "ALA", chainId: "A", resSeq: 1, x: 0.0, y: 0.0, z: 0.0)
        let waterO = Atom(serial: 2, name: "O", element: .oxygen, resName: "HOH", chainId: "W", resSeq: 201, x: 2.80, y: 0.0, z: 0.0, isHetero: true)
        let distantO = Atom(serial: 3, name: "O", element: .oxygen, resName: "GLY", chainId: "A", resSeq: 4, x: 0.0, y: 3.10, z: 0.0)

        let mol = Molecule(
            id: "WATTEST",
            title: "Water H-Bond Test",
            atoms: [focusedN, waterO, distantO],
            bonds: [],
            chains: [],
            center: [0, 0, 0],
            maxExtent: 5.0,
            formula: "N1O2",
            molecularWeight: 46.0
        )

        let withWaters = mol.focusedHBondPairs(for: focusedN, filterWaters: false)
        XCTAssertEqual(withWaters.count, 2)
        XCTAssertEqual(withWaters[0].atomB.resName, "HOH")
        XCTAssertEqual(withWaters[1].atomB.resName, "GLY")

        let withoutWaters = mol.focusedHBondPairs(for: focusedN, filterWaters: true)
        XCTAssertEqual(withoutWaters.count, 1)
        XCTAssertEqual(withoutWaters[0].atomB.resName, "GLY")
    }

    func testBackboneAdjacentResidueExclusion() {
        let res1O = Atom(serial: 1, name: "O", element: .oxygen, resName: "ALA", chainId: "A", resSeq: 1, x: 0.0, y: 0.0, z: 0.0)
        // Adjacent backbone N on same chain at 2.8 Å -> excluded
        let res2BackboneN = Atom(serial: 2, name: "N", element: .nitrogen, resName: "ALA", chainId: "A", resSeq: 2, x: 2.8, y: 0.0, z: 0.0)
        // Adjacent sidechain OG on same chain at 2.8 Å -> included (not both backbone)
        let res2SidechainOG = Atom(serial: 3, name: "OG", element: .oxygen, resName: "SER", chainId: "A", resSeq: 2, x: 0.0, y: 2.8, z: 0.0)
        // i+2 backbone N on same chain at 2.9 Å -> included
        let res3BackboneN = Atom(serial: 4, name: "N", element: .nitrogen, resName: "VAL", chainId: "A", resSeq: 3, x: 0.0, y: 0.0, z: 2.9)

        let mol = Molecule(
            id: "BBTEST",
            title: "Backbone Exclusion Test",
            atoms: [res1O, res2BackboneN, res2SidechainOG, res3BackboneN],
            bonds: [],
            chains: [],
            center: [0, 0, 0],
            maxExtent: 5.0,
            formula: "N2O2",
            molecularWeight: 60.0
        )

        let pairs = mol.focusedHBondPairs(for: res1O, filterWaters: false)
        let partnerSerials = Set(pairs.map(\.atomB.serial))
        XCTAssertFalse(partnerSerials.contains(2))
        XCTAssertTrue(partnerSerials.contains(3))
        XCTAssertTrue(partnerSerials.contains(4))
    }

    func testInteractionPocketDiscoversFocusedAndPartnerResidues() {
        // Focused residue A:1 (2 atoms: CA and O)
        let a1CA = Atom(serial: 1, name: "CA", element: .carbon, resName: "ALA", chainId: "A", resSeq: 1, x: 0.0, y: 0.0, z: 0.0)
        let a1O  = Atom(serial: 2, name: "O", element: .oxygen, resName: "ALA", chainId: "A", resSeq: 1, x: 1.2, y: 0.0, z: 0.0)
        // Partner residue A:5 (2 atoms: CA and N; N is 2.9 Å from a1O)
        let a5CA = Atom(serial: 3, name: "CA", element: .carbon, resName: "LEU", chainId: "A", resSeq: 5, x: 5.0, y: 1.0, z: 0.0)
        let a5N  = Atom(serial: 4, name: "N", element: .nitrogen, resName: "LEU", chainId: "A", resSeq: 5, x: 4.1, y: 0.0, z: 0.0)
        // Unrelated residue A:12 (far away)
        let a12CA = Atom(serial: 5, name: "CA", element: .carbon, resName: "GLY", chainId: "A", resSeq: 12, x: 20.0, y: 20.0, z: 20.0)
        // Water W:100 at 2.7 Å from a1O
        let w100O = Atom(serial: 6, name: "O", element: .oxygen, resName: "HOH", chainId: "W", resSeq: 100, x: 1.2, y: 2.7, z: 0.0, isHetero: true)

        let mol = Molecule(
            id: "POCKET",
            title: "Pocket Discovery Test",
            atoms: [a1CA, a1O, a5CA, a5N, a12CA, w100O],
            bonds: [],
            chains: [],
            center: [0, 0, 0],
            maxExtent: 25.0,
            formula: "C3N1O2",
            molecularWeight: 82.0
        )

        let pocketWithWater = mol.focusInteractionPocket(for: a1CA, filterWaters: false)
        XCTAssertEqual(pocketWithWater.hBondPairs.count, 2)
        XCTAssertEqual(
            pocketWithWater.pocketResidues,
            Set([
                ResidueIdentifier(chainId: "A", resSeq: 1),
                ResidueIdentifier(chainId: "A", resSeq: 5),
                ResidueIdentifier(chainId: "W", resSeq: 100)
            ])
        )
        // Indices: 0, 1 (A:1), 2, 3 (A:5 full residue!), 5 (W:100) — excludes index 4 (A:12)
        XCTAssertEqual(pocketWithWater.pocketAtomIndices, Set([0, 1, 2, 3, 5]))

        let pocketFilteredWater = mol.focusInteractionPocket(for: a1CA, filterWaters: true)
        XCTAssertEqual(pocketFilteredWater.hBondPairs.count, 1)
        XCTAssertEqual(
            pocketFilteredWater.pocketResidues,
            Set([
                ResidueIdentifier(chainId: "A", resSeq: 1),
                ResidueIdentifier(chainId: "A", resSeq: 5)
            ])
        )
        XCTAssertEqual(pocketFilteredWater.pocketAtomIndices, Set([0, 1, 2, 3]))
    }

    func testCrambinResidueHBondsAndPocket() {
        let sample = SampleMolecules.samples.first(where: { $0.id == "1CRN" })!
        let mol = sample.parseMolecule()

        // Pick a helix residue (e.g. residue 10) in Crambin and verify residue-level H-bonds exist
        let res10Atom = mol.atoms.first(where: { $0.resSeq == 10 && $0.isAlphaCarbon })
        XCTAssertNotNil(res10Atom)
        let pocket = mol.focusInteractionPocket(for: res10Atom!, filterWaters: false)
        XCTAssertFalse(pocket.hBondPairs.isEmpty)
        XCTAssertTrue(pocket.pocketResidues.count >= 2)
        XCTAssertTrue(pocket.pocketAtomIndices.count > mol.atoms.filter { $0.resSeq == 10 }.count)
    }
}
