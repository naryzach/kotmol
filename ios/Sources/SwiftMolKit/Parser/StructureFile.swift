import Foundation

/// Opens files that the user picked: PDB files, also zipped ones (.gz).
public enum StructureFile {
    /// Reading can take a while: the file may have to come from iCloud first. So this must not run on the main thread.
    static func read(_ url: URL) throws -> Molecule {
        // False for files that need no permission.
        let isScoped = url.startAccessingSecurityScopedResource()
        defer { if isScoped { url.stopAccessingSecurityScopedResource() } }

        var problem: NSError?
        var content: Result<Data, Error> = .failure(UnreadableStructure("The file could not be read."))
        NSFileCoordinator().coordinate(readingItemAt: url, options: .withoutChanges, error: &problem) { place in
            content = Result { try Data(contentsOf: place) }
        }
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
