import Foundation

/// Opens files that the user picked: PDB files, also zipped ones (.gz).
public enum StructureFile {
    /// The largest structures that can be shown need about 20 MB. Files with many models are longer.
    private static let maxBytes = 300_000_000
    private static let isTooLarge = UnreadableStructure("This file is too large for a structure.")

    /// Reading can take a while: the file may have to come from iCloud first. So this must not run on the main thread.
    static func read(_ url: URL) throws -> Molecule {
        // False for files that need no permission.
        let isScoped = url.startAccessingSecurityScopedResource()
        defer { if isScoped { url.stopAccessingSecurityScopedResource() } }

        var problem: NSError?
        var content: Result<Data, Error> = .failure(UnreadableStructure("The file could not be read."))
        NSFileCoordinator().coordinate(readingItemAt: url, options: .withoutChanges, error: &problem) { place in
            content = Result {
                if let size = try place.resourceValues(forKeys: [.fileSizeKey]).fileSize, size > maxBytes { throw isTooLarge }
                return try Data(contentsOf: place)
            }
        }
        if case .failure(let error as UnreadableStructure) = content { throw error }
        guard problem == nil, case .success(let data) = content else { throw UnreadableStructure("The file could not be read.") }
        return try PdbParser.parse(unzipped(data), defaultId: name(of: url))
    }

    static func name(of url: URL) -> String {
        var url = url
        if url.pathExtension.lowercased() == "gz" { url.deletePathExtension() }
        let name = url.deletingPathExtension().lastPathComponent.uppercased()
        return name.isEmpty ? "CUSTOM" : name
    }

    /// Takes the wrapping of a .gz file off. Everything else stays as it is.
    static func unzipped(_ data: Data) throws -> Data {
        let bytes = [UInt8](data.prefix(4096))
        guard bytes.count > 18, bytes[0] == 0x1F, bytes[1] == 0x8B, bytes[2] == 8 else { return data }
        // The last four bytes tell how much is inside.
        if data.suffix(4).reversed().reduce(0, { $0 << 8 | Int($1) }) > maxBytes { throw isTooLarge }
        let flags = bytes[3]
        var at = 10
        if flags & 4 != 0 { at += 2 + Int(bytes[10]) + Int(bytes[11]) << 8 } // extra field
        for flag in [UInt8(8), 16] where flags & flag != 0 { // name and comment, which end with a zero
            while at < bytes.count && bytes[at] != 0 { at += 1 }
            at += 1
        }
        if flags & 2 != 0 { at += 2 } // checksum
        guard at < data.count - 8,
              let content = try? (data.subdata(in: data.startIndex + at..<data.endIndex - 8) as NSData).decompressed(using: .zlib) else {
            throw UnreadableStructure("The file is damaged: it could not be unzipped.")
        }
        return content as Data
    }
}
