import SwiftUI
#if canImport(SwiftMolKit)
import SwiftMolKit
#endif

public struct AnnotationsAndNotesSheet: View {
    @ObservedObject var appState: AppState
    @Environment(\.dismiss) private var dismiss

    @State private var resSeqInput: String = ""
    @State private var textInput: String = ""
    @State private var selectedColorHex: Int64 = 0x38BDF8 // Cyan

    private let colorChoices: [(String, Int64)] = [
        ("Cyan", 0x38BDF8),
        ("Gold", 0xFACC15),
        ("Emerald", 0x10B981),
        ("Rose", 0xF43F5E),
        ("Purple", 0xA855F7),
        ("Orange", 0xFB923C)
    ]

    public var body: some View {
        NavigationStack {
            List {
                Section(header: Text("SCIENTIFIC NOTES")) {
                    TextEditor(text: $appState.userNotes)
                        .frame(minHeight: 110)
                        .font(.system(size: 14))
                }

                Section(header: Text("ADD RESIDUE ANNOTATION")) {
                    HStack {
                        Text("Residue #")
                            .font(.system(size: 14, weight: .semibold))
                        TextField("e.g. 16", text: $resSeqInput)
                            .keyboardType(.numberPad)
                            .multilineTextAlignment(.trailing)
                    }

                    HStack {
                        Text("Note")
                            .font(.system(size: 14, weight: .semibold))
                        TextField("e.g. Active Site Binding", text: $textInput)
                            .multilineTextAlignment(.trailing)
                    }

                    Picker("Badge Color", selection: $selectedColorHex) {
                        ForEach(colorChoices, id: \.1) { item in
                            Text(item.0).tag(item.1)
                        }
                    }

                    Button(action: {
                        if let seq = Int(resSeqInput.trimmingCharacters(in: .whitespaces)), !textInput.isEmpty {
                            let rName = appState.molecule.atoms.first(where: { $0.resSeq == seq && $0.isAlphaCarbon })?.resName ?? ""
                            appState.addAnnotation(resSeq: seq, resName: rName, text: textInput, colorHex: selectedColorHex)
                            resSeqInput = ""
                            textInput = ""
                        }
                    }) {
                        Label("Add Annotation Pin", systemImage: "plus.circle.fill")
                            .font(.system(size: 15, weight: .bold))
                            .foregroundColor(.blue)
                    }
                    .disabled(Int(resSeqInput.trimmingCharacters(in: .whitespaces)) == nil || textInput.isEmpty)
                }

                if !appState.customAnnotations.isEmpty {
                    Section(header: Text("CUSTOM ANNOTATIONS (\(appState.customAnnotations.count))")) {
                        ForEach(appState.customAnnotations) { anno in
                            HStack {
                                Circle()
                                    .fill(Color(red: Double((anno.colorHex >> 16) & 0xFF) / 255.0,
                                                green: Double((anno.colorHex >> 8) & 0xFF) / 255.0,
                                                blue: Double(anno.colorHex & 0xFF) / 255.0))
                                    .frame(width: 12, height: 12)

                                VStack(alignment: .leading, spacing: 2) {
                                    Text("\(anno.resName)\(anno.resSeq)")
                                        .font(.system(size: 14, weight: .bold))
                                    Text(anno.text)
                                        .font(.system(size: 13))
                                        .foregroundColor(.secondary)
                                }

                                Spacer()

                                Button(action: {
                                    appState.deleteAnnotation(id: anno.id)
                                }) {
                                    Image(systemName: "trash")
                                        .foregroundColor(.red)
                                }
                                .buttonStyle(.borderless)
                            }
                        }
                    }
                }
            }
            .navigationTitle("Annotations & Notes")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .confirmationAction) {
                    Button("Done") {
                        dismiss()
                    }
                }
            }
        }
    }
}
