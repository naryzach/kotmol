import XCTest
@testable import SwiftMolKit

final class PdbParserTests: XCTestCase {
    func testTheSamplesAreWhatTheySay() {
        let crambin = Pdb.crambin
        XCTAssertEqual(crambin.totalAtoms, 331) // 327 of the protein, 3 waters, 1 zinc
        XCTAssertEqual(crambin.totalResidues, 46)
        XCTAssertEqual(crambin.segments.map(\.count), [46])
        XCTAssertEqual(crambin.formula, "C202N55O67S6Zn")
        let bridges = crambin.disulfideBonds.map { [crambin.atoms[$0.atom1Index].resSeq, crambin.atoms[$0.atom2Index].resSeq] }
        XCTAssertEqual(Set(bridges), [[3, 40], [4, 32], [16, 26]])

        let caffeine = Pdb.caffeine
        XCTAssertEqual(caffeine.formula, "C8H10N4O2")
        XCTAssertEqual(caffeine.molecularWeight, 194.19, accuracy: 0.02)
        XCTAssertEqual(caffeine.totalBonds, 25)
        for bond in caffeine.bonds { XCTAssertLessThan(caffeine.atoms[bond.atom1Index].distance(to: caffeine.atoms[bond.atom2Index]), 1.6) }
        func neighbors(_ name: String) -> Set<String> {
            Set(caffeine.bonds.map { [caffeine.atoms[$0.atom1Index].name, caffeine.atoms[$0.atom2Index].name] }.filter { $0.contains(name) }.joined().filter { $0 != name })
        }
        XCTAssertEqual(neighbors("C6"), ["O13", "N1", "C5"])
        XCTAssertEqual(neighbors("C4"), ["N3", "C5", "N9"])
        XCTAssertEqual(Pdb.water.totalBonds, 10)
    }

    func testOnlyTheFirstOfManyModelsIsShown() throws {
        func model(_ n: Int, _ shift: Double) -> String {
            ["MODEL        \(n)", Pdb.atom(1, "CA", "GLY", 1, shift, 0, 0, "C"), Pdb.atom(2, "C", "GLY", 1, 1.5 + shift, 0, 0, "C"), "ENDMDL"].joined(separator: "\n")
        }
        let mol = try Pdb.parse(model(1, 0), model(2, 0.3), model(3, 0.6), "CONECT    1    2")
        XCTAssertEqual(mol.totalAtoms, 2)
        XCTAssertEqual(mol.totalBonds, 1)
        XCTAssertEqual(mol.modelCount, 3)
    }

    func testOfSeveralPlacesOfAnAtomTheMostLikelyOneIsShown() throws {
        let mol = try Pdb.parse(
            Pdb.atom(1, "CA", "SER", 1, 0, 0, 0, "C"),
            Pdb.atom(2, "CB", "SER", 1, 1.5, 0, 0, "C", alternate: "A", occupancy: 0.4),
            Pdb.atom(3, "CB", "SER", 1, 1.4, 0.7, 0, "C", alternate: "B", occupancy: 0.6),
            // Two kinds of residue at the same place
            Pdb.atom(4, "CA", "LEU", 2, 3.8, 0, 0, "C", alternate: "A", occupancy: 0.6),
            Pdb.atom(5, "CA", "ILE", 2, 3.9, 0, 0, "C", alternate: "B", occupancy: 0.4),
            Pdb.atom(6, "CG1", "ILE", 2, 5.4, 0, 0, "C", alternate: "B", occupancy: 0.4)
        )
        XCTAssertEqual(mol.atoms.map(\.serial), [1, 3, 4])
        XCTAssertEqual(mol.residues.map { mol.atoms[$0.first].resName }, ["SER", "LEU"])
    }

    func testElementsAreKnownAlsoWithoutTheirOwnColumn() throws {
        func element(_ name: String, _ residue: String, _ element: String = "", isHetero: Bool = true, raw: String? = nil) throws -> String {
            try Pdb.parse(Pdb.atom(1, name, residue, 1, 0, 0, 0, element, isHetero: isHetero, rawName: raw)).atoms[0].element.name
        }
        XCTAssertEqual(try element("SE", "MSE", "SE"), "Selenium")
        XCTAssertEqual(try element("CU", "CU", "CU"), "Copper")
        XCTAssertEqual(try element("CL", "CL", raw: "CL  "), "Chlorine")
        XCTAssertEqual(try element("FE", "HEM", raw: "FE  "), "Iron")
        XCTAssertEqual(try element("CA", "CA", raw: "CA  "), "Calcium")
        XCTAssertEqual(try element("CA", "ALA", isHetero: false), "Carbon")
        XCTAssertEqual(try element("CA", "ALA", isHetero: false, raw: "CA  "), "Carbon")
        XCTAssertEqual(try element("CD", "PRO", isHetero: false), "Carbon")
        XCTAssertEqual(try element("HG11", "VAL", isHetero: false), "Hydrogen")
        XCTAssertEqual(try element("1HB", "VAL", isHetero: false, raw: "1HB "), "Hydrogen")
        XCTAssertEqual(try element("1", "LIG", raw: " 1  "), "Unknown")
        XCTAssertGreaterThan(try Pdb.parse(Pdb.atom(1, "SE", "MSE", 1, 0, 0, 0, "SE")).molecularWeight, 78)
    }

    func testACalciumIonIsNotAResidue() throws {
        let mol = try Pdb.parse(Pdb.atom(1, "CA", "GLY", 1, 0, 0, 0, "C"), Pdb.atom(2, "CA", "CA", 90, 9, 0, 0, "CA", isHetero: true))
        XCTAssertEqual(mol.totalResidues, 1)
        XCTAssertEqual(mol.atoms[1].element.name, "Calcium")
    }

    func testOddLinesDoNotSpoilTheRest() throws {
        let mol = try Pdb.parse(
            "TITLE", "TITLE     A STRUCTURE", "TITLE    2 WITH TWO LINES", "HELIX", "SHEET    x", "CONECT", "CONECT    1", "ATOM  ", "ATOM      9  CA  GLY A   9     ",
            Pdb.atom(1, "CA", "GLY", 1, 0, 0, 0, "C"),
            Pdb.atom(2, "C", "GLY", 1, 1.5, 0, 0, "C").replacingOccurrences(of: "   1.500", with: "     ***"),
            Pdb.atom(3, "O", "GLY", 1, 1, 0, 0, "O").replacingOccurrences(of: "   1.000   0", with: "     NaN   0")
        )
        XCTAssertEqual(mol.totalAtoms, 1)
        XCTAssertEqual(mol.title, "A STRUCTURE WITH TWO LINES")
    }

    func testAnyLineEndAndAnyLetters() throws {
        let atom = Pdb.atom(1, "CA", "GLY", 1, -12.345, 0, 0, "C")
        XCTAssertEqual(try PdbParser.parse("TITLE     A\r\n\(atom)\r\n\(atom)\r\nEND\r\n").totalAtoms, 2)
        // A file from an old program, not in UTF-8
        let old = Data("TITLE     CAF".utf8) + Data([0xC9, 10]) + Data(atom.utf8)
        let mol = try PdbParser.parse(old, defaultId: "OLD")
        XCTAssertTrue(mol.title.hasPrefix("CAF"))
        XCTAssertEqual(mol.placeInFile(mol.atoms[0]).x, -12.345, accuracy: 0.0001)
    }

    func testHelicesAndStrandsMayHaveNegativeNumbersAndStandAnywhere() throws {
        func ca(_ serial: Int, _ number: Int, _ chain: String = "A") -> String { Pdb.atom(serial, "CA", "ALA", number, Double(serial) * 3.8, 0, 0, "C", chain: chain) }
        let mol = try Pdb.parse(
            ca(1, -2), ca(2, -1), ca(3, 0), ca(4, 1), ca(5, 2), ca(6, -2, "B"),
            "HELIX    1   1 ALA A   -2  ALA A    0  1                                   3",
            "SHEET    1   A 1 ALA A   1  ALA A   2  0"
        )
        XCTAssertEqual(mol.helixResidueCount, 3)
        XCTAssertEqual(mol.sheetResidueCount, 2)
        XCTAssertFalse(mol.atoms.last!.isHelix)
        XCTAssertEqual(mol.chainRanges["A"], -2...2)
    }

    func testListedBondsAreFoundForLongNumbersAndInBothDirections() throws {
        func pair(_ first: Int, _ lines: String...) throws -> Int {
            try PdbParser.parse(([
                Pdb.atom(first, "C1", "LIG", 1, 0, 0, 0, "C", isHetero: true), Pdb.atom(first + 1, "ZN", "LIG", 1, 4, 0, 0, "ZN", isHetero: true)
            ] + lines).joined(separator: "\n")).totalBonds
        }
        XCTAssertEqual(try pair(10001, "CONECT1000110002"), 1)
        XCTAssertEqual(try pair(7, "CONECT    8    7"), 1)
        XCTAssertEqual(try pair(7, "CONECT 7 8"), 1)
        XCTAssertEqual(try pair(7, "CONECT    7    8", "CONECT    8    7"), 1)
        XCTAssertEqual(try pair(7, "CONECT    7    9"), 0)
    }

    func testIonsAndWatersAreNotBondedToWhatIsNear() throws {
        let mol = try Pdb.parse(
            Pdb.atom(1, "NA", "NA", 1, 0, 0, 0, "NA", isHetero: true), Pdb.atom(2, "O", "HOH", 2, 2.4, 0, 0, "O", isHetero: true),
            Pdb.atom(3, "C", "GLY", 3, 3.7, 0, 0, "C")
        )
        XCTAssertEqual(mol.totalBonds, 0)
    }

    func testMetalsAreBondedToNitrogenButNotToCarbon() throws {
        let mol = try Pdb.parse(
            Pdb.atom(1, "ZN", "ZN", 1, 0, 0, 0, "ZN", isHetero: true), Pdb.atom(2, "NE2", "HIS", 2, 2.1, 0, 0, "N"), Pdb.atom(3, "CD1", "ILE", 3, 0, 2.1, 0, "C")
        )
        XCTAssertEqual(mol.bonds, [Bond(atom1Index: 0, atom2Index: 1)])
        let zinc = Pdb.crambin.atoms.firstIndex { $0.resName == "ZN" }!
        XCTAssertFalse(Pdb.crambin.bonds.contains { $0.atom1Index == zinc || $0.atom2Index == zinc })
    }

    func testLargeStructuresGetAllTheirBondsAndQuickly() throws {
        let text = Pdb.protein(2500)
        let start = Date()
        let mol = try PdbParser.parse(text, defaultId: "BIG")
        XCTAssertLessThan(Date().timeIntervalSince(start), 10)
        XCTAssertEqual(mol.totalAtoms, 20_000)
        XCTAssertEqual(Set(mol.bonds.flatMap { [$0.atom1Index, $0.atom2Index] }).count, 20_000)
        XCTAssertEqual(mol.segments.count, 13)
        XCTAssertGreaterThan(mol.polarContacts.count, 200)
        XCTAssertEqual(Set(mol.polarContacts.map(\.id)).count, mol.polarContacts.count)
    }

    func testChangedAminoAcidsBelongToTheChainAndGapsDoNot() throws {
        func ca(_ number: Int, _ x: Double, _ residue: String = "ALA", isHetero: Bool = false, insertion: String = " ") -> String {
            Pdb.atom(number, "CA", residue, number, x, 0, 0, "C", insertion: insertion, isHetero: isHetero)
        }
        let mol = try Pdb.parse(ca(1, 0), ca(2, 3.8, "MSE", isHetero: true), ca(2, 7.6, insertion: "A"), ca(8, 20), ca(9, 23.8), ca(50, 60, "LIG", isHetero: true))
        XCTAssertEqual(mol.segments.map(\.count), [3, 2])
        XCTAssertEqual(mol.totalResidues, 5)
        XCTAssertFalse(mol.atoms[1].isHetero)
        XCTAssertTrue(mol.atoms.last!.isHetero)
        XCTAssertEqual(mol.atom(chainId: "A", resSeq: 2, insCode: "A")?.residueLabel, "ALA 2A")
        XCTAssertEqual(mol.atom(chainId: "A", resSeq: 2)?.residueLabel, "MSE 2")
    }

    func testDNAHasABackboneAndSideChains() throws {
        let mol = try Pdb.parse(
            Pdb.atom(1, "P", "DA", 1, 0, 0, 0, "P"), Pdb.atom(2, "C4'", "DA", 1, 3, 0, 0, "C"), Pdb.atom(3, "N9", "DA", 1, 5, 0, 0, "N"),
            Pdb.atom(4, "P", "DG", 2, 0, 6, 0, "P"), Pdb.atom(5, "C4'", "DG", 2, 3, 6, 0, "C"), Pdb.atom(6, "N9", "DG", 2, 5, 6, 0, "N")
        )
        XCTAssertEqual(mol.segments.map(\.count), [2])
        XCTAssertEqual(mol.atoms.filter(\.isSideChain).map(\.name), ["N9", "N9"])
    }

    func testNumbersThatAreTooLongForTheirColumnGoOnWithLetters() throws {
        let line = Array(Pdb.atom(1, "O", "HOH", 1, 0, 0, 0, "O", isHetero: true))
        func with(_ text: String, at start: Int) throws -> Atom {
            try Pdb.parse(String(line[..<start]) + text + String(line[(start + text.count)...])).atoms[0]
        }
        XCTAssertEqual(try with("A000", at: 22).resSeq, 10_000)
        XCTAssertEqual(try with("A011", at: 22).resSeq, 10_037)
        XCTAssertEqual(try with("A0000", at: 6).serial, 100_000)
    }

    private func problem(_ read: () throws -> Molecule) -> String {
        do {
            _ = try read()
            return "none"
        } catch { return (error as? UnreadableStructure)?.message ?? "\(error)" }
    }

    func testWhatCannotBeShownIsExplained() {
        XCTAssertTrue(problem { try PdbParser.parse("") }.contains("no atoms"))
        XCTAssertTrue(problem { try PdbParser.parse("Dear diary") }.contains("no atoms"))
        XCTAssertTrue(problem { try PdbParser.parse("data_1CRN\nloop_\n_atom_site.group_PDB\nATOM 1 N N . THR A 1 1 17.047 14.099 3.625") }.contains("mmCIF"))
        let line = Pdb.atom(1, "O", "HOH", 1, 0, 0, 0, "O") + "\n"
        XCTAssertTrue(problem { try PdbParser.parse(String(repeating: line, count: PdbParser.maxAtoms + 1)) }.contains("250000"))
    }

    func testFilesAreOpenedAlsoWhenTheyAreZipped() throws {
        let folder = FileManager.default.temporaryDirectory.appendingPathComponent(UUID().uuidString)
        try FileManager.default.createDirectory(at: folder, withIntermediateDirectories: true)
        defer { try? FileManager.default.removeItem(at: folder) }
        let text = Data(Pdb.protein(20).utf8)
        func file(_ name: String, _ content: Data) throws -> URL {
            let url = folder.appendingPathComponent(name)
            try content.write(to: url)
            return url
        }
        let packed = try (text as NSData).compressed(using: .zlib) as Data
        let plain = Data([0x1F, 0x8B, 8, 0, 0, 0, 0, 0, 0, 3]) + packed + Data(count: 8)
        let named = Data([0x1F, 0x8B, 8, 8, 0, 0, 0, 0, 0, 3]) + Data("my.pdb".utf8) + Data([0]) + packed + Data(count: 8)
        for url in [try file("My file.pdb", text), try file("my file.ent.gz", plain), try file("MY FILE.pdb.gz", named)] {
            let mol = try StructureFile.read(url)
            XCTAssertEqual(mol.totalAtoms, 160, url.lastPathComponent)
            XCTAssertEqual(mol.id, "MY FILE")
        }
        let broken = try file("broken.pdb.gz", plain.prefix(60))
        XCTAssertNotEqual(problem { try StructureFile.read(broken) }, "none")
        XCTAssertTrue(problem { try StructureFile.read(folder.appendingPathComponent("gone.pdb")) }.contains("could not be read"))

        // Not a structure at all, but a long film
        let film = try file("film.mov", Data())
        let handle = try FileHandle(forWritingTo: film)
        try handle.truncate(atOffset: 3_000_000_000)
        try handle.close()
        XCTAssertTrue(problem { try StructureFile.read(film) }.contains("too large"))
        let bomb = try file("bomb.pdb.gz", plain.dropLast(4) + Data([0, 0, 0, 0xF0]))
        XCTAssertTrue(problem { try StructureFile.read(bomb) }.contains("too large"))
    }
}
