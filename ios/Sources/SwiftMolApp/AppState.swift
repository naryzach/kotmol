import Foundation
import SwiftUI
#if canImport(SwiftMolKit)
import SwiftMolKit
#endif

@MainActor
public final class AppState: ObservableObject {
    @Published public var molecule: Molecule = Molecule.empty
    @Published public var currentSampleIndex: Int = 0
    @Published public var representation: Representation = .ballAndStick
    @Published public var colorScheme: ColorScheme = .cpk
    @Published public var backgroundTheme: BackgroundTheme = .darkSlate
    @Published public var filterWaters: Bool = false
    @Published public var filterHydrogens: Bool = false
    @Published public var filterLigands: Bool = false
    @Published public var filterSideChains: Bool = false
    @Published public var depthCueing: Bool = true
    @Published public var autoSpin: Bool = false
    @Published public var labelMode: LabelMode = .none
    @Published public var highlightDisulfides: Bool = true
    @Published public var showPolarContacts: Bool = false
    @Published public var showFocusedHBonds: Bool = true

    @Published public var userNotes: String = ""
    @Published public var customAnnotations: [CustomAnnotation] = []
    @Published public var focusedAtom: Atom? = nil

    @Published public var screenLabels: [ScreenLabelItem] = []
    @Published public var focusedHBonds: [FocusedHBondItem] = []
    @Published public var focusedHBondPairs: [HBondPair] = []

    @Published public var isLoading: Bool = false
    @Published public var statusMessage: String? = nil

    @Published public var showFetchDialog: Bool = false
    @Published public var showSampleMenu: Bool = false
    @Published public var showAnnotationSheet: Bool = false
    @Published public var showSettingsSheet: Bool = false
    @Published public var isTopBarActionsExpanded: Bool = false
    @Published public var isBottomMenuExpanded: Bool = true
    @Published public var isExtraSettingsExpanded: Bool = false

    /// Incremented to ask MolecularView to smoothly reset the camera back to overview.
    @Published public var cameraResetToken: Int = 0

    private let rcsbClient = RcsbClient()

    public init() {
        loadSample(index: 0)
    }

    public var renderSettings: RenderSettings {
        RenderSettings(
            representation: representation,
            colorScheme: colorScheme,
            backgroundTheme: backgroundTheme,
            filterWaters: filterWaters,
            filterHydrogens: filterHydrogens,
            filterLigands: filterLigands,
            filterSideChains: filterSideChains,
            depthCueing: depthCueing,
            highlightDisulfides: highlightDisulfides,
            showPolarContacts: showPolarContacts,
            showFocusedHBonds: showFocusedHBonds,
            labelMode: labelMode,
            focusedAtomSerial: focusedAtom?.serial
        )
    }

    public func loadSample(index: Int) {
        guard index >= 0 && index < SampleMolecules.samples.count else { return }
        let sample = SampleMolecules.samples[index]
        self.currentSampleIndex = index
        self.isLoading = true
        let mol = sample.parseMolecule()
        self.molecule = mol
        self.clearAtomFocus()
        self.statusMessage = "Loaded \(sample.name)"
        self.isLoading = false
    }

    public func loadPdbContent(_ content: String, title: String) {
        guard !content.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty else {
            self.statusMessage = "Selected PDB content is empty"
            return
        }
        self.isLoading = true
        let idName = String(title.uppercased().prefix(12))
        let mol = PdbParser.parse(content, defaultId: idName.isEmpty ? "CUSTOM" : idName)
        if mol.atoms.isEmpty {
            self.statusMessage = "No atoms parsed from \(title)"
        } else {
            self.molecule = mol
            self.clearAtomFocus()
            self.statusMessage = "Loaded \(mol.title) (\(mol.totalAtoms) atoms)"
        }
        self.isLoading = false
    }

    public func fetchFromRcsb(pdbId: String) async {
        let cleanId = pdbId.trimmingCharacters(in: .whitespacesAndNewlines).uppercased()
        guard cleanId.count == 4 else {
            self.statusMessage = "PDB ID must be a 4-character code (e.g. 1CRN, 1UBQ)"
            return
        }

        self.isLoading = true
        self.statusMessage = "Fetching \(cleanId) from wwPDB / RCSB..."
        do {
            let mol = try await rcsbClient.fetchPdb(pdbId: cleanId)
            self.molecule = mol
            self.clearAtomFocus()
            self.statusMessage = "Fetched \(cleanId): \(mol.totalAtoms) atoms, \(mol.totalBonds) bonds"
            self.showFetchDialog = false
        } catch {
            self.statusMessage = "Fetch failed: \(error.localizedDescription)"
        }
        self.isLoading = false
    }

    public func selectAtomBySerial(_ serial: Int) {
        if let atom = molecule.atoms.first(where: { $0.serial == serial }) {
            selectAtom(atom)
        }
    }

    public func selectAtom(_ atom: Atom) {
        self.focusedAtom = atom
        self.isTopBarActionsExpanded = false
        self.recomputeFocusedHBonds()
    }

    public func recomputeFocusedHBonds() {
        guard let atom = focusedAtom else {
            self.focusedHBondPairs = []
            self.focusedHBonds = []
            return
        }
        self.focusedHBondPairs = molecule.focusedHBondPairs(
            for: atom,
            filterWaters: filterWaters
        )
    }

    public func clearAtomFocus() {
        self.focusedAtom = nil
        self.focusedHBondPairs = []
        self.focusedHBonds = []
    }

    public func requestCameraReset() {
        clearAtomFocus()
        isTopBarActionsExpanded = false
        cameraResetToken += 1
    }

    public func dismissStatus() {
        self.statusMessage = nil
    }

    public func addAnnotation(resSeq: Int, resName: String, text: String, colorHex: Int64) {
        let trimmed = text.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !trimmed.isEmpty else { return }
        let resolvedName = resName.isEmpty
            ? (molecule.atoms.first(where: { $0.resSeq == resSeq })?.resName ?? "RES")
            : resName
        let anno = CustomAnnotation(resSeq: resSeq, resName: resolvedName, text: trimmed, colorHex: colorHex)
        customAnnotations.append(anno)
    }

    public func deleteAnnotation(id: String) {
        customAnnotations.removeAll { $0.id == id }
    }

    public func clearAllAnnotations() {
        customAnnotations.removeAll()
    }
}
