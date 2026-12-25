import Foundation

public enum RcsbError: LocalizedError, Sendable {
    case invalidPdbId(String)
    case networkError(String)
    case serverError(Int, String)
    case emptyResponse(String)

    public var errorDescription: String? {
        switch self {
        case .invalidPdbId(let id):
            return "PDB ID must be a 4-character code (e.g. 1CRN, 1UBQ), received: '\(id)'"
        case .networkError(let msg):
            return "Network error connecting to RCSB wwPDB: \(msg)"
        case .serverError(let code, let id):
            return "RCSB server returned HTTP \(code): Structure '\(id)' not found or unavailable."
        case .emptyResponse(let id):
            return "Empty response received from RCSB for '\(id)'"
        }
    }
}

public final class RcsbClient: Sendable {
    private let session: URLSession

    public init(session: URLSession = .shared) {
        self.session = session
    }

    public func fetchPdb(pdbId: String) async throws -> Molecule {
        let cleanId = pdbId.trimmingCharacters(in: .whitespacesAndNewlines).uppercased()
        guard cleanId.count == 4 else {
            throw RcsbError.invalidPdbId(pdbId)
        }

        guard let url = URL(string: "https://files.rcsb.org/download/\(cleanId).pdb") else {
            throw RcsbError.invalidPdbId(pdbId)
        }

        var request = URLRequest(url: url)
        request.setValue("SwiftMol-iOS/1.0.0", forHTTPHeaderField: "User-Agent")
        request.timeoutInterval = 25.0

        let (data, response): (Data, URLResponse)
        do {
            (data, response) = try await session.data(for: request)
        } catch {
            throw RcsbError.networkError(error.localizedDescription)
        }

        guard let httpResponse = response as? HTTPURLResponse else {
            throw RcsbError.networkError("Invalid HTTP response")
        }

        guard httpResponse.statusCode == 200 else {
            throw RcsbError.serverError(httpResponse.statusCode, cleanId)
        }

        guard let text = String(data: data, encoding: .utf8), !text.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty else {
            throw RcsbError.emptyResponse(cleanId)
        }

        return PdbParser.parse(text, defaultId: cleanId)
    }
}
