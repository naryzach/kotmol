import SwiftUI
#if canImport(SwiftMolKit)
import SwiftMolKit
#endif

public struct SettingsAndInspectorSheet: View {
    @ObservedObject var appState: AppState
    @Environment(\.dismiss) private var dismiss

    public var body: some View {
        NavigationStack {
            List {
                Section(header: SwiftMolTheme.sectionHeader("STRUCTURE METRICS")) {
                    metricRow("Title", value: appState.molecule.title)
                    metricRow("ID", value: appState.molecule.id, mono: true)
                    metricRow("Chemical Formula", value: appState.molecule.formula.isEmpty ? "—" : appState.molecule.formula, mono: true)
                    metricRow("Molecular Weight", value: "\(Double(appState.molecule.molecularWeight).formatted(.number.precision(.fractionLength(1)))) Da", mono: true)
                    metricRow("Total Atoms", value: appState.molecule.totalAtoms.formatted(), mono: true)
                    metricRow("Covalent Bonds", value: appState.molecule.totalBonds.formatted(), mono: true)
                    metricRow("Chains", value: "\(appState.molecule.totalChains)", mono: true)
                    metricRow("Total Residues", value: appState.molecule.totalResidues.formatted(), mono: true)
                    metricRow("Secondary Structure", value: "\(appState.molecule.helixResidueCount) residues in α-helices, \(appState.molecule.sheetResidueCount) in β-sheets")
                }
                .listRowBackground(SwiftMolTheme.slate800)

                Section(header: SwiftMolTheme.sectionHeader("VIEWPORT & ENVIRONMENT")) {
                    Picker("Background Theme", selection: $appState.settings.backgroundTheme) {
                        ForEach(BackgroundTheme.allCases, id: \.self) { theme in
                            Text(theme.displayName).tag(theme)
                        }
                    }

                    Toggle("Depth Cueing (Atmospheric Fog)", isOn: $appState.depthCueing)
                        .tint(SwiftMolTheme.cyan500)
                    Toggle("Auto-Spin Model", isOn: $appState.autoSpin)
                        .tint(SwiftMolTheme.cyan500)
                }
                .listRowBackground(SwiftMolTheme.slate800)

                Section(header: SwiftMolTheme.sectionHeader("CURATION & FILTERS")) {
                    Toggle("Hide Solvent Waters", isOn: $appState.settings.filterWaters)
                        .tint(SwiftMolTheme.cyan500)
                    Toggle("Hide Hydrogens", isOn: $appState.settings.filterHydrogens)
                        .tint(SwiftMolTheme.cyan500)
                    Toggle("Hide Ligands & Hetero", isOn: $appState.settings.filterLigands)
                        .tint(SwiftMolTheme.cyan500)
                    Toggle("Hide Sidechains (Backbone only)", isOn: $appState.settings.filterSideChains)
                        .tint(SwiftMolTheme.cyan500)
                }
                .listRowBackground(SwiftMolTheme.slate800)

                Section(header: SwiftMolTheme.sectionHeader("RESIDUE 3D LABELS")) {
                    Picker("Label Density", selection: $appState.labelMode) {
                        ForEach(LabelMode.allCases, id: \.self) { mode in
                            Text(mode.displayName).tag(mode)
                        }
                    }
                }
                .listRowBackground(SwiftMolTheme.slate800)

                Section(header: SwiftMolTheme.sectionHeader("INTERACTION HIGHLIGHTS")) {
                    Toggle("Highlight Disulfide Bridges (S-S)", isOn: $appState.settings.highlightDisulfides)
                        .tint(SwiftMolTheme.cyan500)
                    Toggle("Show Global Polar Contacts", isOn: $appState.settings.showPolarContacts)
                        .tint(SwiftMolTheme.cyan500)
                    Toggle("Show Focus H-Bonds", isOn: $appState.showFocusedHBonds)
                        .tint(SwiftMolTheme.cyan500)
                }
                .listRowBackground(SwiftMolTheme.slate800)

                contactSection("DISULFIDE BONDS", appState.molecule.disulfideBonds, SwiftMolTheme.disulfideGold) { "\($0) — \($1)" }
                contactSection("POLAR CONTACTS", appState.molecule.polarContacts, SwiftMolTheme.cyan400) { "\($0) → \($1)" }
            }
            .scrollContentBackground(.hidden)
            .background(SwiftMolTheme.slate950.ignoresSafeArea())
            .navigationTitle("Inspector & Settings")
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
        }
        .preferredColorScheme(.dark)
    }

    /// The first ones of a list that can be very long.
    @ViewBuilder private func contactSection(_ title: String, _ contacts: [Contact], _ color: Color, name: @escaping (String, String) -> String) -> some View {
        let most = 25
        let molecule = appState.molecule
        if !contacts.isEmpty {
            Section(header: SwiftMolTheme.sectionHeader("\(title) (\(contacts.count.formatted()))")) {
                ForEach(contacts.prefix(most)) { contact in
                    let a = molecule.atoms[contact.atom1Index], b = molecule.atoms[contact.atom2Index]
                    HStack {
                        Circle().fill(color).frame(width: 8, height: 8)
                            .accessibilityHidden(true)
                        Text(name("\(molecule.residueName(of: a)):\(a.name)", "\(molecule.residueName(of: b)):\(b.name)"))
                            .font(.system(size: 12, weight: .semibold))
                            .foregroundColor(.white)
                        Spacer()
                        Text(String(format: "%.2f Å", contact.distance))
                            .font(SwiftMolTheme.monoFont(size: 12, weight: .bold))
                            .foregroundColor(color)
                    }
                }
                if contacts.count > most {
                    Text("and \((contacts.count - most).formatted()) more")
                        .font(.system(size: 12))
                        .foregroundColor(SwiftMolTheme.slate400)
                }
            }
            .listRowBackground(SwiftMolTheme.slate800)
        }
    }

    private func metricRow(_ label: String, value: String, mono: Bool = false) -> some View {
        HStack {
            Text(label)
                .foregroundColor(SwiftMolTheme.slate300)
            Spacer()
            Text(value)
                .font(mono ? SwiftMolTheme.monoFont(size: 13, weight: .semibold) : .system(size: 13))
                .foregroundColor(mono ? SwiftMolTheme.cyan400 : SwiftMolTheme.slate100)
                .multilineTextAlignment(.trailing)
        }
    }
}
