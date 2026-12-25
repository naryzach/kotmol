import SwiftUI
#if canImport(SwiftMolKit)
import SwiftMolKit
#endif

public struct AnnotationsAndNotesSheet: View {
    @ObservedObject var appState: AppState
    @Environment(\.dismiss) private var dismiss

    @State private var resSeqInput: String = "1"
    @State private var textInput: String = ""
    @State private var selectedColorHex: Int64 = 0x38BDF8

    private let colorChoices: [(String, Int64)] = [
        ("Cyan", 0x38BDF8),
        ("Gold", 0xFBBF24),
        ("Emerald", 0x34D399),
        ("Rose", 0xFB7185),
        ("Violet", 0xC084FC)
    ]

    private var parsedResSeq: Int {
        Int(resSeqInput.trimmingCharacters(in: .whitespaces)) ?? 1
    }

    private var previewResName: String {
        appState.molecule.atoms.first(where: { $0.resSeq == parsedResSeq })?.resName ?? "RES"
    }

    public var body: some View {
        NavigationStack {
            ScrollView {
                VStack(alignment: .leading, spacing: 16) {
                    // 1. Add Custom 3D Annotation Pin
                    VStack(alignment: .leading, spacing: 8) {
                        SwiftMolTheme.sectionHeader("ADD CUSTOM 3D ANNOTATION PIN")

                        VStack(alignment: .leading, spacing: 10) {
                            HStack(spacing: 10) {
                                Text("Residue #:")
                                    .font(.system(size: 12, weight: .medium))
                                    .foregroundColor(SwiftMolTheme.slate300)

                                TextField("1", text: $resSeqInput)
                                    .keyboardType(.numberPad)
                                    .font(SwiftMolTheme.monoFont(size: 13, weight: .semibold))
                                    .foregroundColor(.white)
                                    .multilineTextAlignment(.center)
                                    .frame(width: 68)
                                    .padding(.vertical, 8)
                                    .background(SwiftMolTheme.slate900)
                                    .overlay(
                                        RoundedRectangle(cornerRadius: 8)
                                            .stroke(SwiftMolTheme.slate600, lineWidth: 1)
                                    )
                                    .clipShape(RoundedRectangle(cornerRadius: 8))

                                Spacer()

                                // Live residue preview badge (`RES #`)
                                Text("\(previewResName) \(parsedResSeq)")
                                    .font(SwiftMolTheme.monoFont(size: 11, weight: .bold))
                                    .foregroundColor(SwiftMolTheme.cyan400)
                                    .padding(.horizontal, 8)
                                    .padding(.vertical, 4)
                                    .background(SwiftMolTheme.cyan500.opacity(0.20))
                                    .overlay(
                                        RoundedRectangle(cornerRadius: 6)
                                            .stroke(SwiftMolTheme.cyan400.opacity(0.45), lineWidth: 1)
                                    )
                                    .clipShape(RoundedRectangle(cornerRadius: 6))
                            }

                            TextField("Label (e.g. Active site, Zn site)...", text: $textInput)
                                .font(.system(size: 13))
                                .foregroundColor(.white)
                                .padding(.horizontal, 10)
                                .padding(.vertical, 9)
                                .background(SwiftMolTheme.slate900)
                                .overlay(
                                    RoundedRectangle(cornerRadius: 8)
                                        .stroke(SwiftMolTheme.slate600, lineWidth: 1)
                                )
                                .clipShape(RoundedRectangle(cornerRadius: 8))

                            HStack {
                                HStack(spacing: 8) {
                                    ForEach(colorChoices, id: \.1) { item in
                                        let isSelected = selectedColorHex == item.1
                                        Button(action: { selectedColorHex = item.1 }) {
                                            Circle()
                                                .fill(Color(hex: item.1))
                                                .frame(width: 24, height: 24)
                                                .overlay(
                                                    Circle()
                                                        .stroke(isSelected ? Color.white : Color.clear, lineWidth: 2)
                                                )
                                        }
                                        .buttonStyle(.plain)
                                        .accessibilityLabel(item.0)
                                    }
                                }

                                Spacer()

                                Button(action: {
                                    let trimmed = textInput.trimmingCharacters(in: .whitespacesAndNewlines)
                                    guard !trimmed.isEmpty else { return }
                                    appState.addAnnotation(
                                        resSeq: parsedResSeq,
                                        resName: previewResName,
                                        text: trimmed,
                                        colorHex: selectedColorHex
                                    )
                                    textInput = ""
                                }) {
                                    Text("+ Pin Label")
                                        .font(.system(size: 12, weight: .bold))
                                        .foregroundColor(SwiftMolTheme.slate950)
                                        .padding(.horizontal, 12)
                                        .padding(.vertical, 7)
                                        .background(
                                            textInput.trimmingCharacters(in: .whitespaces).isEmpty
                                                ? SwiftMolTheme.slate600
                                                : SwiftMolTheme.cyan500
                                        )
                                        .clipShape(RoundedRectangle(cornerRadius: 8))
                                }
                                .buttonStyle(.plain)
                                .disabled(textInput.trimmingCharacters(in: .whitespaces).isEmpty)
                            }
                        }
                        .padding(12)
                        .background(SwiftMolTheme.slate800)
                        .overlay(
                            RoundedRectangle(cornerRadius: 12)
                                .stroke(SwiftMolTheme.slate700, lineWidth: 1)
                        )
                        .clipShape(RoundedRectangle(cornerRadius: 12))
                    }

                    // 2. Pinned 3D Annotations with Clear All
                    if !appState.customAnnotations.isEmpty {
                        VStack(alignment: .leading, spacing: 8) {
                            HStack {
                                SwiftMolTheme.sectionHeader("PINNED 3D ANNOTATIONS (\(appState.customAnnotations.count))")
                                Spacer()
                                Button("Clear All") {
                                    appState.clearAllAnnotations()
                                }
                                .font(.system(size: 11, weight: .semibold))
                                .foregroundColor(SwiftMolTheme.rose500)
                            }

                            VStack(spacing: 6) {
                                ForEach(appState.customAnnotations) { anno in
                                    HStack(spacing: 8) {
                                        Text("📍")
                                            .font(.system(size: 12))

                                        VStack(alignment: .leading, spacing: 2) {
                                            Text(anno.text)
                                                .font(.system(size: 12, weight: .bold))
                                                .foregroundColor(.white)
                                            Text("\(anno.resName) \(anno.resSeq)")
                                                .font(SwiftMolTheme.monoFont(size: 10, weight: .semibold))
                                                .foregroundColor(Color(hex: anno.colorHex))
                                        }

                                        Spacer()

                                        Button(action: {
                                            appState.deleteAnnotation(id: anno.id)
                                        }) {
                                            Image(systemName: "trash")
                                                .font(.system(size: 13))
                                                .foregroundColor(SwiftMolTheme.slate400)
                                        }
                                        .buttonStyle(.plain)
                                    }
                                    .padding(.horizontal, 10)
                                    .padding(.vertical, 8)
                                    .background(SwiftMolTheme.slate800)
                                    .overlay(
                                        RoundedRectangle(cornerRadius: 8)
                                            .stroke(Color(hex: anno.colorHex).opacity(0.5), lineWidth: 1)
                                    )
                                    .clipShape(RoundedRectangle(cornerRadius: 8))
                                }
                            }
                        }
                    }

                    // 3. Automatic 3D Residue Labels
                    VStack(alignment: .leading, spacing: 8) {
                        SwiftMolTheme.sectionHeader("AUTOMATIC 3D RESIDUE LABELS")

                        ScrollView(.horizontal, showsIndicators: false) {
                            HStack(spacing: 6) {
                                ForEach(LabelMode.allCases, id: \.self) { mode in
                                    let isSelected = appState.labelMode == mode
                                    Button(action: { appState.labelMode = mode }) {
                                        Text(mode.displayName)
                                            .font(.system(size: 11, weight: isSelected ? .bold : .medium))
                                            .foregroundColor(isSelected ? SwiftMolTheme.cyan400 : SwiftMolTheme.slate400)
                                            .padding(.horizontal, 10)
                                            .padding(.vertical, 6)
                                            .background(isSelected ? SwiftMolTheme.cyan500.opacity(0.25) : SwiftMolTheme.slate800)
                                            .overlay(
                                                RoundedRectangle(cornerRadius: 8)
                                                    .stroke(isSelected ? SwiftMolTheme.cyan400 : SwiftMolTheme.slate700, lineWidth: 1)
                                            )
                                            .clipShape(RoundedRectangle(cornerRadius: 8))
                                    }
                                    .buttonStyle(.plain)
                                }
                            }
                        }
                    }

                    // 4. Detected Disulfide Bridges (S-S)
                    VStack(alignment: .leading, spacing: 8) {
                        SwiftMolTheme.sectionHeader("DETECTED DISULFIDE BRIDGES (S-S)")

                        if !appState.molecule.disulfideBonds.isEmpty {
                            VStack(spacing: 6) {
                                ForEach(appState.molecule.disulfideBonds) { ds in
                                    HStack {
                                        Text("CYS \(ds.cys1Seq) (SG) — CYS \(ds.cys2Seq) (SG)")
                                            .font(.system(size: 12, weight: .medium))
                                            .foregroundColor(.white)
                                        Spacer()
                                        Text(String(format: "%.2f Å", ds.distance))
                                            .font(SwiftMolTheme.monoFont(size: 12, weight: .bold))
                                            .foregroundColor(SwiftMolTheme.disulfideGold)
                                    }
                                    .padding(.horizontal, 12)
                                    .padding(.vertical, 8)
                                    .background(SwiftMolTheme.slate800)
                                    .overlay(
                                        RoundedRectangle(cornerRadius: 8)
                                            .stroke(SwiftMolTheme.slate700, lineWidth: 1)
                                    )
                                    .clipShape(RoundedRectangle(cornerRadius: 8))
                                }
                            }
                        } else {
                            Text("No covalent disulfide bonds (1.8 - 2.5 Å) detected in this structure.")
                                .font(.system(size: 12))
                                .foregroundColor(SwiftMolTheme.slate400)
                        }
                    }

                    // 5. Polar Contacts / Hydrogen Bonds Summary
                    VStack(alignment: .leading, spacing: 8) {
                        SwiftMolTheme.sectionHeader("HYDROGEN BONDS / POLAR CONTACTS")

                        HStack {
                            VStack(alignment: .leading, spacing: 2) {
                                Text("Donor / Acceptor Contacts")
                                    .font(.system(size: 12, weight: .medium))
                                    .foregroundColor(.white)
                                Text("Backbone & Polar Sidechain Interactions")
                                    .font(.system(size: 10))
                                    .foregroundColor(SwiftMolTheme.slate400)
                            }
                            Spacer()
                            Text("\(appState.molecule.polarContacts.count) detected")
                                .font(SwiftMolTheme.monoFont(size: 11, weight: .bold))
                                .foregroundColor(SwiftMolTheme.cyan400)
                                .padding(.horizontal, 7)
                                .padding(.vertical, 3)
                                .background(SwiftMolTheme.cyan500.opacity(0.20))
                                .overlay(
                                    RoundedRectangle(cornerRadius: 6)
                                        .stroke(SwiftMolTheme.cyan400.opacity(0.45), lineWidth: 1)
                                )
                                .clipShape(RoundedRectangle(cornerRadius: 6))
                        }
                        .padding(.horizontal, 12)
                        .padding(.vertical, 9)
                        .background(SwiftMolTheme.slate800)
                        .overlay(
                            RoundedRectangle(cornerRadius: 8)
                                .stroke(SwiftMolTheme.slate700, lineWidth: 1)
                        )
                        .clipShape(RoundedRectangle(cornerRadius: 8))
                    }

                    // 6. Secondary Structure Composition
                    VStack(alignment: .leading, spacing: 8) {
                        SwiftMolTheme.sectionHeader("SECONDARY STRUCTURE COMPOSITION")

                        HStack(spacing: 8) {
                            compositionCard(
                                title: "α-Helices",
                                value: "\(appState.molecule.helixResidueCount) res",
                                tint: SwiftMolTheme.rose500
                            )
                            compositionCard(
                                title: "β-Sheets",
                                value: "\(appState.molecule.sheetResidueCount) res",
                                tint: SwiftMolTheme.amber500
                            )
                            compositionCard(
                                title: "Total Cα",
                                value: "\(appState.molecule.totalResidues)",
                                tint: SwiftMolTheme.cyan400
                            )
                        }
                    }

                    // 7. Custom Observations & Scientific Notes
                    VStack(alignment: .leading, spacing: 8) {
                        SwiftMolTheme.sectionHeader("CUSTOM OBSERVATIONS & NOTES")

                        ZStack(alignment: .topLeading) {
                            if appState.userNotes.isEmpty {
                                Text("Record notes on active site, ligand binding, disulfide bridges...")
                                    .font(.system(size: 12))
                                    .foregroundColor(SwiftMolTheme.slate500)
                                    .padding(.horizontal, 12)
                                    .padding(.vertical, 12)
                            }
                            TextEditor(text: $appState.userNotes)
                                .scrollContentBackground(.hidden)
                                .font(.system(size: 13))
                                .foregroundColor(.white)
                                .frame(minHeight: 100)
                                .padding(6)
                        }
                        .background(SwiftMolTheme.slate800)
                        .overlay(
                            RoundedRectangle(cornerRadius: 10)
                                .stroke(SwiftMolTheme.slate700, lineWidth: 1)
                        )
                        .clipShape(RoundedRectangle(cornerRadius: 10))
                    }
                }
                .padding(20)
            }
            .background(SwiftMolTheme.slate900.ignoresSafeArea())
            .navigationTitle("Annotations & 3D Labels")
            .navigationBarTitleDisplayMode(.inline)
            .toolbarBackground(SwiftMolTheme.slate900, for: .navigationBar)
            .toolbarBackground(.visible, for: .navigationBar)
            .toolbar {
                ToolbarItem(placement: .confirmationAction) {
                    Button("Done") { dismiss() }
                        .fontWeight(.bold)
                        .foregroundColor(SwiftMolTheme.cyan400)
                }
            }
            .onAppear {
                if let focused = appState.focusedAtom {
                    resSeqInput = "\(focused.resSeq)"
                } else if let firstRes = appState.molecule.atoms.first?.resSeq {
                    resSeqInput = "\(firstRes)"
                }
            }
        }
        .preferredColorScheme(.dark)
    }

    private func compositionCard(title: String, value: String, tint: Color) -> some View {
        VStack(alignment: .leading, spacing: 4) {
            Text(title)
                .font(.system(size: 11, weight: .bold))
                .foregroundColor(tint)
            Text(value)
                .font(SwiftMolTheme.monoFont(size: 13, weight: .semibold))
                .foregroundColor(.white)
        }
        .frame(maxWidth: .infinity, alignment: .leading)
        .padding(10)
        .background(SwiftMolTheme.slate800)
        .overlay(
            RoundedRectangle(cornerRadius: 8)
                .stroke(SwiftMolTheme.slate700, lineWidth: 1)
        )
        .clipShape(RoundedRectangle(cornerRadius: 8))
    }
}
