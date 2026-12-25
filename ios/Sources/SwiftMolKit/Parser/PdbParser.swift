import Foundation

/// The file cannot be shown. The message says why, in words for the person who opened it.
public struct UnreadableStructure: LocalizedError, Equatable, Sendable {
    public let message: String

    public init(_ message: String) { self.message = message }

    public var errorDescription: String? { message }
}

/// Reads files in the PDB format, where every value has its fixed columns.
///
/// Of a file with many models only the first one is read, and of an atom with several possible places only the most likely one.
public enum PdbParser {
    public static let maxAtoms = 250_000

    public static func parse(_ content: String, defaultId: String = "Structure") throws -> Molecule {
        try parse(Data(content.utf8), defaultId: defaultId)
    }

    public static func parse(_ content: Data, defaultId: String) throws -> Molecule {
        var file = PdbFile()
        try content.withUnsafeBytes { try file.read($0) }
        return try file.molecule(id: defaultId)
    }
}

/// One line of the file. Columns are counted from 0, and `to` is the first one that does not belong to a value any more.
private struct Line {
    let bytes: UnsafeRawBufferPointer

    private static let space = UInt8(ascii: " ")

    subscript(column: Int) -> UInt8 { column < bytes.count ? bytes[column] : Self.space }

    func starts(with text: StaticString) -> Bool {
        guard bytes.count >= text.utf8CodeUnitCount else { return false }
        for i in 0..<text.utf8CodeUnitCount where bytes[i] != text.utf8Start[i] { return false }
        return true
    }

    /// The columns without the spaces around them.
    private func trimmed(_ from: Int, _ to: Int) -> Range<Int> {
        var low = from, high = min(to, bytes.count)
        while low < high && bytes[low] <= Self.space { low += 1 }
        while high > low && bytes[high - 1] <= Self.space { high -= 1 }
        return low < high ? low..<high : 0..<0 // The line may end before `from`.
    }

    func text(_ from: Int, _ to: Int) -> String { String(decoding: bytes[trimmed(from, to)], as: UTF8.self) }

    func number(_ from: Int, _ to: Int) -> Float? {
        let range = trimmed(from, to)
        guard !range.isEmpty else { return nil }
        // Nearly all numbers are simple ones, like -12.345.
        var value = 0, decimals = 1, hasPoint = false, digits = 0
        let isNegative = bytes[range.lowerBound] == UInt8(ascii: "-")
        for i in range.dropFirst(isNegative ? 1 : 0) {
            let byte = bytes[i]
            if byte == UInt8(ascii: ".") && !hasPoint {
                hasPoint = true
            } else if byte >= 48 && byte <= 57 && digits < 15 {
                value = value * 10 + Int(byte - 48)
                digits += 1
                if hasPoint { decimals *= 10 }
            } else {
                return Float(text(from, to)).flatMap { $0.isFinite ? $0 : nil }
            }
        }
        guard digits > 0 else { return nil }
        let size = Float(Double(value) / Double(decimals))
        return isNegative ? -size : size
    }

    /// Numbers that have become too long for their columns go on with letters: after 9999 comes A000.
    func count(_ from: Int, _ to: Int) -> Int? {
        let text = self.text(from, to)
        if let number = Int(text) { return number }
        guard text.utf8.count == to - from, let first = text.first, first.isLetter, let value = Int(text, radix: 36) else { return nil }
        var before = 10, decimal = 10
        for _ in 1..<(to - from) {
            before *= 36
            decimal *= 10
        }
        return value >= before ? value - before + decimal : nil
    }
}

private struct PdbFile {
    private struct Section {
        let chain: String
        let numbers: ClosedRange<Int>
    }

    /// No file starts with more remarks than this.
    private static let maxLinesBeforeAtoms = 200_000

    private static let standardResidues: Set<String> = [
        "ALA", "ARG", "ASN", "ASP", "CYS", "GLN", "GLU", "GLY", "HIS", "ILE", "LEU", "LYS", "MET", "PHE", "PRO", "SER", "THR", "TRP", "TYR", "VAL",
        "A", "C", "G", "U", "DA", "DC", "DG", "DT"
    ]

    private var atoms: [Atom] = []
    /// For every atom the letter of its alternate place, or a space.
    private var places: [UInt8] = []
    private var connections: [[Int]] = []
    private var helices: [Section] = []
    private var sheets: [Section] = []
    private var title = ""
    private var models = 0
    private var isOtherModel = false
    private var isCif = false

    mutating func read(_ bytes: UnsafeRawBufferPointer) throws {
        var start = 0, count = 0
        while start < bytes.count && !isCif {
            var end = start
            while end < bytes.count && bytes[end] != 10 && bytes[end] != 13 { end += 1 }
            try read(Line(bytes: UnsafeRawBufferPointer(rebasing: bytes[start..<end])))
            start = end + 1
            count += 1
            if count > Self.maxLinesBeforeAtoms && atoms.isEmpty { return }
            if count % 4096 == 0 { try Task.checkCancellation() }
        }
    }

    private mutating func read(_ line: Line) throws {
        if line.starts(with: "ATOM  ") || line.starts(with: "HETATM") {
            if !isOtherModel { try readAtom(line) }
        } else if line.starts(with: "MODEL ") {
            models += 1
            isOtherModel = !atoms.isEmpty
        } else if line.starts(with: "CONECT") {
            connections.append(connection(line))
        } else if line.starts(with: "TITLE") {
            if title.count < 200 { title += " " + line.text(10, line.bytes.count) }
        } else if line.starts(with: "HELIX ") {
            if let section = section(line, chainAt: 19, startAt: 21) { helices.append(section) }
        } else if line.starts(with: "SHEET ") {
            if let section = section(line, chainAt: 21, startAt: 22) { sheets.append(section) }
        } else if line.starts(with: "_atom_site.") {
            isCif = true
        }
    }

    private func section(_ line: Line, chainAt: Int, startAt: Int) -> Section? {
        guard let start = line.count(startAt, startAt + 4), let end = line.count(33, 37), start <= end else { return nil }
        let chain = line.text(chainAt, chainAt + 1)
        return Section(chain: chain.isEmpty ? "A" : chain, numbers: start...end)
    }

    /// The numbers fill their columns when they are long. Some programs write them with single spaces instead.
    private func connection(_ line: Line) -> [Int] {
        let inColumns = stride(from: 6, to: line.bytes.count, by: 5).map { line.text($0, $0 + 5) }.filter { !$0.isEmpty }
        let numbers = inColumns.compactMap { Int($0) }
        if numbers.count == inColumns.count { return numbers }
        return line.text(6, line.bytes.count).split(separator: " ").compactMap { Int($0) }
    }

    private mutating func readAtom(_ line: Line) throws {
        // An atom without a place cannot be drawn.
        guard let x = line.number(30, 38), let y = line.number(38, 46), let z = line.number(46, 54) else { return }
        guard atoms.count < PdbParser.maxAtoms else {
            throw UnreadableStructure("This structure has more than \(PdbParser.maxAtoms) atoms. That is too much for this app.")
        }
        let isHetero = line.starts(with: "HETATM")
        let residue = line.text(17, 21).uppercased()
        let chain = line.text(21, 22)
        atoms.append(Atom(
            serial: line.count(6, 11) ?? -1,
            name: line.text(12, 16),
            element: Element.known(line.text(76, 78)) ?? element(line, residue, isHetero),
            resName: residue,
            chainId: chain.isEmpty ? "A" : chain,
            resSeq: line.count(22, 26) ?? 1,
            insCode: line.text(26, 27),
            x: x, y: y, z: z,
            occupancy: line.number(54, 60) ?? 1,
            tempFactor: line.number(60, 66) ?? 0,
            isHetero: isHetero
        ))
        places.append(line[16])
    }

    /// The element from the name of the atom: " CA " is a carbon atom, "CA  " is calcium.
    private func element(_ line: Line, _ residue: String, _ isHetero: Bool) -> Element {
        let name = line.text(12, 16)
        if name.uppercased() == residue, let ion = Element.known(name) { return ion }
        func isLetter(_ byte: UInt8) -> Bool { (65...90).contains(byte & 0xDF) }
        let isLong = isLetter(line[12]) && !(name.count == 4 && name.hasPrefix("H"))
        if isLong && isHetero && !Self.standardResidues.contains(residue), let metal = Element.known(line.text(12, 14)) { return metal }
        return name.first { $0.isLetter }.flatMap { Element.known(String($0)) } ?? .unknown
    }

    func molecule(id: String) throws -> Molecule {
        if isCif { throw UnreadableStructure("This is an mmCIF file. SwiftMol can only read files in the PDB format.") }
        if atoms.isEmpty { throw UnreadableStructure("There are no atoms in this file. SwiftMol reads files in the PDB format.") }

        var kept = mostLikelyPlaces()
        try Task.checkCancellation()
        let sum = kept.reduce(into: SIMD3<Double>()) { $0 += SIMD3(Double($1.x), Double($1.y), Double($1.z)) }
        let middle = sum / Double(kept.count)

        let residues = Backbone.residues(of: kept)
        let inChain = Set(Backbone.segments(of: kept, residues).joined())
        for (i, residue) in residues.enumerated() {
            let first = kept[residue.first]
            func isIn(_ sections: [Section]) -> Bool {
                residue.trace != nil && sections.contains { $0.numbers.contains(first.resSeq) && $0.chain == first.chainId }
            }
            let isHelix = isIn(helices)
            let isSheet = !isHelix && isIn(sheets)
            for a in residue.atoms {
                kept[a].x = Float(Double(kept[a].x) - middle.x)
                kept[a].y = Float(Double(kept[a].y) - middle.y)
                kept[a].z = Float(Double(kept[a].z) - middle.z)
                kept[a].isHelix = isHelix
                kept[a].isSheet = isSheet
                // Changed amino acids are listed like ligands, but they are part of the chain.
                if inChain.contains(i) { kept[a].isHetero = false }
            }
        }
        try Task.checkCancellation()

        var atomsOfChain: [String: Int] = [:], residuesOfChain: [String: Int] = [:]
        for a in kept { atomsOfChain[a.chainId, default: 0] += 1 }
        for r in residues { residuesOfChain[kept[r.first].chainId, default: 0] += 1 }
        let name = title.split(whereSeparator: \.isWhitespace).joined(separator: " ")
        return Molecule(
            id: id,
            title: name.isEmpty ? id : name,
            atoms: kept,
            bonds: bonds(kept),
            chains: atomsOfChain.keys.sorted().map { Chain(id: $0, atomCount: atomsOfChain[$0] ?? 0, residueCount: residuesOfChain[$0] ?? 0) },
            center: [Float(middle.x), Float(middle.y), Float(middle.z)],
            maxExtent: max(5, (kept.map { $0.x * $0.x + $0.y * $0.y + $0.z * $0.z }.max() ?? 0).squareRoot()),
            formula: formula(kept),
            molecularWeight: Float(kept.reduce(0.0) { $0 + Double($1.element.mass) }),
            modelCount: max(1, models)
        )
    }

    /// An atom, or a whole side chain, may be listed at several places. Together they would be a tangle.
    private func mostLikelyPlaces() -> [Atom] {
        let single = UInt8(ascii: " ")
        if places.allSatisfy({ $0 == single }) { return atoms }
        var kept: [Atom] = []
        kept.reserveCapacity(atoms.count)
        for residue in Backbone.residues(of: atoms) {
            var best: Int?
            for i in residue.atoms where places[i] != single && atoms[i].occupancy > (best.map { atoms[$0].occupancy } ?? -.infinity) { best = i }
            for i in residue.atoms {
                if let best, places[i] == single ? atoms[i].resName != atoms[best].resName : places[i] != places[best] { continue }
                kept.append(atoms[i])
            }
        }
        return kept
    }

    private func bonds(_ atoms: [Atom]) -> [Bond] {
        var found: [Bond] = []
        var known = Set<Bond>()
        func add(_ i: Int, _ j: Int) {
            let bond = Bond(atom1Index: min(i, j), atom2Index: max(i, j))
            if known.insert(bond).inserted { found.append(bond) }
        }

        if !connections.isEmpty {
            var bySerial: [Int: Int] = [:]
            for (i, a) in atoms.enumerated() { bySerial[a.serial] = bySerial[a.serial] == nil ? i : -1 } // -1: the number is not unique
            for serials in connections {
                guard let first = serials.first, let from = bySerial[first], from >= 0 else { continue }
                for serial in serials.dropFirst() {
                    if let to = bySerial[serial], to >= 0, to != from { add(from, to) }
                }
            }
        }

        // Ions have no bonds, metals only have those with carbon that are listed, and a water molecule only has those of its own.
        func isOrganic(_ a: Atom) -> Bool { a.element == .carbon || a.element.isHydrogen }
        let grid = AtomGrid(atoms, reach: 3.6) { !$0.element.isIon }
        for i in atoms.indices where !atoms[i].element.isIon {
            let a = atoms[i]
            grid.near(i) { j, distance in
                guard j > i, distance > 0.5 else { return }
                let b = atoms[j]
                guard distance <= a.element.covRadius + b.element.covRadius + 0.45, !(a.element.isHydrogen && b.element.isHydrogen) else { return }
                if (a.isWater || b.isWater) && !a.isSameResidue(as: b) { return }
                if (a.element.isMetal && isOrganic(b)) || (b.element.isMetal && isOrganic(a)) { return }
                add(i, j)
            }
        }
        return found
    }

    /// Carbon first, then hydrogen, then the rest by the alphabet. Without carbon, all by the alphabet.
    private func formula(_ atoms: [Atom]) -> String {
        var counts: [String: Int] = [:]
        for a in atoms where a.element != .unknown { counts[a.element.symbol, default: 0] += 1 }
        let first = counts["C"] == nil ? [] : ["C", "H"].filter { counts[$0] != nil }
        return (first + counts.keys.filter { !first.contains($0) }.sorted()).map { symbol in
            let count = counts[symbol] ?? 0
            return count > 1 ? "\(symbol)\(count)" : symbol
        }.joined()
    }
}
