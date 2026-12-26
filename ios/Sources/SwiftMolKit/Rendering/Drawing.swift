import Foundation

/// How the structure is drawn, and what is left out.
public struct RenderSettings: Equatable, Sendable {
    public var representation: Representation = .ballAndStick
    public var colorScheme: ColorScheme = .cpk
    public var backgroundTheme: BackgroundTheme = .darkSlate
    public var filterWaters = false
    public var filterHydrogens = false
    public var filterLigands = false
    public var filterSideChains = false
    public var highlightDisulfides = true
    public var showPolarContacts = false
    /// The atom that is looked at closely.
    public var focusedIndex: Int?

    public init() {}
}

/// Everything that is to be drawn, and what of it can be tapped.
public struct Drawing: Sendable {
    public let molecule: Molecule
    public private(set) var mesh: Mesh
    /// For every atom the radius that it is drawn with, or -1 when it cannot be seen.
    private let shown: [Float]

    private static let ball: Float = 0.24
    private static let sideChain: Float = 0.12
    private static let gold = 0xFAD11F
    private static let cyan = 0x22D3EE

    /// The atom that is looked at, its residue and the partners of its hydrogen bonds are always shown.
    public init(_ molecule: Molecule, _ settings: RenderSettings) {
        self.molecule = molecule
        let atoms = molecule.atoms
        var mesh = Mesh()
        var ball = [Float](repeating: -1, count: atoms.count) // radius of the sphere, or -1 for none
        var stick = ball // radius of the bonds, or -1 for none
        var shown = ball

        // Ribbon and backbone are made for chains. Something else would be invisible.
        var style = settings.representation
        if molecule.segments.isEmpty && (style == .ribbon || style == .backbone) { style = .ballAndStick }
        let isTrace = style == .ribbon || style == .backbone
        let inChain = isTrace ? Set(molecule.segments.joined()) : []
        var hasBond = [Bool](repeating: false, count: atoms.count)
        for bond in molecule.bonds {
            hasBond[bond.atom1Index] = true
            hasBond[bond.atom2Index] = true
        }
        // Thin lines, but never thinner than about two points on the screen.
        let line = max(0.04, molecule.maxExtent / 550)

        for (r, residue) in molecule.residues.enumerated() {
            for i in residue.atoms {
                let a = atoms[i]
                if (settings.filterWaters && a.isWater) || (settings.filterHydrogens && a.element.isHydrogen)
                    || (settings.filterLigands && a.isHetero && !a.isWater) || (settings.filterSideChains && a.isSideChain) { continue }
                if isTrace && inChain.contains(r) {
                    let isTraceAtom = i == residue.trace
                    if style == .backbone {
                        if isTraceAtom { ball[i] = 0.45 }
                    } else if !settings.filterSideChains {
                        let isStart = isTraceAtom || a.name.hasSuffix("'") || (a.name == "N" && a.resName == "PRO")
                        if a.isSideChain || isStart { stick[i] = Self.sideChain }
                        if a.isSideChain { ball[i] = Self.sideChain }
                    }
                    if isTraceAtom { shown[i] = max(ball[i], 0.4) }
                    continue
                }
                switch style {
                case .spacefill:
                    ball[i] = a.element.vdwRadius
                case .sticks:
                    ball[i] = 0.22
                    stick[i] = 0.22
                case .wireframe:
                    if !hasBond[i] { ball[i] = 0.25 }
                    stick[i] = line
                default:
                    ball[i] = a.element.vdwRadius * Self.ball
                    stick[i] = 0.13
                }
            }
        }
        if let focus = settings.focusedIndex, atoms.indices.contains(focus) {
            for i in molecule.focusInteractionPocket(for: atoms[focus], filterWaters: settings.filterWaters).pocketAtomIndices {
                if settings.filterHydrogens && atoms[i].element.isHydrogen && i != focus { continue }
                ball[i] = max(ball[i], atoms[i].element.vdwRadius * Self.ball)
                stick[i] = max(stick[i], 0.13)
            }
        }

        let colorOf = AtomColors(molecule, scheme: settings.colorScheme, background: settings.backgroundTheme)
        let colors = atoms.indices.map { Mesh.light(colorOf.of($0)) }

        let balls = atoms.indices.filter { ball[$0] > 0 }
        let shape = SphereShape.forAtoms(balls.count)
        mesh.reserve(vertices: balls.count * shape.points.count, triangles: balls.count * shape.triangles.count / 3)
        for i in balls { mesh.sphere(atoms[i].place, radius: ball[i], color: colors[i], shape: shape) }
        for i in atoms.indices where ball[i] > 0 || stick[i] > 0 { shown[i] = max(shown[i], ball[i], 0) }

        let sides = molecule.totalBonds <= 1_500 ? 12 : molecule.totalBonds <= 10_000 ? 8 : molecule.totalBonds <= 50_000 ? 5 : 3
        /// Each half has the color of its atom.
        func join(_ i: Int, _ j: Int, _ radius: Float) {
            let a = atoms[i].place, b = atoms[j].place
            if colors[i] == colors[j] { return mesh.stick(a, b, radius: radius, color: colors[i], sides: sides) }
            let middle = (a + b) / 2
            mesh.stick(a, middle, radius: radius, color: colors[i], sides: sides)
            mesh.stick(middle, b, radius: radius, color: colors[j], sides: sides)
        }
        let bridges = settings.highlightDisulfides ? Set(molecule.disulfideBonds.map { Bond(atom1Index: $0.atom1Index, atom2Index: $0.atom2Index) }) : []
        for bond in molecule.bonds {
            let radius = min(stick[bond.atom1Index], stick[bond.atom2Index])
            if radius <= 0 { continue }
            if bridges.contains(bond) {
                mesh.stick(
                    atoms[bond.atom1Index].place, atoms[bond.atom2Index].place, radius: max(radius * 1.4, 0.08), color: Mesh.light(Self.gold), sides: 12, closed: true
                )
            } else {
                join(bond.atom1Index, bond.atom2Index, radius)
            }
        }
        if style == .backbone {
            for segment in molecule.segments {
                for (r, next) in zip(segment, segment.dropFirst()) {
                    if let a = molecule.residues[r].trace, let b = molecule.residues[next].trace { join(a, b, 0.25) }
                }
            }
        }
        if style == .ribbon { Ribbon.add(molecule, colors, to: &mesh) }

        if settings.showPolarContacts {
            let color = Mesh.light(Self.cyan)
            let radius = max(0.05, line)
            for contact in molecule.polarContacts {
                let a = atoms[contact.atom1Index].place, b = atoms[contact.atom2Index].place
                let step = (b - a) / 13
                for dash in 0..<5 {
                    let start = Float(dash) * 2.5 + 0.75
                    mesh.stick(a + step * start, a + step * (start + 1.5), radius: radius, color: color, sides: min(sides, 6), closed: true)
                }
            }
        }
        self.mesh = mesh
        self.shown = shown
    }

    /// The triangles take up a lot of memory. Once the graphics chip has them, they are not needed here any more.
    public mutating func dropMesh() { mesh = Mesh() }

    public func isShown(_ atom: Int) -> Bool { shown[atom] >= 0 }

    /// How large the atom is on the screen.
    func radius(of atom: Int, at spot: Spot, in view: Projection) -> Float { max(shown[atom], 0.3) * view.camera.zoom * view.focal / spot.depth }

    /// The atom at a place on the screen: the front one of those that are hit, else the closest one within `reach` points.
    public func pick(_ view: Projection, x: Float, y: Float, reach: Float) -> Int? {
        var hit: Int?, hitDepth = Float.infinity
        var close: Int?, closeGap = reach
        for i in shown.indices where shown[i] >= 0 {
            guard let spot = view.project(molecule.atoms[i].place) else { continue }
            let radius = shown[i] * view.camera.zoom
            let gap = ((spot.x - x) * (spot.x - x) + (spot.y - y) * (spot.y - y)).squareRoot() - radius * view.focal / spot.depth
            if gap <= 0 && spot.depth - radius < hitDepth {
                hit = i
                hitDepth = spot.depth - radius
            }
            if gap < closeGap {
                close = i
                closeGap = gap
            }
        }
        return hit ?? close
    }
}
