import Foundation

/// A label that the user pinned to a residue.
public struct CustomAnnotation: Codable, Identifiable, Equatable, Hashable, Sendable {
    public let id: String
    public let chainId: String
    public let resSeq: Int
    public let insCode: String
    public let resName: String
    public let text: String
    public let colorHex: Int

    public init(id: String = UUID().uuidString, chainId: String, resSeq: Int, insCode: String = "", resName: String = "", text: String, colorHex: Int = 0x38BDF8) {
        self.id = id
        self.chainId = chainId
        self.resSeq = resSeq
        self.insCode = insCode
        self.resName = resName
        self.text = text
        self.colorHex = colorHex
    }

    public var residueLabel: String { "\(resName) \(resSeq)\(insCode)" }
}

/// What the user wrote about one structure.
public struct StructureNotes: Codable, Equatable, Sendable {
    public var notes = ""
    public var pins: [CustomAnnotation] = []

    public init() {}

    private static func key(_ id: String) -> String { "notes.\(id)" }

    static func load(for id: String, from store: UserDefaults) -> StructureNotes {
        guard let data = store.data(forKey: key(id)), let saved = try? JSONDecoder().decode(StructureNotes.self, from: data) else { return StructureNotes() }
        return saved
    }

    func save(for id: String, to store: UserDefaults) {
        if self == StructureNotes() {
            store.removeObject(forKey: Self.key(id))
        } else if let data = try? JSONEncoder().encode(self) {
            store.set(data, forKey: Self.key(id))
        }
    }
}
