import Foundation

public enum PdbParser {

    private struct SecStructRange {
        let chain: String
        let start: Int
        let end: Int
    }

    public static func parse(_ content: String, defaultId: String = "Structure") -> Molecule {
        var atoms: [Atom] = []
        var explicitBonds: [(Int, Int)] = []
        var helices: [SecStructRange] = []
        var sheets: [SecStructRange] = []
        var title = defaultId
        var chainResidueSet: [String: Set<Int>] = [:]
        var serialToIndex: [Int: Int] = [:]

        let lines = content.components(separatedBy: .newlines)
        for line in lines {
            if line.hasPrefix("TITLE") {
                let startIndex = line.index(line.startIndex, offsetBy: min(10, line.count))
                let t = String(line[startIndex...]).trimmingCharacters(in: .whitespacesAndNewlines)
                if title == defaultId || title.isEmpty {
                    title = t
                } else if title.count < 100 {
                    title += " " + t
                }
            } else if line.hasPrefix("HELIX ") {
                if line.count >= 20 {
                    let chain = substring(line, from: 19, to: 20).trimmingCharacters(in: .whitespaces)
                    let startSeq = Int(substring(line, from: 21, to: 25).trimmingCharacters(in: .whitespaces)) ?? 0
                    let endSeq = Int(substring(line, from: 33, to: 37).trimmingCharacters(in: .whitespaces)) ?? 0
                    if startSeq > 0 && endSeq >= startSeq {
                        helices.append(SecStructRange(chain: chain.isEmpty ? "A" : chain, start: startSeq, end: endSeq))
                    }
                }
            } else if line.hasPrefix("SHEET ") {
                if line.count >= 22 {
                    let chain = substring(line, from: 21, to: 22).trimmingCharacters(in: .whitespaces)
                    let startSeq = Int(substring(line, from: 22, to: 26).trimmingCharacters(in: .whitespaces)) ?? 0
                    let endSeq = Int(substring(line, from: 33, to: 37).trimmingCharacters(in: .whitespaces)) ?? 0
                    if startSeq > 0 && endSeq >= startSeq {
                        sheets.append(SecStructRange(chain: chain.isEmpty ? "A" : chain, start: startSeq, end: endSeq))
                    }
                }
            } else if line.hasPrefix("ATOM  ") || line.hasPrefix("HETATM") {
                let isHetero = line.hasPrefix("HETATM")
                let serialStr = substring(line, from: 6, to: 11).trimmingCharacters(in: .whitespaces)
                let serial = Int(serialStr) ?? (atoms.count + 1)
                let name = substring(line, from: 12, to: 16).trimmingCharacters(in: .whitespaces)
                let resName = substring(line, from: 17, to: 20).trimmingCharacters(in: .whitespaces)
                var chainId = substring(line, from: 21, to: 22).trimmingCharacters(in: .whitespaces)
                if chainId.isEmpty { chainId = "A" }
                let resSeqStr = substring(line, from: 22, to: 26).trimmingCharacters(in: .whitespaces)
                let resSeq = Int(resSeqStr) ?? 1

                let xStr = substring(line, from: 30, to: 38).trimmingCharacters(in: .whitespaces)
                let yStr = substring(line, from: 38, to: 46).trimmingCharacters(in: .whitespaces)
                let zStr = substring(line, from: 46, to: 54).trimmingCharacters(in: .whitespaces)
                let x = Float(xStr) ?? 0.0
                let y = Float(yStr) ?? 0.0
                let z = Float(zStr) ?? 0.0

                let occStr = substring(line, from: 54, to: 60).trimmingCharacters(in: .whitespaces)
                let bFactorStr = substring(line, from: 60, to: 66).trimmingCharacters(in: .whitespaces)
                let occ = Float(occStr) ?? 1.0
                let bFactor = Float(bFactorStr) ?? 0.0

                let symStr = substring(line, from: 76, to: 78).trimmingCharacters(in: .whitespaces)
                let elementSym = !symStr.isEmpty ? symStr : extractElementFromAtomName(name)

                let inHelix = helices.contains { $0.chain == chainId && resSeq >= $0.start && resSeq <= $0.end }
                let inSheet = sheets.contains { $0.chain == chainId && resSeq >= $0.start && resSeq <= $0.end }

                let element = Element.fromSymbol(elementSym)
                let atom = Atom(
                    serial: serial,
                    name: name,
                    element: element,
                    resName: resName,
                    chainId: chainId,
                    resSeq: resSeq,
                    x: x,
                    y: y,
                    z: z,
                    occupancy: occ,
                    tempFactor: bFactor,
                    isHetero: isHetero,
                    isHelix: inHelix,
                    isSheet: inSheet
                )
                serialToIndex[serial] = atoms.count
                atoms.append(atom)

                if !isHetero {
                    var set = chainResidueSet[chainId] ?? Set<Int>()
                    set.insert(resSeq)
                    chainResidueSet[chainId] = set
                }
            } else if line.hasPrefix("CONECT") {
                let parts = line.split(separator: " ", omittingEmptySubsequences: true)
                if parts.count >= 3, let source = Int(parts[1]) {
                    for targetStr in parts.dropFirst(2) {
                        if let target = Int(targetStr) {
                            explicitBonds.append((source, target))
                        }
                    }
                }
            }
        }

        if atoms.isEmpty {
            return Molecule.empty
        }

        // Center calculation
        var sumX: Float = 0.0
        var sumY: Float = 0.0
        var sumZ: Float = 0.0
        for a in atoms {
            sumX += a.x
            sumY += a.y
            sumZ += a.z
        }
        let cx = sumX / Float(atoms.count)
        let cy = sumY / Float(atoms.count)
        let cz = sumZ / Float(atoms.count)

        var maxDistSq: Float = 0.0
        var centeredAtoms: [Atom] = []
        centeredAtoms.reserveCapacity(atoms.count)

        for a in atoms {
            let nx = a.x - cx
            let ny = a.y - cy
            let nz = a.z - cz
            let dSq = nx * nx + ny * ny + nz * nz
            if dSq > maxDistSq {
                maxDistSq = dSq
            }
            centeredAtoms.append(
                Atom(
                    serial: a.serial,
                    name: a.name,
                    element: a.element,
                    resName: a.resName,
                    chainId: a.chainId,
                    resSeq: a.resSeq,
                    x: nx,
                    y: ny,
                    z: nz,
                    occupancy: a.occupancy,
                    tempFactor: a.tempFactor,
                    isHetero: a.isHetero,
                    isHelix: a.isHelix,
                    isSheet: a.isSheet
                )
            )
        }
        let maxExtent = max(10.0, sqrt(maxDistSq))

        // Covalent Bonds
        let bonds = computeBonds(centeredAtoms, explicitBonds: explicitBonds, serialToIndex: serialToIndex)

        // Chains
        var chains: [Chain] = []
        for (cid, residues) in chainResidueSet {
            let atomCount = centeredAtoms.filter { $0.chainId == cid }.count
            chains.append(Chain(id: cid, atomCount: atomCount, residueCount: residues.count))
        }
        chains.sort { $0.id < $1.id }

        // Chemical Formula & Mass
        var counts: [String: Int] = [:]
        var mw: Float = 0.0
        for a in centeredAtoms {
            counts[a.element.symbol, default: 0] += 1
            mw += a.element.mass
        }

        var formula = ""
        if let c = counts["C"] {
            formula += "C" + (c > 1 ? "\(c)" : "")
        }
        if let h = counts["H"] {
            formula += "H" + (h > 1 ? "\(h)" : "")
        }
        for sym in counts.keys.filter({ $0 != "C" && $0 != "H" }).sorted() {
            let cnt = counts[sym] ?? 0
            formula += sym + (cnt > 1 ? "\(cnt)" : "")
        }

        return Molecule(
            id: defaultId,
            title: title.trimmingCharacters(in: .whitespaces).isEmpty ? defaultId : title,
            atoms: centeredAtoms,
            bonds: bonds,
            chains: chains,
            center: [cx, cy, cz],
            maxExtent: maxExtent,
            formula: formula,
            molecularWeight: mw
        )
    }

    private static func substring(_ s: String, from start: Int, to end: Int) -> String {
        guard start < s.count else { return "" }
        let startIndex = s.index(s.startIndex, offsetBy: start)
        let endIndex = s.index(s.startIndex, offsetBy: min(end, s.count))
        guard startIndex <= endIndex else { return "" }
        return String(s[startIndex..<endIndex])
    }

    private static func extractElementFromAtomName(_ name: String) -> String {
        let trimmed = name.trimmingCharacters(in: .whitespaces).uppercased()
        if trimmed.isEmpty { return "C" }
        // Two-letter elements often start with letter followed by lower-case or digit
        let letters = trimmed.filter { $0.isLetter }
        if letters.count >= 2 {
            let firstTwo = String(letters.prefix(2))
            if Element.registry[firstTwo] != nil {
                return firstTwo
            }
        }
        if let first = letters.first {
            return String(first)
        }
        return "C"
    }

    private static func computeBonds(
        _ atoms: [Atom],
        explicitBonds: [(Int, Int)],
        serialToIndex: [Int: Int]
    ) -> [Bond] {
        var result: [Bond] = []
        var bondSet = Set<Int64>()

        func addBond(_ i: Int, _ j: Int) {
            let a = min(i, j)
            let b = max(i, j)
            let key = (Int64(a) << 32) | (Int64(b) & 0xFFFFFFFF)
            if bondSet.insert(key).inserted {
                result.append(Bond(atom1Index: a, atom2Index: b))
            }
        }

        for (s1, s2) in explicitBonds {
            if let i1 = serialToIndex[s1], let i2 = serialToIndex[s2], i1 != i2 {
                addBond(i1, i2)
            }
        }

        let maxAtomsForBondDetection = 8000
        let count = min(atoms.count, maxAtomsForBondDetection)
        let cellSize: Float = 2.4
        var grid: [Int64: [Int]] = [:]

        func cellKey(_ x: Float, _ y: Float, _ z: Float) -> Int64 {
            let xi = Int64(Int(floor(x / cellSize)))
            let yi = Int64(Int(floor(y / cellSize)))
            let zi = Int64(Int(floor(z / cellSize)))
            return ((xi & 0x1FFFFF) << 42) | ((yi & 0x1FFFFF) << 21) | (zi & 0x1FFFFF)
        }

        for i in 0..<count {
            let a = atoms[i]
            if a.isWater { continue }
            let key = cellKey(a.x, a.y, a.z)
            grid[key, default: []].append(i)
        }

        for i in 0..<count {
            let a1 = atoms[i]
            if a1.isWater { continue }

            let xi = Int64(Int(floor(a1.x / cellSize)))
            let yi = Int64(Int(floor(a1.y / cellSize)))
            let zi = Int64(Int(floor(a1.z / cellSize)))

            for dx: Int64 in -1...1 {
                for dy: Int64 in -1...1 {
                    for dz: Int64 in -1...1 {
                        let neighborKey = (((xi + dx) & 0x1FFFFF) << 42) |
                                          (((yi + dy) & 0x1FFFFF) << 21) |
                                          ((zi + dz) & 0x1FFFFF)
                        guard let neighborAtoms = grid[neighborKey] else { continue }

                        for j in neighborAtoms {
                            if i >= j { continue }
                            let a2 = atoms[j]
                            let dxVal = a1.x - a2.x
                            let dyVal = a1.y - a2.y
                            let dzVal = a1.z - a2.z
                            let distSq = dxVal * dxVal + dyVal * dyVal + dzVal * dzVal

                            if distSq < 0.25 { continue }

                            let maxDist = a1.element.covRadius + a2.element.covRadius + 0.45
                            if distSq <= (maxDist * maxDist) {
                                addBond(i, j)
                            }
                        }
                    }
                }
            }
        }

        return result
    }
}
