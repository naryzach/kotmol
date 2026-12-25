import SwiftUI
#if canImport(SwiftMolKit)
import SwiftMolKit
#endif

public struct FetchPdbSheet: View {
    @ObservedObject var appState: AppState
    @Environment(\.dismiss) private var dismiss
    @State private var inputCode: String = ""

    private let suggestions = [
        ("1CRN", "Crambin (Plant Seed)"),
        ("1UBQ", "Ubiquitin (Signaling)"),
        ("4HHB", "Hemoglobin (O₂ Transport)"),
        ("7KRR", "SARS-CoV-2 Spike (Prefusion)")
    ]

    public var body: some View {
        NavigationStack {
            VStack(alignment: .leading, spacing: 20) {
                Text("Enter any 4-character identifier from the worldwide Protein Data Bank (wwPDB / RCSB) to stream the 3D atomic coordinate file directly into SwiftMol.")
                    .font(.system(size: 14))
                    .foregroundColor(.secondary)

                HStack(spacing: 12) {
                    TextField("e.g. 1CRN, 1UBQ", text: $inputCode)
                        .textInputAutocapitalization(.characters)
                        .autocorrectionDisabled()
                        .font(.system(size: 18, weight: .bold, design: .monospaced))
                        .padding(12)
                        .background(Color(UIColor.secondarySystemBackground))
                        .clipShape(RoundedRectangle(cornerRadius: 10))

                    Button(action: {
                        Task {
                            await appState.fetchFromRcsb(pdbId: inputCode)
                            if appState.statusMessage?.contains("Successfully") == true {
                                dismiss()
                            }
                        }
                    }) {
                        if appState.isLoading {
                            ProgressView()
                                .tint(.white)
                                .frame(width: 80, height: 48)
                                .background(Color.blue)
                                .clipShape(RoundedRectangle(cornerRadius: 10))
                        } else {
                            Text("Download")
                                .font(.system(size: 15, weight: .bold))
                                .foregroundColor(.white)
                                .frame(width: 95, height: 48)
                                .background(Color.blue)
                                .clipShape(RoundedRectangle(cornerRadius: 10))
                        }
                    }
                    .disabled(inputCode.trimmingCharacters(in: .whitespaces).count != 4 || appState.isLoading)
                }

                VStack(alignment: .leading, spacing: 10) {
                    Text("POPULAR STRUCTURES")
                        .font(.system(size: 11, weight: .bold))
                        .foregroundColor(.secondary)

                    ForEach(suggestions, id: \.0) { item in
                        Button(action: {
                            inputCode = item.0
                        }) {
                            HStack {
                                Text(item.0)
                                    .font(.system(size: 15, weight: .bold, design: .monospaced))
                                    .foregroundColor(.blue)

                                Text("•  \(item.1)")
                                    .font(.system(size: 13))
                                    .foregroundColor(.primary)

                                Spacer()

                                Image(systemName: "arrow.up.left")
                                    .font(.system(size: 12))
                                    .foregroundColor(.secondary)
                            }
                            .padding(.vertical, 8)
                            .padding(.horizontal, 12)
                            .background(Color(UIColor.tertiarySystemBackground))
                            .clipShape(RoundedRectangle(cornerRadius: 8))
                        }
                    }
                }

                if let status = appState.statusMessage {
                    Text(status)
                        .font(.system(size: 13, weight: .medium))
                        .foregroundColor(status.contains("failed") ? .red : .green)
                        .padding(.top, 4)
                }

                Spacer()
            }
            .padding(20)
            .navigationTitle("Fetch from wwPDB / RCSB")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .cancellationAction) {
                    Button("Cancel") {
                        dismiss()
                    }
                }
            }
        }
    }
}
