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
                    metricRow("Molecular Weight", value: String(format: "%.2f Da", appState.molecule.molecularWeight), mono: true)
                    metricRow("Total Atoms", value: "\(appState.molecule.totalAtoms)", mono: true)
                    metricRow("Covalent Bonds", value: "\(appState.molecule.totalBonds)", mono: true)
                    metricRow("Chains", value: "\(appState.molecule.totalChains)", mono: true)
                    metricRow("Total Residues", value: "\(appState.molecule.totalResidues)", mono: true)
                    metricRow("Secondary Structure", value: "\(appState.molecule.helixResidueCount) α-helices, \(appState.molecule.sheetResidueCount) β-sheets")
                }
                .listRowBackground(SwiftMolTheme.slate800)

                Section(header: SwiftMolTheme.sectionHeader("VIEWPORT & ENVIRONMENT")) {
                    Picker("Background Theme", selection: $appState.backgroundTheme) {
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
                    Toggle("Hide Solvent Waters", isOn: $appState.filterWaters)
                        .tint(SwiftMolTheme.cyan500)
                    Toggle("Hide Hydrogens", isOn: $appState.filterHydrogens)
                        .tint(SwiftMolTheme.cyan500)
                    Toggle("Hide Ligands & Hetero", isOn: $appState.filterLigands)
                        .tint(SwiftMolTheme.cyan500)
                    Toggle("Hide Sidechains (Backbone only)", isOn: $appState.filterSideChains)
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
                    Toggle("Highlight Disulfide Bridges (S-S)", isOn: $appState.highlightDisulfides)
                        .tint(SwiftMolTheme.cyan500)
                    Toggle("Show Global Polar Contacts", isOn: $appState.showPolarContacts)
                        .tint(SwiftMolTheme.cyan500)
                    Toggle("Show Focus H-Bonds", isOn: $appState.showFocusedHBonds)
                        .tint(SwiftMolTheme.cyan500)
                }
                .listRowBackground(SwiftMolTheme.slate800)

                if !appState.molecule.disulfideBonds.isEmpty {
                    Section(header: SwiftMolTheme.sectionHeader("DISULFIDE BONDS (\(appState.molecule.disulfideBonds.count))")) {
                        ForEach(appState.molecule.disulfideBonds) { ss in
                            HStack {
                                Circle().fill(SwiftMolTheme.disulfideGold).frame(width: 8, height: 8)
                                Text("CYS \(ss.cys1Seq) — CYS \(ss.cys2Seq)")
                                    .font(.system(size: 13, weight: .semibold))
                                    .foregroundColor(.white)
                                Spacer()
                                Text(String(format: "%.2f Å", ss.distance))
                                    .font(SwiftMolTheme.monoFont(size: 12, weight: .bold))
                                    .foregroundColor(SwiftMolTheme.disulfideGold)
                            }
                        }
                    }
                    .listRowBackground(SwiftMolTheme.slate800)
                }

                if !appState.molecule.polarContacts.isEmpty {
                    Section(header: SwiftMolTheme.sectionHeader("POLAR CONTACTS (\(appState.molecule.polarContacts.count))")) {
                        ForEach(appState.molecule.polarContacts.prefix(25)) { pc in
                            HStack {
                                Circle().fill(SwiftMolTheme.cyan400).frame(width: 8, height: 8)
                                Text("\(pc.res1Name)\(pc.res1Seq):\(pc.atom1Name) → \(pc.res2Name)\(pc.res2Seq):\(pc.atom2Name)")
                                    .font(.system(size: 12, weight: .semibold))
                                    .foregroundColor(.white)
                                Spacer()
                                Text(String(format: "%.2f Å", pc.distance))
                                    .font(SwiftMolTheme.monoFont(size: 12, weight: .bold))
                                    .foregroundColor(SwiftMolTheme.cyan400)
                            }
                        }
                    }
                    .listRowBackground(SwiftMolTheme.slate800)
                }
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
