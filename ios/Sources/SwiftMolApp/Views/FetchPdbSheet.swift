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
                    .font(.system(size: 13))
                    .foregroundColor(SwiftMolTheme.slate400)

                HStack(spacing: 12) {
                    TextField("e.g. 1UBQ", text: $inputCode)
                        .textInputAutocapitalization(.characters)
                        .autocorrectionDisabled()
                        .font(SwiftMolTheme.monoFont(size: 18, weight: .bold))
                        .foregroundColor(.white)
                        .padding(12)
                        .background(SwiftMolTheme.slate800)
                        .overlay(
                            RoundedRectangle(cornerRadius: 10)
                                .stroke(SwiftMolTheme.cyan400.opacity(0.6), lineWidth: 1)
                        )
                        .clipShape(RoundedRectangle(cornerRadius: 10))
                        .onChange(of: inputCode) { newValue in
                            let clean = newValue.uppercased().filter { $0.isLetter || $0.isNumber }
                            if clean.count > 4 {
                                inputCode = String(clean.prefix(4))
                            } else if clean != newValue {
                                inputCode = clean
                            }
                        }

                    Button(action: {
                        Task {
                            await appState.fetchFromRcsb(pdbId: inputCode)
                            if appState.statusMessage?.hasPrefix("Fetched") == true {
                                dismiss()
                            }
                        }
                    }) {
                        let isValid = inputCode.trimmingCharacters(in: .whitespaces).count == 4 && !appState.isLoading
                        Group {
                            if appState.isLoading {
                                ProgressView()
                                    .tint(SwiftMolTheme.slate950)
                            } else {
                                Text("Fetch")
                                    .font(.system(size: 15, weight: .bold))
                                    .foregroundColor(SwiftMolTheme.slate950)
                            }
                        }
                        .frame(width: 92, height: 48)
                        .background(isValid ? SwiftMolTheme.cyan500 : SwiftMolTheme.slate700)
                        .clipShape(RoundedRectangle(cornerRadius: 10))
                    }
                    .disabled(inputCode.trimmingCharacters(in: .whitespaces).count != 4 || appState.isLoading)
                }

                VStack(alignment: .leading, spacing: 10) {
                    SwiftMolTheme.sectionHeader("POPULAR STRUCTURES")

                    ForEach(suggestions, id: \.0) { item in
                        Button(action: {
                            inputCode = item.0
                        }) {
                            HStack {
                                Text(item.0)
                                    .font(SwiftMolTheme.monoFont(size: 14, weight: .bold))
                                    .foregroundColor(SwiftMolTheme.cyan400)

                                Text("•  \(item.1)")
                                    .font(.system(size: 13))
                                    .foregroundColor(SwiftMolTheme.slate100)

                                Spacer()

                                Image(systemName: "arrow.up.left")
                                    .font(.system(size: 12))
                                    .foregroundColor(SwiftMolTheme.slate400)
                            }
                            .padding(.vertical, 10)
                            .padding(.horizontal, 12)
                            .background(SwiftMolTheme.slate800)
                            .overlay(
                                RoundedRectangle(cornerRadius: 8)
                                    .stroke(SwiftMolTheme.slate700, lineWidth: 1)
                            )
                            .clipShape(RoundedRectangle(cornerRadius: 8))
                        }
                        .buttonStyle(.plain)
                    }
                }

                if let status = appState.statusMessage {
                    Text(status)
                        .font(.system(size: 12, weight: .medium))
                        .foregroundColor(status.lowercased().contains("fail") ? SwiftMolTheme.rose500 : SwiftMolTheme.emerald500)
                        .padding(.top, 4)
                }

                Spacer()
            }
            .padding(20)
            .background(SwiftMolTheme.slate900.ignoresSafeArea())
            .navigationTitle("Fetch from RCSB wwPDB")
            .navigationBarTitleDisplayMode(.inline)
            .toolbarBackground(SwiftMolTheme.slate900, for: .navigationBar)
            .toolbarBackground(.visible, for: .navigationBar)
            .toolbar {
                ToolbarItem(placement: .cancellationAction) {
                    Button("Cancel") { dismiss() }
                        .foregroundColor(SwiftMolTheme.slate400)
                }
            }
        }
        .preferredColorScheme(.dark)
    }
}
