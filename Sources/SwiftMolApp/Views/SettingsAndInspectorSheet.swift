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
                Section(header: Text("STRUCTURE METRICS")) {
                    LabeledContent("Title", value: appState.molecule.title)
                    LabeledContent("ID", value: appState.molecule.id)
                    LabeledContent("Chemical Formula", value: appState.molecule.formula)
                    LabeledContent("Molecular Weight", value: String(format: "%.2f Da", appState.molecule.molecularWeight))
                    LabeledContent("Total Atoms", value: "\(appState.molecule.totalAtoms)")
                    LabeledContent("Covalent Bonds", value: "\(appState.molecule.totalBonds)")
                    LabeledContent("Chains", value: "\(appState.molecule.totalChains)")
                    LabeledContent("Total Residues", value: "\(appState.molecule.totalResidues)")
                    LabeledContent("Secondary Structure", value: "\(appState.molecule.helixResidueCount) α-helices, \(appState.molecule.sheetResidueCount) β-sheets")
                }

                Section(header: Text("VIEWPORT & ENVIRONMENT")) {
                    Picker("Background Theme", selection: $appState.backgroundTheme) {
                        ForEach(BackgroundTheme.allCases, id: \.self) { theme in
                            Text(theme.displayName).tag(theme)
                        }
                    }

                    Toggle("Depth Cueing (Atmospheric Fog)", isOn: $appState.depthCueing)
                    Toggle("Auto-Spin Model", isOn: $appState.autoSpin)
                }

                Section(header: Text("CURATION & FILTERS")) {
                    Toggle("Hide Solvent Waters", isOn: $appState.filterWaters)
                    Toggle("Hide Hydrogens", isOn: $appState.filterHydrogens)
                    Toggle("Hide Ligands & Hetero", isOn: $appState.filterLigands)
                    Toggle("Hide Sidechains (Backbone only)", isOn: $appState.filterSideChains)
                }

                Section(header: Text("RESIDUE 3D LABELS")) {
                    Picker("Label Density", selection: $appState.labelMode) {
                        ForEach(LabelMode.allCases, id: \.self) { mode in
                            Text(mode.displayName).tag(mode)
                        }
                    }
                }

                Section(header: Text("INTERACTION HIGHLIGHTS")) {
                    Toggle("Highlight Disulfide Bridges (S-S)", isOn: $appState.highlightDisulfides)
                    Toggle("Show Polar Contacts (H-Bonds)", isOn: $appState.showPolarContacts)
                }

                if !appState.molecule.disulfideBonds.isEmpty {
                    Section(header: Text("DISULFIDE BONDS (\(appState.molecule.disulfideBonds.count))")) {
                        ForEach(appState.molecule.disulfideBonds) { ss in
                            HStack {
                                Circle().fill(Color.yellow).frame(width: 8, height: 8)
                                Text("CYS \(ss.cys1Seq) — CYS \(ss.cys2Seq)")
                                    .font(.system(size: 14, weight: .semibold))
                                Spacer()
                                Text(String(format: "%.2f Å", ss.distance))
                                    .font(.system(size: 13, weight: .bold, design: .monospaced))
                                    .foregroundColor(.yellow)
                            }
                        }
                    }
                }

                if !appState.molecule.polarContacts.isEmpty {
                    Section(header: Text("POLAR CONTACTS (\(appState.molecule.polarContacts.count))")) {
                        ForEach(appState.molecule.polarContacts.prefix(25)) { pc in
                            HStack {
                                Circle().fill(Color.cyan).frame(width: 8, height: 8)
                                Text("\(pc.res1Name)\(pc.res1Seq):\(pc.atom1Name) → \(pc.res2Name)\(pc.res2Seq):\(pc.atom2Name)")
                                    .font(.system(size: 12, weight: .semibold))
                                Spacer()
                                Text(String(format: "%.2f Å", pc.distance))
                                    .font(.system(size: 12, weight: .bold, design: .monospaced))
                                    .foregroundColor(.cyan)
                            }
                        }
                    }
                }
            }
            .navigationTitle("Inspector & Settings")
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
