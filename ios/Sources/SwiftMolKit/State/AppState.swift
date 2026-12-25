import Combine
import Foundation

/// A line that tells the user something.
public struct Message: Equatable, Sendable {
    public let text: String
    /// Problems stay until they are dismissed.
    public let isProblem: Bool
}

/// What is shown, and everything that can be set.
@MainActor
public final class AppState: ObservableObject {
    @Published public private(set) var molecule: Molecule = .empty
    /// The sample that is shown, if it is one.
    @Published public private(set) var sampleIndex: Int?

    @Published public var settings = RenderSettings() {
        didSet { if settings.filterWaters != oldValue.filterWaters { findPairs() } }
    }
    @Published public var depthCueing = true
    @Published public var autoSpin = false
    @Published public var labelMode: LabelMode = .none { didSet { findLabels() } }
    @Published public var showFocusedHBonds = true
    /// Pins and automatic labels of the structure.
    @Published public private(set) var labels: [PlaceLabel] = []

    /// Notes and pins of the structure that is shown. They are kept for the next time it is opened.
    @Published public var notes = StructureNotes() {
        didSet {
            guard notes != oldValue, !isOpening else { return }
            notes.save(for: molecule.id, to: store)
            if notes.pins != oldValue.pins { findLabels() }
        }
    }
    /// Hydrogen bonds of the residue that is looked at.
    @Published public private(set) var focusedPairs: [HBondPair] = []

    /// What is being loaded, or nil.
    @Published public private(set) var loading: String?
    @Published public private(set) var message: Message?

    @Published public var showFetchDialog = false
    @Published public var showAnnotationSheet = false
    @Published public var showSettingsSheet = false
    @Published public var isMenuOpen = false
    @Published public var isPanelOpen = true
    @Published public var isExtraSettingsExpanded = false

    /// Goes up when the view is to go back to the overview.
    @Published public private(set) var resets = 0

    private let store: UserDefaults
    private let fetchStructure: @Sendable (String) async throws -> Molecule
    private var job: Task<Void, Never>?
    private var turn = 0
    private var isOpening = false

    public init(store: UserDefaults = .standard, fetch: @escaping @Sendable (String) async throws -> Molecule = { try await RcsbClient().fetch($0) }) {
        self.store = store
        fetchStructure = fetch
        loadSample(0)
    }

    // MARK: - Opening structures

    public func loadSample(_ index: Int) {
        guard SampleMolecules.samples.indices.contains(index) else { return }
        cancelLoading()
        show(SampleMolecules.samples[index].parseMolecule(), sample: index)
        message = nil
    }

    public func fetch(_ id: String) {
        let fetchStructure = self.fetchStructure
        load("Fetching \(id) from the Protein Data Bank…", "Fetched") { try await fetchStructure(id) }
    }

    public func open(_ url: URL) {
        load("Reading the file…", "Opened") { try StructureFile.read(url) }
    }

    public func cancelLoading() {
        turn += 1
        job?.cancel()
        loading = nil
    }

    /// Only the structure that was asked for last is shown, whichever is finished first.
    private func load(_ what: String, _ done: String, _ get: @escaping @Sendable () async throws -> Molecule) {
        cancelLoading()
        let mine = turn
        loading = what
        message = nil
        job = Task { [weak self] in
            let work = Task.detached(priority: .userInitiated, operation: get)
            let result = await withTaskCancellationHandler { await work.result } onCancel: { work.cancel() }
            guard let self, mine == self.turn else { return }
            self.loading = nil
            switch result {
            case .success(let molecule):
                self.show(molecule, sample: nil)
                self.showFetchDialog = false
                let models = molecule.modelCount > 1 ? ". The file has \(molecule.modelCount) models, the first one is shown." : ""
                let atoms = molecule.totalAtoms.formatted(), bonds = molecule.totalBonds.formatted()
                self.message = Message(text: "\(done) \(molecule.id): \(atoms) atoms, \(bonds) bonds\(models)", isProblem: false)
            case .failure(let error):
                self.report((error as? UnreadableStructure)?.message ?? "The file could not be read.")
            }
        }
    }

    private func show(_ molecule: Molecule, sample: Int?) {
        settings.focusedIndex = nil
        focusedPairs = []
        isOpening = true
        self.molecule = molecule
        notes = StructureNotes.load(for: molecule.id, from: store)
        isOpening = false
        sampleIndex = sample
        findLabels()
    }

    public func report(_ problem: String) { message = Message(text: problem, isProblem: true) }

    public func dismissMessage() { message = nil }

    // MARK: - Looking at an atom

    public var focusedAtom: Atom? { settings.focusedIndex.map { molecule.atoms[$0] } }

    public func focus(on index: Int?) {
        settings.focusedIndex = index
        if index != nil { isMenuOpen = false }
        findPairs()
    }

    public func resetView() {
        focus(on: nil)
        isMenuOpen = false
        resets += 1
    }

    private func findPairs() {
        focusedPairs = focusedAtom.map { molecule.focusedHBondPairs(for: $0, filterWaters: settings.filterWaters) } ?? []
    }

    // MARK: - Pins and labels

    /// One tap is enough to mark the residue of an atom.
    public func quickPin(_ atom: Atom) {
        pin(atom, text: "\(atom.residueLabel) site")
        message = Message(text: "Pinned \(atom.residueLabel)", isProblem: false)
    }

    /// Pins a text to the residue of an atom.
    public func pin(_ atom: Atom, text: String, colorHex: Int = 0x38BDF8) {
        let text = text.trimmingCharacters(in: .whitespacesAndNewlines)
        let isThere = notes.pins.contains { $0.chainId == atom.chainId && $0.resSeq == atom.resSeq && $0.insCode == atom.insCode && $0.text == text }
        guard !text.isEmpty, !isThere else { return }
        notes.pins.append(CustomAnnotation(
            chainId: atom.chainId, resSeq: atom.resSeq, insCode: atom.insCode, resName: atom.resName, text: text, colorHex: colorHex
        ))
    }

    public func unpin(_ id: String) { notes.pins.removeAll { $0.id == id } }

    public func unpinAll() { notes.pins = [] }

    /// The residue that was typed, such as "52", "-3" or "52A".
    public func residue(_ typed: String, chain: String) -> Atom? {
        let text = typed.trimmingCharacters(in: .whitespaces).uppercased()
        let letters = text.drop { $0.isNumber || $0 == "-" }
        guard let number = Int(text.dropLast(letters.count)) else { return nil }
        return molecule.atom(chainId: chain, resSeq: number, insCode: String(letters))
    }

    private func findLabels() { labels = PlaceLabel.of(molecule, mode: labelMode, pins: notes.pins) }
}
