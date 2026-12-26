import Foundation

/// Gets structures from the Protein Data Bank.
public struct RcsbClient: Sendable {
    private let session: URLSession

    public init(session: URLSession = .shared) { self.session = session }

    public static func isId(_ text: String) -> Bool {
        text.utf8.count == 4 && (48...57).contains(text.utf8.first ?? 0) && text.utf8.allSatisfy { (48...57).contains($0) || (65...90).contains($0) }
    }

    /// Throws `UnreadableStructure` with an explanation when there is nothing to show. Can be cancelled at any time.
    public func fetch(_ id: String) async throws -> Molecule {
        guard Self.isId(id), let url = URL(string: "https://files.rcsb.org/download/\(id).pdb") else {
            throw UnreadableStructure("A PDB ID is a digit and three letters or digits, such as 1CRN.")
        }
        var request = URLRequest(url: url)
        request.setValue("SwiftMol-iOS", forHTTPHeaderField: "User-Agent")
        request.timeoutInterval = 30

        let data: Data, response: URLResponse
        do {
            (data, response) = try await session.data(for: request)
        } catch let error as URLError where error.code != .cancelled {
            throw UnreadableStructure(
                error.code == .timedOut
                    ? "The Protein Data Bank did not answer in time. Try again."
                    : "The Protein Data Bank could not be reached. Check the internet connection."
            )
        }
        let code = (response as? HTTPURLResponse)?.statusCode ?? 0
        if code == 404 {
            throw UnreadableStructure("\(id) was not found. Check the ID. Very large structures are not available in the PDB format.")
        }
        guard code == 200 else { throw UnreadableStructure("The Protein Data Bank has a problem at the moment (\(code)). Try again later.") }
        return try PdbParser.parse(data, defaultId: id)
    }
}
