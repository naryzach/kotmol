import SwiftUI
#if canImport(SwiftMolKit)
import SwiftMolKit
#endif

public struct AnnotationsAndNotesSheet: View {
    @ObservedObject var appState: AppState
    @Environment(\.dismiss) private var dismiss

    @State private var chain = "A"
    @State private var number = ""
    @State private var text = ""
    @State private var colorHex = 0x38BDF8
    @State private var asksToClear = false
    @FocusState private var isTyping: Bool

    private let colors = [("Cyan", 0x38BDF8), ("Gold", 0xFBBF24), ("Emerald", 0x34D399), ("Rose", 0xFB7185), ("Violet", 0xC084FC)]

    private var molecule: Molecule { appState.molecule }
    private var residue: Atom? { appState.residue(number, chain: chain) }
    private var canPin: Bool { residue != nil && !text.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty }

    public var body: some View {
        NavigationStack {
            ScrollView {
                VStack(alignment: .leading, spacing: 16) {
                    section("ADD CUSTOM 3D ANNOTATION PIN") { newPin }
                    if !appState.notes.pins.isEmpty { pins }
                    section("AUTOMATIC 3D RESIDUE LABELS") {
                        ChipRow(values: LabelMode.allCases, chosen: $appState.labelMode) { $0.displayName }
                    }
                    section("DETECTED DISULFIDE BRIDGES (S-S)") { bridges }
                    section("HYDROGEN BONDS / POLAR CONTACTS") { contacts }
                    section("SECONDARY STRUCTURE COMPOSITION") {
                        HStack(spacing: 8) {
                            count("α-Helices", "\(molecule.helixResidueCount) res", SwiftMolTheme.rose500)
                            count("β-Sheets", "\(molecule.sheetResidueCount) res", SwiftMolTheme.amber500)
                            count("Residues", "\(molecule.totalResidues)", SwiftMolTheme.cyan400)
                        }
                    }
                    section("CUSTOM OBSERVATIONS & NOTES") { notes }
                }
                .padding(20)
            }
            .scrollDismissesKeyboard(.interactively)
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
                guard number.isEmpty, let atom = appState.focusedAtom ?? molecule.atoms.first else { return }
                chain = atom.chainId
                number = "\(atom.resSeq)\(atom.insCode)"
            }
        }
        .preferredColorScheme(.dark)
    }

    private func section<Content: View>(_ title: String, @ViewBuilder content: () -> Content) -> some View {
        VStack(alignment: .leading, spacing: 8) {
            SwiftMolTheme.sectionHeader(title)
            content()
        }
    }

    // MARK: - Pins

    private var newPin: some View {
        VStack(alignment: .leading, spacing: 10) {
            HStack(spacing: 10) {
                if molecule.totalChains > 1 {
                    Text("Chain")
                        .font(.system(size: 12, weight: .medium))
                        .foregroundColor(SwiftMolTheme.slate300)
                    Picker("Chain", selection: $chain) {
                        ForEach(molecule.chains) { Text($0.id).tag($0.id) }
                    }
                    .labelsHidden()
                    .tint(SwiftMolTheme.cyan400)
                }
                Text("Residue #")
                    .font(.system(size: 12, weight: .medium))
                    .foregroundColor(SwiftMolTheme.slate300)
                // Numbers can be negative or end with a letter.
                TextField("1", text: $number)
                    .keyboardType(.numbersAndPunctuation)
                    .autocorrectionDisabled()
                    .focused($isTyping)
                    .submitLabel(.done)
                    .font(SwiftMolTheme.monoFont(size: 13, weight: .semibold))
                    .foregroundColor(.white)
                    .multilineTextAlignment(.center)
                    .frame(width: 68, height: 36)
                    .framed(SwiftMolTheme.slate900, border: SwiftMolTheme.slate600)
                    .accessibilityLabel("Residue number")
                Spacer(minLength: 0)
                let color = residue == nil ? SwiftMolTheme.rose500 : SwiftMolTheme.cyan400
                Text(residue?.residueLabel ?? "Not found")
                    .font(SwiftMolTheme.monoFont(size: 11, weight: .bold))
                    .foregroundColor(color)
                    .lineLimit(1)
                    .padding(.horizontal, 8)
                    .padding(.vertical, 4)
                    .framed(color.opacity(0.2), border: color.opacity(0.45), radius: 6)
            }

            TextField("Label (e.g. Active site, Zn site)…", text: $text)
                .font(.system(size: 13))
                .foregroundColor(.white)
                .focused($isTyping)
                .submitLabel(.done)
                .onSubmit(pin)
                .padding(.horizontal, 10)
                .frame(minHeight: 40)
                .framed(SwiftMolTheme.slate900, border: SwiftMolTheme.slate600)

            HStack(spacing: 0) {
                ForEach(colors, id: \.1) { name, hex in
                    Button { colorHex = hex } label: {
                        Circle()
                            .fill(Color(hex: hex))
                            .frame(width: 24, height: 24)
                            .overlay(Circle().stroke(colorHex == hex ? Color.white : Color.clear, lineWidth: 2))
                            .frame(width: 36, height: 40)
                            .contentShape(Rectangle())
                    }
                    .buttonStyle(.plain)
                    .accessibilityLabel(name)
                    .accessibilityAddTraits(colorHex == hex ? .isSelected : [])
                }
                Spacer(minLength: 8)
                Button(action: pin) {
                    Text("+ Pin Label")
                        .font(.system(size: 12, weight: .bold))
                        .foregroundColor(canPin ? SwiftMolTheme.slate950 : SwiftMolTheme.slate400)
                        .fixedSize()
                        .padding(.horizontal, 12)
                        .frame(height: 36)
                        .background(canPin ? SwiftMolTheme.cyan500 : SwiftMolTheme.slate700)
                        .clipShape(RoundedRectangle(cornerRadius: 8))
                }
                .buttonStyle(.plain)
                .disabled(!canPin)
            }
        }
        .padding(12)
        .framed(SwiftMolTheme.slate800, radius: 12)
    }

    private func pin() {
        guard canPin, let residue else { return }
        appState.pin(residue, text: text, colorHex: colorHex)
        text = ""
        isTyping = false
    }

    private var pins: some View {
        VStack(alignment: .leading, spacing: 8) {
            HStack {
                SwiftMolTheme.sectionHeader("PINNED 3D ANNOTATIONS (\(appState.notes.pins.count))")
                Spacer()
                Button("Clear All") { asksToClear = true }
                    .font(.system(size: 12, weight: .semibold))
                    .foregroundColor(SwiftMolTheme.rose500)
                    .confirmationDialog("Remove all pins of this structure?", isPresented: $asksToClear, titleVisibility: .visible) {
                        Button("Remove All", role: .destructive) { appState.unpinAll() }
                    }
            }
            ForEach(appState.notes.pins) { pin in
                HStack(spacing: 8) {
                    Text("📍")
                        .font(.system(size: 12))
                        .accessibilityHidden(true)
                    VStack(alignment: .leading, spacing: 2) {
                        Text(pin.text)
                            .font(.system(size: 12, weight: .bold))
                            .foregroundColor(.white)
                        Text(molecule.totalChains > 1 ? "\(pin.residueLabel) \(pin.chainId)" : pin.residueLabel)
                            .font(SwiftMolTheme.monoFont(size: 10, weight: .semibold))
                            .foregroundColor(Color(hex: pin.colorHex))
                    }
                    Spacer()
                    Button { appState.unpin(pin.id) } label: {
                        Image(systemName: "trash")
                            .font(.system(size: 14))
                            .foregroundColor(SwiftMolTheme.slate400)
                            .frame(width: 44, height: 44)
                            .contentShape(Rectangle())
                    }
                    .buttonStyle(.plain)
                    .accessibilityLabel("Remove \(pin.text)")
                }
                .padding(.leading, 10)
                .framed(SwiftMolTheme.slate800, border: Color(hex: pin.colorHex).opacity(0.5))
            }
        }
    }

    // MARK: - What was found

    @ViewBuilder private var bridges: some View {
        if molecule.disulfideBonds.isEmpty {
            Text("No covalent disulfide bonds (1.8 - 2.5 Å) detected in this structure.")
                .font(.system(size: 12))
                .foregroundColor(SwiftMolTheme.slate400)
        } else {
            LazyVStack(spacing: 6) {
                ForEach(molecule.disulfideBonds) { bond in
                    HStack {
                        Text("\(molecule.residueName(of: molecule.atoms[bond.atom1Index])) — \(molecule.residueName(of: molecule.atoms[bond.atom2Index]))")
                            .font(.system(size: 12, weight: .medium))
                            .foregroundColor(.white)
                        Spacer()
                        Text(String(format: "%.2f Å", bond.distance))
                            .font(SwiftMolTheme.monoFont(size: 12, weight: .bold))
                            .foregroundColor(SwiftMolTheme.disulfideGold)
                    }
                    .padding(.horizontal, 12)
                    .padding(.vertical, 8)
                    .framed(SwiftMolTheme.slate800)
                }
            }
        }
    }

    private var contacts: some View {
        HStack {
            VStack(alignment: .leading, spacing: 2) {
                Text("Donor / Acceptor Contacts")
                    .font(.system(size: 12, weight: .medium))
                    .foregroundColor(.white)
                Text("Backbone & Polar Sidechain Interactions")
                    .font(.system(size: 11))
                    .foregroundColor(SwiftMolTheme.slate400)
            }
            Spacer()
            Text("\(molecule.polarContacts.count.formatted()) detected")
                .font(SwiftMolTheme.monoFont(size: 11, weight: .bold))
                .foregroundColor(SwiftMolTheme.cyan400)
                .fixedSize()
                .padding(.horizontal, 7)
                .padding(.vertical, 3)
                .framed(SwiftMolTheme.cyan500.opacity(0.2), border: SwiftMolTheme.cyan400.opacity(0.45), radius: 6)
        }
        .padding(.horizontal, 12)
        .padding(.vertical, 9)
        .framed(SwiftMolTheme.slate800)
    }

    private func count(_ title: String, _ value: String, _ color: Color) -> some View {
        VStack(alignment: .leading, spacing: 4) {
            Text(title)
                .font(.system(size: 11, weight: .bold))
                .foregroundColor(color)
            Text(value)
                .font(SwiftMolTheme.monoFont(size: 13, weight: .semibold))
                .foregroundColor(.white)
        }
        .frame(maxWidth: .infinity, alignment: .leading)
        .padding(10)
        .framed(SwiftMolTheme.slate800)
        .accessibilityElement(children: .combine)
    }

    private var notes: some View {
        ZStack(alignment: .topLeading) {
            if appState.notes.notes.isEmpty {
                Text("Record notes on active site, ligand binding, disulfide bridges…")
                    .font(.system(size: 13))
                    .foregroundColor(SwiftMolTheme.slate400)
                    .padding(.horizontal, 12)
                    .padding(.vertical, 14)
                    .accessibilityHidden(true)
            }
            TextEditor(text: $appState.notes.notes)
                .scrollContentBackground(.hidden)
                .focused($isTyping)
                .font(.system(size: 13))
                .foregroundColor(.white)
                .frame(minHeight: 100)
                .padding(6)
                .accessibilityLabel("Notes")
        }
        .framed(SwiftMolTheme.slate800, radius: 10)
    }
}
