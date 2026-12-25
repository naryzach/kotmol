import SwiftUI
#if canImport(SwiftMolKit)
import SwiftMolKit
#endif

public struct FetchPdbSheet: View {
    @ObservedObject var appState: AppState
    @Environment(\.dismiss) private var dismiss
    @State private var code = ""
    @FocusState private var isTyping: Bool

    private let suggestions = [
        ("1CRN", "Crambin (Plant Seed)"),
        ("1UBQ", "Ubiquitin (Signaling)"),
        ("4HHB", "Hemoglobin (O₂ Transport)"),
        ("7KRR", "SARS-CoV-2 Spike (Prefusion)")
    ]

    private var isLoading: Bool { appState.loading != nil }

    public var body: some View {
        NavigationStack {
            ScrollView {
                VStack(alignment: .leading, spacing: 20) {
                    Text("Enter any 4-character identifier from the worldwide Protein Data Bank (wwPDB / RCSB) to load its 3D structure into SwiftMol.")
                        .font(.system(size: 13))
                        .foregroundColor(SwiftMolTheme.slate400)

                    VStack(alignment: .leading, spacing: 10) {
                        input
                        if let loading = appState.loading {
                            Text(loading)
                                .font(.system(size: 13, weight: .medium))
                                .foregroundColor(SwiftMolTheme.slate300)
                        } else if let message = appState.message, message.isProblem {
                            Text(message.text)
                                .font(.system(size: 13, weight: .medium))
                                .foregroundColor(SwiftMolTheme.rose500)
                                .fixedSize(horizontal: false, vertical: true)
                        }
                    }

                    VStack(alignment: .leading, spacing: 10) {
                        SwiftMolTheme.sectionHeader("POPULAR STRUCTURES")
                        ForEach(suggestions, id: \.0) { id, name in suggestion(id, name) }
                    }
                }
                .padding(20)
            }
            .scrollDismissesKeyboard(.interactively)
            .background(SwiftMolTheme.slate900.ignoresSafeArea())
            .navigationTitle("Fetch from RCSB wwPDB")
            .navigationBarTitleDisplayMode(.inline)
            .toolbarBackground(SwiftMolTheme.slate900, for: .navigationBar)
            .toolbarBackground(.visible, for: .navigationBar)
            .toolbar {
                ToolbarItem(placement: .cancellationAction) {
                    Button("Cancel") {
                        appState.cancelLoading()
                        appState.dismissMessage()
                        dismiss()
                    }
                    .foregroundColor(SwiftMolTheme.slate300)
                }
            }
            .onAppear { appState.dismissMessage() } // It belongs to something earlier.
        }
        .preferredColorScheme(.dark)
    }

    private var input: some View {
        HStack(spacing: 12) {
            TextField("e.g. 1UBQ", text: $code)
                .textInputAutocapitalization(.characters)
                .autocorrectionDisabled()
                .submitLabel(.go)
                .focused($isTyping)
                .onSubmit(fetch)
                .font(SwiftMolTheme.monoFont(size: 18, weight: .bold))
                .foregroundColor(.white)
                .padding(12)
                .framed(SwiftMolTheme.slate800, border: SwiftMolTheme.cyan400.opacity(0.6), radius: 10)
                .accessibilityLabel("PDB ID")
                .onChange(of: code) { typed in
                    let clean = String(typed.uppercased().filter { $0.isASCII && ($0.isLetter || $0.isNumber) }.prefix(4))
                    if clean != typed { code = clean }
                }

            Button(action: fetch) {
                Group {
                    if isLoading {
                        ProgressView().tint(SwiftMolTheme.slate300)
                    } else {
                        Text("Fetch")
                            .font(.system(size: 15, weight: .bold))
                            .foregroundColor(RcsbClient.isId(code) ? SwiftMolTheme.slate950 : SwiftMolTheme.slate400)
                    }
                }
                .frame(width: 92, height: 48)
                .background(RcsbClient.isId(code) && !isLoading ? SwiftMolTheme.cyan500 : SwiftMolTheme.slate700)
                .clipShape(RoundedRectangle(cornerRadius: 10))
            }
            .buttonStyle(.plain)
            .accessibilityLabel("Fetch")
            .disabled(!RcsbClient.isId(code) || isLoading)
        }
    }

    private func suggestion(_ id: String, _ name: String) -> some View {
        Button { code = id } label: {
            HStack {
                Text(id)
                    .font(SwiftMolTheme.monoFont(size: 14, weight: .bold))
                    .foregroundColor(SwiftMolTheme.cyan400)
                Text("•  \(name)")
                    .font(.system(size: 13))
                    .foregroundColor(SwiftMolTheme.slate100)
                Spacer()
                Image(systemName: "arrow.up.left")
                    .font(.system(size: 12))
                    .foregroundColor(SwiftMolTheme.slate400)
                    .accessibilityHidden(true)
            }
            .padding(.horizontal, 12)
            .frame(minHeight: 44)
            .framed(SwiftMolTheme.slate800)
        }
        .buttonStyle(.plain)
    }

    private func fetch() {
        guard RcsbClient.isId(code), !isLoading else { return }
        isTyping = false
        appState.fetch(code)
    }
}
